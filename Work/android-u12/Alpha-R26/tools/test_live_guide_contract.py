"""Static source guard only; real drawing requires Android instrumentation."""
from pathlib import Path
import unittest
ROOT = Path(__file__).resolve().parents[1]
MAIN = ROOT / 'app/src/main/java/de/dartvision/neo'
class LiveGuideContract(unittest.TestCase):
    def setUp(self):
        self.controller = (MAIN/'CameraController.kt').read_text(encoding='utf-8')
        self.overlay = self.controller.split('class GuideOverlay(',1)[1] if 'class GuideOverlay(' in self.controller else ''
        self.screens = (MAIN/'NeoScreens.kt').read_text(encoding='utf-8')
        self.activity = (MAIN/'NeoActivity.kt').read_text(encoding='utf-8')
    def test_real_preview_and_live_overlay_in_both_screens(self):
        for screen in (self.screens.split('fun guide(',1)[1].split('fun game(',1)[0],self.screens.split('fun game(',1)[1]):
            self.assertIn('image.addView(preview,FrameLayout.LayoutParams(-1,-1))',screen)
            self.assertIn('image.addView(overlay,FrameLayout.LayoutParams(-1,-1))',screen)
            self.assertIn('ScaleType.FIT_CENTER',screen)
            self.assertIn('addCameraPreview(c, root, controlsColumn, image, wide)',screen)
        self.assertIn('root.addView(image,LinearLayout.LayoutParams(-1,0,1f))',self.screens)
        self.assertIn('root.addView(image, LinearLayout.LayoutParams(0, -1, 1f))',self.screens)
        self.assertIn('panel.overlay?.showObservation(observation, camera.lastLiveCalibration)',self.activity)
    def test_unconfirmed_guide_has_no_green(self):
        self.assertIn('if (grid == null)',self.overlay)
        self.assertIn('paint.color=NeoStyle.YELLOW',self.overlay)
        self.assertEqual(self.overlay.count('NeoStyle.GREEN'),1)
        self.assertIn('if (grid != null)',self.overlay)
    def test_projection_requires_matching_view_and_frame(self):
        self.assertIn('projection.viewWidth == width && projection.viewHeight == height',self.overlay)
        self.assertIn('stable.frame == observation.frame',self.overlay)
        self.assertIn('projection.bufferToView(it,',self.overlay)
        self.assertIn('override fun onSizeChanged',self.overlay)
        self.assertIn('showObservation(null)',self.overlay)
    def test_target_ring_is_distinct_from_candidate(self):
        self.assertIn('Der gestrichelte Kreis hilft beim Ausrichten.',self.screens)
        self.assertIn('Lass alle Zahlen im Bild.',self.screens)
        self.assertIn('val grid = calibratedGrid',self.overlay)
        self.assertIn('SCHEIBE AUSGERICHTET',self.overlay)
    def test_invalidation_and_internal_analysis_retained(self):
        self.assertRegex(self.controller, r'calibrationTracker\.observe\(mapped,\s*proposal,\s*registration\s*[,)]')
        for marker in ('boardCallback?.invoke(null)','PreviewProjection.fromSensorMatrices','boardRegistrationGuard.check','lastBoardObservation=mappedBoard;boardCallback?.invoke(mappedBoard)'):
            self.assertIn(marker,self.controller)
if __name__=='__main__':unittest.main()
