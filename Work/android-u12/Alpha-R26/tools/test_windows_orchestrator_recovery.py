import json
import tempfile
import unittest
from pathlib import Path
from unittest.mock import patch
import windows_orchestrator as o
from project_operation import project_operation, OperationBlocked
from instrumentation_result import parse_raw

RAW='''INSTRUMENTATION_STATUS: class=Example
INSTRUMENTATION_STATUS: test=works
INSTRUMENTATION_STATUS: current=1
INSTRUMENTATION_STATUS: numtests=1
INSTRUMENTATION_STATUS_CODE: 1
INSTRUMENTATION_STATUS: class=Example
INSTRUMENTATION_STATUS: test=works
INSTRUMENTATION_STATUS: current=1
INSTRUMENTATION_STATUS: numtests=1
INSTRUMENTATION_STATUS_CODE: 0
OK (1 test)
INSTRUMENTATION_CODE: -1
'''

class OrchestratorTests(unittest.TestCase):
    def setUp(self):
        t=tempfile.TemporaryDirectory();self.addCleanup(t.cleanup);self.root=Path(t.name)
        self.day=self.root/'evidence'/'2026-11-26';self.day.mkdir(parents=True)
        self.build=self.day/'build-new'/'receipt.json';self.boot=self.day/'emulator-ready-new.json';self.test=self.day/'emulator-tests-new'/'receipt.json'
        self.calls=[];self.inventories=[];self.fail=None;self.mutation=None
        self.build_data={'result':'PASS','offline_requested':True,'fresh_junit_checked':True,'gradle_exit_code':0,'apk_sha256':'a'*64,'test_apk_sha256':'b'*64}
        self.boot_data={'startup_status':'READY_TARGET_CONFIRMED','serial':o.SERIAL,'api':36,'readiness':{'serial':o.SERIAL,'avd':o.AVD,'api':o.API,'boot_completed':True,'launcher_alive':True}}
        self.test_data={'result':'PASS','serial':o.SERIAL,'api':o.API,'avd':o.AVD,'build_receipt':self.build.relative_to(self.root).as_posix(),'apk_sha256':'a'*64,'test_apk_sha256':'b'*64,'instrumentation':parse_raw(RAW),'tests':1}
        p=patch.object(o,'verified_build',side_effect=lambda root:(self.build,o.read_record(self.build),None,None));p.start();self.addCleanup(p.stop)
    def put(self,p,d):
        p.parent.mkdir(parents=True,exist_ok=True);p.write_text(json.dumps(d))
    def inv(self,*args,owned_operation=False):
        self.inventories.append(owned_operation)
        return {'status':'BLOCKED' if self.fail==('locked' if owned_operation else 'initial') else 'RESOURCE_CANDIDATES_ONLY'}
    def runner(self,root,stage):
        self.calls.append(stage)
        self.assertTrue((root/'.recovery-operation.pending.json').exists())
        with self.assertRaises(OperationBlocked):
            with project_operation(root,'other'): pass
        if stage==self.fail:return 1
        if self.fail=='exception' and stage=='boot':raise TimeoutError('boot deadline')
        if stage=='build':self.put(self.build,self.build_data)
        if stage=='boot':self.put(self.boot,self.boot_data)
        if stage=='test':
            self.put(self.test,self.test_data);(self.test.parent/'instrumentation.log').write_text(RAW)
        if self.mutation:self.mutation(stage)
        return 0
    def go(self,execute=True):return o.orchestrate(self.root,execute=execute,inventory=self.inv,runner=self.runner)
    def pending(self):return (self.root/'.recovery-operation.pending.json').exists()
    def test_success(self):
        r=self.go();self.assertEqual(r['status'],'EMULATOR_SEQUENCE_CHECKED',r);self.assertEqual(self.calls,['build','boot','test']);self.assertEqual(self.inventories,[False,True]);self.assertFalse(self.pending());self.assertFalse(r['release_permitted']);self.assertEqual(o.read_record(self.root/r['receipt']),r)
    def test_plan_readonly(self):
        self.assertEqual(self.go(False)['status'],'PLAN_ONLY');self.assertFalse(self.calls);self.assertFalse(self.pending());self.assertFalse((self.root/'evidence'/'recovery-orchestrator').exists())
    def test_initial_block_then_retry(self):
        self.fail='initial';self.assertEqual(self.go()['status'],'BLOCKED');self.assertFalse(self.pending());self.fail=None;self.assertEqual(self.go()['status'],'EMULATOR_SEQUENCE_CHECKED')
    def test_locked_preflight_block(self):
        self.fail='locked';self.assertEqual(self.go()['status'],'BLOCKED');self.assertFalse(self.calls);self.assertFalse(self.pending())
    def test_failed_build(self):
        self.fail='build';self.assertEqual(self.go()['status'],'BLOCKED');self.assertEqual(self.calls,['build']);self.assertTrue(self.pending());self.fail=None;self.assertEqual(self.go()['status'],'BLOCKED');self.assertEqual(self.calls,['build'])
    def test_failed_boot(self):
        self.fail='boot';self.assertEqual(self.go()['status'],'BLOCKED');self.assertEqual(self.calls,['build','boot']);self.assertTrue(self.pending())
    def test_boot_timeout(self):
        self.fail='exception';self.assertEqual(self.go()['status'],'BLOCKED');self.assertEqual(self.calls,['build','boot']);self.assertTrue(self.pending())
    def test_stale_build(self):
        self.put(self.build,self.build_data);self.assertEqual(self.go()['status'],'BLOCKED');self.assertEqual(self.calls,['build'])
    def test_missing_receipt(self):
        self.mutation=lambda s:self.boot.unlink() if s=='boot' else None;self.assertEqual(self.go()['status'],'BLOCKED');self.assertEqual(self.calls,['build','boot'])
    def test_duplicate_boot(self):
        self.mutation=lambda s:self.put(self.day/'emulator-ready-other.json',self.boot_data) if s=='boot' else None;self.assertEqual(self.go()['status'],'BLOCKED')
    def test_wrong_boot(self):
        self.boot_data['serial']='emulator-5554';self.assertEqual(self.go()['status'],'BLOCKED');self.assertEqual(self.calls,['build','boot'])
    def test_not_offline(self):
        self.build_data['offline_requested']=False;self.assertEqual(self.go()['status'],'BLOCKED');self.assertEqual(self.calls,['build'])
    def test_wrong_apk(self):
        self.test_data['apk_sha256']='c'*64;self.assertEqual(self.go()['status'],'BLOCKED');self.assertTrue(self.pending())
    def test_raw_log_mismatch(self):
        self.mutation=lambda s:(self.test.parent/'instrumentation.log').write_text('OK (1 test)') if s=='test' else None;self.assertEqual(self.go()['status'],'BLOCKED')
    def test_build_receipt_mutation(self):
        self.mutation=lambda s:self.put(self.build,dict(self.build_data,extra=1)) if s=='boot' else None;self.assertEqual(self.go()['status'],'BLOCKED');self.assertEqual(self.calls,['build','boot'])
    def test_boot_receipt_mutation(self):
        self.mutation=lambda s:self.put(self.boot,dict(self.boot_data,extra=1)) if s=='test' else None;self.assertEqual(self.go()['status'],'BLOCKED')
    def test_failed_test(self):
        self.fail='test';self.assertEqual(self.go()['status'],'BLOCKED');self.assertTrue(self.pending())
    def test_real_linux_preflight_never_executes(self):
        import os
        if os.name!='posix':self.skipTest('Linux-only')
        r=o.orchestrate(o.ROOT,execute=True,runner=lambda *_:self.fail('must not execute'));self.assertEqual(r['status'],'BLOCKED')

if __name__=='__main__':unittest.main()
