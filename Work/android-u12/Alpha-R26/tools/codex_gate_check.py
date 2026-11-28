#!/usr/bin/env python3
"""Lokaler Gate-Auditor: nie einen unbelegten PASS akzeptieren."""
from pathlib import Path
import json, hashlib, sys
root=Path(__file__).resolve().parent.parent
p=root/'tracking'/'ZIELE_STATUS.json'
data=json.loads(p.read_text(encoding='utf-8'))
allowed={'OPEN','ACTIVE','BLOCKED','FAIL','PASS','N/A'}
ids=set(); errors=[]; counts={x:0 for x in allowed}
for row in data['gates']:
 gid=row.get('id',''); state=row.get('status','')
 if gid in ids: errors.append(f'DUPLICATE-ID: {gid}')
 ids.add(gid)
 if state not in allowed: errors.append(f'{gid}: ungueltiger Status {state}'); continue
 counts[state]+=1
 if state in {'PASS','N/A'}:
  rel=row.get('evidence_path','')
  if not rel: errors.append(f'{gid}: {state} ohne evidence_path'); continue
  target=(root/rel).resolve()
  if not target.is_relative_to(root.resolve()) or not target.is_file(): errors.append(f'{gid}: ungültiger/fehlender evidence_path {rel}');continue
  if target.stat().st_size<20: errors.append(f'{gid}: Evidenzdatei zu klein');continue
  expected=row.get('evidence_sha256','').strip().lower()
  evidence=target.read_bytes()
  actual=hashlib.sha256(evidence).hexdigest()
  if not expected or expected!=actual: errors.append(f'{gid}: SHA256 für Evidenz fehlt/falsch')
  if not row.get('last_checked',''): errors.append(f'{gid}: last_checked fehlt')
  if not row.get('notes','').strip(): errors.append(f'{gid}: Nachweis in notes fehlt')
  if state=='N/A':
   try:
    decision=json.loads(evidence)
   except ValueError:
    decision=None
   if (not isinstance(decision,dict) or decision.get('type')!='scope-change' or decision.get('authorized_by')!='user'
       or not isinstance(decision.get('gate_ids'),list) or gid not in decision['gate_ids']
       or any(not isinstance(decision.get(key),str) or not decision[key].strip()
              for key in ('recorded_at_local','user_instruction','decision'))):
    errors.append(f'{gid}: N/A ohne ausdrücklich freigegebenen Scope-Änderungsnachweis nicht erlaubt')
def current_build_chain():
 # Historical receipts remain valid historical evidence, not current release proof.
 rows={row.get('id'):row for row in data['gates']}
 def local_file(rel):
  if not isinstance(rel,str) or not rel or Path(rel).is_absolute():raise ValueError('ungueltiger lokaler Pfad')
  path=(root/rel).resolve()
  if not path.is_relative_to(root.resolve()) or not path.is_file():raise ValueError('Datei fehlt oder liegt ausserhalb des Projekts: '+rel)
  return path
 def digest(path):return hashlib.sha256(path.read_bytes()).hexdigest()
 def receipt(gid):
  row=rows.get(gid,{})
  if row.get('status')!='PASS':raise ValueError(gid+' muss PASS sein')
  path=local_file(row.get('evidence_path'))
  obj=json.loads(path.read_text(encoding='utf-8'))
  if not isinstance(obj,dict):raise ValueError(gid+' erwartet JSON-Beleg')
  return path,obj
 try:
  bp,b=receipt('G01');jp,j=receipt('G02');ep,e=receipt('G03')
  if bp!=jp:raise ValueError('G01/G02 muessen denselben aktuellen Build-Beleg verwenden')
  if b.get('type')!='build' or b.get('result')!='PASS' or type(b.get('gradle_exit_code')) is not int or b['gradle_exit_code']!=0:
   raise ValueError('kein erfolgreicher Build-Beleg')
  counts=b.get('engine_junit',{})
  if not isinstance(counts,dict) or any(type(counts.get(k)) is not int for k in ('tests','failures','errors','skipped')) or counts['tests']<=0 or any(counts[k]!=0 for k in ('failures','errors','skipped')):
   raise ValueError('unvollstaendiger JVM-Nachweis')
  names=('build.gradle.kts','settings.gradle.kts','gradle.properties','app/build.gradle.kts','engine/build.gradle.kts','tools/opencv.lock.properties','tools/prepare_opencv.py','tools/opencv-notices.lock.json','.gitattributes')
  sources={name:digest(local_file(name)) for name in names}
  for folder in ('app/src','engine/src'):
   directory=root/folder
   if not directory.is_dir():raise ValueError('Quellordner fehlt: '+folder)
   paths=[p for p in directory.rglob('*') if p.is_file()]
   if not paths:raise ValueError('Quellordner leer: '+folder)
   for path in paths:
    key=path.relative_to(root).as_posix();sources[key]=digest(local_file(key))
  if b.get('sources_sha256')!=sources:raise ValueError('Build-Quellhashes stimmen nicht exakt mit aktuellem Kandidaten ueberein')
  for artifact in ('apk','test_apk'):
   if digest(local_file(b.get(artifact)))!=b.get(artifact+'_sha256'):raise ValueError('Artefakthash stimmt nicht: '+artifact)
  if (e.get('type')!='android-emulator' or e.get('result')!='PASS' or type(e.get('tests')) is not int or e['tests']<=0 or
      local_file(e.get('build_receipt'))!=bp or any(e.get(k)!=b.get(k) for k in ('apk_sha256','test_apk_sha256'))):
   raise ValueError('Emulator-Beleg passt nicht zum aktuellen Build/APK-Paar')
 except (OSError,ValueError,TypeError,KeyError) as exc:
  errors.append('Aktuelle Build-/JVM-/Emulator-Kette fehlt: '+str(exc))

print('DARTVISION NEO | GATE AUDIT | RELEASE:',data.get('market_release','UNBEKANNT'))
for s in ['PASS','ACTIVE','OPEN','BLOCKED','FAIL','N/A']:print(f'{s:8s}: {counts.get(s,0)}')
if data.get('market_release','ROT')!='ROT':
 expected_ids={f'G{i:02d}' for i in range(25)}
 if ids!=expected_ids:
  errors.append('Release verlangt alle Original-Gates G00-G24; fehlend: '+', '.join(sorted(expected_ids-ids))+'; unerwartet: '+', '.join(sorted(ids-expected_ids)))
 if not errors and not any(counts[s] for s in ('OPEN','ACTIVE','FAIL','BLOCKED')):
  current_build_chain()
 if any(counts[s] for s in ('OPEN','ACTIVE','FAIL','BLOCKED')) or errors:
  errors.append('Release darf mit offenen/aktiven/fehlgeschlagenen Gates nicht GRUEN sein')
if errors:
 print('AUDIT FAILED:')
 for e in errors:print(' -',e)
 sys.exit(1)
print('AUDIT OK: PASS und N/A sind mit Belegen verknüpft. Release-Status siehe oben.')
