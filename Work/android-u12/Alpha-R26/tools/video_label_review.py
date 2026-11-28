"""R08 offline review revisions for R07 optical candidates, never training authorization."""
import argparse
import hashlib
import json
import math
import os
from pathlib import Path
import re
import tempfile
from recovery_scheduler import safe_path, unique, lease, PROTECTED
from video_slice import digest, validate_meta, times_valid, MAX_BYTES, MAX_PIXELS, MAX_FRAMES

ROOT=Path(__file__).resolve().parents[1]
STATES={'VISIBLE_CONTACT','NO_NEW_CONTACT','OCCLUDED_CONTACT','OUTSIDE_FRAME','MISS','BOUNCE','REMOVAL','UNASSESSABLE'}
TOKEN=re.compile(r'[A-Za-z0-9_-]{1,64}')
HEX=re.compile(r'[a-f0-9]{64}')
MAX_REVISIONS=64

def need(ok,msg):
    if not ok:raise ValueError(msg)

def exact(obj,keys):
    need(isinstance(obj,dict) and set(obj)==set(keys.split()),'Unexpected document fields')

def token(x):return isinstance(x,str) and TOKEN.fullmatch(x) is not None

def canon(value):return (json.dumps(value,sort_keys=True,indent=2,allow_nan=False)+'\n').encode()

def sha(data):return hashlib.sha256(data).hexdigest()
def parse(data):return json.loads(data.decode('utf-8'),object_pairs_hook=unique)

def bound(root,path,expected,limit=8*1024*1024):
    p=safe_path(root,path);need(p.is_file() and 0<p.stat().st_size<=limit,'Input size or type')
    data=p.read_bytes();need(len(data)<=limit and sha(data)==expected,'Input hash mismatch');return p,data

def get_review(root,source,manifest,manifest_sha):
    mp,raw=bound(root,manifest,manifest_sha);m=parse(raw)
    need(type(m.get('schema')) is int and m['schema']==1 and m.get('kind')=='video-optical-review-candidates' and m.get('training_permitted') is False and m.get('physical_validation_proof') is False and m.get('scoring_validated') is False,'Not an R07 review manifest')
    validate_meta(m['metadata']);src=safe_path(root,source)
    need(src.is_file() and 0<src.stat().st_size<=MAX_BYTES and src.stat().st_size==m['source_bytes'] and digest(src)==m['source_sha256'],'Video hash mismatch')
    w,h=m['width'],m['height'];need(type(w) is int and type(h) is int and w>0 and h>0 and w*h<=MAX_PIXELS and m['rotation_applied'] is False and m['pixel_format']=='decoded-gray-pgm','Unsupported view')
    times=m['pts_us'];times_valid(times);need(0<len(times)<=MAX_FRAMES and m['frame_count']==len(times),'Invalid timeline')
    frames={};blobs={};header=f'P5\n{w} {h}\n255\n'.encode();total=0
    for f in m['frames']:
        exact(f,'index pts_us path sha256');i=f['index']
        need(type(i) is int and 0<=i<len(times) and i not in frames and f['pts_us']==times[i] and f['path']==f'frame-{i:06d}.pgm','Invalid frame identity')
        p,data=bound(root,(mp.parent.relative_to(root)/f['path']).as_posix(),f['sha256'],len(header)+w*h)
        need(len(data)==len(header)+w*h and data.startswith(header),'Invalid PGM bytes');total+=len(data);need(total<=MAX_BYTES,'Review bytes budget')
        frames[i]=dict(index=i,pts_us=times[i],sha256=f['sha256']);blobs[f['sha256']]=data
    items=[];last=-1
    for c in m['candidates']:
        before,change,after=(c[k] for k in ('before_index','change_index','after_index'))
        need(all(type(i) is int for i in (before,change,after)) and before in frames and after in frames and 0<=before<change<=after<len(times) and change>last and c['change_pts_us']==times[change] and c['state']=='OPTICAL_CHANGE_ONLY' and c['physical_contact_verified'] is False,'Invalid candidate binding')
        last=change;items.append(dict(id=f'candidate-{change:06d}',before=frames[before],after=frames[after],change_pts_us=times[change]))
    # Unknown intervals remain separate, not converted to negative samples.
    unknown=[]
    for c in m['uncertain_intervals']:
        a,b=c['start_index'],c['end_index'];need(type(a) is int and type(b) is int and a in frames and b in frames and a<=b and token(c['reason']),'Invalid uncertain interval')
        unknown.append(dict(start=frames[a],end=frames[b],reason=c['reason']))
    used={f['index'] for item in items for f in (item['before'],item['after'])}|{f['index'] for item in unknown for f in (item['start'],item['end'])}
    need(used==set(frames),'Unexpected extracted frame inventory')
    plan=dict(schema=1,kind='video-label-review-plan',source_sha256=m['source_sha256'],manifest_sha256=manifest_sha,metadata=m['metadata'],width=w,height=h,coordinate_space='decoded-luma-original-pixel',candidates=items,uncertain_intervals=unknown,training_permitted=False,physical_validation_proof=False)
    return plan,blobs

