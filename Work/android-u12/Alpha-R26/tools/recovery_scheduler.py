"""Bounded recovery HOST runner. No SDK, downloads, real model training or arbitrary commands.
This is a workflow integrity tool, not an OS/network sandbox or release authority.
"""
import argparse, contextlib, hashlib, importlib.metadata, json, os, platform, re, signal, stat, subprocess, sys, tempfile, time, uuid
from pathlib import Path
from build_binding import collect_sources

ROOT=Path(__file__).resolve().parents[1]
ACTIONS={'static':['tools/verify-project.py'], 'gate-audit':['tools/codex_gate_check.py'], 'recovery-unit':['-m','unittest','discover','-s','tools','-p','test_*recovery.py','-v'], 'synthetic-calibration':['tools/synthetic_calibration.py'], 'host-unit':['-m','unittest','discover','-s','tools','-p','test_*.py','-v']}
SUCCESS={'VERIFIED_LOCAL','PARTIAL_HOST'}
PROTECTED={'dartvision-neo-codex-ultimate','dartvision-neo-gemini-testlab'}
ID=re.compile(r'[A-Za-z0-9_-]{1,64}')

def digest(p):
    with p.open('rb') as f:return hashlib.file_digest(f,'sha256').hexdigest()
def unique(pairs):
    out={}
    for k,v in pairs:
        if k in out:raise ValueError('Duplicate JSON key')
        out[k]=v
    return out

def read_json(p):
    if p.stat().st_size>8*1024*1024:raise ValueError('JSON exceeds control size limit')
    return json.loads(p.read_text(encoding='utf-8'),object_pairs_hook=unique)

def safe_path(root,relative,missing=False):
    if not isinstance(relative,str) or not relative or '\\' in relative or ':' in relative:raise ValueError('Unsafe relative path')
    rel=Path(relative)
    if rel.is_absolute() or '..' in rel.parts:raise ValueError('Unsafe relative path')
    p=root
    for part in rel.parts:
        p=p/part
        try:info=p.lstat()
        except FileNotFoundError:
            if missing:continue
            raise
        if stat.S_ISLNK(info.st_mode) or getattr(info,'st_file_attributes',0)&0x400:raise ValueError('Linked/reparse path')
    if not p.resolve().is_relative_to(root.resolve()):raise ValueError('Path escape')
    return p

def validate_graph(plan):
    if not isinstance(plan,dict) or set(plan)!={'schema','tasks'} or type(plan['schema']) is not int or plan['schema']!=1 or not isinstance(plan['tasks'],list) or not 1<=len(plan['tasks'])<=64:raise ValueError('Invalid graph')
    tasks={}
    for t in plan['tasks']:
        if not isinstance(t,dict) or set(t)!={'id','action','depends','timeout_seconds'} or not isinstance(t['id'],str) or not ID.fullmatch(t['id']) or t['id'] in tasks or t['action'] not in ACTIONS or type(t['timeout_seconds']) is not int or not 1<=t['timeout_seconds']<=600 or not isinstance(t['depends'],list) or any(not isinstance(x,str) for x in t['depends']) or len(set(t['depends']))!=len(t['depends']):raise ValueError('Invalid task or duplicate id')
        tasks[t['id']]=t
    if any(d not in tasks for t in tasks.values() for d in t['depends']):raise ValueError('Unknown dependency')
    ordered=[]; done=set()
    while len(ordered)<len(tasks):
        ready=[t for i,t in sorted(tasks.items()) if i not in done and set(t['depends'])<=done]
        if not ready:raise ValueError('Dependency cycle')
        for t in ready:ordered.append(t);done.add(t['id'])
    return ordered

def atomic_json(path,value):
    # Temp file in same directory, flushed before replace; no claim of power-loss durability.
    fd,name=tempfile.mkstemp(prefix='.checkpoint-',dir=path.parent)
    try:
        with os.fdopen(fd,'w',encoding='utf-8') as f:json.dump(value,f,indent=2,allow_nan=False);f.write('\n');f.flush();os.fsync(f.fileno())
        os.replace(name,path)
    finally:
        if os.path.exists(name):os.unlink(name)

