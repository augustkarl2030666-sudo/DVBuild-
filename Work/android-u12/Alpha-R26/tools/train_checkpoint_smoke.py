"""Bounded, synthetic-only CPU trainer/checkpoint smoke. NOT DartsVision training or M00/D07 evidence.
No external data, weights, network, deployment, validation or blind split are used.
"""
import argparse, hashlib, json, os, sys, tempfile, time, subprocess
from pathlib import Path
import torch

SEED=62131
CFG={'seed':SEED,'side':16,'samples':32,'batch':8,'epochs':4,'lr':0.01}

def digest(p):return hashlib.sha256(Path(p).read_bytes()).hexdigest()
def tensor_digest(t):return hashlib.sha256(t.detach().cpu().contiguous().numpy().tobytes()).hexdigest()
def configure():
    torch.set_num_threads(1);torch.use_deterministic_algorithms(True);torch.manual_seed(SEED)

def data():
    gen=torch.Generator().manual_seed(SEED+1);x=torch.rand((32,1,16,16),generator=gen)*.1;y=torch.zeros_like(x)
    for i in range(32):
        a,b=torch.randint(2,14,(2,),generator=gen).tolist();x[i,0,a,b]=1.;y[i,0,a,b]=1.
    return x,y

def context(x,y):return {'kind':'synthetic-checkpoint-smoke-v1','config':CFG,'torch':str(torch.__version__),'device':'cpu','source_sha256':digest(__file__),'data_sha256':hashlib.sha256((tensor_digest(x)+tensor_digest(y)).encode()).hexdigest()}
def model():return torch.nn.Sequential(torch.nn.Conv2d(1,4,3,padding=1),torch.nn.ReLU(),torch.nn.Conv2d(4,1,1))
def publish(path,obj):
    if path.exists():raise FileExistsError(path)
    fd,name=tempfile.mkstemp(prefix='.ckpt-',dir=path.parent)
    try:
        with os.fdopen(fd,'wb') as f:torch.save(obj,f);f.flush();os.fsync(f.fileno())
        # Exclusive publish on local host; temp and output are on the same filesystem.
        os.link(name,path)
    finally:
        os.unlink(name)

def run(out,stop,resume=None,expected=None):
    configure();x,y=data();ctx=context(x,y);m=model();opt=torch.optim.Adam(m.parameters(),lr=CFG['lr']);losses=[];start=0
    if resume is not None:
        if not expected or digest(resume)!=expected:raise ValueError('Checkpoint SHA-256 mismatch')
        # Only generated fixture checkpoint, tensor-only loader, no arbitrary classes.
        c=torch.load(resume,map_location='cpu',weights_only=True)
        if c['context']!=ctx or not 0<c['epoch']<stop<=CFG['epochs'] or len(c['losses'])!=c['epoch']:raise ValueError('Checkpoint binding mismatch')
        m.load_state_dict(c['model']);opt.load_state_dict(c['optimizer']);torch.set_rng_state(c['rng']);start=c['epoch'];losses=list(c['losses'])
    if not start<stop<=CFG['epochs']:raise ValueError('Invalid epoch bound')
    started=time.monotonic()
    for epoch in range(start,stop):
        total=0.
        for ids in torch.randperm(len(x)).split(CFG['batch']):
            opt.zero_grad(set_to_none=True);loss=torch.nn.functional.binary_cross_entropy_with_logits(m(x[ids]),y[ids],pos_weight=torch.tensor(30.));loss.backward();opt.step();total+=loss.item()
        losses.append(total/(len(x)//CFG['batch']))
    publish(out,{'context':ctx,'epoch':stop,'losses':losses,'model':m.state_dict(),'optimizer':opt.state_dict(),'rng':torch.get_rng_state()})
    print(json.dumps({'epoch':stop,'elapsed_seconds':time.monotonic()-started,'losses':losses,'checkpoint_sha256':digest(out),'context':ctx,'product_training':False}),flush=True)

def identical(a,b):
    if isinstance(a,torch.Tensor):return isinstance(b,torch.Tensor) and torch.equal(a,b)
    if isinstance(a,dict):return isinstance(b,dict) and a.keys()==b.keys() and all(identical(v,b[k]) for k,v in a.items())
    if isinstance(a,(list,tuple)):return type(a)==type(b) and len(a)==len(b) and all(identical(x,y) for x,y in zip(a,b))
    return a==b

def smoke():
    with tempfile.TemporaryDirectory(prefix='neo-synthetic-smoke-') as d:
        p=Path(d);full=p/'full.pt';first=p/'first.pt';second=p/'second.pt'
        def child(out,stop,resume=None,expected=None,success=True):
            a=[sys.executable,__file__,'--fixture-child','--output',str(out),'--stop',str(stop)]
            if resume is not None:a+=['--resume',str(resume),'--sha256',expected]
            r=subprocess.run(a,capture_output=True,text=True,timeout=40)
            if success:
                if r.returncode:raise RuntimeError(r.stderr)
                print(r.stdout.strip(),flush=True)
            else:
                if r.returncode==0 or out.exists() or 'Checkpoint SHA-256 mismatch' not in r.stderr:raise RuntimeError('Wrong checkpoint hash not rejected')
        child(full,4);child(first,2);child(second,4,first,digest(first));child(p/'bad.pt',4,first,'0'*64,False)
        a=torch.load(full,weights_only=True,map_location='cpu');b=torch.load(second,weights_only=True,map_location='cpu')
        if not identical(a,b):raise RuntimeError('Resumed optimizer/model/RNG/loss mismatch')
        print(json.dumps({'status':'SYNTHETIC_SMOKE_PASS','separate_processes':True,'epochs':4,'same_model_optimizer_rng_and_losses':True,'wrong_hash_rejected':True,'product_training':False,'validation':False,'blind_test':False,'checkpoint_exported':False}),flush=True)

def main():
    p=argparse.ArgumentParser(description=__doc__);p.add_argument('--fixture-child',action='store_true');p.add_argument('--output',type=Path);p.add_argument('--stop',type=int);p.add_argument('--resume',type=Path);p.add_argument('--sha256');a=p.parse_args()
    if a.fixture_child:
        if a.output is None or a.stop is None:raise ValueError('Fixture child arguments missing')
        run(a.output,a.stop,a.resume,a.sha256)
    else:
        if any(v is not None for v in (a.output,a.stop,a.resume,a.sha256)):raise ValueError('Only self-contained smoke is public workflow')
        smoke()
if __name__=='__main__':main()
