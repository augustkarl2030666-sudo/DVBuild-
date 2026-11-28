"""Generated-only heatmap calibration and TorchScript parity. Not real Val/Blind evidence."""
import argparse, hashlib, json, math, tempfile, time
from pathlib import Path
import numpy as np
from multi_contact import match_points

SIDE=32
SEEDS={'train':2026112601,'calibration':2026112602,'holdout':2026112603}
THRESHOLDS=(0.2,0.4,0.6,0.8,0.9,0.95,0.99)

def fixture(partition):
    rng=np.random.default_rng(SEEDS[partition]);x=[];y=[]
    for i in range(48 if partition=='train' else 24):
        before=rng.uniform(.12,.32,(SIDE,SIDE)).astype(np.float32)
        after=np.clip(before+rng.normal(0,.012,before.shape),0,1).astype(np.float32)
        mask=np.zeros((1,SIDE,SIDE),np.float32)
        # Exact negative, one-contact and two-contact examples. Independent generated backgrounds.
        for j in range(i%3):
            px=int(rng.integers(3,14) if j==0 else rng.integers(18,27));py=int(rng.integers(3,28))
            after[py,px]=.95;after[py,px+1:px+4]=.66;mask[0,py,px]=1
        x.append(np.stack([before,after]));y.append(mask)
    return np.stack(x),np.stack(y)

def pair_hash(x):return hashlib.sha256(np.ascontiguousarray(x).tobytes()).hexdigest()

def check_disjoint(parts):
    seen=set()
    for x,y in parts:
        if len(x)!=len(y) or not len(x):raise ValueError('Empty or mismatched split')
        for row in x:
            h=pair_hash(row)
            if h in seen:raise ValueError('Duplicate input across or within synthetic splits')
            seen.add(h)

def decode(prob,threshold,radius=2,max_points=16):
    if prob.shape!=(SIDE,SIDE) or not np.isfinite(prob).all() or np.any(prob<0) or np.any(prob>1):raise ValueError('Invalid probability map')
    if not math.isfinite(threshold) or not 0<threshold<=1 or type(radius) is not int or not 0<=radius<=4 or type(max_points) is not int or not 1<=max_points<=16:raise ValueError('Invalid decoder parameters')
    ranked=sorted(((float(prob[y,x]),y,x) for y,x in np.argwhere(prob>=threshold)),key=lambda a:(-a[0],a[1],a[2]))
    out=[]
    for _,y,x in ranked:
        p=(float(x)+.5,float(y)+.5)
        if all(math.dist(p,q)>radius for q in out):
            out.append(p)
            if len(out)>max_points:return None # overflow must abstain, not silently truncate
    return out

def evaluate(prob,truth,threshold):
    if prob.ndim!=4 or prob.shape!=truth.shape or prob.shape[1:]!=(1,SIDE,SIDE) or len(prob)==0 or not np.isin(truth,[0,1]).all():raise ValueError('Invalid evaluation tensors')
    c=dict(events=len(prob),truth_points=0,tp=0,fp=0,fn=0,negative_events=0,false_alarm_events=0,abstained=0)
    for p,y in zip(prob,truth):
        actual=[(float(x)+.5,float(j)+.5) for j,x in np.argwhere(y[0]==1)]
        if len(actual)>3:raise ValueError('Too many reference contacts')
        c['truth_points']+=len(actual);c['negative_events']+=not actual
        pred=decode(p[0],threshold)
        if pred is None:c['abstained']+=1;c['fn']+=len(actual);continue
        m=len(match_points(actual,pred,1.0));c['tp']+=m;c['fp']+=len(pred)-m;c['fn']+=len(actual)-m;c['false_alarm_events']+=bool(pred and not actual)
    c['precision']=c['tp']/(c['tp']+c['fp']) if c['tp']+c['fp'] else None
    c['recall']=c['tp']/c['truth_points'] if c['truth_points'] else None
    return c

def select_threshold(prob,truth):
    results=[(t,evaluate(prob,truth,t)) for t in THRESHOLDS]
    eligible=[(t,c) for t,c in results if c['abstained']==0 and c['fp']==0 and c['truth_points']>0 and c['negative_events']>0 and c['tp']>0]
    if not eligible:return None,results
    return max(eligible,key=lambda r:(r[1]['tp'],-r[0]))[0],results

def run():
    import torch
    torch.set_num_threads(1);torch.use_deterministic_algorithms(True);torch.manual_seed(20261126)
    train,cal,hold=(fixture(p) for p in SEEDS);check_disjoint([train,cal,hold]);start=time.monotonic()
    x,y=map(torch.from_numpy,train);m=torch.nn.Sequential(torch.nn.Conv2d(2,8,3,padding=1),torch.nn.ReLU(),torch.nn.Conv2d(8,1,1));opt=torch.optim.Adam(m.parameters(),lr=.025)
    for _ in range(100):
        opt.zero_grad(set_to_none=True);loss=torch.nn.functional.binary_cross_entropy_with_logits(m(x),y,pos_weight=torch.tensor(64.));loss.backward();opt.step()
    m.eval()
    def probs(a):
        with torch.no_grad():return torch.sigmoid(m(torch.from_numpy(a))).numpy()
    t,grid=select_threshold(probs(cal[0]),cal[1]);report=dict(status='SYNTHETIC_CALIBRATION_EXECUTED',seeds=SEEDS,split_input_sha256={k:pair_hash(v[0]) for k,v in zip(SEEDS,[train,cal,hold])},split_sizes={k:len(v[0]) for k,v in zip(SEEDS,[train,cal,hold])},threshold=t,calibration_grid=grid,holdout=None,torchscript=None,real_validation=False,product_training=False,release_permitted=False)
    if t is not None:
        h=probs(hold[0]);report['holdout']=evaluate(h,hold[1],t)
        with tempfile.TemporaryDirectory(prefix='neo-synthetic-export-') as d:
            p=Path(d)/'fixture.ts';torch.jit.trace(m,x[:1]).save(str(p));loaded=torch.jit.load(str(p),map_location='cpu');loaded.eval()
            with torch.no_grad():q=torch.sigmoid(loaded(torch.from_numpy(hold[0]))).numpy()
            err=float(np.max(np.abs(h-q)));same=all(decode(a[0],t)==decode(b[0],t) for a,b in zip(h,q));report['torchscript']=dict(max_abs_probability_error=err,decoded_equal=same,local_fixture_parity=err<=1e-6 and same,android_runtime_tested=False,weights_retained=False)
            if not report['torchscript']['local_fixture_parity']:raise RuntimeError('Fixture export parity failed')
    report['elapsed_seconds']=time.monotonic()-start;return report

def main():
    argparse.ArgumentParser(description=__doc__).parse_args();print(json.dumps(run(),allow_nan=False));return 0
if __name__=='__main__':raise SystemExit(main())
