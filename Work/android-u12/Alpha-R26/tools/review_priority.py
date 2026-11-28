"""Deterministic train-only review worklist. No teacher inference, labels, or training grants."""
import argparse, json, os
from pathlib import Path
from video_label_review import bound, canon, exact, need, parse, sha, verify
from recovery_scheduler import safe_path, PROTECTED

SPLITS={'train','validation','calibration','blind'}
HARD={'UNASSESSABLE','OCCLUDED_CONTACT','OUTSIDE_FRAME','BOUNCE','MISS'}

def worklist(root,manifest,manifest_sha,frozen,frozen_sha,limit):
    root=Path(root).resolve();need(not any(p.lower() in PROTECTED for p in root.parts),'Protected root')
    need(type(limit) is int and 1<=limit<=250,'Batch limit')
    _,raw=bound(root,manifest,manifest_sha);doc=parse(raw);exact(doc,'schema kind reviews')
    need(type(doc['schema']) is int and doc['schema']==1 and doc['kind']=='video-review-split-plan' and isinstance(doc['reviews'],list) and 1<=len(doc['reviews'])<=500,'Invalid split manifest')
    _,raw=bound(root,frozen,frozen_sha);f=parse(raw)
    exact(f,'schema kind manifest_sha256 counts reviews exact_image_hash_check near_duplicate_check training_permitted independent_ground_truth_verified physical_validation_proof')
    need(type(f['schema']) is int and f['schema']==1 and f['kind']=='frozen-video-review-inventory' and f['manifest_sha256']==manifest_sha and f['exact_image_hash_check'] is True and f['near_duplicate_check'] is False and all(f[k] is False for k in ('training_permitted','independent_ground_truth_verified','physical_validation_proof')),'Frozen review inventory contract')
    need(isinstance(f['reviews'],list) and len(f['reviews'])==len(doc['reviews']),'Inventory length mismatch')
    plans={};counts={k:0 for k in SPLITS};paths=set()
    for r in f['reviews']:
        exact(r,'plan_sha256 head_sha256 source_sha256 split candidates');need(r['plan_sha256'] not in plans and r['split'] in SPLITS and type(r['candidates']) is int and r['candidates']>=0,'Invalid inventory row');plans[r['plan_sha256']]=r;counts[r['split']]+=r['candidates']
    need(counts==f['counts'],'Frozen counts mismatch')
    selected=[];seen=set()
    for r in doc['reviews']:
        exact(r,'directory plan_sha256 head_sha256 split');h=r['plan_sha256'];p=plans.get(h)
        need(p is not None and h not in seen and r['directory'] not in paths and r['split']==p['split'] and r['head_sha256']==p['head_sha256'],'Split or head mismatch');seen.add(h);paths.add(r['directory'])
        if r['split']!='train':continue # never open validation/calibration/blind review folders
        folder,plan,head,n=verify(root,r['directory'],h)
        need(n>0 and head==p['head_sha256'] and plan['source_sha256']==p['source_sha256'] and len(plan['candidates'])==p['candidates'],'Stale train review')
        revisions=sorted((folder/'revisions').iterdir());latest=parse(bound(folder,'revisions/'+revisions[-1].name,head)[1]);previous={}
        if n>1:
            prev=revisions[-2];previous={l['id']:l for l in parse(bound(folder,'revisions/'+prev.name,prev.name[7:-5])[1])['labels']}
        by_id={c['id']:c for c in plan['candidates']};m=plan['metadata']
        for l in latest['labels']:
            c=by_id[l['id']];prior=previous.get(l['id']);reasons=[]
            if l['state'] in HARD:reasons.append('DIFFICULT_DECLARED_STATE')
            if len(l['points_xy'])>1:reasons.append('MULTIPLE_CONTACTS')
            if prior is not None and (l['state'],l['points_xy'])!=(prior['state'],prior['points_xy']):reasons.append('REVIEW_CORRECTION')
            if not reasons:reasons=['ROUTINE_REVIEW']
            group=tuple(m[k] for k in ('session_id','board_id','device_id','pose_id','light_id'))
            selected.append(dict(plan_sha256=h,head_sha256=head,candidate_id=l['id'],before_sha256=c['before']['sha256'],after_sha256=c['after']['sha256'],state=l['state'],source_kind=m['source_kind'],group=list(group),reasons=reasons,priority=sum({'DIFFICULT_DECLARED_STATE':3,'MULTIPLE_CONTACTS':2,'REVIEW_CORRECTION':4,'ROUTINE_REVIEW':0}[v] for v in reasons)))
    need(seen==set(plans),'Frozen plan set mismatch')
    # Deterministic priority with a group quota preference; exact image-pair duplicate suppression.
    selected.sort(key=lambda r:(-r['priority'],r['plan_sha256'],r['candidate_id']))
    unique=[];pairs=set()
    for r in selected:
        pair=(r['before_sha256'],r['after_sha256'])
        if pair not in pairs:pairs.add(pair);unique.append(r)
    out=[];used={};pending=list(unique)
    while pending and len(out)<limit:
        i=min(range(len(pending)),key=lambda i:(used.get(tuple(pending[i]['group']),0),-pending[i]['priority'],pending[i]['plan_sha256'],pending[i]['candidate_id']))
        r=pending.pop(i);g=tuple(r['group']);used[g]=used.get(g,0)+1;out.append(r)
    return dict(schema=1,kind='train-review-priority-worklist',manifest_sha256=manifest_sha,frozen_sha256=frozen_sha,available=len(selected),exact_pair_duplicates=len(selected)-len(unique),items=out,teacher_inference=False,near_duplicate_check=False,training_permitted=False,physical_validation_proof=False)

def main():
    p=argparse.ArgumentParser(description=__doc__);p.add_argument('--root',required=True);p.add_argument('--manifest',required=True);p.add_argument('--manifest-sha256',required=True);p.add_argument('--frozen',required=True);p.add_argument('--frozen-sha256',required=True);p.add_argument('--limit',type=int,default=100);p.add_argument('--output',required=True);a=p.parse_args();root=Path(a.root).resolve()
    r=worklist(root,a.manifest,a.manifest_sha256,a.frozen,a.frozen_sha256,a.limit);o=safe_path(root,a.output,missing=True)
    with o.open('xb') as f:f.write(canon(r));f.flush();os.fsync(f.fileno())
    print(json.dumps({'selected':len(r['items']),'training_permitted':False}));return 0
if __name__=='__main__':raise SystemExit(main())
