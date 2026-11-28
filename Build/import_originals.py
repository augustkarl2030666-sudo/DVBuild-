"""Reassemble omitted original files from the user's existing downloads."""
from pathlib import Path
import hashlib, json, shutil, sys, zipfile, os
ROOT=Path(__file__).resolve().parents[1]

def sha(p):
    with p.open('rb') as f: return hashlib.file_digest(f,'sha256').hexdigest()

def main():
    default=Path.home()/'Downloads'
    given=sys.argv[1:] or [str(default)]
    dirs=[Path(p.strip('"')).expanduser() for p in given]
    entries=json.loads((ROOT/'Evidence/originale-inventar.json').read_text(encoding='utf-8'))
    missing=[]
    for e in entries:
        dest=ROOT/'Originale'/e['group']/e['name']
        def valid(p): return p.is_file() and p.stat().st_size==e['bytes'] and sha(p)==e['sha256']
        if valid(dest): continue
        found=None
        for folder in dirs:
            if not folder.is_dir(): continue
            for p in folder.rglob(e['name']):
                if valid(p): found=p;break
            if found: break
        if not found: missing.append(e['name']);continue
        dest.parent.mkdir(parents=True,exist_ok=True)
        tmp=dest.with_name(dest.name+'.tmp');shutil.copyfile(found,tmp)
        if not valid(tmp):
            tmp.unlink();raise RuntimeError('Kopie fehlerhaft: '+e['name'])
        os.replace(tmp,dest);print('Importiert:',e['name'])
    if missing:
        print('\nFehlende oder nicht identische Originaldateien:')
        for n in missing: print(' -',n)
        print('Originale herunterladen bzw. in einen gemeinsamen Ordner legen und erneut starten.')
        return 1
    for archive,member,name in [
      ('DartVision-NEO-Training-02-Szenenfilm.zip','DartVision-NEO-Training/Szenenfilm.mp4','Szenenfilm.mp4'),
      ('DartVision-NEO-Training-Raster-Wertungsflaeche_2mm.zip','DartVision-NEO-Training/Raster/Wertungsflaeche_2mm.mp4','Wertungsflaeche_2mm.mp4')]:
        dest=ROOT/'Docs/media'/name;dest.parent.mkdir(parents=True,exist_ok=True)
        tmp=dest.with_name(dest.name+'.tmp')
        with zipfile.ZipFile(ROOT/'Originale/Training'/archive) as z, z.open(member) as src, tmp.open('wb') as out: shutil.copyfileobj(src,out)
        os.replace(tmp,dest);print('Video bereit:',name)
    print(f'{len(entries)}/{len(entries)} Originale verifiziert. Bereit fuer BUILD-UND-SETUP.bat')
    return 0
if __name__=='__main__': sys.exit(main())
