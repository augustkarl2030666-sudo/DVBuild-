#!/usr/bin/env python3
"""Evaluate unreviewed BoardObservation replay files, never game or release readiness."""
import argparse
from collections import Counter
import hashlib
import importlib.util
import json
import math
from pathlib import Path
import re

ROOT=Path(__file__).resolve().parents[1]
spec=importlib.util.spec_from_file_location('diagnostic_captures',Path(__file__).with_name('validate-captures.py'))
captures=importlib.util.module_from_spec(spec);spec.loader.exec_module(captures)
LANDMARKS=('D20_OUTER','D6_OUTER','D3_OUTER','D11_OUTER','BULL_CENTER')
SPACE='buffer-edge-unrotated'


def require(ok,message):
    if not ok:raise ValueError(message)


def sha(path):return hashlib.sha256(path.read_bytes()).hexdigest()


def load(path):
    path=captures.project_path(path)
    require(path.is_file() and path.stat().st_size<=5*1024*1024,'JSON file missing or too large')
    def reject(value):raise ValueError('Non-finite JSON number: '+value)
    return json.loads(path.read_text(encoding='utf-8'),object_pairs_hook=captures.unique_object,parse_constant=reject)


def fields(obj,names):require(type(obj) is dict and set(obj)==set(names.split()),'Unknown or missing fields')


def number(n):return type(n) in (int,float) and math.isfinite(n)


def token(value):return type(value) is str and re.fullmatch(r'[A-Za-z0-9_.-]{1,100}',value) is not None


def relative(base,value):
    require(type(value) is str and value and not Path(value).is_absolute() and '..' not in Path(value).parts,'Unsafe dataset path')
    result=captures.project_path(base/value)
    require(result.resolve().is_relative_to(base.resolve()),'Dataset path outside dataset root')
    return result


def box_ok(box,meta):
    c=meta['crop']
    return type(box) is list and len(box)==4 and all(number(n) for n in box) and c['left']<=box[0]<box[2]<=c['right'] and c['top']<=box[1]<box[3]<=c['bottom']


def points(values,meta,truth):
    require(type(values) is list and len(values)<=len(LANDMARKS),'Invalid keypoint list')
    result={};c=meta['crop']
    for point in values:
        fields(point,'id x y visibility' if truth else 'id x y')
        require(point['id'] in LANDMARKS and point['id'] not in result,'Unknown or duplicate landmark')
        visibility=point['visibility'] if truth else 'VISIBLE'
        require(visibility in ('VISIBLE','OCCLUDED','OUTSIDE'),'Invalid visibility')
        if visibility=='VISIBLE':
            x,y=point['x'],point['y']
            require(number(x) and number(y) and c['left']<=x<=c['right'] and c['top']<=y<=c['bottom'],'Keypoint outside crop or invalid')
        else:require(point['x'] is None and point['y'] is None,'Invisible keypoints must not guess coordinates')
        result[point['id']]=point
    return result


def validate_truth(truth,meta,manifest):
    fields(truth,'schema kind capture_id image_sha256 manifest_sha256 coordinate_space source_kind annotation_origin rights_review board_state profile_id box keypoints')
    require(type(truth['schema']) is int and truth['schema']==1 and truth['kind']=='board-annotation','Unsupported annotation schema')
    require(truth['capture_id']==meta['capture_id'] and truth['image_sha256']==meta['image_sha256'],'Annotation image binding mismatch')
    require(truth['manifest_sha256']==sha(manifest),'Annotation manifest binding mismatch')
    require(truth['coordinate_space']==SPACE,'Unsupported annotation coordinate space')
    require(truth['source_kind']==meta['source_kind'],'Annotation source provenance mismatch')
    expected='synthetic-generator' if meta['source_kind']=='synthetic-test' else 'human-unreviewed'
    require(truth['annotation_origin']==expected and truth['rights_review']=='UNREVIEWED','Schema1 cannot approve annotation provenance or rights')
    require(truth['board_state'] in ('PRESENT','ABSENT','UNASSESSABLE'),'Invalid board state')
    p=points(truth['keypoints'],meta,True)
    if truth['board_state']=='PRESENT':
        require(token(truth['profile_id']) and box_ok(truth['box'],meta),'Present board needs profile label and valid outer-double box')
        require(set(p)==set(LANDMARKS),'Present board needs all landmark visibility labels')
        b=truth['box']
        require(all(v['visibility']!='VISIBLE' or b[0]<=v['x']<=b[2] and b[1]<=v['y']<=b[3] for v in p.values()),'Visible landmark outside board box')
    else:require(truth['profile_id'] is None and truth['box'] is None and not p,'Absent/unassessable boards have no claimed geometry')


