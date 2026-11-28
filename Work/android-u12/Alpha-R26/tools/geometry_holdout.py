"""D04a development-only normalized board reference, not detector or score evidence."""
import argparse,json,math,os
from pathlib import Path
import numpy as np
from dartscribe_contact_reference import fit_homography,project,board_crossing
from video_label_review import bound,canon,exact,need,parse
from recovery_scheduler import safe_path,PROTECTED

RINGS=('bull_inner','bull_outer','treble_inner','treble_outer','double_inner','double_outer')
FIT={(r,i) for r in ('treble_inner','double_outer') for i in range(0,20,2)}
ALL={(r,i) for r in RINGS for i in range(20)}|{('center',None)}

def evaluate(root,manifest,manifest_hash):
    root=Path(root).resolve();need(not any(p.lower() in PROTECTED for p in root.parts),'Protected root')
    _,raw=bound(root,manifest,manifest_hash);m=parse(raw)
    exact(m,'schema kind image_path image_sha256 width height normalized_radii points provenance')
    need(type(m['schema']) is int and m['schema']==1 and m['kind']=='normalized-board-holdout' and m['provenance'] in ('synthetic-fixture','declared-human-landmarks'),'Invalid reference contract')
    w,h=m['width'],m['height'];need(type(w) is int and type(h) is int and 0<w<=4096 and 0<h<=4096 and w*h<=8_000_000,'Image budget')
    header=f'P5\n{w} {h}\n255\n'.encode();_,image=bound(root,m['image_path'],m['image_sha256'],len(header)+w*h)
    need(image.startswith(header) and len(image)==len(header)+w*h,'PGM dimension mismatch')
    radii=m['normalized_radii'];exact(radii,' '.join(RINGS));rs=[radii[r] for r in RINGS]
    need(all(type(v) in (int,float) and math.isfinite(v) for v in rs) and 0<rs[0] and rs[-1]==1 and all(a<b for a,b in zip(rs,rs[1:])),'Invalid normalized ring profile')
    points={};pixels=set()
    need(isinstance(m['points'],list) and len(m['points'])<=len(ALL),'Landmark budget')
    for row in m['points']:
        exact(row,'ring boundary pixel_xy');ring,slot=row['ring'],row['boundary'];xy=row['pixel_xy']
        need(isinstance(ring,str) and (slot is None if ring=='center' else type(slot) is int),'Invalid landmark identity')
        key=(ring,slot);need(key in ALL and key not in points,'Duplicate or unknown landmark')
        need(isinstance(xy,list) and len(xy)==2 and all(type(v) in (int,float) and math.isfinite(v) for v in xy) and 0<=xy[0]<w and 0<=xy[1]<h,'Landmark outside original pixels')
        need(tuple(xy) not in pixels,'Duplicate pixel across semantic landmarks');pixels.add(tuple(xy));points[key]=xy
    need(FIT<=points.keys(),'Required predeclared fit landmarks missing')
    def xy(key):return (0,0) if key[0]=='center' else board_crossing(radii[key[0]],key[1])
    fit=sorted(FIT);matrix=fit_homography([xy(k) for k in fit],[points[k] for k in fit]);denom=1-float(np.linalg.norm(matrix[2,:2]));need(denom>0.20,'Continuous denominator <=0.20')
    need(abs(float(np.linalg.det(matrix)))>1e-9,'Degenerate projective mapping')
    # Preserve semantic orientation; residuals in pixels only, no score/mm inference.
    def residuals(keys):
        if not keys:return []
        return [float(v) for v in np.linalg.norm(project(matrix,[xy(k) for k in keys])-np.asarray([points[k] for k in keys]),axis=1)]
    def stats(values,expected):
        return dict(observed=len(values),expected=expected,median_px=float(np.median(values)) if values else None,p95_px=sorted(values)[math.ceil(.95*len(values))-1] if values else None,max_px=max(values) if values else None)
    checks=sorted(points.keys()-FIT,key=lambda k:(k[0],-1 if k[1] is None else k[1]));all_checks=ALL-FIT
    groups={r:stats(residuals([k for k in checks if k[0]==r]),sum(k[0]==r for k in all_checks)) for r in (*RINGS,'center')}
    return dict(schema=1,kind='normalized-board-holdout-report',manifest_sha256=manifest_hash,image_sha256=m['image_sha256'],provenance=m['provenance'],fit=stats(residuals(fit),len(FIT)),holdout=stats(residuals(checks),len(all_checks)),per_ring=groups,continuous_denominator_min=denom,matrix=matrix.tolist(),same_image_holdout=True,independent_dataset=False,physical_validation_proof=False,scoring_validated=False,training_permitted=False)

def main():
    p=argparse.ArgumentParser(description=__doc__);p.add_argument('--root',required=True);p.add_argument('--manifest',required=True);p.add_argument('--manifest-sha256',required=True);p.add_argument('--output',required=True);a=p.parse_args();root=Path(a.root).resolve();report=evaluate(root,a.manifest,a.manifest_sha256);out=safe_path(root,a.output,missing=True)
    with out.open('xb') as f:f.write(canon(report));f.flush();os.fsync(f.fileno())
    print(json.dumps({'holdout':report['holdout'],'physical_validation_proof':False}));return 0
if __name__=='__main__':raise SystemExit(main())
