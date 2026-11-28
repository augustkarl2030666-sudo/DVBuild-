import copy,json,tempfile,unittest,subprocess,shutil
from pathlib import Path
from video_label_review import init,append,verify,sha,canon
from video_slice import slice_video,Config

class LabelReviewTests(unittest.TestCase):
    def setUp(self):
        self.tmp=tempfile.TemporaryDirectory();self.addCleanup(self.tmp.cleanup);self.r=Path(self.tmp.name)
        self.video=self.r/'clip.mkv';self.video.write_bytes(b'synthetic contract fixture')
        self.m=self.r/'manifest.json';self.meta=dict(source_kind='synthetic-test',local_review_authorized=True,session_id='s',room_id='r',board_id='b',device_id='d',pose_id='p',light_id='l')
        self.frames=[]
        for i in (0,3):
            name=f'frame-{i:06d}.pgm';data=b'P5\n4 4\n255\n'+bytes([i]*16);(self.r/name).write_bytes(data);self.frames.append(dict(index=i,pts_us=i*100,path=name,sha256=sha(data)))
        self.man=dict(schema=1,kind='video-optical-review-candidates',source_sha256=sha(self.video.read_bytes()),source_bytes=self.video.stat().st_size,metadata=self.meta,width=4,height=4,rotation_applied=False,pixel_format='decoded-gray-pgm',frame_count=4,pts_us=[0,100,200,300],frames=self.frames,candidates=[dict(before_index=0,change_index=1,after_index=3,change_pts_us=100,state='OPTICAL_CHANGE_ONLY',physical_contact_verified=False)],uncertain_intervals=[],training_permitted=False,physical_validation_proof=False,scoring_validated=False)
        self.save()
    def save(self):self.m.write_bytes(canon(self.man))
    def initialize(self):
        self.plan=init(self.r,'clip.mkv','manifest.json',sha(self.m.read_bytes()),'review')['plan_sha256'];self.doc=json.loads((self.r/'review/template.json').read_text());self.doc.update(reviewer_id='r1',annotation_origin='synthetic-fixture');self.doc['labels'][0].update(state='VISIBLE_CONTACT',points_xy=[[1,2]],review_ms=100);return self.plan
    def add(self,parent=None):
        p=self.r/'submission.json';p.write_bytes(canon(self.doc));return append(self.r,'review',self.plan,parent,'submission.json',sha(p.read_bytes()))
    def test_init_no_auto_label(self):
        self.initialize();t=json.loads((self.r/'review/template.json').read_text());self.assertEqual(t['labels'][0]['state'],'UNREVIEWED');self.assertEqual(verify(self.r,'review',self.plan)[2:],(None,0));self.assertEqual(len(list((self.r/'review/blobs').iterdir())),2)
    def test_revision_correction_preserves_original(self):
        self.initialize();a=self.add();first=next((self.r/'review/revisions').iterdir());original=first.read_bytes();self.doc['parent_sha256']=a['head_sha256'];self.doc['labels'][0].update(state='MISS',points_xy=[]);b=self.add(a['head_sha256']);self.assertEqual(first.read_bytes(),original);self.assertEqual(verify(self.r,'review',self.plan)[2:],(b['head_sha256'],2));self.assertFalse(b['training_permitted'])
    def test_conflict(self):
        self.initialize();self.add();with_error=lambda:self.add()
        with self.assertRaisesRegex(ValueError,'conflict'):with_error()
    def test_changed_blob(self):
        self.initialize();next((self.r/'review/blobs').iterdir()).write_bytes(b'changed')
        with self.assertRaises(ValueError):verify(self.r,'review',self.plan)
    def test_changed_revision(self):
        self.initialize();self.add();next((self.r/'review/revisions').iterdir()).write_bytes(b'changed')
        with self.assertRaises(ValueError):verify(self.r,'review',self.plan)
    def test_missing_revision(self):
        self.initialize();a=self.add();self.doc['parent_sha256']=a['head_sha256'];self.add(a['head_sha256']);sorted((self.r/'review/revisions').iterdir())[0].unlink()
        with self.assertRaises(ValueError):verify(self.r,'review',self.plan)
    def test_changed_plan(self):
        self.initialize();(self.r/'review/plan.json').write_bytes(b'changed')
        with self.assertRaises(ValueError):verify(self.r,'review',self.plan)
    def test_wrong_origin(self):
        self.initialize();self.doc['annotation_origin']='human-observation'
        with self.assertRaises(ValueError):self.add()
    def test_unknown_no_guess(self):
        self.initialize();self.doc['labels'][0]['state']='UNASSESSABLE'
        with self.assertRaises(ValueError):self.add()
        self.doc['labels'][0]['points_xy']=[];self.add()
    def test_outside_point(self):
        self.initialize();self.doc['labels'][0]['points_xy']=[[4,2]]
        with self.assertRaises(ValueError):self.add()
    def test_duplicate_point(self):
        self.initialize();self.doc['labels'][0]['points_xy']=[[1,2],[1,2]]
        with self.assertRaises(ValueError):self.add()
    def test_incomplete(self):
        self.initialize();self.doc['labels']=[]
        with self.assertRaises(ValueError):self.add()
    def test_changed_source(self):
        self.video.write_bytes(b'new')
        with self.assertRaises(ValueError):self.initialize()
    def test_training_flag_rejected(self):
        self.man['training_permitted']=True;self.save()
        with self.assertRaises(ValueError):self.initialize()
    def test_invalid_pgm_even_with_hash(self):
        p=self.r/self.frames[0]['path'];p.write_bytes(b'bad');self.frames[0]['sha256']=sha(p.read_bytes());self.save()
        with self.assertRaises(ValueError):self.initialize()
    def test_missing_candidate_frame(self):
        self.man['candidates'][0]['before_index']=2;self.save()
        with self.assertRaises(ValueError):self.initialize()
    def test_output_no_overwrite(self):
        self.initialize()
        with self.assertRaises(ValueError):self.initialize()
    def test_unknown_interval_retained(self):
        self.man['candidates']=[];self.man['uncertain_intervals']=[dict(start_index=0,end_index=3,reason='UNSTABLE_TAIL')];self.save();p=init(self.r,'clip.mkv','manifest.json',sha(self.m.read_bytes()),'review');_,plan,_,_=verify(self.r,'review',p['plan_sha256']);self.assertEqual(plan['candidates'],[]);self.assertEqual(len(plan['uncertain_intervals']),1)
    @unittest.skipUnless(shutil.which('ffmpeg') and shutil.which('ffprobe'),'FFmpeg required')
    def test_real_synthetic_video_roundtrip(self):
        raw=self.r/'raw.gray';a=bytearray([80]*1024);b=bytearray(a)
        for y in range(8,16):b[y*32+8:y*32+16]=bytes([210]*8)
        raw.write_bytes(bytes(a)*3+bytes(b)*5);self.video.unlink()
        subprocess.run(['ffmpeg','-v','error','-f','rawvideo','-pixel_format','gray','-video_size','32x32','-framerate','10','-i',str(raw),'-c:v','ffv1',str(self.video)],check=True,timeout=20)
        slice_video(self.r,'clip.mkv','sliced',sha(self.video.read_bytes()),self.meta,Config());m=self.r/'sliced/manifest.json';r=init(self.r,'clip.mkv','sliced/manifest.json',sha(m.read_bytes()),'review');self.plan=r['plan_sha256'];self.doc=json.loads((self.r/'review/template.json').read_text());self.doc.update(reviewer_id='fixture',annotation_origin='synthetic-fixture');self.doc['labels'][0].update(state='VISIBLE_CONTACT',points_xy=[[8,8]],review_ms=1);self.assertEqual(self.add()['revision'],1)
    def freeze(self,rows):
        from video_label_review import freeze_splits
        p=self.r/'splits.json';p.write_bytes(canon(dict(schema=1,kind='video-review-split-plan',reviews=rows)));return freeze_splits(self.r,'splits.json',sha(p.read_bytes()),'frozen.json')
    def row(self,directory='review',split='train'):
        _,_,head,_=verify(self.r,directory,self.plan);return dict(directory=directory,plan_sha256=self.plan,head_sha256=head,split=split)
    def test_freeze_synthetic_train_only(self):
        self.initialize();self.add();r=self.freeze([self.row()]);self.assertEqual(r['counts']['train'],1);self.assertFalse(r['training_permitted']);self.assertFalse(r['near_duplicate_check'])
    def test_freeze_stale_head(self):
        self.initialize();self.add();row=self.row();row['head_sha256']='0'*64
        with self.assertRaises(ValueError):self.freeze([row])
    def test_freeze_unreviewed(self):
        self.initialize()
        with self.assertRaises(ValueError):self.freeze([self.row()])
    def test_freeze_no_synthetic_validation(self):
        self.initialize();self.add()
        with self.assertRaisesRegex(ValueError,'Synthetic'):self.freeze([self.row(split='validation')])
    def test_freeze_no_duplicate_plan(self):
        self.initialize();self.add();row=self.row()
        with self.assertRaises(ValueError):self.freeze([row,row])
    def test_freeze_detects_exact_image_cross_split(self):
        # Simulated owner declaration, not actual consent or physical truth.
        self.meta['source_kind']='owner-authorized-review';self.save();self.initialize();self.doc['annotation_origin']='human-observation';self.add();first=self.row()
        self.video.write_bytes(b'second video fixture');self.man['source_sha256']=sha(self.video.read_bytes());self.man['source_bytes']=self.video.stat().st_size
        for k in self.meta:
            if k.endswith('_id'):self.meta[k]+='2'
        self.save();self.plan=init(self.r,'clip.mkv','manifest.json',sha(self.m.read_bytes()),'review2')['plan_sha256'];doc=json.loads((self.r/'review2/template.json').read_text());doc.update(reviewer_id='r2',annotation_origin='human-observation');doc['labels'][0].update(state='MISS',points_xy=[],review_ms=1);p=self.r/'s2.json';p.write_bytes(canon(doc));append(self.r,'review2',self.plan,None,'s2.json',sha(p.read_bytes()))
        with self.assertRaisesRegex(ValueError,'Split leakage: image'):self.freeze([first,self.row('review2','blind')])
    def test_freeze_no_overwrite(self):
        self.initialize();self.add();row=self.row();self.freeze([row]);old=(self.r/'frozen.json').read_bytes()
        with self.assertRaises(FileExistsError):self.freeze([row])
        self.assertEqual((self.r/'frozen.json').read_bytes(),old)
