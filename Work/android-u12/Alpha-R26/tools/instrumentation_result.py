"""Fail-closed AndroidJUnitRunner raw status audit, not a device test itself."""
import re

TERMINAL={0:'PASS',-1:'ERROR',-2:'FAIL',-3:'SKIP',-4:'SKIP'}

def parse_raw(output):
    if isinstance(output,bytes): output=output.decode('utf-8',errors='strict')
    tests=[]; active=None; fields={}; errors=[]; summaries=[]; final=[]; totals=set(); seen=set(); markers=[]
    for line in output.splitlines():
        if line.startswith('INSTRUMENTATION_STATUS: '):
            key,sep,value=line.removeprefix('INSTRUMENTATION_STATUS: ').partition('=')
            if not sep or key in fields: errors.append('invalid or repeated status field')
            fields[key]=value
        elif line.startswith('INSTRUMENTATION_STATUS_CODE: '):
            try: code=int(line.split(': ',1)[1])
            except ValueError: errors.append('invalid status code'); fields={}; continue
            if final: errors.append('status after final code')
            if code==2:
                if active is None: errors.append('progress outside active test')
                for k,v in fields.items():
                    if k.startswith('neo'): markers.append({'test':active,'key':k,'value':v})
            elif code==1 or code in TERMINAL:
                try:
                    ident=fields['class']+'#'+fields['test']; current=int(fields['current']); total=int(fields['numtests'])
                    if not fields['class'] or not fields['test'] or not 1<=current<=total: raise ValueError()
                    totals.add(total)
                except (KeyError,ValueError): errors.append('missing or invalid test identity/count'); fields={}; continue
                if code==1:
                    if active is not None or ident in seen or current!=len(tests)+1: errors.append('duplicate or out-of-order start')
                    active=ident; seen.add(ident)
                else:
                    # AndroidJUnitRunner may emit an ignored test (-3) without a start.
                    if code==-3 and active is None and ident not in seen: seen.add(ident)
                    elif active!=ident: errors.append('terminal without matching start')
                    if current!=len(tests)+1: errors.append('out-of-order terminal')
                    tests.append({'id':ident,'status':TERMINAL[code],'code':code,'current':current}); active=None
            else: errors.append(f'unknown status code {code}')
            fields={}
        elif line.startswith('INSTRUMENTATION_CODE: '):
            final.append(line.split(': ',1)[1].strip())
        elif re.fullmatch(r'OK \(\d+ tests?\)',line.strip()): summaries.append(int(re.search(r'\d+',line)[0]))
        elif line.startswith(('INSTRUMENTATION_FAILED','INSTRUMENTATION_ABORTED','INSTRUMENTATION_RESULT: shortMsg=','INSTRUMENTATION_RESULT: longMsg=')) or line.strip() in ('FAILURES!!!','Process crashed.'):
            errors.append('runner failure: '+line[:200])
    if active is not None or fields: errors.append('unfinished status')
    if final!=['-1']: errors.append('missing or invalid final instrumentation code')
    if len(totals)!=1 or len(tests)!=next(iter(totals),0): errors.append('declared test count mismatch')
    if summaries!=[len(tests)] or not tests: errors.append('missing or inconsistent JUnit success summary')
    counts={k:sum(t['status']==k for t in tests) for k in ('PASS','FAIL','ERROR','SKIP')}
    return {'tests':tests,'counts':counts,'errors':errors,'proof_markers':markers,'declared_counts':sorted(totals),'final_codes':final,'summary_counts':summaries}

def require_success(result, selector=None, expected_count=None, proof=None):
    if result['errors'] or not result['tests'] or any(result['counts'][k] for k in ('FAIL','ERROR','SKIP')):
        raise ValueError('Raw instrumentation did not prove all required tests passed')
    tests=result['tests']
    if expected_count is not None and len(tests)!=expected_count: raise ValueError('Unexpected test count')
    if selector:
        selectors=selector.split(',')
        if not all(any(t['id']==s or ('#' not in s and t['id'].split('#')[0]==s) for s in selectors) for t in tests): raise ValueError('Unexpected test identity')
        if not all(any(t['id']==s or ('#' not in s and t['id'].split('#')[0]==s) for t in tests) for s in selectors): raise ValueError('Requested test identity missing')
    if proof:
        key,value=proof
        found=[m for m in result['proof_markers'] if m['key']==key]
        if len(found)!=1 or found[0]['value']!=value or found[0]['test']!=tests[0]['id'] or len(tests)!=1: raise ValueError('Missing or ambiguous test-bound proof')
