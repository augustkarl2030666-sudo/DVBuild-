import unittest
from instrumentation_result import parse_raw, require_success

C='de.dartvision.neo.CameraFrameDeviceTest'
def status(code, name='testA', current=1, total=1):
    return '\n'.join([f'INSTRUMENTATION_STATUS: class={C}',f'INSTRUMENTATION_STATUS: current={current}',f'INSTRUMENTATION_STATUS: numtests={total}',f'INSTRUMENTATION_STATUS: test={name}',f'INSTRUMENTATION_STATUS_CODE: {code}'])+'\n'
def end(n=1):
    return f'INSTRUMENTATION_RESULT: stream=\n\nTime: 1.25\n\nOK ({n} test{"s" if n!=1 else ""})\n\nINSTRUMENTATION_CODE: -1\n'
def valid(): return status(1)+status(0)+end()
class InstrumentationTests(unittest.TestCase):
    def test_valid(self):
        r=parse_raw(valid()); require_success(r, C+'#testA',1); self.assertEqual(r['counts']['PASS'],1)
    def test_summary_only(self):
        with self.assertRaises(ValueError): require_success(parse_raw(end()))
    def test_skips_and_failures(self):
        for code,state in [(-1,'ERROR'),(-2,'FAIL'),(-3,'SKIP'),(-4,'SKIP')]:
            with self.subTest(code=code):
                r=parse_raw(status(1)+status(code)+end()); self.assertEqual(r['counts'][state],1)
                with self.assertRaises(ValueError): require_success(r)
    def test_truncated(self):
        for s in [status(1)+end(),status(1)+status(0),valid().replace('INSTRUMENTATION_CODE: -1','INSTRUMENTATION_CODE: 0')]:
            with self.subTest(s=s),self.assertRaises(ValueError): require_success(parse_raw(s))
    def test_wrong_identity(self):
        with self.assertRaises(ValueError): require_success(parse_raw(valid()), C+'#testB',1)
    def test_duplicate(self):
        with self.assertRaises(ValueError): require_success(parse_raw(status(1)+status(0)+status(1)+status(0)+end(2)))
    def test_count_mismatch(self):
        with self.assertRaises(ValueError): require_success(parse_raw(status(1,total=2)+status(0,total=2)+end()))
    def test_marker_bound(self):
        marker='INSTRUMENTATION_STATUS: neoLiveCameraProof=abc\nINSTRUMENTATION_STATUS_CODE: 2\n'
        require_success(parse_raw(status(1)+marker+status(0)+end()), proof=('neoLiveCameraProof','abc'))
        for s in [marker+valid(), status(1)+marker+marker+status(0)+end(),valid()]:
            with self.subTest(s=s),self.assertRaises(ValueError): require_success(parse_raw(s),proof=('neoLiveCameraProof','abc'))
    def test_wrong_terminal(self):
        with self.assertRaises(ValueError): require_success(parse_raw(status(1)+status(0,'testB')+end()))
    def test_crash(self):
        with self.assertRaises(ValueError): require_success(parse_raw(valid()+'INSTRUMENTATION_FAILED: crash\n'))
    def test_multitest(self):
        r=parse_raw(status(1,total=2)+status(0,total=2)+status(1,'testB',2,2)+status(0,'testB',2,2)+end(2)); require_success(r,C,2)
