"""Host regression: real SQLite with source-derived DDL and recency expressions.
The Android EventStore call path is covered by a separate instrumentation test.
"""
import re
import sqlite3
import unittest
from pathlib import Path
SOURCE = (Path(__file__).resolve().parents[1] / 'app/src/main/java/de/dartvision/neo/EventStore.kt').read_text(encoding='utf-8')
DDL = re.findall(r'db.execSQL\("(CREATE [^"]+)"\)', SOURCE)
LAST = re.search(r'rawQuery\("(SELECT id,payload,modified,revision FROM sessions[^"]+)"', SOURCE).group(1)
MAX = re.search(r'rawQuery\("(SELECT MAX\(modified\) FROM sessions)"', SOURCE)
MAX_LONG = 2**63-1

class SessionRecencyTests(unittest.TestCase):
    def setUp(self):
        self.db = sqlite3.connect(':memory:')
        for ddl in DDL:
            self.db.execute(ddl)
        self.db.execute('ALTER TABLE sessions ADD COLUMN revision INTEGER NOT NULL DEFAULT 0')
    def tearDown(self):
        self.db.close()
    def commit(self, sid, eid, wall, fail=False):
        # SQL contract model, not an execution of Android SQLiteOpenHelper.
        with self.db:
            if self.db.execute('SELECT 1 FROM events WHERE id=?',(eid,)).fetchone():
                return False
            prev = self.db.execute(MAX.group(1)).fetchone()[0] if MAX else None
            if prev is not None and prev >= wall:
                if prev == MAX_LONG:
                    raise OverflowError('recency exhausted')
                modified=prev+1
            else:
                modified=wall
            self.db.execute('INSERT INTO events VALUES (?,?,?,?,?)',(eid,sid,'SAVE',eid,wall))
            if fail:
                raise RuntimeError('injected transaction failure')
            self.db.execute('INSERT OR REPLACE INTO sessions(id,payload,modified) VALUES (?,?,?)',(sid,eid,modified))
        return True
    def latest(self):
        return self.db.execute(LAST).fetchone()[:2]
    def test_backward_clock(self):
        self.commit('old','e1',2000);self.commit('new','e2',1000)
        self.assertEqual(('new','e2'),self.latest())
        self.assertEqual(1000,self.db.execute("SELECT created FROM events WHERE id='e2'").fetchone()[0])
    def test_equal_clock(self):
        self.commit('old','e1',2000);self.commit('new','e2',2000)
        self.assertEqual(('new','e2'),self.latest())
        self.assertEqual(2,self.db.execute('SELECT COUNT(DISTINCT modified) FROM sessions').fetchone()[0])
    def test_revisit_old_session(self):
        self.commit('old','e1',1000);self.commit('new','e2',2000);self.commit('old','e3',999)
        self.assertEqual(('old','e3'),self.latest())
    def test_duplicate_and_failure_do_not_advance(self):
        self.commit('old','e1',2000)
        self.assertFalse(self.commit('new','e1',9999))
        with self.assertRaises(RuntimeError):self.commit('new','e2',9999,True)
        self.assertEqual(('old','e1'),self.latest())
        self.assertEqual(1,self.db.execute('SELECT COUNT(*) FROM events').fetchone()[0])
        self.assertTrue(self.commit('new','e2',1000));self.assertEqual(('new','e2'),self.latest())
    def test_exhausted_order_rejects_atomically(self):
        self.commit('old','e1',MAX_LONG)
        with self.assertRaises(OverflowError): self.commit('new','e2',0)
        self.assertEqual(('old','e1'),self.latest())
        self.assertEqual(1,self.db.execute('SELECT COUNT(*) FROM events').fetchone()[0])
    def test_actual_kotlin_wiring(self):
        commit=SOURCE.split('private fun commitInternal(',1)[1].split('fun eventCount(',1)[0]
        self.assertIsNotNone(MAX)
        self.assertLess(commit.index('db.beginTransaction()'),commit.index('SELECT MAX(modified)'))
        self.assertLess(commit.index('if (old) return null'),commit.index('SELECT MAX(modified)'))
        self.assertIn('val modified=nextSessionModified(now,previousModified)',commit)
        self.assertIn('put("modified",modified)',commit)
        self.assertIn('put("created",now)',commit)
        self.assertIn('if(c.isNull(0)) null else c.getLong(0)',commit)
        self.assertIn('check(previousModified < Long.MAX_VALUE)',SOURCE)
    def test_old_tie_determinism_not_historical_order(self):
        self.db.executemany('INSERT INTO sessions(id,payload,modified) VALUES (?,?,?)',[('z','z',9),('a','a',9)])
        self.assertEqual(('a','a'),self.latest())
        self.assertIn('ORDER BY modified DESC,id ASC',LAST)

if __name__=='__main__':unittest.main()
