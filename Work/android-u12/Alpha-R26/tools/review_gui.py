"""Offline R08 review GUI. No teacher labels, scoring, or training authorization."""
import argparse
import json
import os
import tempfile
import time
from pathlib import Path
from video_label_review import (ROOT, STATES, PROTECTED, need, token, bound,
                                verify, append, validate_submission, canon, sha)

class ReviewSession:
    def __init__(self, root, directory, plan_hash, head, reviewer):
        self.root=Path(root).resolve()
        need(not any(p.lower() in PROTECTED for p in self.root.parts),'Protected root')
        need(token(reviewer),'Use a pseudonymous reviewer ID')
        self.folder,self.plan,actual,self.revision=verify(self.root,directory,plan_hash)
        need(head==actual,'Externally recorded head mismatch')
        self.directory=directory; self.plan_hash=plan_hash; self.head=head; self.reviewer=reviewer
        self.items=self.plan['candidates']; self.labels={}; self.index=0; self.points=[]
        self.started=time.monotonic(); self.saved=False
        need(bool(self.items),'No optical candidates to review; uncertain intervals remain in plan')
    def item(self): return self.items[self.index]
    def frame(self, side):
        need(side in ('before','after'),'Invalid frame side')
        h=self.item()[side]['sha256']; w=self.plan['width']; height=self.plan['height']
        header=f'P5\n{w} {height}\n255\n'.encode()
        _,raw=bound(self.folder,'blobs/'+h,h,len(header)+w*height)
        need(raw.startswith(header) and len(raw)==len(header)+w*height,'Invalid PGM dimensions')
        return raw
    def click(self,x,y,zoom):
        need(not self.saved and type(zoom) is int and zoom in (1,2,4),'Invalid zoom/session')
        need(type(x) is int and type(y) is int and 0<=x<self.plan['width']*zoom and 0<=y<self.plan['height']*zoom,'Click outside image')
        point=[x//zoom,y//zoom];need(point not in self.points and len(self.points)<3,'Duplicate or fourth point')
        self.points.append(point)
    def navigate(self,index):
        need(not self.saved and type(index) is int and 0<=index<len(self.items),'Invalid navigation')
        self.index=index; self.points=[]; self.started=time.monotonic()
    def decide(self,state):
        need(not self.saved and state in STATES,'Invalid decision')
        need((1<=len(self.points)<=3) if state=='VISIBLE_CONTACT' else not self.points,'Clear points for non-visible state')
        ms=min(86400000,max(0,round((time.monotonic()-self.started)*1000)))
        self.labels[self.item()['id']]=dict(id=self.item()['id'],state=state,points_xy=[p[:] for p in self.points],review_ms=ms)
        self.points=[]
    def save(self):
        need(not self.saved,'Already saved; reopen with new head for correction')
        doc=dict(schema=1,kind='video-label-review-submission',plan_sha256=self.plan_hash,parent_sha256=self.head,reviewer_id=self.reviewer,annotation_origin='synthetic-fixture' if self.plan['metadata']['source_kind']=='synthetic-test' else 'human-observation',labels=[self.labels[i['id']] for i in self.items if i['id'] in self.labels])
        validate_submission(self.plan,self.plan_hash,doc,self.head)
        data=canon(doc)
        # Temporary submission in root, removed even if the existing CAS rejects it.
        fd,name=tempfile.mkstemp(prefix='.review-gui-',suffix='.json',dir=self.root)
        try:
            with os.fdopen(fd,'wb') as f: f.write(data); f.flush(); os.fsync(f.fileno())
            result=append(self.root,self.directory,self.plan_hash,self.head,Path(name).relative_to(self.root).as_posix(),sha(data))
        finally: Path(name).unlink(missing_ok=True)
        self.saved=True; return result

class ReviewWindow:
    def __init__(self,window,session):
        import tkinter as tk
        from tkinter import ttk,messagebox
        self.tk=tk; self.messagebox=messagebox; self.window=window;self.s=session;self.zoom=1;self.images=[];self.canvases=[];self.ready=False
        window.title('DartVision NEO – lokale Review (kein Training)');window.geometry('1100x740')
        self.status=tk.StringVar(); ttk.Label(window,textvariable=self.status,wraplength=1050).pack(fill='x',padx=8,pady=6)
        content=ttk.Frame(window);content.pack(fill='both',expand=True)
        for side,title in [('before','Vorher'),('after','Nachher – Kontaktpunkt anklicken')]:
            panel=ttk.Frame(content);panel.pack(side='left',fill='both',expand=True)
            ttk.Label(panel,text=title).pack(); grid=ttk.Frame(panel);grid.pack(fill='both',expand=True)
            canvas=tk.Canvas(grid,background='#222',width=500,height=400,highlightthickness=0);canvas.grid(row=0,column=0,sticky='nsew')
            y=ttk.Scrollbar(grid,orient='vertical',command=canvas.yview);y.grid(row=0,column=1,sticky='ns')
            x=ttk.Scrollbar(grid,orient='horizontal',command=canvas.xview);x.grid(row=1,column=0,sticky='ew')
            canvas.configure(xscrollcommand=x.set,yscrollcommand=y.set);grid.rowconfigure(0,weight=1);grid.columnconfigure(0,weight=1)
            if side=='after':canvas.bind('<Button-1>',self.on_click)
            self.canvases.append(canvas)
        controls=ttk.Frame(window);controls.pack(fill='x',padx=8,pady=4)
        for label,fn in [('Zurück',lambda:self.move(-1)),('Weiter',lambda:self.move(1)),('1:1',lambda:self.scale(1)),('2×',lambda:self.scale(2)),('4×',lambda:self.scale(4)),('Punkte löschen (K)',self.clear),('Speichern',self.commit)]:ttk.Button(controls,text=label,command=fn).pack(side='left',padx=2)
        decisions=ttk.Frame(window);decisions.pack(fill='x',padx=8,pady=4)
        labels=[('A: Kontakt','VISIBLE_CONTACT'),('R: Nicht beurteilbar','UNASSESSABLE'),('Kein Kontakt','NO_NEW_CONTACT'),('Verdeckt','OCCLUDED_CONTACT'),('Außer Bild','OUTSIDE_FRAME'),('Fehlwurf','MISS'),('Abpraller','BOUNCE'),('Entnahme','REMOVAL')]
        for i,(label,state) in enumerate(labels):ttk.Button(decisions,text=label,command=lambda v=state:self.decide(v)).grid(row=i//4,column=i%4,sticky='ew',padx=2,pady=2)
        for key,fn in [('a',lambda:self.decide('VISIBLE_CONTACT')),('r',lambda:self.decide('UNASSESSABLE')),('k',self.clear),('Left',lambda:self.move(-1)),('Right',lambda:self.move(1))]:window.bind('<'+key+'>',lambda _e,f=fn:f())
        window.protocol('WM_DELETE_WINDOW',self.close);self.render()
    def guarded(self,fn):
        try: return fn()
        except (ValueError,OSError,RuntimeError,self.tk.TclError) as e:self.messagebox.showerror('Review gesperrt',str(e),parent=self.window)
    def render(self):
        # No fit-to-window interpolation. Integer magnification preserves pixel identity.
        self.ready=False;self.images=[]
        for canvas in self.canvases:canvas.delete('all')
        for side,canvas in zip(('before','after'),self.canvases):
            image=self.tk.PhotoImage(data=self.s.frame(side),format='PPM')
            if self.zoom!=1:image=image.zoom(self.zoom,self.zoom)
            self.images.append(image);canvas.delete('all');canvas.create_image(0,0,image=image,anchor='nw');canvas.configure(scrollregion=(0,0,image.width(),image.height()))
        self.draw_points();self.update_status();self.ready=True
    def draw_points(self):
        c=self.canvases[1];c.delete('points')
        for x,y in self.s.points:
            x=(x+.5)*self.zoom;y=(y+.5)*self.zoom;c.create_oval(x-5,y-5,x+5,y+5,outline='red',width=2,tags='points')
    def update_status(self):
        i=self.s.item();label=self.s.labels.get(i['id'],{}).get('state','OFFEN')
        self.status.set(f'{self.s.index+1}/{len(self.s.items)}  |  {i["id"]}  |  PTS {i["change_pts_us"]} µs  |  {label}  |  {len(self.s.labels)} geprüft  |  {self.zoom}×  |  {len(self.s.plan["uncertain_intervals"])} ungewisse Intervalle separat – kein Training')
    def on_click(self,event):
        def action():
            need(self.ready,'No verified image display');c=self.canvases[1];self.s.click(int(c.canvasx(event.x)),int(c.canvasy(event.y)),self.zoom);self.draw_points();self.update_status()
        self.guarded(action)
    def scale(self,zoom):
        def action():
            need(self.s.plan['width']*self.s.plan['height']*zoom*zoom<=24000000,'Zoom exceeds pixel budget');self.zoom=zoom;self.render()
        self.guarded(action)
    def clear(self):self.s.points=[];self.draw_points();self.update_status()
    def move(self,delta):
        def action():
            if self.s.points:need(self.messagebox.askyesno('Nicht bestätigte Punkte','Punkte verwerfen?',parent=self.window),'Navigation abgebrochen')
            self.s.navigate(self.s.index+delta);self.render()
        self.guarded(action)
    def decide(self,state):
        def action():
            need(self.ready,'No verified image display');self.s.decide(state)
            if self.s.index+1<len(self.s.items):self.s.navigate(self.s.index+1);self.render()
            else:self.draw_points();self.update_status()
        self.guarded(action)
    def commit(self):
        def action():
            need(self.ready,'No verified image display');need(not self.s.points,'Unbestätigte Punkte vorhanden')
            if not self.messagebox.askyesno('Revision speichern','Vollständige Review-Revision lokal speichern?',parent=self.window):return
            result=self.s.save();print(json.dumps(result),flush=True);self.messagebox.showinfo('Revision gespeichert','Extern sichern: '+result['head_sha256'],parent=self.window);self.window.destroy()
        self.guarded(action)
    def close(self):
        if self.s.saved or not (self.s.labels or self.s.points) or self.messagebox.askyesno('Review schließen','Ungespeicherte Review verwerfen?',parent=self.window):self.window.destroy()

def main():
    p=argparse.ArgumentParser(description=__doc__);p.add_argument('--root',default=str(ROOT));p.add_argument('--directory',required=True);p.add_argument('--plan-sha256',required=True);p.add_argument('--head-sha256',required=True);p.add_argument('--reviewer',required=True);a=p.parse_args()
    s=ReviewSession(a.root,a.directory,a.plan_sha256,None if a.head_sha256=='NONE' else a.head_sha256,a.reviewer)
    import tkinter as tk
    window=tk.Tk();ReviewWindow(window,s);window.mainloop()
if __name__=='__main__':main()
