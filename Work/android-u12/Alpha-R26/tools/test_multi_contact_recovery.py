import unittest
from copy import deepcopy
from multi_contact import match_points, evaluate_multi

class MatchTests(unittest.TestCase):
    def test_max_cardinality_not_greedy(self):
        # A greedy nearest-first match leaves the second reference unmatched.
        r=match_points([[10,10],[13,10]],[[11,10],[8,10]],2)
        self.assertEqual([(x['truth_index'],x['prediction_index']) for x in r],[(0,1),(1,0)])
    def test_duplicate_prediction_not_two_matches(self): self.assertEqual(len(match_points([[10,10]],[[10,10],[10,10]],2)),1)
    def test_min_cost_and_order(self):
        r=match_points([[1,1],[5,1]],[[5,1],[1,1]],10); self.assertEqual([x['distance_px'] for x in r],[0,0])
    def test_empty(self): self.assertEqual(match_points([],[[1,2]],1),[])
    def test_tie_deterministic(self): self.assertEqual(match_points([[5,5]],[[4,5],[6,5]],1)[0]['prediction_index'],0)

class EvaluationTests(unittest.TestCase):
    def setUp(self):
        self.plan={'source_kind':'synthetic-test','view':{'crop':{'left':0,'top':0,'right':100,'bottom':100}},'transitions':[{'id':i} for i in range(1,6)],'max_error_px':2}
        self.h='a'*64
        self.labels=dict(schema=2,kind='dart-contact-review-labels',plan_sha256=self.h,reviewer_id='test',annotation_origin='synthetic-fixture',labels=[dict(id=i,state=s,points_xy=p) for i,s,p in [(1,'VISIBLE_CONTACT',[[10,10],[13,10]]),(2,'NO_NEW_CONTACT',[]),(3,'OCCLUDED_CONTACT',[]),(4,'VISIBLE_CONTACT',[[30,30]]),(5,'UNASSESSABLE',[])]])
        self.pred=dict(schema=2,kind='dart-contact-review-predictions',plan_sha256=self.h,predictor_id='test',model_sha256='b'*64,predictions=[dict(id=i,state=s,points_xy=p) for i,s,p in [(1,'FOUND',[[11,10],[8,10],[50,50]]),(2,'FOUND',[[20,20]]),(3,'FOUND',[[10,10]]),(5,'UNCERTAIN',[])]])
    def eval(self):return evaluate_multi(self.plan,self.h,self.labels,self.pred)
    def test_counts(self):
        r=self.eval(); c=r['counts']; self.assertEqual((c['matched_visible'],c['unmatched_visible'],c['unmatched_predictions_on_visible'],c['false_alarm_points_on_negative'],c['unverified_points_on_unknown'],c['missing_prediction_events']),(2,1,1,1,1,1)); self.assertFalse(r['scoring_validated']); self.assertFalse(r['physical_validation_proof'])
    def test_no_mm_or_release_claim(self): self.assertEqual(self.eval()['unit'],'px')
    def test_coverage_distinguishes_missing_and_uncertain_eligible_events(self):
        self.assertEqual(self.eval()['decision_coverage'], {
            'eligible_events': 3, 'decisive_events': 2, 'uncertain_events': 0,
            'missing_events': 1, 'decisive_fraction': 2 / 3,
        })
        self.pred['predictions'].append(dict(id=4, state='UNCERTAIN', points_xy=[]))
        coverage = self.eval()['decision_coverage']
        self.assertEqual((coverage['uncertain_events'], coverage['missing_events']), (1, 0))
        self.assertEqual(coverage['decisive_fraction'], 2 / 3)
    def test_duplicate_truth_rejected(self):
        self.labels['labels'][0]['points_xy']=[[10,10],[10,10]]
        with self.assertRaises(ValueError):self.eval()
    def test_wrong_model_hash(self):
        self.pred['model_sha256']='bad'
        with self.assertRaises(ValueError):self.eval()
    def test_invalid_crop(self):
        self.pred['predictions'][0]['points_xy']=[[100,10]]
        with self.assertRaises(ValueError):self.eval()
    def test_teacher_not_reference(self):
        self.labels['annotation_origin']='teacher_proposed'
        with self.assertRaises(ValueError):self.eval()
    def test_missing_truth(self):
        self.labels['labels'].pop()
        with self.assertRaises(ValueError):self.eval()
    def test_nonfinite(self):
        self.pred['predictions'][0]['points_xy']=[[float('nan'),10]]
        with self.assertRaises(ValueError):self.eval()
    def test_wrong_plan(self):
        self.pred['plan_sha256']='c'*64
        with self.assertRaises(ValueError):self.eval()
    def test_unknown_event(self):
        self.pred['predictions'][0]['id']=9
        with self.assertRaises(ValueError):self.eval()
