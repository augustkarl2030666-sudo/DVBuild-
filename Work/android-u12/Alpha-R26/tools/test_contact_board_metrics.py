import unittest
from copy import deepcopy

from board_replay import SPACE
from contact_board_metrics import compare_projected_contacts, scoring_field
from multi_contact import evaluate_multi


class ProjectedContactTests(unittest.TestCase):
    plan_hash = 'a' * 64
    profile = dict(bull_inner=6.35 / 170, bull_outer=15.9 / 170, treble_inner=99 / 170,
                   treble_outer=107 / 170, double_inner=162 / 170, double_outer=1)

    def setUp(self):
        self.plan = dict(source_kind='synthetic-test', coordinate_space=SPACE,
                         view={'crop': {'left': 0, 'top': 0, 'right': 100, 'bottom': 100}},
                         frames=[dict(capture_id='initial', image_sha256='b' * 64)],
                         transitions=[dict(id=1)], max_error_px=2)
        self.labels = dict(schema=2, kind='dart-contact-review-labels', plan_sha256=self.plan_hash,
                           reviewer_id='reviewer', annotation_origin='synthetic-fixture',
                           labels=[dict(id=1, state='VISIBLE_CONTACT', points_xy=[[50, 12]])])
        self.predictions = dict(schema=2, kind='dart-contact-review-predictions', plan_sha256=self.plan_hash,
                                predictor_id='probe', model_sha256='c' * 64,
                                predictions=[dict(id=1, state='FOUND', points_xy=[[50, 11]])])
        self.reference = dict(schema=1, kind='contact-board-reference', plan_sha256=self.plan_hash,
                              capture_id='initial', image_sha256='b' * 64, coordinate_space=SPACE,
                              annotation_origin='synthetic-fixture', reviewer_id='board-reviewer',
                              double_outer_radius_mm=170, normalized_radii=deepcopy(self.profile),
                              points=dict(D20_OUTER=[50, 10], D6_OUTER=[90, 50], D3_OUTER=[50, 90],
                                          D11_OUTER=[10, 50], BULL_CENTER=[50, 50]))

    def evaluate(self):
        report = evaluate_multi(self.plan, self.plan_hash, self.labels, self.predictions)
        compare_projected_contacts(report, self.plan, self.labels, self.predictions, self.reference, 'd' * 64)
        return report

    def test_small_pixel_error_can_change_the_scoring_field(self):
        result = self.evaluate()
        match, = result['events'][0]['matches']
        self.assertEqual(match['distance_px'], 1)
        self.assertAlmostEqual(match['board_distance_mm'], 4.25)
        self.assertEqual((match['reference_field'], match['predicted_field']), ('S20', 'D20'))
        self.assertEqual(result['projected_board_metrics']['differing_scoring_fields'], 1)
        self.assertFalse(result['scoring_validated'])
        self.assertFalse(result['physical_validation_proof'])

    def test_missing_prediction_does_not_supply_a_measurement(self):
        self.predictions['predictions'] = []
        output = self.evaluate()['projected_board_metrics']
        self.assertEqual(output['projected_matches'], 0)
        self.assertIsNone(output['median_error_mm'])

    def test_reference_bound_to_original_unrotated_frame(self):
        for key, wrong in (('plan_sha256', '0' * 64), ('image_sha256', '0' * 64),
                           ('coordinate_space', 'rotated-preview'), ('capture_id', 'other')):
            with self.subTest(key=key):
                old = self.reference[key]
                self.reference[key] = wrong
                with self.assertRaises(ValueError):
                    self.evaluate()
                self.reference[key] = old

    def test_disagreeing_bull_and_invalid_measured_size_are_rejected(self):
        self.reference['points']['BULL_CENTER'] = [30, 30]
        with self.assertRaisesRegex(ValueError, 'bull center'):
            self.evaluate()
        self.reference['points']['BULL_CENTER'] = [50, 50]
        self.reference['double_outer_radius_mm'] = 0
        with self.assertRaisesRegex(ValueError, 'outer double radius'):
            self.evaluate()

    def test_mirrored_reference_is_rejected(self):
        points = self.reference['points']
        points['D6_OUTER'], points['D11_OUTER'] = points['D11_OUTER'], points['D6_OUTER']
        with self.assertRaisesRegex(ValueError, 'mirrored'):
            self.evaluate()

    def test_canonical_clockwise_fields_and_radial_bands(self):
        radii = tuple(self.profile.values())
        for point, expected in (((0, 0), 'BULL50'), ((0, -.08), 'BULL25'), ((0, -.6), 'T20'),
                                ((.99, 0), 'D6'), ((0, .5), 'S3'), ((-1.01, 0), 'MISS')):
            with self.subTest(point=point):
                self.assertEqual(scoring_field(point, radii), expected)
