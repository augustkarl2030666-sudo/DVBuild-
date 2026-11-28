from hashlib import sha256
import unittest

from recorded_board_replay import parse_framehash, verify_number_windows


DIGEST = "1" * 64
HEADER = "#hash: SHA256\n#tb 0: 1/5\n#dimensions 0: 500x500\n"


class RecordedBoardReplayTest(unittest.TestCase):
    def test_preserves_timestamp_spacing_and_rejects_changes_of_geometry(self):
        original = HEADER + f"0, 0, 0, 1, 250000, {DIGEST}\n0, 1, 1, 1, 250000, {DIGEST}\n"
        frames = parse_framehash(original, 500, 500)
        self.assertEqual([0, 200_000_000], [frame["timestamp_ns"] for frame in frames])
        self.assertEqual([DIGEST, DIGEST], [frame["source_gray_sha256"] for frame in frames])
        with self.assertRaises(ValueError):
            parse_framehash(original, 501, 500)

    def test_rejects_nonmonotonic_or_missing_frame_and_wrong_digest_size(self):
        for last_pts, digest in [(0, DIGEST), (2, DIGEST), (1, "1234")]:
            with self.subTest(last_pts=last_pts, digest=digest):
                original = HEADER + f"0, 0, 0, 1, 250000, {DIGEST}\n0, 1, {last_pts}, 1, 250000, {digest}\n"
                with self.assertRaises(ValueError):
                    parse_framehash(original, 500, 500)

    def test_number_window_metadata_and_bytes_agree(self):
        pixels = bytes(48 * 48)
        windows = [dict(layout=layout, slot=slot, available=False)
                   for layout in ("UPRIGHT", "RADIAL") for slot in range(20)]
        windows[19].update(available=True, byte_offset=0)
        report = dict(side=48, sha256=sha256(pixels).hexdigest(), windows=windows)
        self.assertEqual(1, verify_number_windows(report, pixels))
        with self.assertRaises(ValueError):
            verify_number_windows(report, pixels[:-1])
        windows[19]["byte_offset"] = 1
        with self.assertRaises(ValueError):
            verify_number_windows(report, pixels)
