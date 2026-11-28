"""Schema-2 development contact evaluator; never authorizes an Android score."""
from collections import Counter
from math import dist,isfinite
import re
from board_replay import token

HEX=re.compile(r'[0-9a-f]{64}')
TRUTH={'VISIBLE_CONTACT','NO_NEW_CONTACT','OCCLUDED_CONTACT','OUTSIDE_FRAME','UNASSESSABLE'}
PRED={'FOUND','NO_CONTACT','UNCERTAIN'}

def match_points(truth,predictions,tolerance):
    """Maximum cardinality then minimum distance; stable index tie-break. Bounded 3 x 16."""
    if len(truth)>3 or len(predictions)>16 or not isfinite(tolerance) or tolerance<=0: raise ValueError('Invalid matching bounds')
    distances=[[dist(a,b) for b in predictions] for a in truth]
    best=None; chosen=[]
    def visit(i,used,pairs,total):
        nonlocal best,chosen
        if i==len(truth):
            key=(-len(pairs),total,tuple(pairs))
            if best is None or key<best:best=key; chosen=list(pairs)
            return
        visit(i+1,used,pairs,total)
        for j,d in enumerate(distances[i]):
            if j not in used and d<=tolerance:visit(i+1,used|{j},pairs+[(i,j)],total+d)
    visit(0,set(),[],0.)
    return [dict(truth_index=i,prediction_index=j,distance_px=distances[i][j]) for i,j in chosen]

def _validate_rows(rows,ids,states,positive,crop,max_points):
    if not isinstance(rows,list) or len(rows)>len(ids):raise ValueError('Invalid row count')
    result={}
    for row in rows:
        if not isinstance(row,dict) or set(row)!= {'id','state','points_xy'}:raise ValueError('Invalid row schema')
        i,state,points=row['id'],row['state'],row['points_xy']
        if type(i) is not int or i not in ids or i in result or state not in states:raise ValueError('Invalid event identity or state')
        if not isinstance(points,list) or (state==positive and not 1<=len(points)<=max_points) or (state!=positive and points):raise ValueError('Invalid contact count')
        for p in points:
            if not isinstance(p,list) or len(p)!=2 or any(type(x) not in (int,float) or not isfinite(x) for x in p):raise ValueError('Invalid contact pixel')
            if not crop['left']<=p[0]<crop['right'] or not crop['top']<=p[1]<crop['bottom']:raise ValueError('Point outside analysis crop')
        if positive=='VISIBLE_CONTACT' and len({tuple(p) for p in points})!=len(points):raise ValueError('Duplicate reference contact')
        result[i]=row
    return result

def evaluate_multi(plan,plan_hash,labels,predictions):
    for obj,kind in ((labels,'labels'),(predictions,'predictions')):
        if type(obj.get('schema')) is not int or obj['schema']!=2 or obj.get('kind')!='dart-contact-review-'+kind or obj.get('plan_sha256')!=plan_hash:raise ValueError('Schema or plan checksum mismatch')
    origin='synthetic-fixture' if plan['source_kind']=='synthetic-test' else 'human-observation'
    if labels.get('annotation_origin')!=origin or not token(labels.get('reviewer_id')):raise ValueError('Independent reference declaration required')
    if not token(predictions.get('predictor_id')) or not isinstance(predictions.get('model_sha256'),str) or not HEX.fullmatch(predictions['model_sha256']):raise ValueError('Missing predictor or model digest')
    ids={r['id'] for r in plan['transitions']}; crop=plan['view']['crop']; tolerance=plan['max_error_px']
    if type(tolerance) not in (int,float) or not isfinite(tolerance) or tolerance<=0:raise ValueError('Invalid pixel tolerance')
    truth=_validate_rows(labels['labels'],ids,TRUTH,'VISIBLE_CONTACT',crop,3)
    if set(truth)!=ids:raise ValueError('All reference events required')
    pred=_validate_rows(predictions['predictions'],ids,PRED,'FOUND',crop,16)
    c=Counter({k:0 for k in ('events','visible_points','matched_visible','unmatched_visible','unmatched_predictions_on_visible','negative_events','false_alarm_points_on_negative','unknown_events','unverified_points_on_unknown','missing_prediction_events','correct_negative_events')}); details=[]
    for i in sorted(ids):
        a=truth[i]; b=pred.get(i); points=b['points_xy'] if b else []; state=a['state']; c['events']+=1; c['missing_prediction_events']+=b is None
        row=dict(id=i,truth_state=state,prediction_state=b['state'] if b else 'MISSING',predicted_points=len(points))
        if state=='VISIBLE_CONTACT':
            m=match_points(a['points_xy'],points,tolerance); n=len(a['points_xy']); c['visible_points']+=n; c['matched_visible']+=len(m); c['unmatched_visible']+=n-len(m); c['unmatched_predictions_on_visible']+=len(points)-len(m); row['matches']=m
        elif state=='NO_NEW_CONTACT':
            c['negative_events']+=1; c['false_alarm_points_on_negative']+=len(points); c['correct_negative_events']+=b is not None and b['state']=='NO_CONTACT'
        else:
            c['unknown_events']+=1;c['unverified_points_on_unknown']+=len(points)
        details.append(row)
    eligible = [row for row in details if row['truth_state'] in ('VISIBLE_CONTACT', 'NO_NEW_CONTACT')]
    decisive = sum(row['prediction_state'] in ('FOUND', 'NO_CONTACT') for row in eligible)
    coverage = dict(eligible_events=len(eligible), decisive_events=decisive,
                    uncertain_events=sum(row['prediction_state'] == 'UNCERTAIN' for row in eligible),
                    missing_events=sum(row['prediction_state'] == 'MISSING' for row in eligible),
                    decisive_fraction=decisive / len(eligible) if eligible else None)
    return dict(schema=2,kind='dart-contact-review-evaluation',result='COMPUTED',plan_sha256=plan_hash,predictor_id=predictions['predictor_id'],model_sha256=predictions['model_sha256'],model_bytes_verified=False,declared_annotation_origin=origin,unit='px',max_error_px=tolerance,counts=dict(c),decision_coverage=coverage,events=details,physical_validation_proof=False,scoring_validated=False)