def dataset(path):
    path=captures.project_path(path);data=load(path)
    fields(data,'schema kind dataset_id experiment samples')
    require(type(data['schema']) is int and data['schema']==1 and data['kind']=='board-replay-dataset' and captures.canonical_uuid(data['dataset_id']),'Unsupported dataset schema')
    experiment=data['experiment'];fields(experiment,'id max_error_px min_box_iou')
    require(token(experiment['id']) and number(experiment['max_error_px']) and experiment['max_error_px']>0 and number(experiment['min_box_iou']) and 0<experiment['min_box_iou']<=1,'Invalid declared experiment thresholds')
    require(type(data['samples']) is list and data['samples'],'Empty dataset')
    rows={};partitions={}
    for sample in data['samples']:
        fields(sample,'capture_dir annotation annotation_sha256 split groups')
        require(sample['split'] in ('train','validation','test'),'Invalid split')
        fields(sample['groups'],'room camera board')
        require(all(token(g) for g in sample['groups'].values()),'Unknown independence groups must be assigned before replay')
        folder=relative(path.parent,sample['capture_dir']);captures.validate_capture(folder)
        annotation=relative(path.parent,sample['annotation'])
        require(annotation.is_file() and annotation.stat().st_size<=5*1024*1024 and sha(annotation)==sample['annotation_sha256'],'Annotation integrity mismatch')
        manifest=folder/'manifest.json';meta=load(manifest);truth=load(annotation)
        validate_truth(truth,meta,manifest)
        cid=meta['capture_id'];require(cid not in rows,'Duplicate dataset capture')
        # Any shared room/device/board/capture session or identical image must stay in one partition.
        keys=list(sample['groups'].items())+[('capture_group',meta['capture_group_id']),('image',meta['image_sha256'])]
        for key in keys:
            require(key not in partitions or partitions[key]==sample['split'],'Dataset leakage across partitions: '+key[0])
            partitions[key]=sample['split']
        rows[cid]=dict(meta=meta,truth=truth,manifest_sha256=sha(manifest),split=sample['split'])
    return data,rows


def predictions(path,rows,dataset_hash):
    data=load(path);fields(data,'schema kind dataset_sha256 predictor_id coordinate_space samples')
    require(type(data['schema']) is int and data['schema']==1 and data['kind']=='board-predictions','Unsupported prediction schema')
    require(data['dataset_sha256']==dataset_hash,'Predictions bind a different dataset/experiment')
    require(token(data['predictor_id']) and data['coordinate_space']==SPACE,'Invalid predictor or coordinate space')
    require(type(data['samples']) is list,'Invalid predictions')
    result={}
    for prediction in data['samples']:
        fields(prediction,'capture_id image_sha256 manifest_sha256 status profile_id box keypoints')
        cid=prediction['capture_id'];require(type(cid) is str and cid in rows and rows[cid]['split']=='test','Unknown or non-test prediction capture')
        require(cid not in result,'Duplicate prediction capture')
        row=rows[cid];meta=row['meta']
        require(prediction['image_sha256']==meta['image_sha256'] and prediction['manifest_sha256']==row['manifest_sha256'],'Stale prediction image/manifest binding')
        require(prediction['status'] in ('FOUND','NOT_FOUND','UNCERTAIN'),'Invalid prediction status')
        p=points(prediction['keypoints'],meta,False)
        if prediction['status']=='FOUND':require(token(prediction['profile_id']) and box_ok(prediction['box'],meta),'FOUND requires valid geometry/profile label')
        else:require(prediction['profile_id'] is None and prediction['box'] is None and not p,'Abstention must not claim geometry')
        result[cid]=prediction
    return data,result


def iou(a,b):
    intersection=max(0,min(a[2],b[2])-max(a[0],b[0]))*max(0,min(a[3],b[3])-max(a[1],b[1]))
    return intersection/((a[2]-a[0])*(a[3]-a[1])+(b[2]-b[0])*(b[3]-b[1])-intersection)


