import shutil,tempfile,unittest,json
from pathlib import Path
import numpy as np
from synthetic_review_train import make_fixture,paired_tensors
from video_label_review import canon,sha,append

@unittest.skipUnless(shutil.which('ffmpeg') and shutil.which('ffprobe'),'Local FFmpeg required')
class SyntheticReviewTrainTests(unittest.TestCase):
    def setUp(self):
        t=tempfile.TemporaryDirectory();self.addCleanup(t.cleanup);self.r=Path(t.name);self.p,self.h=make_fixture(self.r)
    def read(self):return paired_tensors(self.r,'review',self.p,self.h)
    def revise(self,change):
        f=sorted((self.r/'review/revisions').iterdir())[-1];d=json.loads(f.read_text());d['parent_sha256']=self.h;change(d);raw=canon(d);(self.r/'rev.json').write_bytes(raw);self.h=append(self.r,'review',self.p,self.h,'rev.json',sha(raw))['head_sha256']
    def test_tensor_shape_and_original_coordinates(self):
        x,y,ids,excluded=self.read();self.assertEqual(x.shape,(8,2,32,32));self.assertEqual(y.shape,(8,1,32,32));self.assertEqual(int(y.sum()),8);self.assertEqual(excluded,{'REMOVAL':8});self.assertEqual(y[0,0,6,6],1);self.assertGreater(x[0,1,6,6],x[0,0,6,6]);self.assertEqual(len(set(ids)),8)
    def test_stale_head(self):
        with self.assertRaises(ValueError):paired_tensors(self.r,'review',self.p,'0'*64)
    def test_tampered_blob(self):
        next((self.r/'review/blobs').iterdir()).write_bytes(b'tampered')
        with self.assertRaises(ValueError):self.read()
    def test_excludes_unknown_and_keeps_explicit_negative(self):
        def edit(d):
            d['labels'][0].update(state='UNASSESSABLE',points_xy=[]);d['labels'][2].update(state='NO_NEW_CONTACT',points_xy=[])
        self.revise(edit);x,y,ids,excluded=self.read();self.assertEqual(len(x),7);self.assertEqual(int(y.sum()),6);self.assertEqual(int(y[0].sum()),0);self.assertEqual(excluded['UNASSESSABLE'],1)
    def test_multi_contact(self):
        self.revise(lambda d:d['labels'][0].update(points_xy=[[6.5,6.5],[8.5,6.5]]));_,y,_,_=self.read();self.assertEqual(int(y.sum()),9)
    def test_reject_quantized_collision(self):
        self.revise(lambda d:d['labels'][0].update(points_xy=[[6.5,6.5],[6.7,6.7]]))
        with self.assertRaisesRegex(ValueError,'collide'):self.read()
if __name__=='__main__':unittest.main()
