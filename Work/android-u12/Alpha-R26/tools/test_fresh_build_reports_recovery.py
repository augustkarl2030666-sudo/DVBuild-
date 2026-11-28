import tempfile, unittest, time, os
from pathlib import Path
from unittest.mock import patch
import prepare_opencv as cv
from build_reports import verify_task, collect_junit

class FreshBuildReportsTest(unittest.TestCase):
    def setUp(self):
        self.t=tempfile.TemporaryDirectory();self.addCleanup(self.t.cleanup);self.root=Path(self.t.name)
        self.start=time.time_ns()-2_000_000_000
    def report(self, name='TEST-example.xml', text='<testsuite name="example" tests="1" failures="0" errors="0" skipped="0"><testcase classname="example" name="test"/></testsuite>'):
        p=self.root/name;p.write_text(text);return p
    def test_task_executed(self):self.assertEqual(verify_task('> Task :engine:test\n',':engine:test'),'EXECUTED')
    def test_windows_crlf(self):self.assertEqual(verify_task('> Task :engine:test\r\n',':engine:test'),'EXECUTED')
    def test_task_cached(self):
        for state in ('UP-TO-DATE','FROM-CACHE','SKIPPED','NO-SOURCE','FAILED'):
            with self.subTest(state=state), self.assertRaises(ValueError):verify_task('> Task :engine:test '+state+'\n',':engine:test')
    def test_task_missing(self):
        with self.assertRaises(ValueError):verify_task('BUILD SUCCESSFUL\n',':engine:test')
    def test_task_conflicting(self):
        with self.assertRaises(ValueError):verify_task('> Task :engine:test\n> Task :engine:test SKIPPED\n',':engine:test')
    def test_no_source_explicit(self):self.assertEqual(verify_task('> Task :app:testDebugUnitTest NO-SOURCE\n',':app:testDebugUnitTest',allow_no_source=True),'NO_SOURCE')
    def test_valid(self):
        self.report();c,files=collect_junit(self.root,self.start);self.assertEqual(c,dict(tests=1,failures=0,errors=0,skipped=0));self.assertEqual(len(files),1)
    def test_missing(self):
        with self.assertRaises(ValueError):collect_junit(self.root,self.start)
    def test_stale(self):
        p=self.report();os.utime(p,ns=(self.start-1,self.start-1))
        with self.assertRaises(ValueError):collect_junit(self.root,self.start)
    def test_counts_lie(self):
        self.report(text='<testsuite tests="2" failures="0" errors="0" skipped="0"><testcase classname="example" name="test"/></testsuite>')
        with self.assertRaises(ValueError):collect_junit(self.root,self.start)
    def test_duplicate_case(self):
        self.report();self.report('TEST-2.xml')
        with self.assertRaises(ValueError):collect_junit(self.root,self.start)
    def test_skipped(self):
        self.report(text='<testsuite tests="1" failures="0" errors="0" skipped="1"><testcase classname="example" name="test"><skipped/></testcase></testsuite>')
        with self.assertRaises(ValueError):collect_junit(self.root,self.start)
    def test_hidden_failure(self):
        self.report(text='<testsuite tests="1" failures="0" errors="0" skipped="0"><testcase classname="example" name="test"><failure/></testcase></testsuite>')
        with self.assertRaises(ValueError):collect_junit(self.root,self.start)
    def test_invalid_xml(self):
        self.report(text='<bad>')
        with self.assertRaises(ValueError):collect_junit(self.root,self.start)
    def test_missing_cache_never_downloads(self):
        (self.root/'tools').mkdir();(self.root/'tools/opencv.lock.properties').write_bytes((cv.ROOT/'tools/opencv.lock.properties').read_bytes())
        with patch.object(cv,'ROOT',self.root),patch.object(cv.urllib.request,'urlopen',side_effect=AssertionError('network forbidden')):
            with self.assertRaisesRegex(ValueError,'Cache-only'):cv.prepare(cache_only=True)
    def test_offline_never_downloads(self):
        (self.root/'tools').mkdir();(self.root/'tools/opencv.lock.properties').write_bytes((cv.ROOT/'tools/opencv.lock.properties').read_bytes())
        with patch.object(cv,'ROOT',self.root),patch.object(cv.urllib.request,'urlopen',side_effect=AssertionError('network forbidden')):
            with self.assertRaisesRegex(ValueError,'Cache-only'):cv.prepare(allow_network=False)
