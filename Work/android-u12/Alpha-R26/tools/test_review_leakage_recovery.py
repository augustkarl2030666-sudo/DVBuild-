import tempfile,unittest,json,subprocess,sys
from pathlib import Path
from review_leakage_audit import evaluate,ancestry,thumbnail
from video_label_review import init,append,canon,sha

class LeakageTests(unittest.TestCase):
    def setUp(self):
        t=tempfile.TemporaryDirectory();self.addCleanup(t.cleanup);self.r=Path(t.name);self.rows=[];self.lineage=[]
    def review(self,name,part,level,parent=None,kind='owner-authorized-review'):
        d=self.r/name;d.mkdir();video=b'contract fixture '+name.encode();(d/'clip.mkv').write_bytes(video);s=sha(video);frames=[]
        for i in (0,3):
            p=d/f'frame-{i:06d}.pgm';raw=b'P5\n16 16\n255\n'+bytes([level+i])*256;p.write_bytes(raw);frames.append(dict(index=i,pts_us=i*100,path=p.name,sha256=sha(raw)))
        meta=dict(source_kind=kind,local_review_authorized=True,**{k+'_id':name+'_'+k for k in ('session','room','board','device','pose','light')})
        m=dict(schema=1,kind='video-optical-review-candidates',source_sha256=s,source_bytes=len(video),metadata=meta,width=16,height=16,rotation_applied=False,pixel_format='decoded-gray-pgm',frame_count=4,pts_us=[0,100,200,300],frames=frames,candidates=[dict(before_index=0,change_index=1,after_index=3,change_pts_us=100,state='OPTICAL_CHANGE_ONLY',physical_contact_verified=False)],uncertain_intervals=[],training_permitted=False,physical_validation_proof=False,scoring_validated=False)
        raw=canon(m);(d/'manifest.json').write_bytes(raw);p=init(self.r,name+'/clip.mkv',name+'/manifest.json',sha(raw),name+'/review')['plan_sha256'];doc=json.loads((d/'review/template.json').read_text());doc.update(reviewer_id='fixture',annotation_origin='synthetic-fixture' if kind=='synthetic-test' else 'human-observation');doc['labels'][0].update(state='MISS',points_xy=[],review_ms=1);raw=canon(doc);(d/'submission.json').write_bytes(raw);head=append(self.r,name+'/review',p,None,name+'/submission.json',sha(raw))['head_sha256'];self.rows.append(dict(directory=name+'/review',plan_sha256=p,head_sha256=head,split=part));self.lineage.append(dict(source_sha256=s,parent_sha256=parent));return s
    def manifest(self):
        raw=canon(dict(schema=1,kind='video-review-split-plan',reviews=self.rows));(self.r/'splits.json').write_bytes(raw);raw=canon(dict(schema=1,kind='review-leakage-audit',split_manifest='splits.json',split_manifest_sha256=sha(raw),lineage=self.lineage));(self.r/'audit.json').write_bytes(raw);return sha(raw)
    def report(self):return evaluate(self.r,'audit.json',self.manifest())
    def test_similar_cross_split(self):
        self.review('a','train',50);self.review('b','blind',51);r=self.report();self.assertEqual(r['status'],'REVIEW_REQUIRED');self.assertEqual(r['cross_split_pairs'],4);self.assertGreater(len(r['similarity_candidates']),0);self.assertFalse(r['training_permitted'])
    def test_exact_cross_split(self):
        self.review('a','train',50);self.review('b','validation',50);self.assertEqual(len(self.report()['exact_conflicts']),2)
    def test_distant(self):
        self.review('a','train',10);self.review('b','validation',200);r=self.report();self.assertEqual(r['status'],'NO_CONFLICTS_DETECTED');self.assertFalse(r['near_duplicate_completeness_verified'])
    def test_same_split(self):
        self.review('a','train',50);self.review('b','train',51);self.assertEqual(self.report()['cross_split_pairs'],0)
    def test_ancestry(self):
        s=self.review('a','train',10);self.review('b','validation',200,s);self.assertEqual(len(self.report()['declared_ancestor_conflicts']),1)
    def test_missing_parent(self):
        self.review('a','train',10,'c'*64)
        with self.assertRaises(ValueError):self.report()
    def test_cycle(self):
        a='a'*64;b='b'*64
        with self.assertRaises(ValueError):ancestry([dict(source_sha256=a,parent_sha256=b),dict(source_sha256=b,parent_sha256=a)],{a:'train'})
    def test_missing_source(self):
        self.review('a','train',10);self.lineage=[]
        with self.assertRaises(ValueError):self.report()
    def test_stale_revision(self):
        self.review('a','train',10);self.rows[0]['head_sha256']='f'*64
        with self.assertRaises(ValueError):self.report()
    def test_synthetic_blind(self):
        self.review('a','blind',10,kind='synthetic-test')
        with self.assertRaises(ValueError):self.report()
    def test_bad_pgm(self):
        with self.assertRaises(ValueError):thumbnail(b'bad',16,16)
    def test_cli_conflict_nonzero(self):
        self.review('a','train',50);self.review('b','blind',51);h=self.manifest();r=subprocess.run([sys.executable,'-B',str(Path(__file__).with_name('review_leakage_audit.py')),'--root',str(self.r),'--manifest','audit.json','--manifest-sha256',h,'--output','report.json'],capture_output=True,timeout=15);self.assertEqual(r.returncode,2,r.stderr);self.assertEqual(json.loads((self.r/'report.json').read_text())['status'],'REVIEW_REQUIRED')
if __name__=='__main__':unittest.main()
