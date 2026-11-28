#!/usr/bin/env python3
"""Fixed, cooperative Windows offline build/boot/instrumentation sequence.

No arbitrary command plan, retry after mutation, emulator replacement or release approval.
An uncertain/failed execution retains the operation marker for manual inspection.
"""
import argparse
import hashlib
import importlib.util
import json
import os
from pathlib import Path
import sys
from uuid import uuid4
from datetime import datetime, timezone
from types import SimpleNamespace
import windows_preflight as pre
from build_binding import publish_receipt, verified_build
from project_operation import project_operation, OperationBlocked
from instrumentation_result import require_success, parse_raw
from emulator_target import SERIAL, AVD, API

ROOT = Path(__file__).resolve().parents[1]


def digest(path):
    pre.safe(path)
    if not path.is_file() or path.stat().st_nlink != 1:
        raise ValueError('Unsafe evidence file')
    with path.open('rb') as f:
        return hashlib.file_digest(f, 'sha256').hexdigest()


def read_record(path):
    digest(path)
    if path.stat().st_size > 8 * 1024 * 1024:
        raise ValueError('Oversized receipt')
    def unique(pairs):
        data = {}
        for k,v in pairs:
            if k in data: raise ValueError('Duplicate receipt key')
            data[k] = v
        return data
    data = json.loads(path.read_bytes(), object_pairs_hook=unique)
    if not isinstance(data, dict): raise ValueError('Invalid receipt')
    return data


def receipts(root, kind):
    evidence = pre.safe(root/'evidence')
    if not evidence.exists(): return set()
    found = set()
    for day in evidence.iterdir():
        if not __import__('re').fullmatch(r'\d{4}-\d{2}-\d{2}',day.name): continue
        pre.safe(day)
        if not day.is_dir(): continue
        for item in day.iterdir():
            if kind == 'boot' and item.name.startswith('emulator-ready-') and item.suffix == '.json':
                pre.safe(item); found.add(item)
            elif kind in ('build','test') and item.name.startswith('build-' if kind=='build' else 'emulator-tests-'):
                pre.safe(item)
                if item.is_dir() and (item/'receipt.json').exists():
                    found.add(pre.safe(item/'receipt.json'))
    return found


def fresh(root, kind, old):
    new = receipts(root, kind) - old
    if len(new) != 1: raise ValueError(f'Expected exactly one fresh {kind} receipt, got {len(new)}')
    return new.pop()


def run_fixed(root, stage):
    names = {'build':'build-apk.py','boot':'start-emulator.py','test':'run-emulator-tests.py'}
    path = pre.safe(root/'tools'/names[stage])
    spec = importlib.util.spec_from_file_location('_recovery_r25_'+stage,path)
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    if module.ROOT != root: raise ValueError('Entrypoint root mismatch')
    # execute() deliberately called under the outer operation lock; no nested lock.
    if stage == 'build': return module.execute(SimpleNamespace(offline=True,rerun_tasks=True))
    if stage == 'boot': return module.execute(SimpleNamespace(api=36,camera_image=None,camera_video=None,camera_sha256=None),argparse.ArgumentParser())
    return module.execute(SimpleNamespace(test_class=None,grant_camera=False,offline_speech_engine=None,camera_fixture_receipt=None))


def bound(root,path):
    return {'path':path.relative_to(root).as_posix(),'sha256':digest(path)}


