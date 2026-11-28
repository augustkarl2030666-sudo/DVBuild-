import unittest
from replay_timing import validate_timeline, audit_processing
from copy import deepcopy

def frames():
    return [dict(index=i,timestamp_ns=i*200_000_000,name=f'{i:05d}.png',png_sha256='a'*64,source_gray_sha256='b'*64) for i in range(3,6)]
class TimelineTests(unittest.TestCase):
    def test_valid_subset(self):
        r=validate_timeline(frames()); self.assertEqual(r['media_span_ns'],400_000_000); self.assertEqual(r['media_interval_ns'],200_000_000)
    def test_reject_bad_index(self):
        for bad in [True,-1,3,6,4.0]:
            f=frames(); f[1]['index']=bad
            with self.subTest(bad=bad),self.assertRaises(ValueError): validate_timeline(f)
    def test_reject_bad_time(self):
        for bad in [True,-1,600_000_000,800_000_001,2**63]:
            f=frames(); f[1]['timestamp_ns']=bad
            with self.subTest(bad=bad),self.assertRaises(ValueError): validate_timeline(f)
    def test_reject_bad_names_hashes(self):
        for key,bad in [('name','../00003.png'),('png_sha256','x'*64),('source_gray_sha256','a')]:
            f=frames(); f[0][key]=bad
            with self.subTest(key=key),self.assertRaises(ValueError): validate_timeline(f)
    def test_no_frames(self):
        with self.assertRaises(ValueError): validate_timeline([])
    def test_single_frame_interval_unknown(self): self.assertIsNone(validate_timeline(frames()[:1])['media_interval_ns'])
    def test_time_domains_distinct(self):
        f=frames(); r=audit_processing(f,[dict(x,elapsed_ms=300) for x in f]); self.assertEqual(r['frames_over_media_interval'],3); self.assertEqual(r['processing_total_ms'],900); self.assertFalse(r['live_latency_proven'])
    def test_bad_elapsed(self):
        for bad in [True,-1,float('nan'),float('inf'),'1',None]:
            f=frames(); rows=[dict(x,elapsed_ms=1) for x in f]; rows[0]['elapsed_ms']=bad
            with self.subTest(bad=bad),self.assertRaises(ValueError): audit_processing(f,rows)
    def test_missing_or_misaligned(self):
        f=frames(); rows=[dict(x,elapsed_ms=1) for x in f]
        for bad in [rows[:-1],list(reversed(rows))]:
            with self.assertRaises(ValueError): audit_processing(f,bad)
