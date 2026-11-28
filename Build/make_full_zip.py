"""Create a standalone full archive from an imported and verified package."""
from pathlib import Path
import hashlib, json, zipfile, sys
ROOT = Path(__file__).resolve().parents[1]
EXCLUDED = {'.venv', '.git', '__pycache__', '.pytest_cache', 'dist', 'Output', 'Control', 'payload', 'pyinstaller'}
def digest(f): return hashlib.file_digest(f, 'sha256').hexdigest()
def main():
    entries=json.loads((ROOT/'Evidence/originale-inventar.json').read_text(encoding='utf-8'))
    for e in entries:
        p=ROOT/'Originale'/e['group']/e['name']
        if not p.is_file() or p.stat().st_size != e['bytes']:
            raise SystemExit('Original fehlt oder Groesse falsch: '+str(p))
        with p.open('rb') as f:
            if digest(f)!=e['sha256']: raise SystemExit('SHA256 falsch: '+str(p))
    for p in (ROOT/'Docs/media/Szenenfilm.mp4',ROOT/'Docs/media/Wertungsflaeche_2mm.mp4',ROOT/'PROMPT-LOOP-CODEX.md'):
        if not p.is_file(): raise SystemExit('Fehlende Datei: '+str(p))
    for p in (ROOT/'Originale/Training').glob('*.zip'):
        with zipfile.ZipFile(p) as z:
            n=next(n for n in z.namelist() if n.lower().endswith('.mp4'))
            with z.open(n) as a,(ROOT/'Docs/media'/Path(n).name).open('rb') as b:
                if digest(a)!=digest(b): raise SystemExit('Video-Hash falsch: '+n)
    target=ROOT.parent/'DartVision-NEO-Ultimate-Gesamtpaket.zip'
    i=1
    while target.exists():
        target=ROOT.parent/f'DartVision-NEO-Ultimate-Gesamtpaket-{i}.zip';i+=1
    partial=target.with_suffix('.zip.partial')
    if partial.exists(): raise SystemExit('Unvollstaendiges Archiv existiert: '+str(partial))
    files=[p for p in ROOT.rglob('*') if p.is_file() and not p.is_symlink() and not any(n in EXCLUDED for n in p.relative_to(ROOT).parts)]
    with zipfile.ZipFile(partial,'x',allowZip64=True,compression=zipfile.ZIP_DEFLATED,compresslevel=3) as z:
        for p in sorted(files):
            z.write(p,p.relative_to(ROOT).as_posix(),compress_type=zipfile.ZIP_STORED if p.suffix.lower() in {'.zip','.mp4','.exe','.png','.jpg','.jfif','.docx'} else zipfile.ZIP_DEFLATED)
    with zipfile.ZipFile(partial) as z:
        if z.testzip() is not None: raise SystemExit('ZIP-CRC Fehler')
        for e in entries:
            with z.open('Originale/'+e['group']+'/'+e['name']) as f:
                if digest(f)!=e['sha256']: raise SystemExit('ZIP SHA256 Fehler: '+e['name'])
    partial.rename(target)
    with target.open('rb') as f: checksum=digest(f)
    target.with_suffix('.sha256.txt').write_text(checksum+'  '+target.name+'\n',encoding='utf-8')
    print(f'FERTIG: {target}\n{len(files)} Dateien, {len(entries)} Originale geprueft. SHA256: {checksum}')
if __name__=='__main__': main()
