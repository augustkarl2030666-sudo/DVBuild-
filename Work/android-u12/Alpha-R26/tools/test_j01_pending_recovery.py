"""Actual Kotlin coordinator / separate SQLite process tests. Run with J01_HOST_JAR set.
No Android or physical power-loss proof. Generic host suite skips if not explicitly built.
"""
import base64, hashlib, json, os, shutil, sqlite3, subprocess, sys, tempfile, time, unittest, uuid
from pathlib import Path
from j01_host_server import request

JAR=os.environ.get('J01_HOST_JAR')
SERVER=Path(__file__).with_name('j01_host_server.py')
@unittest.skipUnless(JAR and shutil.which('java'),'Explicitly compiled J01_HOST_JAR required')
class J01Pending(unittest.TestCase):
    def setUp(self):
        self.temp=tempfile.TemporaryDirectory();self.addCleanup(self.temp.cleanup)
        self.root=Path(self.temp.name).resolve();self.coord=self.root/'coordinator';self.coord.mkdir();self.db=self.root/'host.db'
        self.eid=str(uuid.uuid4());self.evidence='a'*64
        subprocess.run([sys.executable,str(SERVER),'init',str(self.db)],check=True,timeout=10)
    def args(self,op,root=None,db=None,eid=None,before=10,evidence=None):
        a=['java','-jar',JAR,op,str(root or self.coord),sys.executable,str(SERVER),str(db or self.db)]
        return a if op in ('query', 'restore') else a+[eid or self.eid,str(before),evidence or self.evidence]
    def run_cli(self,op,**kwargs):return subprocess.run(self.args(op,**kwargs),capture_output=True,text=True,timeout=15)
    def status(self,op,expected,**kwargs):
        r=self.run_cli(op,**kwargs);self.assertEqual(0,r.returncode,r.stderr);self.assertEqual(expected,r.stdout.splitlines()[0]);return r.stdout.splitlines()
    def rows(self):
        with sqlite3.connect(self.db) as db:return db.execute('SELECT revision,payload FROM sessions').fetchone(),db.execute('SELECT event_id,before_rev,after_rev,request FROM receipts').fetchall()
    def pending(self):return (self.coord/'pending.bin').read_bytes()
    def check_commit(self):
        before=self.rows();self.assertEqual(11,before[0][0]);self.assertEqual(1,len(before[1]));self.assertEqual(self.pending(),before[1][0][3]);self.assertEqual(request(self.pending())[3],before[0][1]);self.assertIn('Spieler Ä',before[0][1]);return before
    def test_normal_then_read_only_reconcile(self):
        first=self.status('submit','COMMITTED');self.assertEqual(self.pending(),base64.b64decode(first[2]));rows=self.check_commit();h=hashlib.sha256(self.db.read_bytes()).hexdigest();self.assertEqual(first,self.status('query','COMMITTED'));self.assertEqual(rows,self.rows());self.assertEqual(h,hashlib.sha256(self.db.read_bytes()).hexdigest())
    def test_server_exit_before_commit(self):
        self.status('crash-before-commit','UNKNOWN');self.assertEqual(((10,'initial'),[]),self.rows());self.status('query','ABSENT');self.assertNotEqual(0,self.run_cli('submit').returncode);self.assertEqual(((10,'initial'),[]),self.rows())
    def test_lost_reply_after_commit(self):
        self.status('crash-after-commit','UNKNOWN');rows=self.check_commit();self.status('query','COMMITTED');self.assertEqual(rows,self.rows());self.assertNotEqual(0,self.run_cli('submit').returncode)
    def test_restores_persisted_game_and_undo_after_ack_and_coordinator_exit(self):
        crashed = self.run_cli('crash-after-ack')
        self.assertEqual(84, crashed.returncode, crashed.stderr)
        self.assertEqual('', crashed.stdout)
        rows = self.check_commit()
        saved = json.loads(rows[0][1])
        digest = hashlib.sha256(self.db.read_bytes()).hexdigest()
        recovered = self.status('restore', 'COMMITTED')
        self.assertEqual('11', recovered[1])
        self.assertEqual(self.pending(), base64.b64decode(recovered[2]))
        actual = list(map(json.loads, recovered[3:]))
        self.assertEqual(saved, actual[0])
        self.assertEqual(['Spieler Ä', 'Spieler Ö'], actual[0]['names'])
        self.assertEqual(221, actual[0]['snapshot']['players'][0]['score'])
        self.assertEqual(1, actual[0]['snapshot']['active'])
        self.assertEqual(list(reversed(saved['history'])), [item['snapshot'] for item in actual[1:]])
        self.assertEqual([3, 2, 1, 0], [item['snapshot']['darts'] for item in actual[1:]])
        self.assertEqual(301, actual[-1]['snapshot']['players'][0]['score'])
        self.assertEqual([], actual[-1]['history'])
        self.assertEqual(digest, hashlib.sha256(self.db.read_bytes()).hexdigest())
        self.assertEqual(rows, self.rows())

    def test_materialized_session_must_match_receipt_at_same_revision(self):
        self.status('submit', 'COMMITTED')
        with sqlite3.connect(self.db) as db:
            db.execute("UPDATE sessions SET payload='inconsistent' WHERE id='session'")
        before = self.rows()
        self.assertEqual(['CONFLICT'], self.status('query', 'CONFLICT'))
        self.assertEqual(before, self.rows())
    def test_coordinator_halt_after_pending(self):
        r=self.run_cli('crash-after-pending');self.assertEqual(83,r.returncode,r.stderr);self.assertEqual(self.eid,request(self.pending())[0]);self.status('query','ABSENT');self.assertEqual(((10,'initial'),[]),self.rows())
    def test_pending_write_failure_never_calls_sqlite(self):
        failed = self.run_cli('write-enospc')
        self.assertNotEqual(0, failed.returncode)
        self.assertIn('Injected ENOSPC', failed.stderr)
        self.assertFalse((self.coord / 'pending.bin').exists())
        self.assertEqual([], list(self.coord.glob('.pending-*.tmp')))
        self.assertEqual(['UNKNOWN'], self.status('query', 'UNKNOWN'))
        self.assertEqual(((10, 'initial'), []), self.rows())

    def test_process_exit_before_atomic_rename_leaves_no_pending_request(self):
        stopped = self.run_cli('halt-before-rename')
        self.assertEqual(85, stopped.returncode, stopped.stderr)
        self.assertFalse((self.coord / 'pending.bin').exists())
        orphan, = self.coord.glob('.pending-*.tmp')
        self.assertEqual(self.eid, request(orphan.read_bytes())[0])
        self.assertEqual(['UNKNOWN'], self.status('query', 'UNKNOWN'))
        self.assertEqual(((10, 'initial'), []), self.rows())

    def test_process_exit_after_rename_does_not_send_before_directory_sync(self):
        stopped = self.run_cli('halt-before-directory-sync')
        self.assertEqual(86, stopped.returncode, stopped.stderr)
        self.assertEqual(self.eid, request(self.pending())[0])
        self.assertEqual(['ABSENT'], self.status('query', 'ABSENT'))
        self.assertNotEqual(0, self.run_cli('submit').returncode)
        self.assertEqual(((10, 'initial'), []), self.rows())

    def test_real_coordinator_kill_and_lock(self):
        proc=subprocess.Popen(self.args('pause-after-pending'),stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL)
        try:
            deadline=time.monotonic()+8
            while not (self.coord/'ready').exists() and proc.poll() is None and time.monotonic()<deadline:time.sleep(.05)
            self.assertTrue((self.coord/'ready').exists());self.assertNotEqual(0,self.run_cli('query').returncode)
        finally:
            if proc.poll() is None:proc.kill()
            proc.wait(timeout=5)
        self.status('query','ABSENT');self.assertEqual(((10,'initial'),[]),self.rows())
    def test_stale_revision(self):
        self.status('submit','CONFLICT',before=9);self.status('query','CONFLICT');self.assertEqual(((10,'initial'),[]),self.rows())
    def test_foreign_same_id_different_evidence(self):
        self.status('submit','COMMITTED');other=self.root/'other';other.mkdir();self.status('submit','CONFLICT',root=other,evidence='b'*64);self.status('query','CONFLICT',root=other);self.check_commit()
    def test_duplicate_id_exact_does_not_commit_twice(self):
        self.status('submit','COMMITTED');other=self.root/'other';other.mkdir();self.status('submit','COMMITTED',root=other);self.check_commit()
    def test_rejects_receipt_with_nonconsecutive_revision_from_database(self):
        self.status('submit', 'COMMITTED')
        with sqlite3.connect(self.db) as db:
            db.execute('UPDATE receipts SET after_rev=? WHERE event_id=?', (12, self.eid))
        before = self.rows()
        self.status('query', 'CONFLICT')
        self.assertEqual(before, self.rows())

    def test_rejects_receipt_with_nonconsecutive_revision_from_transport(self):
        self.status('submit', 'COMMITTED')
        before = self.check_commit()
        fixture = self.root / 'mismatched_receipt.py'
        fixture.write_text(
            'import base64, sys\n'
            'print("COMMITTED", "12", base64.b64encode(sys.stdin.buffer.read()).decode(), sep="\\n")\n',
            encoding='utf-8',
        )
        args = self.args('query')
        args[6] = str(fixture)
        observed = subprocess.run(args, capture_output=True, text=True, timeout=15)
        self.assertEqual(0, observed.returncode, observed.stderr)
        self.assertEqual(['CONFLICT'], observed.stdout.splitlines())
        self.assertEqual(before, self.rows())

    def test_corrupt_pending(self):
        self.status('submit','COMMITTED');rows=self.check_commit();raw=self.pending();(self.coord/'pending.bin').write_bytes(raw[:-1]+bytes([raw[-1]^1]));self.status('query','UNKNOWN');self.assertEqual(rows,self.rows())
    def test_database_missing_unknown(self):
        self.status('submit','UNKNOWN',db=self.root/'missing.db');self.status('query','UNKNOWN',db=self.root/'missing.db');self.assertFalse((self.root/'missing.db').exists());self.assertEqual(((10,'initial'),[]),self.rows())
    def test_pending_path_obstruction_before_transport(self):
        (self.coord/'pending.bin').mkdir();self.assertNotEqual(0,self.run_cli('submit').returncode);self.assertEqual(((10,'initial'),[]),self.rows())
    def test_missing_pending_never_queries_or_submits(self):
        self.status('query','UNKNOWN');self.assertEqual(((10,'initial'),[]),self.rows())
if __name__=='__main__':unittest.main()
