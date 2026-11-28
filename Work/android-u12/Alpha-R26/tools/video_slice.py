"""Bounded offline video review candidate extraction (D03a partial).
Never produces a physical-contact label, score or training authorization.
"""
import argparse
from dataclasses import asdict, dataclass
from decimal import Decimal
import hashlib
import json
from pathlib import Path
import re
import shutil
import subprocess
import tempfile
import numpy as np
from recovery_scheduler import safe_path, PROTECTED, read_json

ROOT = Path(__file__).resolve().parents[1]
MAX_FRAMES = 600
MAX_BYTES = 128 * 1024 * 1024
MAX_PIXELS = 1920 * 1080
HEX = re.compile(r'[0-9a-f]{64}')
TOKEN = re.compile(r'[A-Za-z0-9_-]{1,64}')

@dataclass(frozen=True)
class Config:
    stable_frames: int = 3
    pixel_delta: int = 24
    min_fraction: float = .002
    max_fraction: float = .20
    stable_fraction: float = .001
    max_light_shift: int = 20
    max_gap_us: int = 500000
    def validate(self):
        if not (type(self.stable_frames) is int and 2 <= self.stable_frames <= 20 and type(self.pixel_delta) is int and 1 <= self.pixel_delta <= 255 and 0 <= self.stable_fraction < self.min_fraction < self.max_fraction <= 1 and type(self.max_light_shift) is int and 0 <= self.max_light_shift <= 255 and type(self.max_gap_us) is int and 1 <= self.max_gap_us <= 2000000):
            raise ValueError('Invalid configuration')

def digest(path):
    with path.open('rb') as f: return hashlib.file_digest(f,'sha256').hexdigest()

def times_valid(times):
    if any(type(t) is not int for t in times) or any(b<=a for a,b in zip(times,times[1:])): raise ValueError('Expected strictly increasing integer PTS')

def difference(a,b,config):
    delta=b.astype(np.int16)-a.astype(np.int16)
    shift=float(np.median(delta))
    fraction=float(np.count_nonzero(np.abs(delta-shift)>=config.pixel_delta)/delta.size)
    return fraction,abs(shift)

def detect(frames,times,config):
    config.validate();times_valid(times)
    if len(frames)!=len(times) or not frames or len(frames)>MAX_FRAMES: raise ValueError('Invalid frame count')
    shape=frames[0].shape
    if len(shape)!=2 or not 0<frames[0].size<=MAX_PIXELS or any(f.shape!=shape or f.dtype!=np.uint8 for f in frames): raise ValueError('Invalid luma frames')
    candidates=[];unknown=[];stable=1;anchor=None;pending=None;contaminated=False
    for i in range(1,len(frames)):
        frac,light=difference(frames[i-1],frames[i],config)
        gap=times[i]-times[i-1]>config.max_gap_us
        bad=gap or light>config.max_light_shift or frac>config.max_fraction
        quiet=frac<=config.stable_fraction and light<=config.max_light_shift and not gap
        if anchor is None:
            stable=stable+1 if quiet else 1
            if stable>=config.stable_frames:
                anchor=i
                if i>config.stable_frames-1:unknown.append({'start_index':0,'end_index':i,'reason':'INITIAL_UNSTABLE_REFERENCE'})
            continue
        if pending is None:
            changed,shift=difference(frames[anchor],frames[i],config)
            if bad or changed>=config.min_fraction or shift>config.max_light_shift:
                pending=i;contaminated=bad or changed>config.max_fraction or shift>config.max_light_shift;stable=1
            elif quiet:anchor=i
            continue
        contaminated |= bad
        stable=stable+1 if quiet else 1
        if stable<config.stable_frames:continue
        changed,shift=difference(frames[anchor],frames[i],config)
        if contaminated or changed>config.max_fraction or shift>config.max_light_shift:
            unknown.append({'start_index':pending,'end_index':i,'reason':'GLOBAL_CHANGE_OCCLUSION_OR_GAP'})
        elif changed>=config.min_fraction:
            candidates.append(dict(before_index=anchor,change_index=pending,after_index=i,change_pts_us=times[pending],state='OPTICAL_CHANGE_ONLY',changed_fraction=changed,physical_contact_verified=False))
        anchor=i;pending=None;stable=config.stable_frames;contaminated=False
    if pending is not None:unknown.append({'start_index':pending,'end_index':len(frames)-1,'reason':'UNSTABLE_TAIL'})
    if anchor is None:unknown.append({'start_index':0,'end_index':len(frames)-1,'reason':'NO_STABLE_REFERENCE'})
    return dict(candidates=candidates,uncertain_intervals=unknown)

