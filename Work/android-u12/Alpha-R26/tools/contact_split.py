"""Validate declared contact-data splits against existing diagnostic sequence bytes.
This does not grant training consent, verify group identities, or detect near duplicates.
"""
from collections import Counter
from pathlib import Path
import argparse
import json
from board_replay import captures, fields, load, relative, require, sha, token

GROUPS='source session room board device throw turn'
SPLITS=('train','validation','calibration','blind')

def validate(path):
    path=captures.project_path(path); data=load(path)
    fields(data,'schema kind sequences'); require(type(data['schema']) is int and data['schema']==1 and data['kind']=='contact-diagnostic-splits','Unsupported split manifest')
    require(type(data['sequences']) is list and bool(data['sequences']),'No sequence rows')
    assigned={}; ids=set(); counts=Counter(); image_counts=Counter()
    for row in data['sequences']:
        fields(row,'sequence sequence_sha256 split groups'); split=row['split']; require(split in SPLITS,'Invalid split')
        fields(row['groups'],GROUPS); require(all(token(x) for x in row['groups'].values()),'Missing declared grouping identity')
        directory=relative(path.parent,row['sequence']); info=captures.validate_sequence(directory)
        require(sha(directory/'manifest.json')==row['sequence_sha256'],'Sequence manifest checksum mismatch')
        require(info['sequence_id'] not in ids,'Duplicate sequence'); ids.add(info['sequence_id'])
        # Diagnostic source contract explicitly disallows training, even if user declares a partition.
        keys=list(row['groups'].items())+[('sequence',info['sequence_id'])]+[('image',f['image_sha256']) for f in info['frames']]
        for key in keys:
            require(key not in assigned or assigned[key]==split,'Split leakage: '+key[0]); assigned[key]=split
        counts[split]+=1;image_counts[split]+=len(info['frames'])
    return dict(result='COMPUTED',manifest_sha256=sha(path),sequence_counts={s:counts[s] for s in SPLITS},frame_counts={s:image_counts[s] for s in SPLITS},declared_identity_groups_only=True,exact_image_hash_check=True,near_duplicate_check=False,training_permitted=False,independent_ground_truth_verified=False,physical_validation_proof=False)

def main():
    p=argparse.ArgumentParser(description=__doc__);p.add_argument('--manifest',type=Path,required=True);p.add_argument('--output',type=Path,required=True);a=p.parse_args();out=captures.project_path(a.output); report=validate(a.manifest)
    with out.open('x',encoding='utf-8') as f:json.dump(report,f,indent=2,allow_nan=False)
    print(json.dumps(report,indent=2));return 0
if __name__=='__main__':raise SystemExit(main())
