"""Fresh Gradle console/JUnit evidence, not an authenticated build attestation."""
import re, stat, xml.etree.ElementTree as ET
from pathlib import Path

COUNTS=('tests','failures','errors','skipped')

def verify_task(log,task,allow_no_source=False):
    rows=re.findall(r'^> Task '+re.escape(task)+r'(?: ([A-Z-]+))?[ \t]*$', '\n'.join(log.splitlines()),re.M)
    if rows==['']:return 'EXECUTED'
    if rows==['NO-SOURCE'] and allow_no_source:return 'NO_SOURCE'
    raise ValueError(f'Missing, repeated or nonexecuted Gradle task: {task}')

def collect_junit(directory,start_ns):
    directory=Path(directory)
    def checked(p):
        s=p.lstat()
        if stat.S_ISLNK(s.st_mode) or getattr(s,'st_file_attributes',0)&0x400:raise ValueError('Linked JUnit report path')
        return s
    for p in [*reversed(directory.parents),directory]:checked(p)
    paths=sorted(directory.glob('TEST-*.xml'));tot=dict.fromkeys(COUNTS,0);ids=set()
    if not paths:raise ValueError('Missing JUnit XML reports')
    for p in paths:
        s=checked(p)
        if not stat.S_ISREG(s.st_mode) or s.st_mtime_ns<start_ns or not 0<s.st_size<=32*1024*1024:raise ValueError('Stale or invalid JUnit XML')
        try:root=ET.parse(p).getroot()
        except ET.ParseError as exc:raise ValueError('Malformed JUnit XML') from exc
        if root.tag!='testsuite':raise ValueError('Unexpected JUnit root')
        cases=root.findall('testcase');actual=dict(tests=len(cases),failures=0,errors=0,skipped=0)
        for case in cases:
            key=(case.get('classname'),case.get('name'))
            if not all(key) or key in ids:raise ValueError('Missing or duplicate testcase identity')
            ids.add(key)
            for tag,field in [('failure','failures'),('error','errors'),('skipped','skipped')]:actual[field]+=bool(case.findall(tag))
        for k in COUNTS:
            raw=root.get(k)
            if raw is None or not re.fullmatch(r'[0-9]+',raw) or int(raw)!=actual[k]:raise ValueError('JUnit summary disagrees with testcases')
            tot[k]+=actual[k]
    if not tot['tests'] or any(tot[k] for k in COUNTS[1:]):raise ValueError('Empty, failed or skipped required tests')
    return tot,paths
