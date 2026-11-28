"""Simulated read-only ADB transport; actual cooperative lock contention."""
import importlib.util
import os
from pathlib import Path
import subprocess
import sys
import tempfile
import unittest
from unittest.mock import Mock, patch
import emulator_startup as start
import project_operation as op
from emulator_target import SERIAL, AVD

TOOLS = Path(__file__).resolve().parent
DEV = b'List of devices attached\n'+SERIAL.encode()+b'\tdevice\n'
ABSENT = b'List of devices attached\nemulator-5554\tdevice\n'
OFFLINE = DEV.replace(b'\tdevice', b'\toffline')
READY = [DEV, (AVD+'\nOK\n').encode(), b'1\n', b'36\n', b'1\n', DEV]

class StartupTests(unittest.TestCase):
    def setUp(self):
        self.now=0.; self.proc=Mock(); self.proc.poll.return_value=None
        tmp=tempfile.TemporaryDirectory(); self.addCleanup(tmp.cleanup); self.root=Path(tmp.name)
    def clock(self):return self.now
    def sleep(self, delay):self.now+=delay
    def ready(self, responses, timeout=10):
        with patch.object(start.subprocess,'check_output',side_effect=responses) as run:
            result=start.await_ready(self.proc,'adb.exe',{},timeout=timeout,interval=1,clock=self.clock,sleep=self.sleep)
            for call in run.call_args_list:
                cmd=call.args[0]; self.assertTrue(cmd[1:]==['devices'] or cmd[1:3]==['-s',SERIAL]); self.assertGreater(call.kwargs['timeout'],0)
            return result
    def test_ready(self):self.assertTrue(self.ready(READY)['boot_completed'])
    def test_windows_console_line_endings(self):
        name = (AVD + '\r\r\nOK\r\r\n').encode()
        self.assertTrue(self.ready([DEV, name, *READY[2:]])['boot_completed'])
    def test_extra_console_line_is_rejected(self):
        name = (AVD + '\r\r\nother\r\r\nOK\r\r\n').encode()
        with self.assertRaisesRegex(RuntimeError, 'AVD'):
            self.ready([DEV, name])
    def test_wait_absent_offline_booting(self):
        r=self.ready([ABSENT,OFFLINE,*READY[:4],b'0\n',*READY]); self.assertEqual(r['elapsed_seconds'],3)
    def test_deadline(self):
        with self.assertRaises(TimeoutError):self.ready([ABSENT]*10,3)
        self.assertEqual(self.now,3)
    def test_exit(self):
        self.proc.poll.return_value=1
        with patch.object(start.subprocess,'check_output') as run:
            with self.assertRaisesRegex(RuntimeError,'exited'):self.ready([])
            # inner mock exhausted if incorrectly dispatched
            run.assert_not_called()
    def test_wrong_avd(self):
        with self.assertRaisesRegex(RuntimeError,'AVD'):self.ready([DEV,b'other\nOK\n'])
    def test_wrong_api(self):
        with self.assertRaisesRegex(RuntimeError,'API'):self.ready([*READY[:3],b'35'])
    def test_wrong_kernel(self):
        with self.assertRaisesRegex(RuntimeError,'kernel'):self.ready([*READY[:2],b'0'])
    def test_ambiguous_transport(self):
        with self.assertRaisesRegex(RuntimeError,'transport'):self.ready([DEV+SERIAL.encode()+b'\tdevice\n'])
    def test_transport_disappears_at_confirmation(self):
        with self.assertRaisesRegex(RuntimeError,'changed'):self.ready([*READY[:-1],ABSENT])
    def test_adb_timeout_keeps_pending(self):
        with self.assertRaises(subprocess.TimeoutExpired):
            with op.project_operation(self.root,'start'):
                self.ready([subprocess.TimeoutExpired('adb',1)])
        self.assertTrue((self.root/op.PENDING).exists())
        with self.assertRaises(op.OperationBlocked):
            with op.project_operation(self.root,'second'):self.fail('entered')
    def test_lock_blocks_second_process_during_boot(self):
        responses=iter(READY)
        real_run=subprocess.run
        def probe(*args,**kwargs):
            self.assertTrue((self.root/op.PENDING).exists())
            result=real_run([sys.executable,'-c','import sys;from project_operation import guarded_call;sys.exit(guarded_call(sys.argv[1],"other",lambda:0))',str(self.root)],cwd=TOOLS,capture_output=True,timeout=5)
            self.assertEqual(result.returncode,2)
            return next(responses)
        with op.project_operation(self.root,'start'):
            self.ready(probe)
        self.assertFalse((self.root/op.PENDING).exists())
    def test_launcher_wiring_and_pending(self):
        spec=importlib.util.spec_from_file_location('launcher_r23',TOOLS/'start-emulator.py'); m=importlib.util.module_from_spec(spec);spec.loader.exec_module(m)
        image=self.root/'.local-tools/android-sdk/system-images/android-36/default/x86_64';image.mkdir(parents=True);(image/'system.img').write_bytes(b'x');(image/'source.properties').write_text('x')
        def confirm(*args):
            self.assertTrue((self.root/op.PENDING).exists());return {'boot_completed':True}
        with patch.object(m,'ROOT',self.root),patch.dict(os.environ,{'ANDROID_HOME':str(self.root/'sdk')}),patch.object(sys,'argv',['start-emulator.py']),patch.object(m.subprocess,'check_output',return_value=ABSENT),patch.object(m,'require_free_target'),patch.object(m.subprocess,'Popen',return_value=Mock(pid=123)),patch.object(m.subprocess,'CREATE_NO_WINDOW',0,create=True),patch.object(m,'await_ready',side_effect=confirm):
            self.assertEqual(m.main(),0)
        self.assertFalse((self.root/op.PENDING).exists());self.assertEqual(len(list(self.root.glob('evidence/*/emulator-ready-*.json'))),1)
