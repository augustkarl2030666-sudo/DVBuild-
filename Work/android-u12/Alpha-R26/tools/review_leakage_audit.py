"""Review-only cross-split similarity and declared lineage audit. No training permission."""
import argparse,json,os
from pathlib import Path
import numpy as np
from recovery_scheduler import safe_path,PROTECTED
from video_label_review import bound,canon,exact,need,parse,verify,HEX
from video_slice import MAX_PIXELS

MAX_IMAGES=1200
MAX_PAIRS=300000
MAX_TOTAL_BYTES=256*1024*1024
SIDE=16
MAE_LIMIT=4.0  # diagnostic threshold; not calibrated on actual dart data

def thumbnail(raw,w,h):
    need(type(w) is int and type(h) is int and 0<w and 0<h and w*h<=MAX_PIXELS,'Image budget')
    header=f'P5\n{w} {h}\n255\n'.encode();need(raw.startswith(header) and len(raw)==len(header)+w*h,'Invalid original PGM bytes')
    a=np.frombuffer(raw,dtype=np.uint8,offset=len(header)).reshape(h,w)
    # Deterministic grid mean, including low-resolution fixtures. Not invariant to crop/rotation.
    ys=np.linspace(0,h,SIDE+1,dtype=int);xs=np.linspace(0,w,SIDE+1,dtype=int)
    return np.array([[a[ys[y]:max(ys[y]+1,ys[y+1]),xs[x]:max(xs[x]+1,xs[x+1])].mean() for x in range(SIDE)] for y in range(SIDE)],dtype=np.float32)

def ancestry(rows,source_parts):
    need(isinstance(rows,list) and 1<=len(rows)<=2000,'Lineage inventory budget')
    parents={}
    for r in rows:
        exact(r,'source_sha256 parent_sha256');s,p=r['source_sha256'],r['parent_sha256'];need(isinstance(s,str) and HEX.fullmatch(s) and s not in parents and (p is None or isinstance(p,str) and HEX.fullmatch(p)),'Invalid lineage identity');parents[s]=p
    need(set(source_parts)<=parents.keys(),'Missing reviewed source lineage')
    roots={}
    for s in parents:
        chain=set();x=s
        while x is not None:
            need(x in parents and x not in chain,'Missing ancestor or lineage cycle');chain.add(x);last=x;x=parents[x]
        roots[s]=last
    by_root={};conflicts=[]
    for s,part in sorted(source_parts.items()):by_root.setdefault(roots[s],set()).add(part)
    for r,parts in sorted(by_root.items()):
        if len(parts)>1:conflicts.append(dict(root_sha256=r,splits=sorted(parts)))
    return conflicts

def evaluate(root,manifest,manifest_sha):
    root=Path(root).resolve();need(not any(p.lower() in PROTECTED for p in root.parts),'Protected root')
    _,raw=bound(root,manifest,manifest_sha);m=parse(raw);exact(m,'schema kind split_manifest split_manifest_sha256 lineage')
    need(type(m['schema']) is int and m['schema']==1 and m['kind']=='review-leakage-audit','Invalid audit manifest')
    _,raw=bound(root,m['split_manifest'],m['split_manifest_sha256']);split=parse(raw);exact(split,'schema kind reviews')
    need(type(split['schema']) is int and split['schema']==1 and split['kind']=='video-review-split-plan' and isinstance(split['reviews'],list) and 1<=len(split['reviews'])<=500,'Invalid split manifest')
    images={};sources={};groups={};plans=set();total=0;exact_conflicts=[]
    for row in split['reviews']:
        exact(row,'directory plan_sha256 head_sha256 split');part=row['split'];need(part in ('train','validation','calibration','blind'),'Invalid split')
        folder,p,head,n=verify(root,row['directory'],row['plan_sha256']);need(n>0 and head==row['head_sha256'] and row['plan_sha256'] not in plans,'Stale or repeated review');plans.add(row['plan_sha256'])
        meta=p['metadata'];need(meta['source_kind']!='synthetic-test' or part=='train','Synthetic review outside train')
        s=p['source_sha256'];need(s not in sources or sources[s]==part,'Exact source cross-split');sources[s]=part
        for key in ('session_id','room_id','board_id','device_id'):
            g=(key,meta[key]);need(g not in groups or groups[g]==part,'Declared group leakage');groups[g]=part
        for f in sorted((folder/'blobs').iterdir()):
            h=f.name
            if (h,part) in images:continue
            need(len(images)<MAX_IMAGES,'Image audit budget exceeded');_,data=bound(folder,'blobs/'+h,h,MAX_PIXELS+128);total+=len(data);need(total<=MAX_TOTAL_BYTES,'Audit byte budget exceeded')
            images[h,part]=thumbnail(data,p['width'],p['height'])
    lineage=ancestry(m['lineage'],sources)
    entries=sorted(images);pairs=sum(a[1]!=b[1] for i,a in enumerate(entries) for b in entries[i+1:]);need(pairs<=MAX_PAIRS,'Pair audit budget exceeded')
    similar=[]
    for i,a in enumerate(entries):
        for b in entries[i+1:]:
            if a[1]==b[1]:continue
            dist=float(np.abs(images[a]-images[b]).mean())
            if a[0]==b[0]:exact_conflicts.append([*a,*b])
            elif dist<=MAE_LIMIT:similar.append(dict(image_a=a[0],split_a=a[1],image_b=b[0],split_b=b[1],mean_absolute_luma=dist))
    return dict(schema=1,kind='review-leakage-report',manifest_sha256=manifest_sha,split_manifest_sha256=m['split_manifest_sha256'],image_split_entries=len(entries),cross_split_pairs=pairs,bytes_checked=total,threshold=MAE_LIMIT,exact_conflicts=exact_conflicts,similarity_candidates=similar,declared_ancestor_conflicts=lineage,status='REVIEW_REQUIRED' if exact_conflicts or similar or lineage else 'NO_CONFLICTS_DETECTED',lineage_declared_only=True,near_duplicate_completeness_verified=False,independent_ground_truth_verified=False,training_permitted=False,physical_validation_proof=False)

def main():
    p=argparse.ArgumentParser(description=__doc__);p.add_argument('--root',required=True);p.add_argument('--manifest',required=True);p.add_argument('--manifest-sha256',required=True);p.add_argument('--output',required=True);a=p.parse_args();root=Path(a.root).resolve();r=evaluate(root,a.manifest,a.manifest_sha256)
    with safe_path(root,a.output,missing=True).open('xb') as f:f.write(canon(r));f.flush();os.fsync(f.fileno())
    print(json.dumps({'status':r['status'],'pairs':r['cross_split_pairs'],'training_permitted':False}));return 2 if r['status']=='REVIEW_REQUIRED' else 0
if __name__=='__main__':raise SystemExit(main())