def compare_events(reference, candidates, tolerance_us):
    """Match ordered events by maximum count, then minimum total absolute offset."""
    times_valid(reference)
    times_valid(candidates)
    if type(tolerance_us) is not int or tolerance_us < 0:
        raise ValueError('Invalid tolerance')
    if max(len(reference), len(candidates)) > MAX_FRAMES:
        raise ValueError('Event timeline exceeds frame limit')

    # One additional match always outweighs the largest possible sum of offsets.
    match_value = min(len(reference), len(candidates)) * tolerance_us + 1
    width = len(candidates) + 1
    choices = [bytearray(width) for _ in range(len(reference) + 1)]
    previous = [0] * width
    for i, reference_time in enumerate(reference, 1):
        current = [0] * width
        for j, candidate_time in enumerate(candidates, 1):
            current[j] = previous[j]
            if current[j - 1] > current[j]:
                current[j] = current[j - 1]
                choices[i][j] = 1
            offset = abs(candidate_time - reference_time)
            if offset <= tolerance_us:
                matched = previous[j - 1] + match_value - offset
                if matched > current[j]:
                    current[j] = matched
                    choices[i][j] = 2
        previous = current

    i, j = len(reference), len(candidates)
    pairs = []
    while i and j:
        choice = choices[i][j]
        if choice == 2:
            pairs.append([i - 1, j - 1])
            i -= 1
            j -= 1
        elif choice == 1:
            j -= 1
        else:
            i -= 1
    pairs.reverse()
    return dict(matched=len(pairs), missed=len(reference) - len(pairs),
                extra=len(candidates) - len(pairs), pairs=pairs,
                reference_count=len(reference), candidate_count=len(candidates),
                tolerance_us=tolerance_us, physical_validation_proof=False)


def validate_meta(meta):
    ids={'session_id','room_id','board_id','device_id','pose_id','light_id'}
    if not isinstance(meta,dict) or set(meta)!=ids|{'source_kind','local_review_authorized'} or meta['source_kind'] not in ('synthetic-test','owner-authorized-review') or meta['local_review_authorized'] is not True or any(not isinstance(meta[k],str) or not TOKEN.fullmatch(meta[k]) for k in ids):raise ValueError('Explicit local review authorization and declared grouping required')

