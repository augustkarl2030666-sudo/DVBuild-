"""Actual child process contention and crash tests; no device access."""
import hashlib
import json
import os
from pathlib import Path
import signal
import subprocess
import sys
import tempfile
import unittest
from unittest.mock import patch
import project_operation as op
import build_binding as b

TOOLS=Path(__file__).resolve().parent

class OperationTests(unittest.TestCase):
    def setUp(self):
        self.tmp=tempfile.TemporaryDirectory();self.addCleanup(self.tmp.cleanup)
        self.root=Path(self.tmp.name)
    def child(self, code):
        return subprocess.Popen([sys.executable,'-u','-c',code,str(self.root)],cwd=TOOLS,stdin=subprocess.PIPE,stdout=subprocess.PIPE,stderr=subprocess.PIPE,text=True)
    def hold(self):
        p=self.child('import os, sys;from project_operation import project_operation;\nwith project_operation(sys.argv[1],"child"):\n print("READY",os.getpid(),flush=True);sys.stdin.readline()')
        def cleanup():
            if p.poll() is None:p.kill()
            p.communicate(timeout=10)
        self.addCleanup(cleanup)
        status, holder_pid = p.stdout.readline().split()
        self.assertEqual(status, 'READY')
        return p, int(holder_pid)
    def test_clean_releases(self):
        with op.project_operation(self.root,'first'):
            self.assertTrue((self.root/op.PENDING).exists())
        self.assertFalse((self.root/op.PENDING).exists())
        with op.project_operation(self.root,'second'):pass
    def test_cross_process_contention(self):
        p, holder_pid = self.hold()
        with self.assertRaises(op.OperationBlocked):
            with op.project_operation(self.root,'second'):self.fail('entered')
        self.assertEqual(json.loads((self.root/op.PENDING).read_text())['pid'], holder_pid)
        p.communicate('\n',timeout=10);self.assertEqual(p.returncode,0)
        with op.project_operation(self.root,'after'):pass
    def test_parent_lock_blocks_child(self):
        with op.project_operation(self.root,'parent'):
            p=self.child('import sys;from project_operation import guarded_call;sys.exit(guarded_call(sys.argv[1],"child",lambda:0))')
            _,err=p.communicate(timeout=10);self.assertEqual(p.returncode,2);self.assertIn('BLOCKED',err)
    def test_crash_fails_closed(self):
        p, holder_pid = self.hold()
        os.kill(holder_pid, signal.SIGTERM if os.name == 'nt' else signal.SIGKILL)
        p.communicate(timeout=10)
        self.assertTrue((self.root/op.PENDING).is_file())
        with self.assertRaisesRegex(op.OperationBlocked,'did not finish'):
            with op.project_operation(self.root,'next'):self.fail('entered')
    def test_exception_fails_closed(self):
        with self.assertRaisesRegex(RuntimeError,'injected'):
            with op.project_operation(self.root,'failure'):raise RuntimeError('injected')
        self.assertTrue((self.root/op.PENDING).exists())
    def test_handled_failure_releases(self):
        self.assertEqual(op.guarded_call(self.root,'failed',lambda:1),1)
        self.assertFalse((self.root/op.PENDING).exists())
    def test_link_rejected(self):
        target=self.root/'outside';target.write_text('unchanged')
        try:(self.root/op.LOCK).symlink_to(target)
        except OSError:self.skipTest('symlink unavailable')
        with self.assertRaises(op.OperationBlocked):
            with op.project_operation(self.root,'link'):pass
        self.assertEqual(target.read_text(),'unchanged')
    def test_existing_pending_preserved(self):
        marker=self.root/op.PENDING;marker.write_text('broken')
        self.assertEqual(op.guarded_call(self.root,'next',lambda:0),2)
        self.assertEqual(marker.read_text(),'broken')
    def test_separate_projects(self):
        second=self.root/'other';second.mkdir()
        with op.project_operation(self.root,'a'),op.project_operation(second,'b'):pass

class PointerTests(unittest.TestCase):
    def setUp(self):
        self.tmp=tempfile.TemporaryDirectory();self.addCleanup(self.tmp.cleanup);self.root=Path(self.tmp.name)
        for name in (*b.FIXED_INPUTS,'app/src/App.kt','engine/src/Core.kt','a.apk','t.apk'):
            p=self.root/name;p.parent.mkdir(parents=True,exist_ok=True);p.write_text(name)
        self.receipt=dict(result='PASS',sources_sha256=b.collect_sources(self.root),apk='a.apk',test_apk='t.apk')
        for key in ('apk','test_apk'):self.receipt[key+'_sha256']=hashlib.sha256((self.root/self.receipt[key]).read_bytes()).hexdigest()
        self.old=self.root/'evidence/2026-11-26/build-200000';self.old.mkdir(parents=True);b.publish_receipt(self.old/'receipt.json',self.receipt)
        self.new=self.root/'evidence/2026-11-25/build-100000'
    def test_clock_rollback_pending_blocks(self):
        b.begin_build_attempt(self.root,self.new)
        with self.assertRaises(ValueError):b.verified_build(self.root)
    def test_clock_rollback_complete_selected(self):
        b.begin_build_attempt(self.root,self.new);b.publish_receipt(self.new/'receipt.json',self.receipt)
        self.assertEqual(b.verified_build(self.root)[0],self.new/'receipt.json')
    def test_intent_before_directory(self):
        with patch.object(Path,'mkdir',autospec=True,side_effect=lambda p,**kw: (_ for _ in ()).throw(OSError('injected')) if p==self.new else self.original_mkdir(p,**kw)):
            with self.assertRaises(OSError):b.begin_build_attempt(self.root,self.new)
        self.assertFalse(self.new.exists())
        with self.assertRaises(ValueError):b.verified_build(self.root)
    original_mkdir=staticmethod(Path.mkdir)
    def test_failed_pointer_never_falls_back(self):
        b.begin_build_attempt(self.root,self.new);b.publish_receipt(self.new/'receipt.json',{'result':'FAIL'})
        with self.assertRaises(ValueError):b.verified_build(self.root)
    def test_collision_rejected(self):
        with self.assertRaises(ValueError):b.begin_build_attempt(self.root,self.old)
        self.assertFalse((self.root/'evidence'/b.LATEST_ATTEMPT).exists())
    def test_bad_pointer_rejected(self):
        for v in ({'schema':True,'attempt':self.old.relative_to(self.root).as_posix()},{'schema':1,'attempt':'../outside'},{'schema':1,'attempt':'evidence\\foo\\build-xyz'}):
            b.publish_receipt(self.root/'evidence'/b.LATEST_ATTEMPT,v)
            with self.assertRaises(ValueError):b.verified_build(self.root)
    def test_cli_guards(self):
        for name in ('build-apk.py','run-emulator-tests.py','smoke-permission-denied.py','smoke-process-recovery.py','smoke-setup-recovery.py','dartscribe_takeout_replay.py','recorded_board_replay.py','dartscribe_geometry.py'):
            self.assertIn('guarded_call(ROOT,', (TOOLS/name).read_text(),name)