def metrics(rows,predictions,experiment):
    c=Counter();squared=[];images=set()
    for cid,row in rows.items():
        truth=row['truth'];pred=predictions.get(cid);state=truth['board_state'];found=pred is not None and pred['status']=='FOUND'
        c['frames_total']+=1;images.add(row['meta']['image_sha256'])
        c['missing_predictions']+=pred is None;c['returned_predictions']+=pred is not None
        c['found_predictions']+=found;c['abstentions']+=not found
        c[state.lower()+'_total']+=1
        if state=='UNASSESSABLE':c['found_on_unassessable']+=found;continue
        if state=='ABSENT':c['fp' if found else 'tn']+=1;continue
        localized=found and iou(truth['box'],pred['box'])>=experiment['min_box_iou']
        c['tp' if localized else 'fn']+=1
        c['fp']+=found and not localized
        expected={p['id']:p for p in truth['keypoints']};actual={p['id']:p for p in pred['keypoints']} if found else {}
        complete=localized and truth['profile_id']!='UNKNOWN' and pred['profile_id']==truth['profile_id']
        c['correct_profile_on_present']+=found and truth['profile_id']!='UNKNOWN' and pred['profile_id']==truth['profile_id']
        for key,p in expected.items():
            c[p['visibility'].lower()+'_keypoints_total']+=1
            if p['visibility']!='VISIBLE':complete=False;continue
            ok=False
            if key in actual:
                q=actual[key];error2=(p['x']-q['x'])**2+(p['y']-q['y'])**2
                squared.append(error2);c['matched_visible_keypoints']+=1;ok=math.sqrt(error2)<=experiment['max_error_px']
            c['keypoints_within_threshold']+=ok;complete=complete and ok
        c['complete_geometry_correct']+=bool(complete)
    keys='frames_total present_total absent_total unassessable_total found_on_unassessable returned_predictions missing_predictions found_predictions abstentions tp fp fn tn visible_keypoints_total occluded_keypoints_total outside_keypoints_total matched_visible_keypoints keypoints_within_threshold correct_profile_on_present complete_geometry_correct'.split()
    result={k:c[k] for k in keys}
    def ratio(n,d):return n/d if d else None
    result.update(precision=ratio(c['tp'],c['tp']+c['fp']),recall=ratio(c['tp'],c['tp']+c['fn']),
        keypoint_fraction_all_visible=ratio(c['keypoints_within_threshold'],c['visible_keypoints_total']),
        rmse_matched_visible_px=math.sqrt(sum(squared)/len(squared)) if squared else None,
        unique_images=len(images),duplicate_image_frames=c['frames_total']-len(images))
    return result


def evaluate(dataset_path,prediction_path):
    data,all_rows=dataset(dataset_path);digest=sha(dataset_path)
    prediction_data,pred=predictions(prediction_path,all_rows,digest)
    selected={k:v for k,v in all_rows.items() if v['split']=='test'};require(selected,'No declared test frames')
    sources=sorted({row['meta']['source_kind'] for row in selected.values()})
    by_source={source:metrics({k:v for k,v in selected.items() if v['meta']['source_kind']==source},pred,data['experiment']) for source in sources}
    return dict(type='board-diagnostic-replay',result='COMPUTED',dataset_sha256=digest,predictions_sha256=sha(prediction_path),
        dataset_id=data['dataset_id'],experiment=data['experiment'],predictor_id=prediction_data['predictor_id'],
        annotation_review='UNREVIEWED',real_validation_ready=False,scoring_validated=False,by_source=by_source,
        all_partition_counts=dict(Counter(v['split'] for v in all_rows.values())),coordinate_space=SPACE)


def main():
    parser=argparse.ArgumentParser(description=__doc__);parser.add_argument('--dataset',required=True);parser.add_argument('--predictions',required=True);parser.add_argument('--output',required=True)
    args=parser.parse_args();output=captures.project_path(args.output)
    require(not output.exists(),'Output already exists')
    try:report=evaluate(captures.project_path(args.dataset),captures.project_path(args.predictions))
    except (ValueError,TypeError,KeyError,AttributeError,OSError) as error:report=dict(type='board-diagnostic-replay',result='FAIL',error=str(error),real_validation_ready=False,scoring_validated=False)
    output.parent.mkdir(parents=True,exist_ok=True)
    with output.open('x',encoding='utf-8') as stream:json.dump(report,stream,indent=2,allow_nan=False)
    print(json.dumps(report,indent=2,allow_nan=False));return 0 if report['result']=='COMPUTED' else 1


if __name__=='__main__':raise SystemExit(main())