@contextlib.contextmanager
def lease(path):
    # OS advisory lock: released at process exit. Windows byte-range / POSIX flock.
    with path.open('a+b') as f:
        if f.seek(0,os.SEEK_END)==0:f.write(b'0');f.flush()
        f.seek(0)
        try:
            if os.name=='nt':
                import msvcrt;msvcrt.locking(f.fileno(),msvcrt.LK_NBLCK,1)
            else:
                import fcntl;fcntl.flock(f.fileno(),fcntl.LOCK_EX|fcntl.LOCK_NB)
        except OSError as e:raise RuntimeError('Another scheduler holds the lease') from e
        try:yield
        finally:
            f.seek(0)
            if os.name=='nt':msvcrt.locking(f.fileno(),msvcrt.LK_UNLCK,1)
            else:fcntl.flock(f.fileno(),fcntl.LOCK_UN)

def classify(action,exit_code,log):
    if type(exit_code) is not int or exit_code!=0:return 'FAILED'
    if action=='static':return 'VERIFIED_LOCAL' if re.search(r'(?m)^STATIC: 32/32 PASS\s*$',log) else 'FAILED'
    if action=='gate-audit':return 'VERIFIED_LOCAL' if 'AUDIT OK:' in log and 'AUDIT FAILED:' not in log else 'FAILED'
    if action=='synthetic-calibration':
        try:
            r=json.loads(log,object_pairs_hook=unique)
            h=r['holdout'];p=r['torchscript'];sizes=r['split_sizes']
            ok=(r['status']=='SYNTHETIC_CALIBRATION_EXECUTED' and type(r['threshold']) in (int,float) and 0<r['threshold']<=1
                and sizes=={'train':48,'calibration':24,'holdout':24} and h['events']==24 and h['truth_points']==24
                and all(type(h[k]) is int and h[k]>=0 for k in ('events','truth_points','tp','fn','fp','abstained'))
                and h['tp']>0 and h['tp']+h['fn']==h['truth_points'] and h['fp']==0 and h['abstained']==0
                and p['local_fixture_parity'] is True and p['decoded_equal'] is True and 0<=p['max_abs_probability_error']<=1e-6
                and all(r[k] is False for k in ('real_validation','product_training','release_permitted'))
                and p['android_runtime_tested'] is False and p['weights_retained'] is False)
            return 'VERIFIED_LOCAL' if ok else 'FAILED'
        except (ValueError,TypeError,KeyError,AttributeError):return 'FAILED'
    ran=re.search(r'(?m)^Ran ([1-9]\d*) tests? in [0-9.]+s\s*$',log)
    end=re.search(r'(?m)^OK(?: \(skipped=([1-9]\d*)\))?\s*\Z',log)
    if not ran or not end:return 'FAILED'
    return 'PARTIAL_HOST' if end[1] else 'VERIFIED_LOCAL'

def execute(command,root,timeout,log):
    started = time.monotonic()
    env = {k: v for k, v in os.environ.items() if k in {
        'PATH', 'SystemRoot', 'SYSTEMROOT', 'WINDIR', 'TEMP', 'TMP', 'TMPDIR',
        'LOCALAPPDATA', 'USERPROFILE', 'HOME', 'LANG', 'LC_ALL', 'SYSTEMDRIVE', 'COMSPEC',
    }}
    env.update(PYTHONDONTWRITEBYTECODE='1', PYTHONUTF8='1', PYTHONUNBUFFERED='1')
    with log.open('xb') as f:
        try:
            with subprocess.Popen(command,cwd=root,env=env,stdout=f,stderr=subprocess.STDOUT,start_new_session=os.name!='nt') as p:
                try:p.wait(timeout=timeout)
                except (subprocess.TimeoutExpired,KeyboardInterrupt) as exc:
                    if os.name!='nt':
                        try:os.killpg(p.pid,signal.SIGKILL)
                        except ProcessLookupError:pass
                    else:p.kill()
                    p.wait()
                    if isinstance(exc,KeyboardInterrupt):raise
                    return dict(exit=None,status='TIMEOUT',elapsed_s=time.monotonic()-started)
                return dict(exit=p.returncode,status='EXECUTED',elapsed_s=time.monotonic()-started)
        except OSError:
            raise

