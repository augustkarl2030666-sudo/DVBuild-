"""Host SQLite contract tests; Android integration remains instrumentation-only."""
import re
import sqlite3
import tempfile
import unittest
from pathlib import Path

SOURCE = (Path(__file__).resolve().parents[1] / 'app/src/main/java/de/dartvision/neo/EventStore.kt').read_text(encoding='utf-8')
DDL = re.findall(r'db.execSQL\("(CREATE [^"]+)"\)', SOURCE)

class VersionedJournalTests(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.path = str(Path(self.tmp.name)/'journal.db')
        self.a = sqlite3.connect(self.path, isolation_level=None)
        self.b = sqlite3.connect(self.path, isolation_level=None)
        for sql in DDL: self.a.execute(sql)
        self.a.execute('INSERT INTO sessions VALUES (?,?,?)', ('s','initial',10))
    def tearDown(self):
        self.a.close(); self.b.close(); self.tmp.cleanup()
    def commit(self, db, expected, eid, payload, sid='s', fail=False):
        # Independent SQL reference, not Android execution. BEGIN IMMEDIATE serializes writers.
        db.execute('BEGIN IMMEDIATE')
        try:
            row = db.execute('SELECT modified FROM sessions WHERE id=?',(sid,)).fetchone()
            if row is None or row[0] != expected or db.execute('SELECT 1 FROM events WHERE id=?',(eid,)).fetchone():
                db.rollback(); return None
            next_rev = db.execute('SELECT MAX(modified) FROM sessions').fetchone()[0]+1
            db.execute('INSERT INTO events VALUES (?,?,?,?,?)',(eid,sid,'THROW',payload,1))
            if fail: raise RuntimeError('simulated failure')
            db.execute('INSERT OR REPLACE INTO sessions VALUES (?,?,?)',(sid,payload,next_rev))
            db.commit(); return next_rev
        except Exception:
            db.rollback(); raise
    def state(self): return self.a.execute('SELECT payload,modified FROM sessions WHERE id=?',('s',)).fetchone()
    def test_source_wiring(self):
        self.assertIn('fun commitIfCurrent(',SOURCE)
        self.assertIn('fun versionedSession(',SOURCE)
        body=SOURCE.split('private fun commitInternal(',1)[1].split('fun eventCount(',1)[0]
        self.assertLess(body.index('db.beginTransaction()'),body.index('SELECT modified,revision,payload FROM sessions WHERE id=?'))
        self.assertLess(body.index('current?.modified != expectedModified'),body.index('db.insertOrThrow("events"'))
        self.assertLess(body.index('current?.revision != expectedRevision'),body.index('db.insertOrThrow("events"'))
        self.assertIn('return CommitVersion(modified, revision)',body)
    def test_stale_two_writers(self):
        self.assertEqual(11,self.commit(self.a,10,'a','new'))
        self.assertIsNone(self.commit(self.b,10,'b','stale'))
        self.assertEqual(('new',11),self.state())
        self.assertEqual(1,self.a.execute('SELECT COUNT(*) FROM events').fetchone()[0])
    def test_aba_even_same_payload(self):
        self.commit(self.a,10,'a','new'); self.commit(self.a,11,'undo','initial')
        self.assertIsNone(self.commit(self.b,10,'stale','wrong'))
        self.assertEqual(('initial',12),self.state())
    def test_duplicate(self):
        self.commit(self.a,10,'a','new')
        self.assertIsNone(self.commit(self.b,11,'a','other'))
        self.assertEqual(('new',11),self.state())
    def test_rollback(self):
        with self.assertRaises(RuntimeError): self.commit(self.a,10,'a','new',fail=True)
        self.assertEqual(('initial',10),self.state())
        self.assertEqual(0,self.a.execute('SELECT COUNT(*) FROM events').fetchone()[0])
        self.assertEqual(11,self.commit(self.b,10,'a','new'))
    def test_missing_session(self):
        self.assertIsNone(self.commit(self.a,10,'a','new',sid='missing'))
        self.assertEqual(0,self.a.execute('SELECT COUNT(*) FROM events').fetchone()[0])

if __name__=='__main__': unittest.main()
