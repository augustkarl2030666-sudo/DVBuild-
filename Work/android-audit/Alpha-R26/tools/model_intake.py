"""Offline candidate byte/provenance inventory; never load weights or authorize a model."""
import argparse, hashlib, json, os, re, stat
from pathlib import Path
from urllib.parse import urlsplit
from recovery_scheduler import safe_path, PROTECTED
from video_label_review import bound, canon, exact, need, parse, token

HASH=re.compile(r'[0-9a-f]{64}')
REV=re.compile(r'[0-9a-f]{40}')
LICENSE=re.compile(r'[A-Za-z0-9][A-Za-z0-9.+-]{0,79}')
LIMIT=512*1024*1024
ROLES={'weights','model-card','model-license','code-license','dataset-license','dataset-card','preprocessing'}
REQUIRED=ROLES.copy()

def file_receipt(root,row,remaining):
    exact(row,'role path sha256 bytes')
    role=row['role'];need(role in ROLES,'Unknown role')
    n=row['bytes'];h=row['sha256'];need(type(n) is int and 0<n<=remaining and isinstance(h,str) and HASH.fullmatch(h),'Invalid artifact budget or hash')
    p=safe_path(root,row['path']);info=p.stat();need(stat.S_ISREG(info.st_mode) and info.st_size==n,'Artifact size or type mismatch')
    need(role!='weights' or p.suffix.lower() in ('.onnx','.safetensors','.tflite','.pt'),'Unsupported weight suffix')
    # No deserialization, imports or execution, including .pt files.
    count=0;d=hashlib.sha256()
    with p.open('rb') as f:
        while data:=f.read(1024*1024):
            count+=len(data);need(count<=n,'Artifact grew during read');d.update(data)
    need(count==n and d.hexdigest()==h,'Artifact hash mismatch')
    return dict(row)

def evaluate(root,manifest,manifest_sha):
    root=Path(root).resolve();need(not any(x.lower() in PROTECTED for x in root.parts),'Protected root')
    _,raw=bound(root,manifest,manifest_sha);m=parse(raw)
    exact(m,'schema kind candidate_id sources licenses artifacts')
    need(type(m['schema']) is int and m['schema']==1 and m['kind']=='offline-model-candidate' and token(m['candidate_id']),'Invalid intake contract')
    exact(m['sources'],'model code dataset');exact(m['licenses'],'model code dataset')
    for k,s in m['sources'].items():
        exact(s,'url revision');u=s['url'];rev=s['revision'];need(isinstance(u,str) and len(u)<=512 and isinstance(rev,str) and REV.fullmatch(rev),'Unpinned source')
        q=urlsplit(u);need(q.scheme=='https' and q.hostname and q.username is None and q.password is None and not q.query and not q.fragment and bool(q.path.strip('/')),'Invalid source URL')
        lic=m['licenses'][k];need(isinstance(lic,str) and LICENSE.fullmatch(lic) and lic.lower() not in {'unknown','none','noassertion','unlicensed'},'Missing license identifier')
    rows=m['artifacts'];need(isinstance(rows,list) and 7<=len(rows)<=32,'Artifact inventory size')
    roles=set();paths=set();out=[];remaining=LIMIT
    for row in rows:
        r=file_receipt(root,row,remaining);p=safe_path(root,r['path']).resolve();need(p not in paths,'Repeated artifact path');paths.add(p);roles.add(r['role']);remaining-=r['bytes'];out.append(r)
    need(roles==REQUIRED,'Incomplete license, source or weight inventory')
    return dict(schema=1,kind='offline-model-intake-report',manifest_sha256=manifest_sha,candidate_id=m['candidate_id'],sources=m['sources'],declared_licenses=m['licenses'],artifacts=out,bytes_checked=LIMIT-remaining,byte_integrity_verified=True,upstream_origin_verified=False,license_compatibility_verified=False,format_validated=False,weights_loaded=False,training_permitted=False,baseline_permitted=False,release_permitted=False,status='BYTES_VERIFIED_REVIEW_REQUIRED')

def main():
    p=argparse.ArgumentParser(description=__doc__);p.add_argument('--root',required=True);p.add_argument('--manifest',required=True);p.add_argument('--manifest-sha256',required=True);p.add_argument('--output',required=True);a=p.parse_args();root=Path(a.root).resolve();r=evaluate(root,a.manifest,a.manifest_sha256)
    with safe_path(root,a.output,missing=True).open('xb') as f:f.write(canon(r));f.flush();os.fsync(f.fileno())
    print(json.dumps({'status':r['status'],'bytes_checked':r['bytes_checked'],'baseline_permitted':False}));return 0
if __name__=='__main__':raise SystemExit(main())
