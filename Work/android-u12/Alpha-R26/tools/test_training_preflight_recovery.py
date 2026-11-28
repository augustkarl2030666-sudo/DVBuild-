import json, tempfile, unittest, subprocess, sys
from pathlib import Path
from video_label_review import canon, sha, init, append
from training_preflight import evaluate

class PreflightTests(unittest.TestCase):
    def setUp(self):
        t=tempfile.TemporaryDirectory();self.addCleanup(t.cleanup);self.r=Path(t.name)
        self.video=b'contract fixture only';(self.r/'clip.mkv').write_bytes(self.video);frames=[]
        for i in (0,3):
            raw=b'P5\n16 16\n255\n'+bytes([20+i])*256;name=f'frame-{i:06d}.pgm';(self.r/name).write_bytes(raw);frames.append(dict(index=i,pts_us=i*100,path=name,sha256=sha(raw)))
        self.meta=dict(source_kind='synthetic-test',local_review_authorized=True,**{k+'_id':k for k in ('session','room','board','device','pose','light')})
        self.m=dict(schema=1,kind='video-optical-review-candidates',source_sha256=sha(self.video),source_bytes=len(self.video),metadata=self.meta,width=16,height=16,rotation_applied=False,pixel_format='decoded-gray-pgm',frame_count=4,pts_us=[0,100,200,300],frames=frames,candidates=[dict(before_index=0,change_index=1,after_index=3,change_pts_us=100,state='OPTICAL_CHANGE_ONLY',physical_contact_verified=False)],uncertain_intervals=[],training_permitted=False,physical_validation_proof=False,scoring_validated=False)
        self.mh=self.write('manifest.json',self.m);self.h=init(self.r,'clip.mkv','manifest.json',self.mh,'review')['plan_sha256'];d=json.loads((self.r/'review/template.json').read_text());d.update(reviewer_id='fixture',annotation_origin='synthetic-fixture');d['labels'][0].update(state='VISIBLE_CONTACT',points_xy=[[8,8]],review_ms=1);self.head=append(self.r,'review',self.h,None,'submission.json',self.write('submission.json',d))['head_sha256']
        self.split=dict(schema=1,kind='video-review-split-plan',reviews=[dict(directory='review',plan_sha256=self.h,head_sha256=self.head,split='train')]);self.audit=dict(schema=1,kind='review-leakage-audit',split_manifest='split.json',split_manifest_sha256=self.write('split.json',self.split),lineage=[dict(source_sha256=sha(self.video),parent_sha256=None)])
        self.ref=dict(schema=1,kind='video-independent-event-reference',source_sha256=sha(self.video),annotation_origin='synthetic-fixture',reviewer_id='fixture-ref',start_pts_us=0,end_pts_us=300,coverage_complete=True,events=[dict(event_id='e1',pts_us=100,state='CONTACT')]);self.p=dict(schema=1,kind='training-preflight',audit='audit.json',audit_sha256=self.write('audit.json',self.audit),sources=[dict(plan_sha256=self.h,video='clip.mkv',manifest='manifest.json',manifest_sha256=self.mh,reference='ref.json',reference_sha256=self.write('ref.json',self.ref))],model=None,model_sha256=None,tolerance_us=0)
    def write(self,name,d):
        b=canon(d);(self.r/name).write_bytes(b);return sha(b)
    def report(self):return evaluate(self.r,'preflight.json',self.write('preflight.json',self.p))
    def test_correct_but_blocked(self):
        r=self.report();self.assertEqual(r['status'],'BLOCKED');self.assertFalse(r['training_permitted']);self.assertEqual(r['counts']['train']['states']['VISIBLE_CONTACT'],1);self.assertEqual(r['reviews'][0]['matched'],1);self.assertIn('MODEL_ARTIFACTS_MISSING',r['blockers'])
    def test_changed_video(self):
        (self.r/'clip.mkv').write_bytes(b'tampered')
        with self.assertRaises(ValueError):self.report()
    def test_changed_reference(self):
        (self.r/'ref.json').write_bytes(b'tampered')
        with self.assertRaises(ValueError):self.report()
    def test_missing_reference(self):
        (self.r/'ref.json').unlink()
        with self.assertRaises((ValueError,FileNotFoundError)):self.report()
    def test_missing_source_row(self):
        self.p['sources']=[]
        with self.assertRaises(ValueError):self.report()
    def test_wrong_manifest_hash(self):
        self.p['sources'][0]['manifest_sha256']='a'*64
        with self.assertRaises(ValueError):self.report()
    def test_incomplete_coverage(self):
        self.ref['coverage_complete']=False;self.p['sources'][0]['reference_sha256']=self.write('ref.json',self.ref)
        with self.assertRaises(ValueError):self.report()
    def test_unmatched_counts(self):
        self.ref['events'][0]['pts_us']=200;self.p['sources'][0]['reference_sha256']=self.write('ref.json',self.ref);r=self.report();self.assertIn('TIMING_DISCREPANCIES',r['blockers']);self.assertEqual(r['counts']['train']['missed_events'],1);self.assertEqual(r['counts']['train']['extra_candidates'],1)
    def test_invalid_tolerance(self):
        self.p['tolerance_us']=500001
        with self.assertRaises(ValueError):self.report()
    def test_model_pair_required(self):
        self.p['model']='model.json'
        with self.assertRaises(ValueError):self.report()
    def test_cli_blocked_not_success(self):
        h=self.write('preflight.json',self.p);r=subprocess.run([sys.executable,'-B',str(Path(__file__).with_name('training_preflight.py')),'--root',str(self.r),'--manifest','preflight.json','--manifest-sha256',h,'--output','report.json'],capture_output=True,timeout=20);self.assertEqual(r.returncode,2,r.stderr);self.assertFalse(json.loads((self.r/'report.json').read_text())['release_permitted'])
if __name__=='__main__':unittest.main()
