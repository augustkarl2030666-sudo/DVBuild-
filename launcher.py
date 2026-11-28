"""Local Windows control center. No automatic network access or executable downloads."""
from pathlib import Path, PurePosixPath
import hashlib, json, os, shutil, subprocess, sys, tempfile, threading, zipfile
import tkinter as tk
from tkinter import ttk, messagebox
ROOT = Path(sys.executable).resolve().parent if getattr(sys,'frozen',False) else Path(__file__).resolve().parent
if not getattr(sys,'frozen',False): sys.path.insert(0,str(ROOT/'Trainer'))
from trainer.app import main as trainer_main
from trainer.gui import UI_SCALES, apply_ui_scale
WORK = Path.home()/'DartVision-NEO-Arbeitsdaten'

def sha(path):
    with path.open('rb') as f: return hashlib.file_digest(f,'sha256').hexdigest()

def checked_originals(root=ROOT):
    entries=json.loads((root/'Evidence'/'originale-inventar.json').read_text(encoding='utf-8'))
    results=[]
    for e in entries:
        p=root/'Originale'/e['group']/e['name']
        results.append((e['name'],p.is_file() and p.stat().st_size==e['bytes'] and sha(p)==e['sha256']))
    return results

def unpack(archive, target):
    if target.exists(): raise FileExistsError(f'Ziel existiert bereits: {target}')
    target.parent.mkdir(parents=True,exist_ok=True)
    temp=Path(tempfile.mkdtemp(prefix='.dartvision-',dir=target.parent))
    try:
        with zipfile.ZipFile(archive) as z:
            seen=set()
            for i in z.infolist():
                p=PurePosixPath(i.filename)
                if p.is_absolute() or not p.parts or any(x in ('.','..') or ':' in x or '\\' in x for x in p.parts) or (i.external_attr>>16)&0o170000==0o120000:
                    raise ValueError(f'Unsicherer Archivpfad: {i.filename}')
                k=str(p).casefold()
                if k in seen: raise ValueError(f'Doppelter Archivpfad: {p}')
                seen.add(k)
                out=temp.joinpath(*p.parts)
                if i.is_dir(): out.mkdir(parents=True,exist_ok=True)
                else:
                    out.parent.mkdir(parents=True,exist_ok=True)
                    with z.open(i) as a,out.open('xb') as b: shutil.copyfileobj(a,b)
        if target.exists(): raise FileExistsError(target)
        temp.rename(target)
    finally:
        if temp.exists(): shutil.rmtree(temp)
    return target

def start(path):
    if not path.exists(): raise FileNotFoundError(path)
    if sys.platform=='win32': os.startfile(str(path))
    else: subprocess.Popen(['xdg-open',str(path)])

