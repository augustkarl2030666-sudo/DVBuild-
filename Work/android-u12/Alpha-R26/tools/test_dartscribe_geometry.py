"""Synthetic tests for matching a publisher's named ring and sector coordinates."""
from copy import deepcopy
import unittest

from dartscribe_geometry import read_board_reference, compare_proposal, marked_crop


def reference_fixture():
    return {
        "board": {
            "board_diameter": 450, "double_outer_diameter": 340, "double_bed_size": 10,
            "treble_outer_diameter": 214, "treble_bed_size": 10,
            "bull_outer_diameter": 34, "bull_inner_diameter": 14,
        },
        "cameras": [{
            "name": "device-0", "resolution": {"width": 640, "height": 480},
            "board_points": {
                "bull": {"x": 300.0, "y": 240.0},
                "crossings": [
                    {"ring_wire": "DoubleOuter", "radial_wire": "Between20And1", "position": {"x": 301.0, "y": 100.0}},
                    {"ring_wire": "TrebleInner", "radial_wire": "Between5And20", "position": {"x": 291.0, "y": 140.0}},
                ],
            },
        }],
        "dart_throws": [{"source": "detected", "hit": {"segment": 20}}],
    }


class DartscribeReferenceTest(unittest.TestCase):
    def test_missing_crossings_are_preserved_and_detected_hits_omitted(self):
        reference = read_board_reference(reference_fixture(), "device-0")
        self.assertEqual([300.0, 240.0], reference["bull"])
        self.assertEqual({"DoubleOuter": {"0": [301.0, 100.0]}, "TrebleInner": {"19": [291.0, 140.0]}},
                         reference["crossings"])
        self.assertNotIn("dart_throws", reference)
        self.assertEqual(340, reference["board"]["double_outer_diameter"])

    def test_rejects_duplicate_wrong_sector_outside_image_and_incompatible_measurements(self):
        for fault in ("duplicate", "not adjacent", "out of image", "invalid board"):
            data = reference_fixture()
            crossings = data["cameras"][0]["board_points"]["crossings"]
            if fault == "duplicate":
                crossings.append(deepcopy(crossings[0]))
            elif fault == "not adjacent":
                crossings[0]["radial_wire"] = "Between20And17"
            elif fault == "out of image":
                crossings[0]["position"]["x"] = 641
            else:
                data["board"]["double_bed_size"] = 200
            with self.subTest(fault=fault), self.assertRaises(ValueError):
                read_board_reference(data, "device-0")

    def test_independent_residuals_follow_named_slots_and_keep_null_for_abstention(self):
        reference = read_board_reference(reference_fixture(), "device-0")
        prediction = {
            "bull": [303, 244],
            "crossings": {
                "DoubleOuter": [[304, 104]] + [[0, 0]] * 19,
                "TrebleInner": [[0, 0]] * 19 + [[294, 144]],
            },
        }
        error = compare_proposal(reference, prediction)
        self.assertEqual(5.0, error["bull_px"])
        self.assertEqual(5.0, error["p95_crossing_px"])
        self.assertEqual(2, error["mapped_crossings"])
        self.assertIsNone(compare_proposal(reference, None))

    def test_marked_crop_adds_room_for_numbers_and_preserves_original_pixel_bounds(self):
        reference = read_board_reference(reference_fixture(), "device-0")
        grid = [(240, 200), (240, 240), (240, 280), (400, 200), (400, 240), (400, 280),
                (270, 180), (320, 180), (370, 180), (270, 300), (320, 300), (370, 300)]
        reference["crossings"]["DoubleOuter"] = {str(i): point for i, point in enumerate(grid)}
        self.assertEqual([184, 138, 456, 342], marked_crop(reference))
        reference["crossings"]["DoubleOuter"] = {str(i): (x - 240, y - 180) for i, (x, y) in enumerate(grid)}
        self.assertEqual([0, 0, 216, 162], marked_crop(reference))
        del reference["crossings"]["DoubleOuter"]["0"]
        with self.assertRaisesRegex(ValueError, "outer crossings"):
            marked_crop(reference)
