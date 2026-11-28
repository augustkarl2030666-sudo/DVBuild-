"""Regression tests for a research-only dart-contact ranker."""
import importlib.util
import unittest


@unittest.skipUnless(importlib.util.find_spec("numpy") is not None, "Verified Dartscribe tools venv required")
class ContactRankerTest(unittest.TestCase):
    def setUp(self):
        import dartscribe_contact_model as target
        import numpy as np
        self.target = target
        self.np = np

    def test_no_change_has_no_prediction_candidates(self):
        image = self.np.full((96, 128), 100, dtype=self.np.uint8)
        matrix = self.np.asarray([[30, 5, 64], [0, -24, 48], [0, 0, 1]])
        coords, features = self.target.motion_candidates(image, image.copy(), matrix)
        self.assertEqual((0, 2), coords.shape)
        self.assertEqual((0, len(self.target.FEATURE_NAMES)), features.shape)

    def test_diff_outside_board_cannot_become_candidate(self):
        before = self.np.full((96, 128), 100, dtype=self.np.uint8)
        after = before.copy()
        after[42:49, 61:65] = 200
        after[4:10, 4:10] = 240
        matrix = self.np.asarray([[30, 5, 64], [0, -24, 48], [0, 0, 1]])
        coords, features = self.target.motion_candidates(before, after, matrix)
        self.assertGreater(len(coords), 0)
        self.assertTrue((coords[:, 0] > 35).all())
        self.assertTrue(self.np.isfinite(features).all())

    def test_training_promotes_the_positive_placement(self):
        rows = self.np.asarray([[2., 2.], [3., 1.], [18., 1.], [14., 2.]])
        placement = self.np.asarray([[0.5, 0.5], [3.5, 2.5], [26.5, 0.5], [30.5, 0.5]])
        case = self.target.Transition("session-a", "device-0", 1, placement, rows, (0.5, 0.5))
        model = self.target.fit_ranker([case])
        scores = model.score(rows)
        self.assertGreater(min(scores[:2]), max(scores[2:]))

    def test_split_keeps_all_views_of_every_session_together(self):
        cases = [self.target.Transition(group, camera, 1, None, None, None)
                 for group in ("a", "b", "c") for camera in ("0", "1")]
        for _, train, held in self.target.session_folds(cases):
            self.assertEqual(2, len(held))
            self.assertEqual(4, len(train))
            self.assertFalse({t.group for t in train} & {t.group for t in held})

    def test_evaluation_reference_does_not_change_predicted_position(self):
        rows = self.np.asarray([[.5, .1], [.2, .4], [.9, .5], [.3, .6]])
        coords = self.np.asarray([[.5, .5], [3.5, 2.5], [26.5, .5], [30.5, .5]])
        training = self.target.Transition("training", "device-0", 1, coords, rows, (.5, .5))
        first = self.target.Transition("held", "device-1", 1, coords, rows, (.5, .5))
        changed_label = self.target.Transition("held", "device-1", 1, coords, rows, (99., 22.))
        a, b = self.target.evaluate_ranker(self.target.fit_ranker([training]), [first, changed_label])
        self.assertEqual(a["ranker_xy"], b["ranker_xy"])
        self.assertEqual(a["contrast_xy"], b["contrast_xy"])
        self.assertNotEqual(a["ranker_error_px"], b["ranker_error_px"])

    def test_rectified_center_retains_source_point_and_identical_luma(self):
        size = 32
        mid = size / 2
        radius = size / 2.2
        identity_mapping = self.np.asarray([[radius, 0, mid], [0, -radius, mid], [0, 0, 1.]])
        frame = (self.np.arange(size * size).reshape((size, size)) % 251).astype(self.np.uint8)
        original, duplicate, mapping = self.target.rectified_pair(frame, frame, identity_mapping, side=size)
        self.np.testing.assert_array_equal(frame, original)
        self.np.testing.assert_array_equal(original, duplicate)
        self.np.testing.assert_allclose(self.np.eye(3), mapping, atol=1e-12)

    def test_resampling_moves_neither_camera_pixel_result_nor_coordinate_convention(self):
        before = self.np.full((96, 128), 100, dtype=self.np.uint8)
        after = before.copy()
        after[45:52, 61:68] = 200
        mapping = self.np.asarray([[34, 8, 64], [4, -29, 48], [.1, -.07, 1.]])
        points, features = self.target.rectified_candidates(before, after, mapping)
        self.assertGreater(len(points), 0)
        self.assertEqual(len(points), len(features))
        self.assertLess(self.np.linalg.norm(points - (64.5, 48.5), axis=1).min(), 1)