def orchestrate(root, *, execute=False, inventory=pre.inventory, runner=run_fixed):
    root = pre.safe(root)
    initial = inventory(root,os.environ,os.name,sys.executable)
    state = {'schema':1,'status':'BLOCKED' if initial['status']!='RESOURCE_CANDIDATES_ONLY' else 'PLAN_ONLY',
             'preflight':initial,'steps':[], 'release_permitted':False,'physical_device_validated':False,
             'fresh_android_execution':False,'retry_policy':'No automatic retry after execution begins; inspect pending marker and processes.'}
    if not execute or state['status']=='BLOCKED': return state
    record = None
    try:
        with project_operation(root,'windows_orchestrator.py'):
            # Resource checks rerun while the same kernel lock remains held across all stages.
            checked = inventory(root,os.environ,os.name,sys.executable,owned_operation=True)
            state['locked_preflight'] = checked
            if checked['status']!='RESOURCE_CANDIDATES_ONLY':
                state['status']='BLOCKED'; return state
            output = pre.safe(root/'evidence'/'recovery-orchestrator')
            output.mkdir(parents=True,exist_ok=True)
            run = output/uuid4().hex;run.mkdir()
            record = run/'receipt.json'
            state['receipt'] = record.relative_to(root).as_posix()
            state['status']='RUNNING'
            state['started_utc']=datetime.now(timezone.utc).isoformat()
            publish_receipt(record,state)
            build_path=build_hash=build=None
            for stage in ('build','boot','test'):
                old=receipts(root,stage)
                step={'id':stage,'status':'RUNNING'};state['steps'].append(step)
                publish_receipt(record,state)
                if runner(root,stage)!=0: raise RuntimeError(f'{stage} returned nonzero')
                path=fresh(root,stage,old); data=read_record(path)
                if stage=='build':
                    build_path,build,_,_=verified_build(root)
                    if build_path!=path or build!=data or data.get('offline_requested') is not True or data.get('fresh_junit_checked') is not True or data.get('gradle_exit_code')!=0:
                        raise ValueError('Fresh offline build not proven')
                    build_hash=digest(path)
                elif stage=='boot':
                    r=data.get('readiness',{})
                    if (data.get('startup_status')!='READY_TARGET_CONFIRMED' or data.get('serial')!=SERIAL or data.get('api')!=36 or r.get('serial')!=SERIAL or r.get('avd')!=AVD or r.get('api')!=API or r.get('boot_completed') is not True or r.get('launcher_alive') is not True):
                        raise ValueError('Dedicated boot not confirmed')
                else:
                    if data.get('result')!='PASS' or data.get('serial')!=SERIAL or data.get('avd')!=AVD or data.get('api')!=API or data.get('build_receipt')!=build_path.relative_to(root).as_posix() or any(data.get(k)!=build[k] for k in ('apk_sha256','test_apk_sha256')):
                        raise ValueError('Instrumentation/build binding mismatch')
                    log=path.parent/'instrumentation.log';step['raw_log']=bound(root,log)
                    if log.stat().st_size>64*1024*1024: raise ValueError('Oversized instrumentation log')
                    raw=parse_raw(log.read_text(encoding='utf-8'))
                    require_success(raw)
                    if raw!=data.get('instrumentation') or data.get('tests')!=raw['counts']['PASS']:
                        raise ValueError('Raw instrumentation receipt mismatch')
                if verified_build(root)[0]!=build_path or digest(build_path)!=build_hash:
                    raise ValueError('Build receipt changed during execution')
                step.update(status='CHECKED',evidence=bound(root,path))
                publish_receipt(record,state)
            # Recheck recorded evidence before completion. No real-device or release claim.
            for step in state['steps']:
                for key in ('evidence','raw_log'):
                    if key in step and digest(root/step[key]['path'])!=step[key]['sha256']:
                        raise ValueError('Evidence changed during orchestration')
            state.update(status='EMULATOR_SEQUENCE_CHECKED',fresh_android_execution=True)
        # Only publish the successful final state after clean lock exit.
        publish_receipt(record,state)
    except Exception as exc:
        state.update(status='BLOCKED',error=str(exc),fresh_android_execution=False)
        if state['steps'] and state['steps'][-1]['status']=='RUNNING': state['steps'][-1]['status']='FAILED_OR_UNCERTAIN'
        if record is not None: publish_receipt(record,state)
    return state


def main():
    p=argparse.ArgumentParser(description=__doc__);p.add_argument('--execute',action='store_true');args=p.parse_args()
    result=orchestrate(ROOT,execute=args.execute)
    print(json.dumps(result,indent=2));return 0 if result['status'] in ('PLAN_ONLY','EMULATOR_SEQUENCE_CHECKED') else 2

if __name__=='__main__':sys.exit(main())
