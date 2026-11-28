"""Checks for the development-only conversion of Dartscribe coordinate labels."""
import importlib.util
import unittest


@unittest.skipUnless(importlib.util.find_spec("numpy") is not None, "Verified Dartscribe tools venv required")
class PublisherContactReferenceTest(unittest.TestCase):
    def setUp(self):
        import dartscribe_contact_reference as target
        import numpy as np
        self.target = target
        self.np = np

    def test_fitted_projectivity_recovers_an_unseen_camera_point(self):
        source = self.np.asarray([[-1, -1], [-1, 1], [1, -1], [1, 1], [0, 0], [.3, .1]])
        matrix = self.np.asarray([[510, 35, 620], [30, -240, 320], [.16, .12, 1]])
        pixels = self.target.project(matrix, source)
        found = self.target.fit_homography(source, pixels)
        unseen = self.np.asarray([[.76, -.41], [-.36, .54]])
        self.np.testing.assert_allclose(self.target.project(found, unseen), self.target.project(matrix, unseen), atol=1e-8)

    def test_collinear_evidence_cannot_supply_a_projection(self):
        source = self.np.asarray([[0, 0], [.25, .25], [.5, .5], [.75, .75]])
        with self.assertRaisesRegex(ValueError, "rank"):
            self.target.fit_homography(source, source * 50 + 40)

    def test_named_ring_boundary_after_twenty_has_right_and_up_coordinates(self):
        x, y = self.target.board_crossing(1.0, 0)
        self.assertGreater(x, 0)
        self.assertGreater(y, x)
        self.assertAlmostEqual(x, 0.15643446504023087)
        self.assertAlmostEqual(y, 0.9876883405951378)

    def test_signed_luma_offset_is_removed_before_contact_neighborhood_diagnostics(self):
        before = self.np.full((128, 128), 40, dtype=self.np.uint8)
        after = self.np.full_like(before, 48)
        after[30:36, 70:82] = 112
        report, control = self.target.nearby_changes(before, after, [(75.5, 33.5), (3.5, 115.5)])
        self.assertEqual(8, report["global_offset"])
        self.assertEqual(0.0, report["nearest_changed_pixel_px"])
        self.assertGreater(report["changed_pixels"], 0)
        self.assertIsNone(control["nearest_changed_pixel_px"])

    def test_rotated_controls_are_inside_crop_and_beyond_contact_exclusion(self):
        matrix = self.np.asarray([[70, 0, 64], [0, -60, 64], [0, 0, 1]])
        center = self.target.project(matrix, [(.5, 0)])[0]
        controls = self.target.rotated_controls(matrix, (.5, 0), 128, 128)
        self.assertTrue(0 < len(controls) < 19)
        self.assertTrue(all(self.np.linalg.norm(p - center) >= 16 for p in controls))
        self.assertEqual([], self.target.rotated_controls(matrix, (0, 0), 128, 128))
