"""Bounded CPU integration smoke: generated video -> review -> paired tensors -> heatmap.
No external inputs or weights; no real training, calibration, validation or deployment.
"""
import argparse,json,math,shutil,subprocess,tempfile,time
from pathlib import Path
import numpy as np
from video_slice import slice_video,Config
from video_label_review import init,append,verify,bound,parse,canon,sha,need
from recovery_scheduler import safe_path

SIDE=32
SEED=20261126

def paired_tensors(root,directory,plan_sha,head_sha):
    folder,p,head,n=verify(root,directory,plan_sha)
    need(n>0 and head==head_sha and p['metadata']['source_kind']=='synthetic-test','Synthetic reviewed head required')
    need(p['width']==SIDE and p['height']==SIDE,'Fixed fixture resolution required')
    rev=sorted((folder/'revisions').iterdir())[-1];doc=parse(bound(folder,'revisions/'+rev.name,head)[1]);need(doc['annotation_origin']=='synthetic-fixture','Synthetic origin required')
    items={r['id']:r for r in p['candidates']};xs=[];ys=[];ids=[];excluded={};pairs=set()
    for label in sorted(doc['labels'],key=lambda r:r['id']):
        state=label['state']
        # Only known fixture-visible contact or explicit no-new-contact. No guessing negatives from misses, removal or occlusion.
        if state not in ('VISIBLE_CONTACT','NO_NEW_CONTACT'):
            excluded[state]=excluded.get(state,0)+1;continue
        c=items[label['id']];pair=tuple(c[k]['sha256'] for k in ('before','after'));need(pair not in pairs,'Repeated pair');pairs.add(pair)
        frames=[];header=f'P5\n{SIDE} {SIDE}\n255\n'.encode()
        for h in pair:
            _,b=bound(folder,'blobs/'+h,h,len(header)+SIDE*SIDE);need(b.startswith(header) and len(b)==len(header)+SIDE*SIDE,'Invalid fixture PGM');frames.append(np.frombuffer(b[len(header):],dtype=np.uint8).reshape(SIDE,SIDE).astype(np.float32)/255.)
        y=np.zeros((1,SIDE,SIDE),dtype=np.float32)
        for x0,y0 in label['points_xy']:
            # Quantize to nearest pixel center, with the half-open coordinate convention.
            ix,iy=math.floor(x0),math.floor(y0);need(y[0,iy,ix]==0,'Contact targets collide in a single pixel');y[0,iy,ix]=1
        xs.append(np.stack(frames));ys.append(y);ids.append(label['id'])
    need(0<len(xs)<=64,'Missing or excessive fixture examples')
    return np.stack(xs),np.stack(ys),ids,excluded

def make_fixture(root):
    rng=np.random.default_rng(SEED);base=rng.integers(50,75,(SIDE,SIDE),dtype=np.uint8);seq=[base.copy() for _ in range(3)];truth=[]
    # Stable alternating additions and removals; generated coordinates are not physical ground truth.
    for x,y in [(6,6),(11,9),(20,7),(25,21),(8,25),(18,17),(23,12),(13,23)]:
        a=base.copy();a[y,x]=240;a[y,x+1:x+5]=170;truth.append(('VISIBLE_CONTACT',[[x+.5,y+.5]]));seq.extend([a.copy() for _ in range(4)])
        truth.append(('REMOVAL',[]));seq.extend([base.copy() for _ in range(4)])
    raw=root/'raw.gray';raw.write_bytes(b''.join(a.tobytes() for a in seq));clip=root/'clip.mkv'
    subprocess.run(['ffmpeg','-v','error','-nostdin','-f','rawvideo','-pixel_format','gray','-video_size',f'{SIDE}x{SIDE}','-framerate','10','-i',str(raw),'-c:v','ffv1',str(clip)],check=True,timeout=20)
    meta=dict(source_kind='synthetic-test',local_review_authorized=True,**{k+'_id':'fixture_'+k for k in ('session','room','board','device','pose','light')})
    r=slice_video(root,'clip.mkv','sliced',sha(clip.read_bytes()),meta,Config());need(len(r['candidates'])==len(truth) and not r['uncertain_intervals'],'Fixture slicer mismatch')
    # Verify time-index association instead of trusting candidate list length.
    need([c['change_index'] for c in r['candidates']]==list(range(3,3+4*len(truth),4)),'Fixture event order mismatch')
    mp=root/'sliced/manifest.json';ph=init(root,'clip.mkv','sliced/manifest.json',sha(mp.read_bytes()),'review')['plan_sha256'];doc=parse((root/'review/template.json').read_bytes());doc.update(reviewer_id='generated_fixture',annotation_origin='synthetic-fixture')
    for row,(state,pts) in zip(doc['labels'],truth):row.update(state=state,points_xy=pts,review_ms=0)
    b=canon(doc);(root/'submission.json').write_bytes(b);hh=append(root,'review',ph,None,'submission.json',sha(b))['head_sha256'];return ph,hh

def train_smoke():
    import torch
    torch.set_num_threads(1);torch.use_deterministic_algorithms(True);torch.manual_seed(SEED)
    with tempfile.TemporaryDirectory(prefix='neo-review-fixture-') as d:
        root=Path(d);ph,hh=make_fixture(root);x,y,ids,excluded=paired_tensors(root,'review',ph,hh)
        need(len(ids)==8 and excluded=={'REMOVAL':8} and int(y.sum())==8,'Unexpected fixture tensors')
        xx=torch.from_numpy(x);yy=torch.from_numpy(y);m=torch.nn.Sequential(torch.nn.Conv2d(2,8,3,padding=1),torch.nn.ReLU(),torch.nn.Conv2d(8,1,1));opt=torch.optim.Adam(m.parameters(),lr=.025)
        def loss():return torch.nn.functional.binary_cross_entropy_with_logits(m(xx),yy,pos_weight=torch.tensor(64.))
        with torch.no_grad():first=float(loss())
        start=time.monotonic()
        for _ in range(60):
            opt.zero_grad(set_to_none=True);v=loss();v.backward();opt.step()
        with torch.no_grad():
            final=float(loss());pred=m(xx).flatten(1).argmax(dim=1).numpy();target=yy.flatten(1).argmax(dim=1).numpy();exact=int((pred==target).sum())
        need(math.isfinite(final) and final<first,'Fixture training loss did not improve')
        return dict(status='SYNTHETIC_REVIEW_TRAIN_SMOKE_PASS',torch=str(torch.__version__),seed=SEED,plan_sha256=ph,head_sha256=hh,tensor_sha256=sha(x.tobytes()+y.tobytes()),examples=len(ids),excluded=excluded,epochs=60,initial_loss=first,final_loss=final,training_set_argmax_exact=exact,training_set_examples=len(ids),elapsed_seconds=time.monotonic()-start,product_training=False,real_validation=False,weights_exported=False,release_permitted=False)

def main():
    argparse.ArgumentParser(description=__doc__).parse_args();print(json.dumps(train_smoke(),allow_nan=False));return 0
if __name__=='__main__':raise SystemExit(main())
