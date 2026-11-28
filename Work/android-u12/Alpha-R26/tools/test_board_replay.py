"""Synthetic and adversarial tests of the independent replay evaluator."""
import copy
import hashlib
import json
from pathlib import Path
import tempfile
import unittest
import uuid
import zlib
import struct

import board_replay as replay


class BoardReplayTest(unittest.TestCase):
    def setUp(self):
        base = replay.ROOT / '.local-tools/board-replay-tests'
        base.mkdir(parents=True, exist_ok=True)
        self.temp = tempfile.TemporaryDirectory(dir=base)
        self.addCleanup(self.temp.cleanup)
        self.root = Path(self.temp.name)
        self.samples=[];self.predictions=[]
        self.dataset=dict(schema=1,kind='board-replay-dataset',dataset_id=str(uuid.uuid4()),
            experiment=dict(id='synthetic-evaluator-test',max_error_px=2.0,min_box_iou=0.5),samples=self.samples)

    def write(self, path, data):
        path.parent.mkdir(parents=True,exist_ok=True)
        path.write_text(json.dumps(data),encoding='utf-8')
        # Explicit fixture edits rebind the dataset; the tampering test bypasses this helper.
        for sample in self.samples:
            if path==self.root/sample['annotation']:sample['annotation_sha256']=replay.sha(path)

    def sample(self, state='PRESENT', source='synthetic-test', split='test', group=None):
        cid=str(uuid.uuid4());folder=self.root/('capture-'+cid);folder.mkdir()
        def chunk(k,v):return struct.pack('>I',len(v))+k+v+struct.pack('>I',zlib.crc32(k+v)&0xffffffff)
        # Unrelated pixels are intentional: this tests evaluation, not a detector.
        color=bytes([len(self.samples)+10,20,30])
        png=b'\x89PNG\r\n\x1a\n'+chunk(b'IHDR',struct.pack('>IIBBBBB',100,100,8,2,0,0,0))+chunk(b'IDAT',zlib.compress((b'\0'+color*100)*100))+chunk(b'IEND',b'')
        (folder/'image.png').write_bytes(png)
        metadata=dict(schema=1,kind='local-diagnostic-capture',capture_id=cid,capture_group_id=str(uuid.uuid4()),captured_at_utc='2026-11-22T22:00:00Z',source_kind=source,
            consent_local_diagnostic=True,pixel_origin='imageproxy-buffer-unrotated',image_file='image.png',image_sha256=hashlib.sha256(png).hexdigest(),image_bytes=len(png),
            width=100,height=100,rotation_degrees=90,crop=dict(left=0,top=0,right=100,bottom=100),camera_id='fixture',timestamp_ns=100,frame_id=1,generation_id=1,zoom_state_ratio=1,
            board_profile='UNKNOWN',annotation_status='UNLABELLED',split_group=None,training_permitted=False,physical_validation_proof=False)
        self.write(folder/'manifest.json',metadata)
        manifest_hash=hashlib.sha256((folder/'manifest.json').read_bytes()).hexdigest()
        positions=[(50,10),(90,50),(50,90),(10,50),(50,50)]
        points=[dict(id=k,x=x,y=y,visibility='VISIBLE') for k,(x,y) in zip(replay.LANDMARKS,positions)] if state=='PRESENT' else []
        truth=dict(schema=1,kind='board-annotation',capture_id=cid,image_sha256=metadata['image_sha256'],manifest_sha256=manifest_hash,
            coordinate_space='buffer-edge-unrotated',source_kind=source,annotation_origin='synthetic-generator' if source=='synthetic-test' else 'human-unreviewed',
            rights_review='UNREVIEWED',board_state=state,profile_id='SYNTHETIC_STEEL20' if state=='PRESENT' else None,
            box=[10,10,90,90] if state=='PRESENT' else None,keypoints=points)
        label='labels/'+cid+'.json';self.write(self.root/label,truth)
        group=group or cid
        self.samples.append(dict(capture_dir=folder.name,annotation=label,annotation_sha256=replay.sha(self.root/label),split=split,groups=dict(room=group,camera=group,board=group)))
        prediction=dict(capture_id=cid,image_sha256=metadata['image_sha256'],manifest_sha256=manifest_hash,status='FOUND' if state=='PRESENT' else 'NOT_FOUND',
            profile_id=truth['profile_id'],box=truth['box'],keypoints=[{k:v for k,v in p.items() if k!='visibility'} for p in points])
        self.predictions.append(prediction)
        return truth,prediction,folder

    def evaluate(self, predictions=None):
        dataset_path=self.root/'dataset.json';self.write(dataset_path,self.dataset)
        document=dict(schema=1,kind='board-predictions',dataset_sha256=hashlib.sha256(dataset_path.read_bytes()).hexdigest(),
            predictor_id='synthetic-oracle-test',coordinate_space='buffer-edge-unrotated',samples=self.predictions if predictions is None else predictions)
        prediction_path=self.root/'predictions.json';self.write(prediction_path,document)
        return replay.evaluate(dataset_path,prediction_path)

    def metrics(self, result):return result['by_source']['synthetic-test']

    def test_correct_fixture_reports_exact_denominators_without_real_claim(self):
        self.sample();self.sample('ABSENT')
        report=self.evaluate();m=self.metrics(report)
        self.assertEqual((1,0,0,1),(m['tp'],m['fp'],m['fn'],m['tn']))
        self.assertEqual(5,m['visible_keypoints_total']);self.assertEqual(5,m['keypoints_within_threshold'])
        self.assertEqual(1,m['complete_geometry_correct']);self.assertEqual(0,m['rmse_matched_visible_px'])
        self.assertFalse(report['real_validation_ready']);self.assertFalse(report['scoring_validated']);self.assertEqual('COMPUTED',report['result'])

    def test_missing_prediction_stays_in_recall_and_keypoint_denominators(self):
        self.sample();self.sample()
        result=self.evaluate(self.predictions[:1]);m=self.metrics(result)
        self.assertEqual(1,m['fn']);self.assertEqual(1,m['missing_predictions']);self.assertEqual(0.5,m['recall'])
        self.assertEqual(10,m['visible_keypoints_total']);self.assertEqual(5,m['keypoints_within_threshold'])

    def test_wrong_box_is_false_positive_and_false_negative(self):
        _,p,_=self.sample();p['box']=[0,0,5,5];p['keypoints']=[]
        m=self.metrics(self.evaluate());self.assertEqual((0,1,1),(m['tp'],m['fp'],m['fn']))
        self.assertEqual(0,m['complete_geometry_correct'])

    def test_absent_board_false_positive_and_unassessable_are_explicit(self):
        _,p,_=self.sample('ABSENT');p.update(status='FOUND',profile_id='SYNTHETIC_STEEL20',box=[1,1,90,90],keypoints=[])
        _,p,_=self.sample('UNASSESSABLE');p.update(status='FOUND',profile_id='SYNTHETIC_STEEL20',box=[1,1,90,90],keypoints=[])
        m=self.metrics(self.evaluate());self.assertEqual(1,m['fp']);self.assertEqual(1,m['unassessable_total']);self.assertEqual(1,m['found_on_unassessable'])

    def test_invisible_landmarks_never_silently_become_correct_geometry(self):
        t,_,folder=self.sample();t['keypoints'][0].update(visibility='OCCLUDED',x=None,y=None)
        self.write(self.root/self.samples[0]['annotation'],t)
        m=self.metrics(self.evaluate());self.assertEqual(4,m['visible_keypoints_total']);self.assertEqual(1,m['occluded_keypoints_total']);self.assertEqual(0,m['complete_geometry_correct'])

    def test_shifted_and_missing_keypoints_count_against_all_visible(self):
        _,p,_=self.sample();p['keypoints'][0]['x']+=3;p['keypoints'].pop()
        m=self.metrics(self.evaluate());self.assertEqual(5,m['visible_keypoints_total']);self.assertEqual(3,m['keypoints_within_threshold']);self.assertEqual(4,m['matched_visible_keypoints'])
        self.assertEqual(0,m['complete_geometry_correct'])

    def test_capture_manifest_change_rejects_stale_annotations(self):
        _,_,folder=self.sample();m=json.loads((folder/'manifest.json').read_text());m['generation_id']=2;self.write(folder/'manifest.json',m)
        with self.assertRaisesRegex(ValueError,'manifest'):self.evaluate()

    def test_group_leakage_across_train_test_is_rejected(self):
        self.sample(split='train',group='same-room');self.predictions.clear();self.sample(group='same-room')
        with self.assertRaisesRegex(ValueError,'leakage'):self.evaluate()

    def test_duplicate_prediction_and_unknown_capture_rejected(self):
        self.sample()
        with self.assertRaisesRegex(ValueError,'Duplicate prediction'):self.evaluate(self.predictions*2)
        p=copy.deepcopy(self.predictions[0]);p['capture_id']=str(uuid.uuid4())
        with self.assertRaisesRegex(ValueError,'Unknown'):self.evaluate([p])

    def test_sources_are_never_pooled(self):
        self.sample();self.sample('ABSENT',source='android-emulator')
        report=self.evaluate();self.assertEqual({'synthetic-test','android-emulator'},set(report['by_source']))
        self.assertEqual(1,report['by_source']['synthetic-test']['frames_total']);self.assertEqual(1,report['by_source']['android-emulator']['frames_total'])

    def test_rotation_space_and_outside_points_rejected(self):
        t,_,_=self.sample();t['coordinate_space']='preview-view';self.write(self.root/self.samples[0]['annotation'],t)
        with self.assertRaisesRegex(ValueError,'coordinate'):self.evaluate()
        t['coordinate_space']='buffer-edge-unrotated';t['keypoints'][0]['x']=101;self.write(self.root/self.samples[0]['annotation'],t)
        with self.assertRaisesRegex(ValueError,'outside'):self.evaluate()

    def test_path_traversal_rejected_before_read(self):
        self.sample();self.samples[0]['annotation']='../outside.json'
        with self.assertRaisesRegex(ValueError,'path'):self.evaluate()

    def test_each_independence_axis_is_checked(self):
        self.sample(split='train');self.predictions.clear();self.sample()
        original=copy.deepcopy(self.samples[1]['groups'])
        for axis in ('room','camera','board'):
            self.samples[1]['groups']=copy.deepcopy(original)
            self.samples[1]['groups'][axis]=self.samples[0]['groups'][axis]
            with self.subTest(axis=axis),self.assertRaisesRegex(ValueError,'leakage'):self.evaluate()

    def test_shared_capture_group_or_identical_image_cannot_cross_partitions(self):
        _,_,first=self.sample(split='train');self.predictions.clear();truth,_,second=self.sample()
        before=json.loads((second/'manifest.json').read_text());other=json.loads((first/'manifest.json').read_text())
        changed=copy.deepcopy(before);changed['capture_group_id']=other['capture_group_id'];self.write(second/'manifest.json',changed)
        truth['manifest_sha256']=replay.sha(second/'manifest.json');self.write(self.root/self.samples[1]['annotation'],truth)
        with self.assertRaisesRegex(ValueError,'leakage'):self.evaluate()
        (second/'image.png').write_bytes((first/'image.png').read_bytes())
        changed=copy.deepcopy(before);changed['image_sha256']=other['image_sha256'];changed['image_bytes']=other['image_bytes'];self.write(second/'manifest.json',changed)
        truth['manifest_sha256']=replay.sha(second/'manifest.json');truth['image_sha256']=other['image_sha256'];self.write(self.root/self.samples[1]['annotation'],truth)
        with self.assertRaisesRegex(ValueError,'leakage'):self.evaluate()

    def test_dataset_threshold_change_rejects_stale_prediction_binding(self):
        self.sample();self.evaluate()
        self.dataset['experiment']['max_error_px']=20;self.write(self.root/'dataset.json',self.dataset)
        with self.assertRaisesRegex(ValueError,'different dataset'):replay.evaluate(self.root/'dataset.json',self.root/'predictions.json')

    def test_no_predicted_board_has_null_not_perfect_precision_or_rmse(self):
        self.sample('ABSENT');m=self.metrics(self.evaluate([]))
        self.assertIsNone(m['precision']);self.assertIsNone(m['recall']);self.assertIsNone(m['rmse_matched_visible_px'])
        self.assertEqual(1,m['missing_predictions']);self.assertEqual(1,m['tn'])

    def test_boolean_coordinates_and_forged_rights_approval_rejected(self):
        truth,p,_=self.sample();p['keypoints'][0]['x']=True
        with self.assertRaisesRegex(ValueError,'invalid'):self.evaluate()
        p['keypoints'][0]['x']=50;truth['rights_review']='APPROVED';self.write(self.root/self.samples[0]['annotation'],truth)
        with self.assertRaisesRegex(ValueError,'cannot approve'):self.evaluate()

    def test_annotation_edit_after_predictions_must_invalidate_dataset_binding(self):
        truth,_,_=self.sample();self.evaluate()
        truth['keypoints'][0]['x']+=1
        path=self.root/self.samples[0]['annotation'];path.write_text(json.dumps(truth),encoding='utf-8')
        with self.assertRaisesRegex(ValueError,'Annotation integrity'):
            replay.evaluate(self.root/'dataset.json',self.root/'predictions.json')


if __name__=='__main__':unittest.main(verbosity=2)