def slice_video(root,source,output,expected_sha,meta,config):
    config.validate();validate_meta(meta);root=Path(root).resolve()
    if any(p.lower() in PROTECTED for p in root.parts):raise ValueError('Protected project root')
    src=safe_path(root,source);out=safe_path(root,output,missing=True)
    if out.exists():raise FileExistsError(out)
    if not out.parent.is_dir() or not src.is_file() or not 0<src.stat().st_size<=MAX_BYTES or not isinstance(expected_sha,str) or not HEX.fullmatch(expected_sha) or digest(src)!=expected_sha:raise ValueError('Invalid input bytes or output parent')
    if src.suffix.lower() not in ('.mkv','.mp4','.mov','.avi','.webm'):raise ValueError('Unsupported local video container')
    ffmpeg=shutil.which('ffmpeg');ffprobe=shutil.which('ffprobe')
    if not ffmpeg or not ffprobe:raise RuntimeError('FFmpeg and ffprobe required')
    # Do not resample, rotate or synthesize frames; pair decoder display order with probe PTS.
    common=['-v','error','-protocol_whitelist','file,pipe']
    probe=[ffprobe,*common,'-select_streams','v:0','-show_entries','stream=width,height:frame=best_effort_timestamp_time,width,height','-of','json',str(src)]
    data=json.loads(subprocess.check_output(probe,timeout=30));stream=data['streams'][0];w,h=stream['width'],stream['height']
    if type(w) is not int or type(h) is not int or not 0<w*h<=MAX_PIXELS or w<=0 or h<=0:raise ValueError('Unsupported frame dimensions')
    if any(f.get('width')!=w or f.get('height')!=h for f in data['frames']):raise ValueError('Changing frame dimensions')
    times=[int(Decimal(f['best_effort_timestamp_time'])*1000000) for f in data['frames']];times_valid(times)
    if not 1<=len(times)<=MAX_FRAMES or times[-1]-times[0]>30_000_000 or len(times)*w*h>MAX_BYTES:raise ValueError('Pilot clip exceeds frame, duration or memory budget')
    with tempfile.TemporaryDirectory(prefix='.slice-',dir=out.parent) as tmp:
        tmp=Path(tmp);raw=tmp/'decode.gray';stage=tmp/'result';stage.mkdir()
        decode=[ffmpeg,*common,'-nostdin','-noautorotate','-i',str(src),'-map','0:v:0','-an','-sn','-dn','-fps_mode','passthrough','-frames:v',str(MAX_FRAMES+1),'-pix_fmt','gray','-f','rawvideo',str(raw)]
        subprocess.run(decode,check=True,timeout=45)
        if raw.stat().st_size!=len(times)*w*h or digest(src)!=expected_sha:raise ValueError('Decode/probe mismatch or changed video')
        arr=np.memmap(raw,dtype=np.uint8,mode='r',shape=(len(times),h,w));result=detect(list(arr),times,config);del arr
        selected=sorted({i for row in result['candidates'] for i in (row['before_index'],row['after_index'])}|{i for row in result['uncertain_intervals'] for i in (row['start_index'],row['end_index'])})
        rows=[]
        with raw.open('rb') as f:
            for i in selected:
                f.seek(i*w*h);p=stage/f'frame-{i:06d}.pgm';p.write_bytes(f'P5\n{w} {h}\n255\n'.encode()+f.read(w*h));rows.append(dict(index=i,pts_us=times[i],path=p.name,sha256=digest(p)))
        report=dict(schema=1,kind='video-optical-review-candidates',source_sha256=expected_sha,source_bytes=src.stat().st_size,metadata=meta,frame_count=len(times),width=w,height=h,rotation_applied=False,pixel_format='decoded-gray-pgm',pts_us=times,config=asdict(config),frames=rows,**result,training_permitted=False,physical_validation_proof=False,scoring_validated=False,tool_versions={name:subprocess.check_output([exe,'-version'],timeout=5,text=True).splitlines()[0] for name,exe in [('ffmpeg',ffmpeg),('ffprobe',ffprobe)]},tool_sha256={name:digest(Path(exe)) for name,exe in [('ffmpeg',ffmpeg),('ffprobe',ffprobe)]})
        (stage/'manifest.json').write_text(json.dumps(report,indent=2,allow_nan=False)+'\n',encoding='utf-8')
        if out.exists():raise FileExistsError(out)
        stage.rename(out)
    return report

