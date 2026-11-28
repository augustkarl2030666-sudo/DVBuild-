"""Source-wiring guards; the actual Kotlin helper is tested separately."""
from pathlib import Path
import unittest
s=(Path(__file__).resolve().parents[1]/'app/src/main/java/de/dartvision/neo/CameraController.kt').read_text(encoding='utf-8')
class FrameProcessingAgeTests(unittest.TestCase):
    def test_receipt_clock_not_sensor_clock(self):
        a=s.split('private fun analyze(',1)[1].split('private fun pauseUnreadableFrame(',1)[0]
        self.assertIn('val receivedNs=SystemClock.elapsedRealtimeNanos()',a)
        self.assertIn('inspectBetweenGeometryFrames(image, generation, receivedNs, afterClose)',a)
        self.assertIn('remainingFrameMillis(receivedNs)',a)
    def test_full_callback_rejects_stale_before_publishing(self):
        a=s.split('val observedBoard=board',1)[1].split('private fun pauseUnreadableFrame(',1)[0]
        self.assertLess(a.index('if (remainingFrameMillis(receivedNs) == null)'),a.index('lastFrame=mapped'))
        self.assertIn('val remaining = remainingFrameMillis(receivedNs) ?: run',a)
        self.assertIn('postDelayed(expireCalibration, remaining)',a)
        self.assertIn('postDelayed(expireGuideQuality, remaining)',a)
    def test_fast_callback_rejects_stale(self):
        a=s.split('private fun inspectBetweenGeometryFrames(',1)[1].split('private fun readBoardLuma(',1)[0]
        self.assertLess(a.index('if (remainingFrameMillis(receivedNs) == null)'),a.index('boardRegistrationGuard.check'))
    def test_expiry_clears_frame_and_keeps_reference(self):
        a=s.split('private fun pauseExpiredFrame()',1)[1].split('private fun publishGuideQuality',1)[0]
        self.assertIn('lastFrame = null',a)
        self.assertIn('invalidateBoard(preserveImageReference = true)',a)
        self.assertIn('pauseExpiredFrame()',s.split('private val expireCalibration',1)[1].split('private val expireGuideQuality',1)[0])
if __name__=='__main__':unittest.main()
