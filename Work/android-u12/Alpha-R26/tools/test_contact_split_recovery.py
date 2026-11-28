import json,hashlib,subprocess,sys,unittest
from pathlib import Path
import test_validate_captures as fixture
from contact_split import validate
from contact_review import make_plan
from board_replay import sha

class SplitAndCliTests(unittest.TestCase):
    setUp=fixture.CaptureInterchangeTest.setUp
    write=fixture.CaptureInterchangeTest.write
    make_sequence=fixture.CaptureInterchangeTest.make_sequence
    def row(self,directory,split,suffix):
        return dict(sequence=directory.name,sequence_sha256=sha(directory/'manifest.json'),split=split,groups={k:k+suffix for k in ('source','session','room','board','device','throw','turn')})
    def manifest(self,*rows):
        p=self.root/'split.json';p.write_text(json.dumps(dict(schema=1,kind='contact-diagnostic-splits',sequences=rows)));return p
    def test_real_fixture_bytes_and_no_training_permission(self):
        a,_=self.make_sequence();r=validate(self.manifest(self.row(a,'train','1')));self.assertEqual(r['frame_counts']['train'],12);self.assertFalse(r['training_permitted'])
    def test_duplicate_image_across_splits(self):
        a,_=self.make_sequence();b,_=self.make_sequence()
        with self.assertRaisesRegex(ValueError,'image'):validate(self.manifest(self.row(a,'train','1'),self.row(b,'blind','2')))
    def test_group_leakage(self):
        a,_=self.make_sequence();b,_=self.make_sequence()
        with self.assertRaisesRegex(ValueError,'source'):validate(self.manifest(self.row(a,'train','1'),self.row(b,'calibration','1')))
    def test_corrupt_image_rejected(self):
        a,m=self.make_sequence();p=a/('capture-'+m['frames'][0]['capture_id'])/'image.png';p.write_bytes(b'bad')
        with self.assertRaises(ValueError):validate(self.manifest(self.row(a,'blind','1')))
    def test_duplicate_sequence(self):
        a,_=self.make_sequence();r=self.row(a,'blind','1')
        with self.assertRaisesRegex(ValueError,'Duplicate'):validate(self.manifest(r,r))
    def test_actual_cli_v2_model_binding(self):
        a,_=self.make_sequence(); tool=Path(__file__).with_name('contact_review.py'); prep=self.root/'review'
        def run(*args):return subprocess.run([sys.executable,'-B',str(tool),*map(str,args)],capture_output=True,text=True)
        p=run('prepare','--sequence',a,'--max-error-px',0.2,'--output',prep,'--multi-contact');self.assertEqual(p.returncode,0,p.stderr)
        plan=prep/'review-plan.json'; labels=prep/'label-template.json'; l=json.loads(labels.read_text());self.assertEqual(l['schema'],2);l.update(reviewer_id='test',annotation_origin='synthetic-fixture')
        for row in l['labels']:row.update(state='NO_NEW_CONTACT',points_xy=[])
        labels.write_text(json.dumps(l));model=self.root/'model.bin';model.write_bytes(b'synthetic-only')
        pred=self.root/'pred.json';pred.write_text(json.dumps(dict(schema=2,kind='dart-contact-review-predictions',plan_sha256=sha(plan),predictor_id='test',model_sha256=sha(model),predictions=[dict(id=x['id'],state='NO_CONTACT',points_xy=[]) for x in l['labels']])))
        out=self.root/'report.json';args=('evaluate','--sequence',a,'--plan',plan,'--labels',labels,'--labels-sha256',sha(labels),'--predictions',pred,'--model',model,'--output',out)
        model.write_bytes(b'changed');self.assertNotEqual(run(*args).returncode,0);self.assertFalse(out.exists());model.write_bytes(b'synthetic-only')
        p=run(*args);self.assertEqual(p.returncode,0,p.stderr);r=json.loads(out.read_text());self.assertTrue(r['model_bytes_verified']);self.assertEqual(r['counts']['correct_negative_events'],11);self.assertFalse(r['physical_validation_proof'])

        document = json.loads(plan.read_text())
        l['labels'][0].update(state='VISIBLE_CONTACT', points_xy=[[.5, .12]])
        labels.write_text(json.dumps(l))
        predictions = json.loads(pred.read_text())
        predictions['predictions'][0].update(state='FOUND', points_xy=[[.5, .11]])
        pred.write_text(json.dumps(predictions))
        first = document['frames'][0]
        geometry = self.root / 'board-reference.json'
        geometry.write_text(json.dumps(dict(
            schema=1, kind='contact-board-reference', plan_sha256=sha(plan),
            capture_id=first['capture_id'], image_sha256=first['image_sha256'],
            coordinate_space=document['coordinate_space'], annotation_origin='synthetic-fixture',
            reviewer_id='synthetic-board', double_outer_radius_mm=170,
            normalized_radii=dict(bull_inner=.04, bull_outer=.09, treble_inner=.58,
                                  treble_outer=.63, double_inner=.96, double_outer=1),
            points=dict(D20_OUTER=[.5, .1], D6_OUTER=[.9, .5], D3_OUTER=[.5, .9],
                        D11_OUTER=[.1, .5], BULL_CENTER=[.5, .5]),
        )))
        projected = self.root / 'projected-report.json'
        evaluate = ('evaluate', '--sequence', a, '--plan', plan, '--labels', labels,
                    '--labels-sha256', sha(labels), '--predictions', pred, '--model', model,
                    '--output', projected, '--board-reference', geometry, '--board-reference-sha256')
        self.assertNotEqual(run(*evaluate, '0' * 64).returncode, 0)
        self.assertFalse(projected.exists())
        proc = run(*evaluate, sha(geometry))
        self.assertEqual(proc.returncode, 0, proc.stderr)
        report = json.loads(projected.read_text())
        self.assertEqual(report['projected_board_metrics']['differing_scoring_fields'], 1)
        self.assertAlmostEqual(report['projected_board_metrics']['median_error_mm'], 4.25)
        self.assertEqual(report['decision_coverage']['decisive_fraction'], 1)