def input_inventory(root):
    # Bind exact Android build inputs, scripts, contract docs, tracking and bounded evidence.
    files=collect_sources(root); total=0
    for name in ('tools','docs','tracking','CODEX_HANDOFF_2026-11-22','reference-only','evidence'):
        pending=[safe_path(root,name)]
        while pending:
            d=pending.pop()
            for child in sorted(d.iterdir()):
                if child.name=='__pycache__':continue
                rel=child.relative_to(root).as_posix();p=safe_path(root,rel)
                if p.is_dir():pending.append(p);continue
                if not p.is_file():raise ValueError('Non-regular input')
                total+=p.stat().st_size
                if total>100*1024*1024 or len(files)>20000:raise ValueError('Recovery input budget exceeded; use small isolated project')
                files[rel]=digest(p)
    for name in ('AGENTS.md','README.md','RELEASE_GATES.md','DELTA_NEUAUFBAU.md','DATENSCHUTZ_OFFLINE.md'):
        files[name]=digest(safe_path(root,name))
    versions={}
    for pkg in ('numpy','PyYAML','opencv-python','scipy','torch'):
        try:versions[pkg]=importlib.metadata.version(pkg)
        except importlib.metadata.PackageNotFoundError:versions[pkg]=None
    return dict(files=files,python=sys.version,executable=str(Path(sys.executable).resolve()),platform=platform.platform(),packages=versions)

def hash_object(o):return hashlib.sha256(json.dumps(o,sort_keys=True,separators=(',',':'),allow_nan=False).encode()).hexdigest()

def load_state(path,plan_hash,input_hash):
    if not path.exists():return dict(schema=1,plan_sha256=plan_hash,input_sha256=input_hash,receipts={})
    state=read_json(path)
    if not isinstance(state,dict) or set(state)!={'schema','plan_sha256','input_sha256','receipts'} or type(state['schema']) is not int or state['schema']!=1 or state['plan_sha256']!=plan_hash or state['input_sha256']!=input_hash or not isinstance(state['receipts'],dict):raise ValueError('Stale/corrupt checkpoint; use a new run id')
    return state

def verify_receipt(run,name,expected,task,plan_hash,input_hash):
    p=safe_path(run,name)
    if digest(p)!=expected:raise ValueError('Receipt hash mismatch')
    r=read_json(p)
    if r.get('schema')!=1 or r.get('id')!=task['id'] or r.get('action')!=task['action'] or r.get('plan_sha256')!=plan_hash or r.get('input_sha256')!=input_hash:raise ValueError('Receipt binding mismatch')
    log=safe_path(run,r['log'])
    if digest(log)!=r['log_sha256']:raise ValueError('Log hash mismatch')
    result=classify(task['action'],r['exit'],log.read_text(encoding='utf-8',errors='replace'))
    if r['status'] not in SUCCESS|{'FAILED','TIMEOUT','STALE'}:raise ValueError('Unknown receipt state')
    if r['status'] in SUCCESS and result!=r['status']:raise ValueError('Invalid successful receipt')
    return r

