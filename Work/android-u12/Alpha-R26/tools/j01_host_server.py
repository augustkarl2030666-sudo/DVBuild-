"""Isolated SQLite reference server, not Android storage or a scoring path."""
import base64, hashlib, io, os, re, sqlite3, struct, sys, uuid
from pathlib import Path
LIMIT=1024*1024+512
MAGIC=b'DVJ01-HOST-1\n'

def request(raw):
    if not (len(MAGIC)+32<len(raw)<=LIMIT and raw.startswith(MAGIC) and hashlib.sha256(raw[:-32]).digest()==raw[-32:]):raise ValueError('Invalid request')
    f=io.BytesIO(raw[len(MAGIC):-32])
    def text(n):
        k=struct.unpack('>i',f.read(4))[0]
        if not 1<=k<=n:raise ValueError('Invalid length')
        b=f.read(k)
        if len(b)!=k:raise ValueError('Short request')
        return b.decode('utf-8',errors='strict')
    eid,sid=text(36),text(64);before=struct.unpack('>q',f.read(8))[0]
    payload,evidence=text(1024*1024),text(64)
    if str(uuid.UUID(eid))!=eid or not re.fullmatch(r'[A-Za-z0-9_-]{1,64}',sid) or before<0 or not re.fullmatch(r'[a-f0-9]{64}',evidence) or f.read(1):raise ValueError('Invalid request')
    return eid,sid,before,payload,evidence

def initialize(path):
    fd=os.open(path,os.O_WRONLY|os.O_CREAT|os.O_EXCL,0o600);os.close(fd)
    with sqlite3.connect(path) as db:
        db.executescript("CREATE TABLE sessions(id TEXT PRIMARY KEY, revision INTEGER NOT NULL, payload TEXT NOT NULL); CREATE TABLE receipts(event_id TEXT PRIMARY KEY, session_id TEXT NOT NULL, before_rev INTEGER NOT NULL, after_rev INTEGER NOT NULL, request BLOB NOT NULL); INSERT INTO sessions VALUES ('session',10,'initial');")

def lookup(db,raw,eid,sid,before,payload):
    old=db.execute('SELECT session_id,before_rev,after_rev,request FROM receipts WHERE event_id=?',(eid,)).fetchone()
    current = db.execute('SELECT revision,payload FROM sessions WHERE id=?', (sid,)).fetchone()
    if old is not None:
        if old[0] != sid or old[1] != before or old[3] != raw or old[2] != before + 1:
            return ('CONFLICT',)
        if current is None or current[0] < old[2] or (current[0] == old[2] and current[1] != payload):
            return ('CONFLICT',)
        return ('COMMITTED',str(old[2]),base64.b64encode(old[3]).decode('ascii'))
    return ('ABSENT',) if current is not None and current[0] == before else ('CONFLICT',)

def run(path,action,raw):
    eid,sid,before,payload,evidence=request(raw)
    mode='ro' if action=='query' else 'rw'
    db=sqlite3.connect(path.resolve().as_uri()+'?mode='+mode,uri=True,isolation_level=None,timeout=3)
    try:
        if action=='query':
            db.execute('BEGIN');return lookup(db,raw,eid,sid,before,payload)
        if action not in ('submit','crash-before-commit','crash-after-commit'):raise ValueError('Unknown operation')
        db.execute('PRAGMA synchronous=FULL');db.execute('BEGIN IMMEDIATE')
        status=lookup(db,raw,eid,sid,before,payload)
        if status[0]!='ABSENT':db.rollback();return status
        if before>=2**63-1:db.rollback();return ('CONFLICT',)
        after=before+1
        db.execute('INSERT INTO receipts VALUES(?,?,?,?,?)',(eid,sid,before,after,raw))
        if db.execute('UPDATE sessions SET revision=?,payload=? WHERE id=? AND revision=?',(after,payload,sid,before)).rowcount!=1:raise RuntimeError('CAS mismatch')
        if action=='crash-before-commit':os._exit(81)
        db.commit()
        if action=='crash-after-commit':os._exit(82)
        return ('COMMITTED',str(after),base64.b64encode(raw).decode('ascii'))
    finally:db.close()

def main():
    action=sys.argv[1];path=Path(sys.argv[2])
    if action=='init':initialize(path);return
    print('\n'.join(run(path,action,sys.stdin.buffer.read(LIMIT+1))))
if __name__=='__main__':main()
