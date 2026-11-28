"""Tests review-only prioritization; no real data or teacher model."""
import tempfile, unittest, json
from pathlib import Path
from video_label_review import canon, sha
from review_priority import worklist
import test_video_label_review_recovery as fixtures

class ReviewPriorityTests(unittest.TestCase):
    def setUp(self):
        self.fixture=fixtures.LabelReviewTests('test_init_no_auto_label');self.fixture.setUp();self.addCleanup(self.fixture.doCleanups);self.r=self.fixture.r
    def create(self,state='MISS'):
        f=self.fixture;f.initialize();f.doc['labels'][0].update(state=state,points_xy=[] if state!='VISIBLE_CONTACT' else [[1,2]]);f.add();f.freeze([f.row()]);return f
    def run_queue(self,limit=100):return worklist(self.r,'splits.json',sha((self.r/'splits.json').read_bytes()),'frozen.json',sha((self.r/'frozen.json').read_bytes()),limit)
    def test_hard_example_review_only(self):
        self.create();r=self.run_queue();self.assertEqual(len(r['items']),1);self.assertEqual(r['items'][0]['priority'],3);self.assertFalse(r['training_permitted']);self.assertFalse(r['teacher_inference'])
    def test_correction_priority(self):
        f=self.fixture;f.initialize();a=f.add();f.doc['parent_sha256']=a['head_sha256'];f.doc['labels'][0].update(state='BOUNCE',points_xy=[]);f.add(a['head_sha256']);f.freeze([f.row()]);r=self.run_queue();self.assertIn('REVIEW_CORRECTION',r['items'][0]['reasons']);self.assertEqual(r['items'][0]['priority'],7)
    def test_stale_head(self):
        f=self.create();head=f.row()['head_sha256'];f.doc['parent_sha256']=head;f.add(head)
        with self.assertRaises(ValueError):self.run_queue()
    def test_frozen_hash_mismatch(self):
        self.create()
        with self.assertRaises(ValueError):worklist(self.r,'splits.json',sha((self.r/'splits.json').read_bytes()),'frozen.json','0'*64,10)
    def test_frozen_counts_mismatch(self):
        self.create();p=self.r/'frozen.json';d=json.loads(p.read_text());d['counts']['train']=2;p.write_bytes(canon(d))
        with self.assertRaises(ValueError):self.run_queue()
    def test_no_training_claim(self):
        self.create();p=self.r/'frozen.json';d=json.loads(p.read_text());d['training_permitted']=True;p.write_bytes(canon(d))
        with self.assertRaises(ValueError):self.run_queue()
    def test_nontrain_not_opened(self):
        self.create();p=self.r/'splits.json';d=json.loads(p.read_text());d['reviews'][0]['split']='blind';d['reviews'][0]['directory']='not-opened';p.write_bytes(canon(d));p=self.r/'frozen.json';d=json.loads(p.read_text());d['manifest_sha256']=sha((self.r/'splits.json').read_bytes());d['reviews'][0]['split']='blind';d['counts']['train']=0;d['counts']['blind']=1;p.write_bytes(canon(d));self.assertEqual(self.run_queue()['items'],[])
    def test_limit_and_determinism(self):
        self.create();self.assertEqual(self.run_queue(1),self.run_queue(1))
        with self.assertRaises(ValueError):self.run_queue(251)
