"""Fixed-rate replay integrity; media PTS and processing duration are distinct clocks."""
from math import isfinite, fsum
import re
DIGEST=re.compile(r'[0-9a-f]{64}')
MAX_LONG=2**63-1

def validate_timeline(frames):
    if not isinstance(frames,list) or not 1<=len(frames)<=600: raise ValueError('Invalid replay frame count')
    times=[]; indices=[]
    for row in frames:
        if not isinstance(row,dict): raise ValueError('Invalid frame row')
        i,t=row.get('index'),row.get('timestamp_ns')
        if type(i) is not int or not 0<=i<=2**31-1 or type(t) is not int or not 0<=t<=MAX_LONG: raise ValueError('Invalid replay frame index or timestamp')
        if row.get('name')!=f'{i:05d}.png': raise ValueError('Invalid replay frame name')
        for key in ('png_sha256','source_gray_sha256'):
            if not isinstance(row.get(key),str) or not DIGEST.fullmatch(row[key]): raise ValueError('Invalid replay digest')
        if indices and (i!=indices[-1]+1 or t<=times[-1]): raise ValueError('Missing or reordered frame')
        indices.append(i); times.append(t)
    gaps={b-a for a,b in zip(times,times[1:])}
    if len(gaps)>1: raise ValueError('Unexpected variable-rate replay; source contract is fixed-rate')
    interval=next(iter(gaps),None)
    if interval is not None and any(t!=i*interval for i,t in zip(indices,times)): raise ValueError('Media timestamp inconsistent with source frame index')
    return {'frames':len(frames),'media_span_ns':times[-1]-times[0],'media_interval_ns':interval,'first_index':indices[0],'last_index':indices[-1]}

def audit_processing(expected, recorded):
    timeline=validate_timeline(expected)
    if not isinstance(recorded,list) or len(recorded)!=len(expected): raise ValueError('Missing or additional replay report frame')
    durations=[]
    for ref,row in zip(expected,recorded):
        if not isinstance(row,dict) or any(type(row.get(k)) is not type(ref[k]) or row[k]!=ref[k] for k in ('index','timestamp_ns','png_sha256','source_gray_sha256')): raise ValueError('Misaligned replay frame')
        elapsed=row.get('elapsed_ms')
        if type(elapsed) not in (float,int) or not isfinite(elapsed) or elapsed<0: raise ValueError('Invalid monotonic processing duration')
        durations.append(elapsed)
    interval=timeline['media_interval_ns']
    return dict(timeline,processing_total_ms=fsum(durations),processing_max_ms=max(durations),frames_over_media_interval=None if interval is None else sum(x>interval/1e6 for x in durations),live_latency_proven=False)
