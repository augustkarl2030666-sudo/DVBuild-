import tempfile,unittest,subprocess,sys,json
from pathlib import Path
from model_intake import evaluate,ROLES
from video_label_review import canon,sha

class IntakeTests(unittest.TestCase):
    def setUp(self):
        t=tempfile.TemporaryDirectory();self.addCleanup(t.cleanup);self.r=Path(t.name);rows=[]
        for role in sorted(ROLES):
            name=role+('.pt' if role=='weights' else '.txt');raw=('fixture '+role).encode();(self.r/name).write_bytes(raw);rows.append(dict(role=role,path=name,bytes=len(raw),sha256=sha(raw)))
        self.m=dict(schema=1,kind='offline-model-candidate',candidate_id='fixture',sources={k:dict(url='https://example.org/'+k,revision='a'*40) for k in ('model','code','dataset')},licenses=dict(model='AGPL-3.0-only',code='MIT',dataset='CC-BY-SA-4.0'),artifacts=rows)
    def run_report(self):
        b=canon(self.m);(self.r/'m.json').write_bytes(b);return evaluate(self.r,'m.json',sha(b))
    def test_bytes_only(self):
        r=self.run_report();self.assertTrue(r['byte_integrity_verified']);self.assertFalse(r['weights_loaded']);self.assertFalse(r['license_compatibility_verified']);self.assertFalse(r['baseline_permitted']);self.assertFalse(r['upstream_origin_verified'])
    def test_tampered_same_size(self):
        row=self.m['artifacts'][0];(self.r/row['path']).write_bytes(b'x'*row['bytes'])
        with self.assertRaisesRegex(ValueError,'hash mismatch'):self.run_report()
    def test_size(self):
        self.m['artifacts'][0]['bytes']+=1
        with self.assertRaises(ValueError):self.run_report()
    def test_branch_rejected(self):
        self.m['sources']['model']['revision']='main'
        with self.assertRaises(ValueError):self.run_report()
    def test_unknown_license(self):
        self.m['licenses']['code']='NOASSERTION'
        with self.assertRaises(ValueError):self.run_report()
    def test_missing_role(self):
        self.m['artifacts'][0]['role']='weights' # invalid suffix or repeated role
        with self.assertRaises(ValueError):self.run_report()
    def test_escape(self):
        self.m['artifacts'][0]['path']='../outside'
        with self.assertRaises(ValueError):self.run_report()
    def test_duplicate_path(self):
        self.m['artifacts'].append(dict(self.m['artifacts'][0]))
        with self.assertRaises(ValueError):self.run_report()
    def test_url_credentials(self):
        self.m['sources']['model']['url']='https://user:pass@example.org/model'
        with self.assertRaises(ValueError):self.run_report()
    def test_cli_immutable_output(self):
        self.run_report();m=self.r/'m.json';args=[sys.executable,'-B',str(Path(__file__).with_name('model_intake.py')),'--root',str(self.r),'--manifest','m.json','--manifest-sha256',sha(m.read_bytes()),'--output','report.json'];r=subprocess.run(args,capture_output=True,timeout=15);self.assertEqual(r.returncode,0,r.stderr);old=(self.r/'report.json').read_bytes();self.assertNotEqual(subprocess.run(args,capture_output=True,timeout=15).returncode,0);self.assertEqual(old,(self.r/'report.json').read_bytes());self.assertFalse(json.loads(old)['release_permitted'])
if __name__=='__main__':unittest.main()