class Center(tk.Tk):
    def __init__(self):
        super().__init__(); self.title('DartVision NEO Ultimate | Trainingszentrale'); self.geometry('1050x720'); self.minsize(820,600)
        self.configure(bg='#101922'); self.busy=False
        head=tk.Frame(self,bg='#101922'); head.pack(fill='x',padx=28,pady=18)
        tk.Label(head,text='DARTVISION  /  NEO ULTIMATE',fg='#58d8bc',bg='#101922',font=('Segoe UI',11,'bold')).pack(anchor='w')
        tk.Label(head,text='Trainings- und Entwicklungszentrale',fg='white',bg='#101922',font=('Segoe UI',24,'bold')).pack(anchor='w')
        tk.Label(head,text='Offline • Originale getrennt • Simulation ≠ reale Kameraerkennung',fg='#a8b8c8',bg='#101922',font=('Segoe UI',11)).pack(anchor='w')
        scale_row=tk.Frame(head,bg='#101922'); scale_row.pack(anchor='w',pady=(8,0))
        tk.Label(scale_row,text='Darstellung',fg='#a8b8c8',bg='#101922').pack(side='left')
        self.scale_choice=ttk.Combobox(scale_row,width=6,state='readonly',values=[str(v) for v in UI_SCALES])
        self.scale_choice.set('100'); self.scale_choice.pack(side='left',padx=8)
        self.scale_choice.bind('<<ComboboxSelected>>',lambda _e: apply_ui_scale(self,int(self.scale_choice.get())))
        apply_ui_scale(self,100)
        body=ttk.Notebook(self);body.pack(fill='both',expand=True,padx=28,pady=(0,12))
        def tab(name):
            f=ttk.Frame(body,padding=18);body.add(f,text=name);return f
        def action(f,title,detail,cmd):
            row=ttk.Frame(f,padding=(0,6));row.pack(fill='x');ttk.Button(row,text=title,width=34,command=lambda:self.safe(cmd)).pack(side='left');ttk.Label(row,text=detail,wraplength=550).pack(side='left',padx=12)
        f=tab('Start');action(f,'HTML-Anleitung öffnen','Klickbare Simulation und genaue Bedienung aller Trainer-Register.',lambda:start(ROOT/'Docs'/'START-HIER.html'))
        action(f,'Trainer öffnen','Kalibrierung, Match, Zieltraining, Datensatz, Cache.',self.trainer)
        action(f,'Field Lab starten','Mitgelieferte Original-EXE; Ausführung erst nach Bestätigung.',self.fieldlab)
        action(f,'Beispielfoto öffnen','Synthetische Referenzscheibe für die ersten Tests.',lambda:start(ROOT/'Trainer'/'samples'/'sample-board.png'))
        action(f,'Arbeitsdaten öffnen','Eigener Ordner für entpackte Archive; Originale bleiben unverändert.',self.work)
        f=tab('Videos & Android')
        for group in ('Training','Android'):
            for p in sorted((ROOT/'Originale'/group).glob('*.zip')):
                action(f,p.stem[:36],p.name,lambda p=p:self.archive(p))
        action(f,'Android-Status öffnen','Release-Gates: reale Kameratests und automatische Erkennung weiterhin offen.',lambda:start(ROOT/'Docs'/'Android-RELEASE_GATES.md'))
        f=tab('Nachweise & Quellen'); action(f,'Alle Originaldateien prüfen','SHA-256 und Dateigröße mit 23 archivierten Einträgen vergleichen.',self.verify)
        action(f,'Originale öffnen','Alle Dokumente, Bilder, ZIPs und Field Lab im Explorer.',lambda:start(ROOT/'Originale'))
        action(f,'Prüfbericht öffnen','Linux-Testergebnisse, Windows-Abnahme und Grenzen.',lambda:start(ROOT/'Docs'/'PRUEFBERICHT.txt'))
        action(f,'Android-Werkzeugliste öffnen','Liste der Skripte aus dem Quellarchiv. SDK wird nicht mitinstalliert.',lambda:start(ROOT/'Evidence'/'android-tools.txt'))
        self.status=tk.StringVar(value='Bereit. Beginne mit der HTML-Anleitung.');ttk.Label(self,textvariable=self.status,wraplength=980).pack(fill='x',padx=28,pady=(0,12))
    def safe(self,fn):
        try:fn()
        except Exception as e:messagebox.showerror('DartVision',str(e),parent=self)
    def background(self,fn,done):
        if self.busy: return messagebox.showinfo('DartVision','Ein Vorgang läuft bereits.',parent=self)
        self.busy=True; self.status.set('Vorgang läuft …')
        from queue import Queue
        q=Queue()
        def run():
            try:q.put((True,fn()))
            except Exception as e:q.put((False,str(e)))
        def poll():
            if q.empty():self.after(100,poll);return
            self.busy=False;ok,result=q.get();self.status.set('Fertig.' if ok else 'Fehler: '+result)
            if ok:self.safe(lambda:done(result))
            else:messagebox.showerror('DartVision',result,parent=self)
        threading.Thread(target=run,daemon=True).start();self.after(100,poll)
    def trainer(self):
        cmd=[sys.executable,'--trainer'] if getattr(sys,'frozen',False) else [sys.executable,str(ROOT/'launcher.py'),'--trainer']
        subprocess.Popen(cmd,cwd=ROOT)
    def fieldlab(self):
        p=ROOT/'Originale'/'FieldLab'/'DartVision-Field-Lab-1.1.0-portable.exe'
        if messagebox.askyesno('Originalprogramm starten','Field Lab ist eine separat mitgelieferte EXE. Sie wurde hier nicht ausgeführt oder sicherheitszertifiziert. Jetzt starten?',parent=self):start(p)
    def work(self):WORK.mkdir(exist_ok=True);start(WORK)
    def archive(self,p):
        target=WORK/p.stem
        if target.exists():start(target);return
        if not messagebox.askyesno('Archiv entpacken',f'{p.name}\n\nNach {target} entpacken? Original bleibt unverändert.',parent=self):return
        self.background(lambda:unpack(p,target),start)
    def verify(self):
        def done(r):
            bad=[n for n,ok in r if not ok];messagebox.showinfo('Integritätsprüfung',f'{len(r)-len(bad)}/{len(r)} Originale stimmen überein.\n'+('\n'.join(bad) if bad else 'Alle SHA-256 stimmen.'),parent=self)
        self.background(checked_originals,done)

if __name__=='__main__':
    if '--trainer' in sys.argv:
        sys.argv.remove('--trainer');raise SystemExit(trainer_main())
    elif '--verify' in sys.argv:
        r=checked_originals();print(f'{sum(ok for _,ok in r)}/{len(r)} Originale OK');raise SystemExit(0 if all(ok for _,ok in r) else 1)
    else:Center().mainloop()
