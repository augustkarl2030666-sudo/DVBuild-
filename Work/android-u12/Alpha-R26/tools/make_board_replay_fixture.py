#!/usr/bin/env python3
"""Create owned synthetic replay fixtures and an optional previously inspected emulator negative.

Oracle predictions test the evaluator; they are never detector performance.
"""
import argparse
from datetime import datetime, timezone
import json
import math
from pathlib import Path
import shutil
import struct
import uuid
import zlib

import board_replay as replay

EMULATOR_NEGATIVE_SHA='cdaed3988c4d389214ebd65d80e11495992f83244d123d1b294f7ee66bc4d88a'


def identity(value):return str(uuid.uuid5(uuid.NAMESPACE_URL,'dartvision-neo-owned-synthetic-fixture-v1/'+value))


def write(path,data):path.write_text(json.dumps(data,indent=2,allow_nan=False)+'\n',encoding='utf-8')


def project(h,x,y):
    d=h[6]*x+h[7]*y+h[8]
    return ((h[0]*x+h[1]*y+h[2])/d,(h[3]*x+h[4]*y+h[5])/d)


def inverse(h):
    a,b,c,d,e,f,g,j,k=h
    adj=[e*k-f*j,c*j-b*k,b*f-c*e,f*g-d*k,a*k-c*g,c*d-a*f,d*j-e*g,b*g-a*j,a*e-b*d]
    determinant=a*adj[0]+b*adj[3]+c*adj[6]
    return [v/determinant for v in adj]


