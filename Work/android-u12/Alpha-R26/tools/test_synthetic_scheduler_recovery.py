import json,unittest
import recovery_scheduler as s

class SyntheticSchedulerTests(unittest.TestCase):
    def report(self):return dict(status='SYNTHETIC_CALIBRATION_EXECUTED',threshold=.4,split_sizes=dict(train=48,calibration=24,holdout=24),holdout=dict(events=24,truth_points=24,tp=24,fn=0,fp=0,abstained=0),torchscript=dict(local_fixture_parity=True,decoded_equal=True,max_abs_probability_error=0,android_runtime_tested=False,weights_retained=False),real_validation=False,product_training=False,release_permitted=False)
    def result(self,r,exit=0):return s.classify('synthetic-calibration',exit,json.dumps(r))
    def test_accept_local_only(self):self.assertEqual(self.result(self.report()),'VERIFIED_LOCAL')
    def test_no_threshold(self):
        r=self.report();r['threshold']=None;self.assertEqual(self.result(r),'FAILED')
    def test_false_alarm(self):
        r=self.report();r['holdout']['fp']=1;self.assertEqual(self.result(r),'FAILED')
    def test_release_claim(self):
        r=self.report();r['release_permitted']=True;self.assertEqual(self.result(r),'FAILED')
    def test_parity_mismatch(self):
        r=self.report();r['torchscript']['max_abs_probability_error']=.01;self.assertEqual(self.result(r),'FAILED')
    def test_bad_exit(self):self.assertEqual(self.result(self.report(),1),'FAILED')
    def test_malformed(self):self.assertEqual(s.classify('synthetic-calibration',0,'OK'),'FAILED')
    def test_missing_reference(self):
        r=self.report();r['holdout']['truth_points']=0;self.assertEqual(self.result(r),'FAILED')
