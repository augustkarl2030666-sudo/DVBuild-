"""Offline end-to-end preflight of R07–R15 review evidence. Never grants training rights."""
import argparse, json, os
from pathlib import Path
from recovery_scheduler import safe_path, PROTECTED
from video_label_review import bound, canon, exact, need, parse, verify, get_review, STATES
from video_slice import evaluate_reference
from review_leakage_audit import evaluate as leakage
from model_intake import evaluate as intake

PARTS=('train','validation','calibration','blind')

def evaluate(root, manifest, manifest_sha):
    root=Path(root).resolve();need(not any(p.lower() in PROTECTED for p in root.parts),'Protected root')
    _,raw=bound(root,manifest,manifest_sha);m=parse(raw)
    exact(m,'schema kind audit audit_sha256 sources model model_sha256 tolerance_us')
    need(type(m['schema']) is int and m['schema']==1 and m['kind']=='training-preflight','Invalid preflight manifest')
    need(type(m['tolerance_us']) is int and 0<=m['tolerance_us']<=500000,'Invalid timing tolerance')
    _,raw=bound(root,m['audit'],m['audit_sha256']);a=parse(raw)
    l=leakage(root,m['audit'],m['audit_sha256'])
    _,raw=bound(root,a['split_manifest'],a['split_manifest_sha256']);split=parse(raw)
    need(isinstance(m['sources'],list) and len(m['sources'])==len(split['reviews']),'Source inventory mismatch')
    sources={}
    for row in m['sources']:
        exact(row,'plan_sha256 video manifest manifest_sha256 reference reference_sha256')
        key=row['plan_sha256'];need(key not in sources,'Repeated source row');sources[key]=row
    counts={k:{'reviews':0,'declared_owner_reviews':0,'states':{s:0 for s in sorted(STATES)},'uncertain_intervals':0,'reference_events':0,'missed_events':0,'extra_candidates':0} for k in PARTS}
    rows=[];used=set();blockers=[]
    for row in split['reviews']:
        h=row['plan_sha256'];need(h in sources and h not in used,'Missing or repeated source binding');used.add(h);src=sources[h]
        folder,p,head,n=verify(root,row['directory'],h)
        need(n>0 and head==row['head_sha256'],'Review head changed')
        original,blobs=get_review(root,src['video'],src['manifest'],src['manifest_sha256'])
        need(original==p and canon(original)==(folder/'plan.json').read_bytes(),'Original video manifest/review mismatch')
        for k,v in blobs.items():need(bound(folder,'blobs/'+k,k,len(v))[1]==v,'Original frame bytes mismatch')
        timing=evaluate_reference(root,src['video'],src['manifest'],src['manifest_sha256'],src['reference'],src['reference_sha256'],m['tolerance_us'])
        rev=sorted((folder/'revisions').iterdir())[-1]
        labels=parse(bound(folder,'revisions/'+rev.name,head)[1])['labels']
        c=counts[row['split']];c['reviews']+=1;c['declared_owner_reviews']+=int(p['metadata']['source_kind']=='owner-authorized-review');c['uncertain_intervals']+=len(p['uncertain_intervals'])
        for label in labels:c['states'][label['state']]+=1
        c['reference_events']+=timing['reference_count'];c['missed_events']+=timing['missed'];c['extra_candidates']+=timing['extra']
        rows.append(dict(plan_sha256=h,head_sha256=head,split=row['split'],source_sha256=p['source_sha256'],manifest_sha256=src['manifest_sha256'],reference_sha256=src['reference_sha256'],matched=timing['matched'],missed=timing['missed'],extra=timing['extra']))
    need(used==sources.keys(),'Unbound source rows')
    if l['status']!='NO_CONFLICTS_DETECTED':blockers.append('LEAKAGE_REVIEW_REQUIRED')
    if any(not counts[k]['declared_owner_reviews'] for k in PARTS):blockers.append('REAL_SPLIT_COVERAGE_MISSING')
    if not counts['train']['states']['VISIBLE_CONTACT']:blockers.append('VISIBLE_TRAIN_CONTACTS_MISSING')
    if any(c['missed_events'] or c['extra_candidates'] for c in counts.values()):blockers.append('TIMING_DISCREPANCIES')
    if any(c['uncertain_intervals'] for c in counts.values()):blockers.append('UNCERTAIN_INTERVALS_REVIEW_REQUIRED')
    need((m['model'] is None)==(m['model_sha256'] is None),'Incomplete model binding')
    model=None if m['model'] is None else intake(root,m['model'],m['model_sha256'])
    if model is None:blockers.append('MODEL_ARTIFACTS_MISSING')
    blockers.extend(['TRAINING_RIGHTS_NOT_VERIFIED','INDEPENDENT_GROUND_TRUTH_NOT_VERIFIED','MODEL_PROVENANCE_LICENSE_AND_FORMAT_NOT_VERIFIED'])
    return dict(schema=1,kind='training-preflight-report',manifest_sha256=manifest_sha,split_manifest_sha256=a['split_manifest_sha256'],counts=counts,reviews=rows,leakage_status=l['status'],model_intake=model,blockers=blockers,status='BLOCKED',training_permitted=False,baseline_permitted=False,release_permitted=False)

def main():
    p=argparse.ArgumentParser(description=__doc__);p.add_argument('--root',required=True);p.add_argument('--manifest',required=True);p.add_argument('--manifest-sha256',required=True);p.add_argument('--output',required=True);a=p.parse_args();root=Path(a.root).resolve();r=evaluate(root,a.manifest,a.manifest_sha256)
    with safe_path(root,a.output,missing=True).open('xb') as f:f.write(canon(r));f.flush();os.fsync(f.fileno())
    print(json.dumps({'status':r['status'],'blockers':r['blockers']}));return 2
if __name__=='__main__':raise SystemExit(main())
