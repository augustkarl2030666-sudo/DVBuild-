"""Prepare clean payload for Inno Setup; verify all original files before build."""
from pathlib import Path
import hashlib,json,shutil,sys,zipfile
ROOT=Path(__file__).resolve().parents[1]

def sha(p):
    with p.open('rb') as f:return hashlib.file_digest(f,'sha256').hexdigest()

def main():
    entries=json.loads((ROOT/'Evidence/originale-inventar.json').read_text(encoding='utf-8'))
    for e in entries:
        p=ROOT/'Originale'/e['group']/e['name']
        if not p.exists() or p.stat().st_size!=e['bytes'] or sha(p)!=e['sha256']:
            raise SystemExit(f'Original fehlt oder ist verändert: {p}\nGesamt-ZIP vollständig in einen Ordner entpacken.')
    print(f'{len(entries)}/{len(entries)} Originale SHA-256 verifiziert')
    if '--verify-only' in sys.argv:return
    exe=ROOT/'dist/DartVision-NEO-Ultimate/DartVision-NEO-Ultimate.exe'
    if not exe.is_file():raise SystemExit('PyInstaller Windows-EXE fehlt.')
    stage=ROOT/'Build/payload'
    if stage.exists():shutil.rmtree(stage)
    shutil.copytree(exe.parent,stage)
    for folder in ('Originale','Docs','Evidence','Trainer'):
        shutil.copytree(ROOT/folder,stage/folder,ignore=shutil.ignore_patterns('__pycache__','.pytest_cache','.venv','build','dist'))
    shutil.copy2(ROOT/'launcher.py',stage/'launcher.py')
    shutil.copy2(ROOT/'PROMPT-LOOP-CODEX.md',stage/'PROMPT-LOOP-CODEX.md')
    print('Inno-Setup-Payload fertig:',stage)
if __name__=='__main__':main()
