"""Source-level lifecycle contract; Android callbacks are tested separately."""
from pathlib import Path
import unittest
s=(Path(__file__).resolve().parents[1]/'app/src/main/java/de/dartvision/neo/NeoActivity.kt').read_text(encoding='utf-8')
class LifecycleChecks(unittest.TestCase):
    def test_stop_invalidates_before_super(self):
        a=s.split('override fun onStop()',1)[1].split('override fun onDestroy()',1)[0]
        self.assertIn('cameraStarted=false',a)
        self.assertIn('camera.stop(preserveZoom = true)',a)
        self.assertLess(a.index('cameraStarted=false'),a.index('camera.stop('))
        self.assertLess(a.index('camera.stop('),a.index('super.onStop()'))
    def test_start_rebinds_only_current_panel(self):
        self.assertIn('override fun onStart()',s)
        a=s.split('override fun onStart()',1)[1].split('override fun onStop()',1)[0]
        self.assertIn('cameraStarted=true',a)
        self.assertIn('activePanel?.let{startCameraForPanel(it)}',a)
    def test_bind_and_permission_gate(self):
        self.assertIn('private fun startCameraForPanel(',s)
        a=s.split('private fun startCameraForPanel(',1)[1].split('private fun showGuide(',1)[0]
        for x in ('!cameraStarted','activePanel!==panel','cameraRequestedPanel===panel','cameraPermissionPending','cameraPermissionAskedPanel!==panel'):
            self.assertIn(x,a)
        self.assertEqual(s.count('camera.bind(this,panel.preview)'),1)
        self.assertNotIn('camera.bind(this,it.preview)',s)
    def test_no_new_diagnostic_when_stopped(self):
        a=s.split('private fun canCapture(',1)[1].split('private fun startDiagnosticCapture',1)[0]
        self.assertIn('cameraStarted &&',a)
    def test_navigation_clears_panel_binding(self):
        a=s.split('private fun open(',1)[1].split('private fun showHome(',1)[0]
        self.assertIn('cameraRequestedPanel=null',a)
        self.assertIn('cameraPermissionAskedPanel=null',a)
        self.assertIn('camera.stop(preserveZoom = preserveZoom)',a)
if __name__=='__main__':unittest.main()