def render(path,h):
    width,height=320,240;raw=bytearray();inv=inverse(h)
    for y in range(height):
        raw.append(0)
        for x in range(width):
            color=(38+(x//32+y//32)%2*5,42,48)
            if h[2]>=0:
                u,v=project(inv,x+.5,y+.5);radius=math.hypot(u,v)
                sector=math.floor((math.atan2(u,-v)+math.pi/20)/(math.pi/10))%20
                if radius<=1.10:color=(72,75,80)
                if radius<=1:
                    ring=162/170<=radius or 99/170<=radius<=107/170
                    color=((180,35,35) if sector%2==0 else (20,120,60)) if ring else ((210,198,158) if sector%2==0 else (20,24,23))
                if radius<=15.9/170:color=(20,120,60)
                if radius<=6.35/170:color=(180,35,35)
            raw.extend(color)
    def chunk(kind,payload):return struct.pack('>I',len(payload))+kind+payload+struct.pack('>I',zlib.crc32(kind+payload)&0xffffffff)
    path.write_bytes(b'\x89PNG\r\n\x1a\n'+chunk(b'IHDR',struct.pack('>IIBBBBB',width,height,8,2,0,0,0))+chunk(b'IDAT',zlib.compress(raw))+chunk(b'IEND',b''))


def main():
    parser=argparse.ArgumentParser(description=__doc__);parser.add_argument('--output',required=True);parser.add_argument('--emulator-capture')
    args=parser.parse_args();root=replay.captures.project_path(args.output)
    replay.require(root.is_relative_to(replay.ROOT/'.local-tools') and not root.exists(),'Fixture output must be a new ignored project cache directory')
    source=None
    if args.emulator_capture:
        source=replay.captures.project_path(args.emulator_capture);replay.captures.validate_capture(source)
        m=replay.load(source/'manifest.json')
        replay.require(m['source_kind']=='android-emulator' and m['image_sha256']==EMULATOR_NEGATIVE_SHA,'Only the visually inspected color-pattern capture can be assigned this negative label')
    root.mkdir(parents=True);(root/'captures').mkdir();(root/'labels').mkdir()
    dataset=dict(schema=1,kind='board-replay-dataset',dataset_id=identity('dataset'),experiment=dict(id='owned-fixture-v1-two-pixel-half-box',max_error_px=2.0,min_box_iou=0.5),samples=[])
    oracle=[];made=[]
    def append(folder,meta,state,h=None):
        cid=meta['capture_id'];manifest_hash=replay.sha(folder/'manifest.json')
        board=None;points=[]
        if state=='PRESENT':
            circle=[project(h,math.cos(i*math.pi/360),math.sin(i*math.pi/360)) for i in range(720)]
            board=[min(p[0] for p in circle),min(p[1] for p in circle),max(p[0] for p in circle),max(p[1] for p in circle)]
            points=[dict(id=key,x=project(h,*p)[0],y=project(h,*p)[1],visibility='VISIBLE') for key,p in zip(replay.LANDMARKS,[(0,-1),(1,0),(0,1),(-1,0),(0,0)])]
        truth=dict(schema=1,kind='board-annotation',capture_id=cid,image_sha256=meta['image_sha256'],manifest_sha256=manifest_hash,
            coordinate_space=replay.SPACE,source_kind=meta['source_kind'],annotation_origin='synthetic-generator' if h else 'human-unreviewed',rights_review='UNREVIEWED',
            board_state=state,profile_id='SYNTHETIC_STEEL20' if state=='PRESENT' else None,box=board,keypoints=points)
        write(root/'labels'/f'{cid}.json',truth)
        # Rendered scenes share a generator/pattern and must not pretend to be independent rooms/devices.
        groups=dict(room='owned-scene-family-v1',camera='owned-renderer-v1',board='owned-pattern-v1') if h else dict(room='avd-api36-color-pattern',camera='avd-emulated-camera-v1',board='no-board-virtual-scene')
        dataset['samples'].append(dict(capture_dir='captures/'+folder.name,annotation=f'labels/{cid}.json',annotation_sha256=replay.sha(root/'labels'/f'{cid}.json'),split='test',groups=groups))
        oracle.append(dict(capture_id=cid,image_sha256=meta['image_sha256'],manifest_sha256=manifest_hash,status='FOUND' if state=='PRESENT' else 'NOT_FOUND',
            profile_id=truth['profile_id'],box=board,keypoints=[{k:v for k,v in p.items() if k!='visibility'} for p in points]))
        made.append(dict(capture_id=cid,source_kind=meta['source_kind'],board_state=state,image_sha256=meta['image_sha256'],manifest_sha256=manifest_hash))
    cases=[('front','PRESENT',[85,0,160,0,85,120,0,0,1]),('perspective','PRESENT',[72,20,155,10,65,115,.22,.10,1]),
           ('absent','ABSENT',[85,0,-1000,0,85,120,0,0,1]),('partial','UNASSESSABLE',[85,0,25,0,85,120,0,0,1])]
    for i,(name,state,h) in enumerate(cases):
        cid=identity(name);folder=root/'captures'/('capture-'+cid);folder.mkdir();render(folder/'image.png',h)
        image=folder/'image.png'
        meta=dict(schema=1,kind='local-diagnostic-capture',capture_id=cid,capture_group_id=identity('group-'+name),captured_at_utc=datetime.now(timezone.utc).isoformat(),
            source_kind='synthetic-test',consent_local_diagnostic=True,pixel_origin='imageproxy-buffer-unrotated',image_file='image.png',image_sha256=replay.sha(image),image_bytes=image.stat().st_size,
            width=320,height=240,rotation_degrees=90,crop=dict(left=0,top=0,right=320,bottom=240),camera_id='owned-renderer-v1',timestamp_ns=i+1,frame_id=i+1,generation_id=1,zoom_state_ratio=None,
            board_profile='UNKNOWN',annotation_status='UNLABELLED',split_group=None,training_permitted=False,physical_validation_proof=False)
        write(folder/'manifest.json',meta);append(folder,meta,state,h)
    if source:
        folder=root/'captures'/source.name;folder.mkdir()
        for name in ('manifest.json','image.png'):shutil.copyfile(source/name,folder/name)
        append(folder,replay.load(folder/'manifest.json'),'ABSENT')
    write(root/'dataset.json',dataset);digest=replay.sha(root/'dataset.json')
    for name,samples in [('oracle-contract-only',oracle),('missing-all',[])]:
        write(root/(name+'.json'),dict(schema=1,kind='board-predictions',dataset_sha256=digest,predictor_id=name,coordinate_space=replay.SPACE,samples=samples))
    wrong=json.loads(json.dumps(oracle));target=wrong[-1];target.update(status='FOUND',profile_id='UNKNOWN',box=[1,1,50,50],keypoints=[])
    # If no emulator was supplied, use the synthetic absent frame rather than the partial board.
    if not source:
        wrong=json.loads(json.dumps(oracle));wrong[2].update(status='FOUND',profile_id='UNKNOWN',box=[1,1,50,50],keypoints=[])
    write(root/'false-positive-contract-only.json',dict(schema=1,kind='board-predictions',dataset_sha256=digest,predictor_id='intentional-false-positive',coordinate_space=replay.SPACE,samples=wrong))
    write(root/'fixture-receipt.json',dict(type='owned-synthetic-and-emulator-fixture',generator_sha256=replay.sha(Path(__file__)),dataset_sha256=digest,
        real_ground_truth_ready=False,training_permitted=False,predictions='Oracle and deliberately faulty fixtures only; no detector ran',samples=made))
    # Validate all produced files through the independent reader before advertising a fixture.
    data,rows=replay.dataset(root/'dataset.json');replay.predictions(root/'oracle-contract-only.json',rows,digest)
    print(json.dumps(dict(output=root.relative_to(replay.ROOT).as_posix(),samples=len(made),dataset_sha256=digest,real_ground_truth_ready=False),indent=2))


if __name__=='__main__':main()
