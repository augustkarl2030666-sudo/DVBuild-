import json, tempfile, unittest, sys
from pathlib import Path
from unittest.mock import patch
import recovery_scheduler as s

def task(id='A',action='static',depends=None,timeout=5):return dict(id=id,action=action,depends=depends or [],timeout_seconds=timeout)
def plan(*tasks):return dict(schema=1,tasks=list(tasks))
class GraphTests(unittest.TestCase):
    def test_order(self):self.assertEqual([t['id'] for t in s.validate_graph(plan(task('B',depends=['A']),task()))],['A','B'])
    def test_cycle(self):
        with self.assertRaises(ValueError):s.validate_graph(plan(task('A',depends=['B']),task('B',depends=['A'])))
    def test_unknown_dependency(self):
        with self.assertRaises(ValueError):s.validate_graph(plan(task(depends=['X'])))
    def test_unknown_action_or_path(self):
        for t in (task(action='powershell'),task('../escape'),task(timeout=True),task(timeout=0)):
            with self.subTest(t=t),self.assertRaises(ValueError):s.validate_graph(plan(t))
    def test_duplicate_task(self):
        with self.assertRaises(ValueError):s.validate_graph(plan(task(),task()))
    def test_nonzero_and_forged_pass(self):
        self.assertEqual(s.classify('static',1,'STATIC: 32/32 PASS'),'FAILED')
        self.assertEqual(s.classify('static',0,'fake'),'FAILED')
    def test_skip_is_partial(self):self.assertEqual(s.classify('host-unit',0,'Ran 217 tests in 1.0s\n\nOK (skipped=1)\n'),'PARTIAL_HOST')
    def test_symlink_rejected(self):
        with tempfile.TemporaryDirectory() as d:
            root=Path(d)
            try: (root/'link').symlink_to(root,target_is_directory=True)
            except OSError as exc: self.skipTest(f'Symlink not available: {exc}')
            with self.assertRaises(ValueError):s.safe_path(root,'link')
    def test_traversal_rejected(self):
        with tempfile.TemporaryDirectory() as d:
            with self.assertRaises(ValueError):s.safe_path(Path(d),'../other',missing=True)
    def test_lease_excludes_second_writer(self):
        with tempfile.TemporaryDirectory() as d:
            p=Path(d)/'lock'
            with s.lease(p):
                with self.assertRaises(RuntimeError):
                    with s.lease(p):pass
            with s.lease(p):pass
    def test_timeout(self):
        with tempfile.TemporaryDirectory() as d:
            log=Path(d)/'log';r=s.execute([sys.executable,'-c','import time; print("start",flush=True); time.sleep(5)'],Path(d),1,log)
            self.assertEqual(r['status'],'TIMEOUT');self.assertIn('start',log.read_text())
    def test_child_logs_preserve_the_terminal_unittest_result(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            log = root / 'test.log'
            child = (
                'import sys; print("diagnostic from a test"); '
                'print("Ran 1 test in 0.1s\\n\\nOK", file=sys.stderr)'
            )
            result = s.execute([sys.executable, '-c', child], root, 5, log)
            output = log.read_text(encoding='utf-8')
            self.assertTrue(output.startswith('diagnostic from a test\n'), output)
            self.assertEqual('VERIFIED_LOCAL', s.classify('host-unit', result['exit'], output))
    def test_corrupt_checkpoint(self):
        with tempfile.TemporaryDirectory() as d:
            p=Path(d)/'state.json';p.write_text('{')
            with self.assertRaises(ValueError):s.load_state(p,'a','b')
    def test_stale_state(self):
        with tempfile.TemporaryDirectory() as d:
            p=Path(d)/'state.json';s.atomic_json(p,{'schema':1,'plan_sha256':'a','input_sha256':'old','receipts':{}})
            with self.assertRaises(ValueError):s.load_state(p,'a','b')
    def test_receipt_log_tamper(self):
        with tempfile.TemporaryDirectory() as d:
            p=Path(d);log=p/'a.log';log.write_text('STATIC: 32/32 PASS\n');r=dict(schema=1,id='A',action='static',plan_sha256='a',input_sha256='b',status='VERIFIED_LOCAL',exit=0,log='a.log',log_sha256=s.digest(log));f=p/'a.json';s.atomic_json(f,r)
            self.assertEqual(s.verify_receipt(p,'a.json',s.digest(f),task(),'a','b')['status'],'VERIFIED_LOCAL')
            log.write_text('forged')
            with self.assertRaises(ValueError):s.verify_receipt(p,'a.json',s.digest(f),task(),'a','b')
