import hashlib,json,shutil,subprocess,tempfile,unittest
from pathlib import Path
import numpy as np
from video_slice import Config, detect, slice_video, compare_events

class VideoSliceTests(unittest.TestCase):
    def frames(self, states):
        result=[]
        for state in states:
            a=np.full((32,32),80,dtype=np.uint8)
            if state=='dart':a[8:16,8:16]=210
            if state=='hand':a[:24,:24]=210
            if state=='light':a[:,:]=125
            result.append(a)
        return result
    def run_frames(self,states):
        return detect(self.frames(states),[i*100000 for i in range(len(states))],Config())
    def test_stable_contact_candidate(self):
        r=self.run_frames(['empty']*3+['dart']*5);self.assertEqual(len(r['candidates']),1);self.assertEqual(r['candidates'][0]['before_index'],2);self.assertEqual(r['candidates'][0]['change_index'],3);self.assertFalse(r['candidates'][0]['physical_contact_verified'])
    def test_no_duplicate_in_stable_tail(self):
        self.assertEqual(len(self.run_frames(['empty']*3+['dart']*20)['candidates']),1)
    def test_constant_video(self):self.assertEqual(self.run_frames(['empty']*20)['candidates'],[])
    def test_transient_does_not_confirm(self):self.assertEqual(self.run_frames(['empty']*3+['dart']+['empty']*5)['candidates'],[])
    def test_global_light(self):self.assertEqual(self.run_frames(['empty']*3+['light']*5)['candidates'],[])
    def test_occlusion_is_unknown(self):
        r=self.run_frames(['empty']*3+['hand']*4+['dart']*5);self.assertEqual(r['candidates'],[]);self.assertTrue(r['uncertain_intervals'])
    def test_removal_is_not_a_throw(self):
        r=self.run_frames(['empty']*3+['dart']*5+['empty']*5);self.assertEqual(len(r['candidates']),2);self.assertTrue(all(x['state']=='OPTICAL_CHANGE_ONLY' for x in r['candidates']))
    def test_timestamps_fail_closed(self):
        with self.assertRaises(ValueError):detect(self.frames(['empty']*4),[0,1,1,3],Config())
    def test_tail_incomplete(self):
        r=self.run_frames(['empty']*3+['dart']);self.assertEqual(r['candidates'],[]);self.assertTrue(r['uncertain_intervals'])
    def test_reference_counts_unmatched(self):
        r=compare_events([100000,300000],[100000,200000],1000);self.assertEqual((r['matched'],r['missed'],r['extra']),(1,1,1))
    def test_reference_one_to_one(self):self.assertEqual(compare_events([100,101],[100],5)['matched'],1)
    def test_invalid_reference(self):
        with self.assertRaises(ValueError):compare_events([1,1],[1],2)
    @unittest.skipUnless(shutil.which('ffmpeg') and shutil.which('ffprobe'),'local FFmpeg/ffprobe required')
    def test_actual_video_and_digest(self):
        with tempfile.TemporaryDirectory() as d:
            root=Path(d); raw=root/'raw.gray';raw.write_bytes(b''.join(a.tobytes() for a in self.frames(['empty']*3+['dart']*5)))
            clip=root/'clip.mkv';subprocess.run(['ffmpeg','-v','error','-f','rawvideo','-pixel_format','gray','-video_size','32x32','-framerate','10','-i',str(raw),'-c:v','ffv1',str(clip)],check=True,timeout=20)
            h=hashlib.sha256(clip.read_bytes()).hexdigest();meta={'source_kind':'synthetic-test','session_id':'s','room_id':'r','board_id':'b','device_id':'d','pose_id':'p','light_id':'l','local_review_authorized':True}
            with self.assertRaises(ValueError):slice_video(root,'clip.mkv','out','0'*64,meta,Config())
            self.assertFalse((root/'out').exists());report=slice_video(root,'clip.mkv','out',h,meta,Config());self.assertEqual(report['frame_count'],8);self.assertEqual(len(report['candidates']),1);self.assertFalse(report['training_permitted']);self.assertFalse(report['physical_validation_proof']);self.assertTrue((root/'out'/'manifest.json').is_file());self.assertEqual(hashlib.sha256(clip.read_bytes()).hexdigest(),h)
            for row in report['frames']:
                self.assertEqual(hashlib.sha256((root/'out'/row['path']).read_bytes()).hexdigest(),row['sha256'])
            with self.assertRaises(FileExistsError):slice_video(root,'clip.mkv','out',h,meta,Config())
    def test_missing_consent(self):
        with tempfile.TemporaryDirectory() as d:
            with self.assertRaisesRegex(ValueError,'authorization'):slice_video(Path(d),'clip.mkv','out','0'*64,{},Config())
    def test_gap_cannot_be_candidate(self):
        f=self.frames(['empty']*3+['dart']*5);r=detect(f,[0,100000,200000,900000,1000000,1100000,1200000,1300000],Config());self.assertEqual(r['candidates'],[]);self.assertTrue(r['uncertain_intervals'])
    def test_unstable_initial_reference(self):
        r=self.run_frames(['empty','dart','empty','dart','empty','empty','empty']);self.assertEqual(r['candidates'],[]);self.assertEqual(r['uncertain_intervals'][0]['reason'],'INITIAL_UNSTABLE_REFERENCE')
    def test_path_escape(self):
        meta={'source_kind':'synthetic-test','session_id':'s','room_id':'r','board_id':'b','device_id':'d','pose_id':'p','light_id':'l','local_review_authorized':True}
        with tempfile.TemporaryDirectory() as d:
            with self.assertRaisesRegex(ValueError,'Unsafe'):slice_video(Path(d),'../clip.mkv','out','0'*64,meta,Config())
    def test_resolution_change(self):
        f=self.frames(['empty']*3);f[-1]=np.zeros((16,16),np.uint8)
        with self.assertRaisesRegex(ValueError,'luma'):detect(f,[0,1,2],Config())
    def test_budget(self):
        f=self.frames(['empty']);
        with self.assertRaisesRegex(ValueError,'count'):detect(f*601,list(range(601)),Config())
