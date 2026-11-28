import hashlib,json,tempfile,unittest
from pathlib import Path
from video_slice import evaluate_reference

class ReferenceTests(unittest.TestCase):
    def setUp(self):
        self.temp=tempfile.TemporaryDirectory();self.addCleanup(self.temp.cleanup);self.root=Path(self.temp.name)
        self.source=self.root/'video.mkv';self.source.write_bytes(b'fixture video reference only');self.sha=lambda p:hashlib.sha256(p.read_bytes()).hexdigest()
        self.manifest=self.root/'manifest.json';self.reference=self.root/'reference.json'
        self.m=dict(schema=1,kind='video-optical-review-candidates',source_sha256=self.sha(self.source),source_bytes=self.source.stat().st_size,metadata={'source_kind':'synthetic-test'},frame_count=6,pts_us=[0,100,200,300,400,500],candidates=[dict(change_index=1,change_pts_us=100,state='OPTICAL_CHANGE_ONLY',physical_contact_verified=False),dict(change_index=4,change_pts_us=400,state='OPTICAL_CHANGE_ONLY',physical_contact_verified=False)],frames=[],training_permitted=False,physical_validation_proof=False)
        self.r=dict(schema=1,kind='video-independent-event-reference',source_sha256=self.sha(self.source),annotation_origin='synthetic-fixture',reviewer_id='review01',start_pts_us=0,end_pts_us=500,coverage_complete=True,events=[dict(event_id='e1',pts_us=100,state='CONTACT'),dict(event_id='e2',pts_us=200,state='MISS_OR_BOUNCE'),dict(event_id='e3',pts_us=400,state='REMOVAL')]);self.save()
    def save(self):self.manifest.write_text(json.dumps(self.m));self.reference.write_text(json.dumps(self.r))
    def evaluate(self):return evaluate_reference(self.root,'video.mkv','manifest.json',self.sha(self.manifest),'reference.json',self.sha(self.reference),10)
    def test_unmatched_miss_counted(self):
        r=self.evaluate();self.assertEqual(r['matched'],2);self.assertEqual(r['missed'],1);self.assertEqual(r['by_state']['MISS_OR_BOUNCE']['missed'],1);self.assertFalse(r['physical_validation_proof']);self.assertFalse(r['training_permitted'])
    def test_negative_interval_extra(self):
        self.r['events']=[];self.save();r=self.evaluate();self.assertEqual(r['extra'],2);self.assertEqual(r['reference_count'],0)
    def test_wrong_hash(self):
        with self.assertRaises(ValueError):evaluate_reference(self.root,'video.mkv','manifest.json','0'*64,'reference.json',self.sha(self.reference),10)
    def test_modified_video(self):
        self.source.write_bytes(b'changed');
        with self.assertRaises(ValueError):self.evaluate()
    def test_incomplete_reference(self):
        self.r['coverage_complete']=False;self.save()
        with self.assertRaises(ValueError):self.evaluate()
    def test_forged_independent_origin(self):
        self.r['annotation_origin']='human-observation';self.save()
        with self.assertRaises(ValueError):self.evaluate()
    def test_duplicate_event_id(self):
        self.r['events'][1]['event_id']='e1';self.save()
        with self.assertRaises(ValueError):self.evaluate()
    def test_invalid_candidate_index(self):
        self.m['candidates'][0]['change_index']=2;self.save()
        with self.assertRaises(ValueError):self.evaluate()
    def test_unknown_not_scored_as_contact(self):
        self.r['events'][0]['state']='UNKNOWN';self.save();r=self.evaluate();self.assertEqual(r['by_state']['UNKNOWN']['matched'],1);self.assertEqual(r['by_state']['CONTACT']['matched'],0)
    def test_frame_mutation(self):
        f=self.root/'frame.pgm';f.write_bytes(b'original');self.m['frames']=[dict(index=0,pts_us=0,path='frame.pgm',sha256=self.sha(f))];self.save();f.write_bytes(b'modified')
        with self.assertRaises(ValueError):self.evaluate()

    def test_prefers_closest_timestamp_and_lists_unmatched_events(self):
        self.m['candidates'].insert(1, dict(change_index=2, change_pts_us=200,
                                           state='OPTICAL_CHANGE_ONLY', physical_contact_verified=False))
        self.r['events'][0]['pts_us'] = 200
        self.r['events'][1]['pts_us'] = 301
        self.r['events'][2]['pts_us'] = 410
        self.save()
        result = evaluate_reference(self.root, 'video.mkv', 'manifest.json', self.sha(self.manifest),
                                    'reference.json', self.sha(self.reference), 100)
        self.assertEqual(result['pairs'], [[0, 1], [2, 2]])
        self.assertEqual(result['missed_events'], [self.r['events'][1]])
        self.assertEqual(result['extra_candidate_pts_us'], [100])
        self.assertEqual([row['offset_us'] for row in result['matched_events']], [0, -10])