EVENT_STATES=('CONTACT','MISS_OR_BOUNCE','REMOVAL','UNKNOWN')
def evaluate_reference(root,source,manifest,manifest_sha,reference,reference_sha,tolerance_us):
    root=Path(root).resolve();src=safe_path(root,source);mp=safe_path(root,manifest);rp=safe_path(root,reference)
    if digest(mp)!=manifest_sha or digest(rp)!=reference_sha:raise ValueError('Changed review or reference manifest')
    m=read_json(mp);r=read_json(rp)
    if m.get('schema')!=1 or m.get('kind')!='video-optical-review-candidates' or m.get('training_permitted') is not False or m.get('physical_validation_proof') is not False or digest(src)!=m.get('source_sha256') or src.stat().st_size!=m.get('source_bytes'):raise ValueError('Unbound video or invalid review manifest')
    times=m['pts_us'];times_valid(times)
    if not 1<=len(times)<=MAX_FRAMES or m['frame_count']!=len(times):raise ValueError('Invalid frame timeline')
    seen=set()
    for f in m['frames']:
        i=f['index'];rel=(mp.parent.relative_to(root)/f['path']).as_posix()
        if type(i) is not int or i in seen or not 0<=i<len(times) or times[i]!=f['pts_us'] or digest(safe_path(root,rel))!=f['sha256']:raise ValueError('Changed extracted frame')
        seen.add(i)
    candidates=[]
    for c in m['candidates']:
        i=c['change_index']
        if type(i) is not int or not 0<=i<len(times) or times[i]!=c['change_pts_us'] or c['state']!='OPTICAL_CHANGE_ONLY' or c['physical_contact_verified'] is not False:raise ValueError('Invalid candidate timeline')
        candidates.append(times[i])
    expected_origin={'synthetic-test':'synthetic-fixture','owner-authorized-review':'human-observation'}.get(m['metadata']['source_kind'])
    if set(r)!={'schema','kind','source_sha256','annotation_origin','reviewer_id','start_pts_us','end_pts_us','coverage_complete','events'} or r['schema']!=1 or r['kind']!='video-independent-event-reference' or r['source_sha256']!=m['source_sha256'] or expected_origin is None or r['annotation_origin']!=expected_origin or not isinstance(r['reviewer_id'],str) or not TOKEN.fullmatch(r['reviewer_id']) or r['coverage_complete'] is not True or r['start_pts_us']!=times[0] or r['end_pts_us']!=times[-1]:raise ValueError('Full reference coverage and declared independent origin required')
    events=r['events'];ids=set()
    if not isinstance(events,list) or len(events)>MAX_FRAMES:raise ValueError('Invalid reference events')
    for e in events:
        if set(e)!={'event_id','pts_us','state'} or not isinstance(e['event_id'],str) or not TOKEN.fullmatch(e['event_id']) or e['event_id'] in ids or type(e['pts_us']) is not int or not times[0]<=e['pts_us']<=times[-1] or e['state'] not in EVENT_STATES:raise ValueError('Invalid reference event')
        ids.add(e['event_id'])
    result = compare_events([event['pts_us'] for event in events], candidates, tolerance_us)
    matched_reference = {i for i, _ in result['pairs']}
    matched_candidates = {j for _, j in result['pairs']}
    matched_events = [
        dict(event=events[i], candidate_pts_us=candidates[j], offset_us=candidates[j] - events[i]['pts_us'])
        for i, j in result['pairs']
    ]
    missed_events = [event for i, event in enumerate(events) if i not in matched_reference]
    extra_candidates = [time for j, time in enumerate(candidates) if j not in matched_candidates]
    by_state = {
        state: dict(reference=sum(event['state'] == state for event in events),
                    matched=sum(row['event']['state'] == state for row in matched_events),
                    missed=sum(event['state'] == state for event in missed_events))
        for state in EVENT_STATES
    }
    return dict(result, kind='video-optical-timing-evaluation', source_sha256=m['source_sha256'],
                manifest_sha256=manifest_sha, reference_sha256=reference_sha, by_state=by_state,
                matched_events=matched_events, missed_events=missed_events,
                extra_candidate_pts_us=extra_candidates, declared_annotation_origin=expected_origin,
                independent_ground_truth_verified=False, training_permitted=False, scoring_validated=False)


def reference_cli(argv):
    p=argparse.ArgumentParser(description='Compare optical candidate times against a separate full-clip reference; no score or training permission.');p.add_argument('--source',required=True);p.add_argument('--manifest',required=True);p.add_argument('--manifest-sha256',required=True);p.add_argument('--reference',required=True);p.add_argument('--reference-sha256',required=True);p.add_argument('--tolerance-us',type=int,required=True);p.add_argument('--output',required=True);a=p.parse_args(argv)
    out=safe_path(ROOT,a.output,missing=True);r=evaluate_reference(ROOT,a.source,a.manifest,a.manifest_sha256,a.reference,a.reference_sha256,a.tolerance_us)
    with out.open('x',encoding='utf-8') as f:json.dump(r,f,indent=2,allow_nan=False)
    print(json.dumps(r,indent=2));return 0

def main():
    import sys
    if any(p.lower() in PROTECTED for p in ROOT.parts):raise ValueError('Protected project root')
    if len(sys.argv)>1 and sys.argv[1]=='evaluate':return reference_cli(sys.argv[2:])
    p=argparse.ArgumentParser(description=__doc__);p.add_argument('--source',required=True);p.add_argument('--source-sha256',required=True);p.add_argument('--metadata',required=True);p.add_argument('--output',required=True);p.add_argument('--dry-run',action='store_true');a=p.parse_args();meta=read_json(safe_path(ROOT,a.metadata));validate_meta(meta)
    if a.dry_run:
        src=safe_path(ROOT,a.source);out=safe_path(ROOT,a.output,missing=True)
        if out.exists() or not out.parent.is_dir() or digest(src)!=a.source_sha256:raise ValueError('Invalid dry-run inputs')
        print(json.dumps({'status':'PLAN_ONLY','source_sha256':a.source_sha256,'training_permitted':False}));return 0
    print(json.dumps(slice_video(ROOT,a.source,a.output,a.source_sha256,meta,Config()),indent=2));return 0
if __name__=='__main__':raise SystemExit(main())