def init(root,source,manifest,manifest_sha,output):
    root=Path(root).resolve();need(not any(p.lower() in PROTECTED for p in root.parts),'Protected root')
    out=safe_path(root,output,missing=True);need(not out.exists() and out.parent.is_dir(),'New output directory required')
    plan,blobs=get_review(root,source,manifest,manifest_sha)
    with tempfile.TemporaryDirectory(prefix='.review-',dir=out.parent) as d:
        stage=Path(d)/'stage';stage.mkdir();(stage/'blobs').mkdir();(stage/'revisions').mkdir()
        for h,data in blobs.items():(stage/'blobs'/h).write_bytes(data)
        (stage/'plan.json').write_bytes(canon(plan));(stage/'template.json').write_bytes(canon(dict(schema=1,kind='video-label-review-submission',plan_sha256=sha(canon(plan)),parent_sha256=None,reviewer_id=None,annotation_origin=None,labels=[dict(id=x['id'],state='UNREVIEWED',points_xy=[],review_ms=None) for x in plan['candidates']])))
        with lease(safe_path(root,(out.parent.relative_to(root)/'.video-label-publish.lock').as_posix(),missing=True)):
            need(not out.exists(),'Output already exists');stage.rename(out)
    return dict(plan_sha256=sha(canon(plan)),candidates=len(plan['candidates']),blobs=len(blobs),training_permitted=False)

def validate_submission(plan,plan_hash,doc,parent):
    exact(doc,'schema kind plan_sha256 parent_sha256 reviewer_id annotation_origin labels')
    expected='synthetic-fixture' if plan['metadata']['source_kind']=='synthetic-test' else 'human-observation'
    need(type(doc['schema']) is int and doc['schema']==1 and doc['kind']=='video-label-review-submission' and doc['plan_sha256']==plan_hash and doc['parent_sha256']==parent and token(doc['reviewer_id']) and doc['annotation_origin']==expected,'Invalid revision binding or origin')
    ids={x['id'] for x in plan['candidates']};seen=set()
    need(isinstance(doc['labels'],list),'Labels must be a list')
    for row in doc['labels']:
        exact(row,'id state points_xy review_ms');i,s,pts,ms=(row[k] for k in ('id','state','points_xy','review_ms'))
        need(i in ids and i not in seen and s in STATES and type(ms) is int and 0<=ms<=86400000,'Invalid label or review duration');seen.add(i)
        need(isinstance(pts,list) and (1<=len(pts)<=3 if s=='VISIBLE_CONTACT' else not pts),'Invalid point count')
        for p in pts:need(isinstance(p,list) and len(p)==2 and all(type(v) in (int,float) and math.isfinite(v) for v in p) and 0<=p[0]<plan['width'] and 0<=p[1]<plan['height'],'Invalid original-pixel point')
        need(len({tuple(p) for p in pts})==len(pts),'Duplicate reference point')
    need(seen==ids,'Complete explicit candidate review required')

def verify(root,directory,expected_plan):
    folder=safe_path(root,directory);pp,raw=bound(folder,'plan.json',expected_plan);plan=parse(raw);need(canon(plan)==raw and plan['training_permitted'] is False and plan['physical_validation_proof'] is False,'Invalid plan bytes')
    hashes={f['sha256'] for item in plan['candidates'] for f in (item['before'],item['after'])}|{f['sha256'] for item in plan['uncertain_intervals'] for f in (item['start'],item['end'])}
    bd=safe_path(folder,'blobs');need({p.name for p in bd.iterdir()}==hashes,'Blob inventory mismatch')
    for h in hashes:need(isinstance(h,str) and HEX.fullmatch(h) is not None,'Invalid blob hash');bound(folder,'blobs/'+h,h,MAX_PIXELS+128)
    rd=safe_path(folder,'revisions');files=sorted(rd.iterdir());need(len(files)<=MAX_REVISIONS,'Revision limit');parent=None
    for i,p in enumerate(files,1):
        need(re.fullmatch(rf'{i:06d}-[a-f0-9]{{64}}\.json',p.name) is not None,'Revision sequence mismatch');h=p.name[7:-5];_,data=bound(folder,'revisions/'+p.name,h);doc=parse(data);need(canon(doc)==data,'Revision encoding mismatch');validate_submission(plan,expected_plan,doc,parent);parent=h
    return folder,plan,parent,len(files)

