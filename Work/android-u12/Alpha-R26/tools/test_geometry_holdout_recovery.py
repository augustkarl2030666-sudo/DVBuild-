import tempfile,unittest,math
from pathlib import Path
import numpy as np
from geometry_holdout import evaluate,RINGS,FIT,ALL
from dartscribe_contact_reference import board_crossing,project
from video_label_review import canon,sha

class GeometryHoldoutTests(unittest.TestCase):
    def setUp(self):
        tmp=tempfile.TemporaryDirectory();self.addCleanup(tmp.cleanup);self.root=Path(tmp.name);self.image=self.root/'frame.pgm';self.image.write_bytes(b'P5\n200 200\n255\n'+bytes(40000));radii=dict(zip(RINGS,(.04,.09,.54,.59,.95,1)))
        matrix=np.array([[60,4,100],[3,-52,100],[.12,.06,1]])
        self.doc=dict(schema=1,kind='normalized-board-holdout',image_path='frame.pgm',image_sha256=sha(self.image.read_bytes()),width=200,height=200,normalized_radii=radii,provenance='synthetic-fixture',points=[dict(ring=r,boundary=i,pixel_xy=project(matrix,[(0,0) if r=='center' else board_crossing(radii[r],i)])[0].tolist()) for r,i in sorted(ALL,key=lambda k:(k[0],-1 if k[1] is None else k[1]))])
    def run_report(self):
        raw=canon(self.doc);(self.root/'m.json').write_bytes(raw);return evaluate(self.root,'m.json',sha(raw))
    def test_exact_projection(self):
        r=self.run_report();self.assertEqual(r['fit']['observed'],20);self.assertEqual(r['holdout']['observed'],101);self.assertLess(r['holdout']['max_px'],1e-9);self.assertFalse(r['physical_validation_proof']);self.assertFalse(r['independent_dataset']);self.assertGreater(r['continuous_denominator_min'],.2)
    def test_holdout_not_used_for_fit(self):
        before=self.run_report();next(p for p in self.doc['points'] if p['ring']=='bull_outer')['pixel_xy'][0]+=8;after=self.run_report();self.assertEqual(before['matrix'],after['matrix']);self.assertGreater(after['holdout']['max_px'],7)
    def test_missing_holdout_counted(self):
        self.doc['points']=[p for p in self.doc['points'] if p['ring']!='center'];r=self.run_report();self.assertEqual(r['holdout']['observed'],100);self.assertEqual(r['per_ring']['center']['expected'],1);self.assertIsNone(r['per_ring']['center']['max_px'])
    def test_missing_fit_denied(self):
        self.doc['points']=[p for p in self.doc['points'] if (p['ring'],p['boundary'])!=('double_outer',0)]
        with self.assertRaisesRegex(ValueError,'fit landmarks'):self.run_report()
    def test_duplicate_identity(self):
        self.doc['points'][-1]=self.doc['points'][0].copy()
        with self.assertRaises(ValueError):self.run_report()
    def test_duplicate_pixels(self):
        self.doc['points'][1]['pixel_xy']=self.doc['points'][0]['pixel_xy'][:]
        with self.assertRaises(ValueError):self.run_report()
    def test_ring_order(self):
        self.doc['normalized_radii']['bull_inner']=.8
        with self.assertRaises(ValueError):self.run_report()
    def test_changed_image(self):
        self.image.write_bytes(b'changed')
        with self.assertRaises(ValueError):self.run_report()
    def test_noninteger_boundary(self):
        self.doc['points'][0]['boundary']=False
        with self.assertRaises(ValueError):self.run_report()
    def test_continuous_horizon(self):
        matrix=np.array([[10,0,100],[0,-10,100],[.85,0,1]])
        # Transform with scaling+translation after projection to stay inside image.
        matrix=np.array([[.1,0,50],[0,.1,50],[0,0,1]])@matrix
        for p in self.doc['points']:
            key=(p['ring'],p['boundary']);v=(0,0) if key[0]=='center' else board_crossing(self.doc['normalized_radii'][key[0]],key[1]);p['pixel_xy']=project(matrix,[v])[0].tolist()
        with self.assertRaisesRegex(ValueError,'Continuous denominator'):self.run_report()
