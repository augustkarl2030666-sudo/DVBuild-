import unittest
import numpy as np
from synthetic_calibration import SIDE,fixture,check_disjoint,decode,evaluate,select_threshold

class SyntheticCalibrationTests(unittest.TestCase):
    def maps(self):return np.zeros((2,1,SIDE,SIDE),np.float32)
    def test_independent_generated_splits(self):check_disjoint([fixture(x) for x in ('train','calibration','holdout')])
    def test_duplicate(self):
        a=fixture('train')
        with self.assertRaises(ValueError):check_disjoint([a,a])
    def test_decoder_suppression(self):
        p=self.maps()[0,0];p[3,3]=.9;p[3,4]=.8;p[20,20]=.7
        self.assertEqual(decode(p,.5),[(3.5,3.5),(20.5,20.5)])
    def test_overflow_abstains(self):self.assertIsNone(decode(np.ones((SIDE,SIDE)),.5))
    def test_invalid_map(self):
        p=self.maps()[0,0];p[0,0]=float('nan')
        with self.assertRaises(ValueError):decode(p,.5)
    def test_counts(self):
        p=self.maps();y=self.maps();y[0,0,3,3]=1;y[0,0,8,8]=1;p[0,0,3,3]=.9;p[1,0,9,9]=.9
        c=evaluate(p,y,.5);self.assertEqual((c['tp'],c['fp'],c['fn'],c['false_alarm_events']),(1,1,1,1))
    def test_abstention_is_miss(self):
        p=self.maps();y=self.maps();p[0]=1;y[0,0,3,3]=1;c=evaluate(p,y,.5);self.assertEqual((c['abstained'],c['fn']),(1,1))
    def test_calibration_selects_without_false_alarm(self):
        p=self.maps();y=self.maps();y[0,0,3,3]=1;p[0,0,3,3]=.85;p[1,0,8,8]=.5;t,_=select_threshold(p,y);self.assertEqual(t,.6)
    def test_no_useful_threshold(self):
        p=self.maps();y=self.maps();y[0,0,3,3]=1;self.assertIsNone(select_threshold(p,y)[0])
    def test_no_negative_reference_no_threshold(self):
        p=self.maps();y=self.maps();y[:,0,3,3]=1;p[:,0,3,3]=.9;self.assertIsNone(select_threshold(p,y)[0])
    def test_reject_nonbinary_truth(self):
        p=self.maps();y=self.maps();y[0,0,0,0]=.5
        with self.assertRaises(ValueError):evaluate(p,y,.5)
