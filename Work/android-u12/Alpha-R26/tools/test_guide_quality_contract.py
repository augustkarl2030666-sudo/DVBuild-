"""Source-level wiring checks only. Android instrumentation is separate."""
from pathlib import Path
import unittest
ROOT = Path(__file__).resolve().parents[1]
APP = ROOT / 'app/src/main/java/de/dartvision/neo'
class GuideQualityContract(unittest.TestCase):
    def setUp(self):
        self.camera=(APP/'CameraController.kt').read_text(encoding='utf-8')
        self.activity=(APP/'NeoActivity.kt').read_text(encoding='utf-8')
        self.screens=(APP/'NeoScreens.kt').read_text(encoding='utf-8')
        self.guide=self.screens.split('fun guide(',1)[1].split('fun game(',1)[0]
    def test_four_indicators_in_existing_header(self):
        for name in ('Scheibe','Winkel','Licht','Ruhe'):
            self.assertIn(name,self.screens)
        self.assertIn('guideHeader.addView(indicators.row, LinearLayout.LayoutParams(-1, NeoStyle.dp(c, 22)))',self.guide)
        self.assertIn('controlsColumn.addView(guideHeader,LinearLayout.LayoutParams(-1,NeoStyle.dp(c,90)))',self.guide)
        self.assertIn('controlsColumn.addView(status,LinearLayout.LayoutParams(-1,NeoStyle.dp(c,60)))',self.guide)
    def test_current_frame_evidence_and_expiry(self):
        self.assertIn('GuideImageQuality.measure(mean, variance, motion)',self.camera)
        visibility = self.camera.split('val visibleGrid =', 1)[1].split('if (guideQualityCallback', 1)[0]
        self.assertIn('projection != null', visibility)
        self.assertIn('stable?.displayImage?.gridInBuffer?.all', visibility)
        self.assertIn('line.all', visibility)
        self.assertIn('} == true', visibility)
        self.assertIn('projection.bufferToView(it, mapped.generationId) != null',self.camera)
        self.assertIn('GuideQuality.from(',self.camera)
        self.assertIn('if (stable == null) calibrationTimeout.postDelayed(expireGuideQuality, remaining)',self.camera)
        self.assertIn('removeCallbacks(expireGuideQuality)',self.camera)
        self.assertIn('publishGuideQuality(GuideQuality.UNKNOWN)',self.camera)
    def test_panel_identity_and_stop(self):
        self.assertIn('camera.guideQualityCallback=null',self.activity)
        self.assertIn('if(activePanel===panel)panel.guideQuality?.invoke(quality)',self.activity)
    def test_text_and_color_both_used(self):
        self.assertIn('KAMERA POSITIONIEREN',self.guide)
        self.assertIn('signal.symbol',self.screens)
        self.assertIn('signal.description',self.screens)
        self.assertIn('GuideSignal.CONFIRMED',self.screens)
        self.assertIn('if (ratio == null) NeoStyle.MUTED else NeoStyle.WHITE',self.screens)
        self.assertIn('zoomCallback?.invoke(applied)',self.camera)
        self.assertIn('capture=::confirmDiagnosticCapture',self.activity)
if __name__=='__main__':unittest.main()
