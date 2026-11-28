"""No real device: exercise command wrapper and fail-closed state transitions."""
import importlib.util
from pathlib import Path
import subprocess
import sys
import tempfile
import unittest
from unittest.mock import patch
import project_operation as op
from emulator_target import SERIAL

TOOLS = Path(__file__).resolve().parent
CMD = ['adb.exe', '-s', SERIAL, 'shell', 'am', 'instrument']

class AdbUncertainty(unittest.TestCase):
    def setUp(self):
        t=tempfile.TemporaryDirectory(); self.addCleanup(t.cleanup); self.root=Path(t.name)
    def assert_pending(self):
        self.assertTrue((self.root/op.PENDING).is_file())
        with self.assertRaises(op.OperationBlocked):
            with op.project_operation(self.root,'next'): self.fail('entered')
    def test_normal_success_releases(self):
        with patch.object(op.subprocess,'run',return_value=subprocess.CompletedProcess(CMD,0,stdout=b'OK')) as run:
            with op.project_operation(self.root,'success'):
                self.assertEqual(op.guarded_adb_run(CMD,timeout=1).stdout,b'OK')
                op.guarded_adb_run(CMD,timeout=1)
            self.assertEqual(run.call_count,2)
        self.assertFalse((self.root/op.PENDING).exists())
    def test_timeout_swallowed_by_runner_still_blocks(self):
        with patch.object(op.subprocess,'run',side_effect=subprocess.TimeoutExpired(CMD,1,output=b'partial')) as run:
            def task():
                try:op.guarded_adb_run(CMD,timeout=1)
                except subprocess.TimeoutExpired as exc:self.assertEqual(exc.output,b'partial')
                return 1
            self.assertEqual(op.guarded_call(self.root,'timeout',task),2)
            run.assert_called_once()
        self.assert_pending()
    def test_cleanup_not_dispatched_after_timeout(self):
        with patch.object(op.subprocess,'run',side_effect=subprocess.TimeoutExpired(CMD,1)) as run:
            with self.assertRaisesRegex(op.OperationBlocked,'Uncertain ADB completion'):
                with op.project_operation(self.root,'timeout'):
                    with self.assertRaises(subprocess.TimeoutExpired):op.guarded_adb_run(CMD)
                    with self.assertRaises(op.OperationBlocked):op.guarded_adb_run(['adb','-s',SERIAL,'shell','pm','grant'])
            run.assert_called_once()
        self.assert_pending()
    def test_nonzero_preserves_process_result_and_blocks_success(self):
        with patch.object(op.subprocess,'run',return_value=subprocess.CompletedProcess(CMD,7,stdout=b'failed')):
            def task():
                self.assertEqual(op.guarded_adb_run(CMD).returncode,7)
                return 0
            self.assertEqual(op.guarded_call(self.root,'nonzero',task),2)
        self.assert_pending()
    def test_os_error_swallowed_preserves_marker(self):
        with patch.object(op.subprocess,'run',side_effect=OSError('injected')):
            def task():
                with self.assertRaises(OSError):op.guarded_adb_run(CMD)
                return 1
            self.assertEqual(op.guarded_call(self.root,'oserror',task),2)
        self.assert_pending()
    def test_without_guard_no_dispatch(self):
        with patch.object(op.subprocess,'run') as run:
            with self.assertRaises(op.OperationBlocked):op.guarded_adb_run(CMD)
            run.assert_not_called()
    def test_wrong_serial_and_shell_rejected(self):
        with patch.object(op.subprocess,'run') as run:
            with op.project_operation(self.root,'bad args'):
                for command,kw in [(['adb','-s','emulator-5554','shell'],{}),(['adb','devices'],{}),(CMD,{'shell':True}),(CMD,{'check':True}),(['other','-s',SERIAL,'shell'],{})]:
                    with self.subTest(command=command,kw=kw),self.assertRaises(op.OperationBlocked):op.guarded_adb_run(command,**kw)
            run.assert_not_called()
    def test_launcher_respects_existing_operation(self):
        spec=importlib.util.spec_from_file_location('start_emulator_test',TOOLS/'start-emulator.py');module=importlib.util.module_from_spec(spec);spec.loader.exec_module(module)
        with patch.object(module,'ROOT',self.root),patch.object(module,'execute') as run,patch.object(sys,'argv',['start-emulator.py']):
            with op.project_operation(self.root,'another'):
                self.assertEqual(module.main(),2)
            run.assert_not_called()
    def test_launcher_clean_call(self):
        spec=importlib.util.spec_from_file_location('start_emulator_test',TOOLS/'start-emulator.py');module=importlib.util.module_from_spec(spec);spec.loader.exec_module(module)
        def execute(*args):
            self.assertTrue((self.root/op.PENDING).exists());return 0
        with patch.object(module,'ROOT',self.root),patch.object(module,'execute',side_effect=execute),patch.object(sys,'argv',['start-emulator.py']):
            self.assertEqual(module.main(),0)
        self.assertFalse((self.root/op.PENDING).exists())
    def test_device_cli_wiring(self):
        for name in ('run-emulator-tests.py','recorded_board_replay.py','smoke-permission-denied.py','smoke-process-recovery.py','smoke-setup-recovery.py'):
            code=(TOOLS/name).read_text();self.assertIn('guarded_adb_run(invocation,',code);self.assertNotIn('subprocess.run(invocation,',code)