def append(root,directory,expected_plan,expected_parent,submission,submission_sha):
    root=Path(root).resolve();need(not any(p.lower() in PROTECTED for p in root.parts),'Protected root')
    folder=safe_path(root,directory)
    with lease(safe_path(folder,'.revision.lock',missing=True)):
        folder,plan,parent,n=verify(root,directory,expected_plan);need(parent==expected_parent and n<MAX_REVISIONS,'Revision conflict or limit')
        p,raw=bound(root,submission,submission_sha);doc=parse(raw);validate_submission(plan,expected_plan,doc,parent)
        data=canon(doc);h=sha(data);target=folder/'revisions'/f'{n+1:06d}-{h}.json'
        # Stage on the same filesystem, publish under the cooperative lock.
        fd,name=tempfile.mkstemp(prefix='.revision-',dir=folder)
        try:
            with os.fdopen(fd,'wb') as f:f.write(data);f.flush();os.fsync(f.fileno())
            need(not target.exists(),'Revision already exists');os.replace(name,target)
        finally:
            if os.path.exists(name):os.unlink(name)
        return dict(revision=n+1,head_sha256=h,training_permitted=False,physical_validation_proof=False)


def freeze_splits(root,manifest,manifest_sha,output):
    """Freeze a review-only dataset inventory, not a grant of data rights."""
    root=Path(root).resolve();need(not any(p.lower() in PROTECTED for p in root.parts),'Protected root')
    _,raw=bound(root,manifest,manifest_sha);doc=parse(raw);exact(doc,'schema kind reviews')
    need(type(doc['schema']) is int and doc['schema']==1 and doc['kind']=='video-review-split-plan' and isinstance(doc['reviews'],list) and 1<=len(doc['reviews'])<=500,'Invalid split plan')
    splits=('train','validation','calibration','blind');counts={k:0 for k in splits};assigned={};plans=set();rows=[]
    for row in doc['reviews']:
        exact(row,'directory plan_sha256 head_sha256 split');part=row['split'];need(part in splits,'Invalid split')
        _,plan,head,n=verify(root,row['directory'],row['plan_sha256'])
        need(n>0 and head==row['head_sha256'] and row['plan_sha256'] not in plans,'Unreviewed, stale or repeated plan');plans.add(row['plan_sha256'])
        meta=plan['metadata'];need(meta['source_kind']!='synthetic-test' or part=='train','Synthetic review may only belong to train')
        keys=[('source',plan['source_sha256'])]+[(k,meta[k]) for k in ('session_id','room_id','board_id','device_id')]
        keys+= [('image',f['sha256']) for item in plan['candidates'] for f in (item['before'],item['after'])]
        keys+= [('image',f['sha256']) for item in plan['uncertain_intervals'] for f in (item['start'],item['end'])]
        for key in keys:
            need(key not in assigned or assigned[key]==part,'Split leakage: '+key[0]);assigned[key]=part
        rows.append(dict(plan_sha256=row['plan_sha256'],head_sha256=head,source_sha256=plan['source_sha256'],split=part,candidates=len(plan['candidates'])))
        counts[part]+=len(plan['candidates'])
    report=dict(schema=1,kind='frozen-video-review-inventory',manifest_sha256=manifest_sha,counts=counts,reviews=rows,exact_image_hash_check=True,near_duplicate_check=False,training_permitted=False,independent_ground_truth_verified=False,physical_validation_proof=False)
    out=safe_path(root,output,missing=True);need(out.parent.is_dir(),'Output parent required')
    with out.open('xb') as f:f.write(canon(report));f.flush();os.fsync(f.fileno())
    return report

def main():
    p=argparse.ArgumentParser(description=__doc__);sub=p.add_subparsers(dest='action',required=True)
    a=sub.add_parser('freeze');a.add_argument('--manifest',required=True);a.add_argument('--manifest-sha256',required=True);a.add_argument('--output',required=True)
    a=sub.add_parser('init');a.add_argument('--source',required=True);a.add_argument('--manifest',required=True);a.add_argument('--manifest-sha256',required=True);a.add_argument('--output',required=True)
    for name in ('verify','append'):
        a=sub.add_parser(name);a.add_argument('--directory',required=True);a.add_argument('--plan-sha256',required=True)
        if name=='verify':a.add_argument('--head-sha256',required=True)
        if name=='append':a.add_argument('--parent-sha256',required=True);a.add_argument('--submission',required=True);a.add_argument('--submission-sha256',required=True)
    a=p.parse_args()
    if a.action=='freeze':r=freeze_splits(ROOT,a.manifest,a.manifest_sha256,a.output)
    elif a.action=='init':r=init(ROOT,a.source,a.manifest,a.manifest_sha256,a.output)
    elif a.action=='append':r=append(ROOT,a.directory,a.plan_sha256,None if a.parent_sha256=='NONE' else a.parent_sha256,a.submission,a.submission_sha256)
    else:
        _,_,head,n=verify(ROOT,a.directory,a.plan_sha256);need(head==(None if a.head_sha256=='NONE' else a.head_sha256),'Pinned head mismatch');r=dict(head_sha256=head,revisions=n,training_permitted=False,physical_validation_proof=False)
    print(json.dumps(r,indent=2));return 0
if __name__=='__main__':raise SystemExit(main())
