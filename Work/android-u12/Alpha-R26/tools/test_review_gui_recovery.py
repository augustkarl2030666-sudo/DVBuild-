import unittest
import test_video_label_review_recovery as fixtures
from review_gui import ReviewSession
from video_label_review import verify

class ReviewGuiTests(unittest.TestCase):
    def setUp(self):
        self.f=fixtures.LabelReviewTests();self.f.setUp();self.addCleanup(self.f.doCleanups);self.f.initialize()
    def session(self,head=None):return ReviewSession(self.f.r,'review',self.f.plan,head,'reviewer')
    def test_exact_pixel_zoom(self):
        s=self.session();s.click(7,11,4);self.assertEqual(s.points,[[1,2]]);s.decide('VISIBLE_CONTACT');r=s.save();self.assertEqual(verify(self.f.r,'review',self.f.plan)[2],r['head_sha256']);self.assertFalse(r['training_permitted'])
    def test_no_default_label(self):
        s=self.session();self.assertEqual(s.labels,{})
        with self.assertRaises(ValueError):s.save()
    def test_visible_without_point(self):
        with self.assertRaises(ValueError):self.session().decide('VISIBLE_CONTACT')
    def test_no_silent_discard(self):
        s=self.session();s.click(1,1,1)
        with self.assertRaises(ValueError):s.decide('MISS')
    def test_explicit_unknown(self):
        s=self.session();s.decide('UNASSESSABLE');self.assertEqual(s.labels[s.item()['id']]['points_xy'],[]);s.save()
    def test_wrong_head(self):
        with self.assertRaises(ValueError):self.session('0'*64)
    def test_concurrent_revision(self):
        a=self.session();b=self.session();a.decide('MISS');a.save();b.decide('BOUNCE')
        with self.assertRaisesRegex(ValueError,'conflict'):b.save()
        self.assertEqual(list(self.f.r.glob('.review-gui-*')),[])
    def test_bounds(self):
        s=self.session()
        for x,y,z in [(4,1,1),(-1,0,1),(0,4,1),(1,1,3)]:
            with self.assertRaises(ValueError):s.click(x,y,z)
    def test_duplicate_and_fourth(self):
        s=self.session();s.click(0,0,1)
        with self.assertRaises(ValueError):s.click(0,0,1)
        s.click(1,0,1);s.click(2,0,1)
        with self.assertRaises(ValueError):s.click(3,0,1)
    def test_read_revalidates(self):
        s=self.session();p=s.folder/'blobs'/s.item()['after']['sha256'];p.write_bytes(b'changed')
        with self.assertRaises(ValueError):s.frame('after')
    def test_correction_explicit(self):
        a=self.session();a.decide('MISS');h=a.save()['head_sha256'];b=self.session(h);self.assertEqual(b.labels,{})
        b.decide('REMOVAL');self.assertEqual(b.save()['revision'],2)
    def test_repeat_save_denied(self):
        s=self.session();s.decide('MISS');s.save()
        with self.assertRaises(ValueError):s.save()
# unittest discovery must not count imported baseline class again.
