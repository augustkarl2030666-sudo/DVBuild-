"""Source wiring guard; not an Android runtime test."""
from pathlib import Path
import unittest
s=(Path(__file__).resolve().parents[1]/'app/src/main/java/de/dartvision/neo/CameraController.kt').read_text()
class Checks(unittest.TestCase):
 def test_full_frame_failure(self):
  full=s.split('private fun analyze(',1)[1].split('        val sensorValues=',1)[0]
  self.assertIn('pauseUnreadableFrame(packet.generationId, afterClose)',full)
  self.assertLess(full.index('val packet=frames.packet'),full.index('val stats=LumaStatistics.sample'))
 def test_fast_frame_failure(self):
  fast=s.split('private fun inspectBetweenGeometryFrames(',1)[1].split('private fun readBoardLuma(',1)[0]
  self.assertIn('pauseUnreadableFrame(packet.generationId, afterClose)',fast)
 def test_current_generation_and_diagnostics(self):
  h=s.split('private fun pauseUnreadableFrame(',1)[1].split('private fun inspectBetweenGeometryFrames(',1)[0]
  for marker in ('afterClose','frames.isCurrent(generation)','sequenceRequest.get() == null','lastFrame = null','invalidateBoard(preserveImageReference = true)','pausiert'):
   self.assertIn(marker,h)
 def test_existing_expiry_and_overlay(self):
  for marker in ('postDelayed(expireCalibration, remaining)','boardCallback?.invoke(null)','publishGuideQuality(GuideQuality.UNKNOWN)','finally {image.close();afterClose?.let{main.execute(it)}}'):
   self.assertIn(marker,s)
if __name__=='__main__':unittest.main()