def main():
    p=argparse.ArgumentParser(description=__doc__);p.add_argument('--root',required=True,type=Path);p.add_argument('--plan',default='tools/recovery-host-plan.json');p.add_argument('--run-id',required=True);p.add_argument('--budget-seconds',type=int,default=120);p.add_argument('--dry-run',action='store_true');a=p.parse_args()
    if a.root.absolute()!=ROOT or not ID.fullmatch(a.run_id) or not 1<=a.budget_seconds<=3600:raise ValueError('Explicit root must be the isolated project of this script; invalid run ID/budget')
    root=ROOT
    if any(part.casefold() in PROTECTED for part in root.parts):raise ValueError('Protected original/Gemini path; use isolated recovery copy')
    plan_path=safe_path(root,a.plan);graph=validate_graph(read_json(plan_path));plan_hash=digest(plan_path);inventory=input_inventory(root);input_hash=hash_object(inventory)
    if a.dry_run:
        print(json.dumps(dict(dry_run=True,plan_sha256=plan_hash,input_sha256=input_hash,tasks=graph),indent=2));return 0
    control=safe_path(root,'.local-tools/recovery-scheduler',missing=True);control.mkdir(parents=True,exist_ok=True); lock=safe_path(control,'lease.lock',missing=True)
    with lease(lock):
        run=safe_path(control,a.run_id,missing=True);run.mkdir(exist_ok=True); state_path=safe_path(run,'state.json',missing=True);state=load_state(state_path,plan_hash,input_hash)
        inventory_path=safe_path(run,'inputs.json',missing=True)
        if inventory_path.exists():
            if hash_object(read_json(inventory_path))!=input_hash:raise ValueError('Input inventory differs from checkpoint')
        else:atomic_json(inventory_path,inventory)
        tasks={t['id']:t for t in graph};statuses={};started=time.monotonic()
        for i,ref in state['receipts'].items():
            if i not in tasks or not isinstance(ref,dict) or set(ref)!={'name','sha256'}:raise ValueError('Unexpected checkpoint entry')
            statuses[i]=verify_receipt(run,ref['name'],ref['sha256'],tasks[i],plan_hash,input_hash)['status']
        for i in statuses:
            if any(statuses.get(d)!='VERIFIED_LOCAL' for d in tasks[i]['depends']):raise ValueError('Receipt dependency not verified')
        for task in graph:
            i=task['id']
            if i in statuses:continue
            if safe_path(control,'STOP',missing=True).exists() or safe_path(run,'STOP',missing=True).exists():break
            if not all(statuses.get(d)=='VERIFIED_LOCAL' for d in task['depends']):continue
            remaining=a.budget_seconds-(time.monotonic()-started)
            if remaining<1:break
            if hash_object(input_inventory(root))!=input_hash:raise ValueError('Input changed during run')
            token=uuid.uuid4().hex;log=safe_path(run,f'{i}-{token}.log',missing=True); command=[sys.executable,'-B',*ACTIONS[task['action']]];res=execute(command,root,min(remaining,task['timeout_seconds']),log)
            if res['status']=='EXECUTED':res['status']=classify(task['action'],res['exit'],log.read_text(encoding='utf-8',errors='replace'))
            if hash_object(input_inventory(root))!=input_hash:res['status']='STALE'
            receipt=dict(schema=1,id=i,action=task['action'],plan_sha256=plan_hash,input_sha256=input_hash,log=log.name,log_sha256=digest(log),command=command,**res)
            rp=safe_path(run,f'{i}-{token}.json',missing=True);atomic_json(rp,receipt);state['receipts'][i]={'name':rp.name,'sha256':digest(rp)};atomic_json(state_path,state);statuses[i]=res['status']; print(i,res['status'],flush=True)
            if res['status']=='STALE':break
        pending=[i for i in tasks if i not in statuses];print(json.dumps(dict(statuses=statuses,pending=pending,release='ROT_NOT_EVALUATED',run=str(run)),indent=2));return (2 if 'PARTIAL_HOST' in statuses.values() else 0) if not pending and all(s in SUCCESS for s in statuses.values()) else 1
if __name__=='__main__':raise SystemExit(main())
