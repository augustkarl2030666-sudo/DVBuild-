"""Synthetic graphical smoke under a real display (Linux Xvfb or local desktop)."""
import json
import tkinter as tk
from test_video_label_review_recovery import LabelReviewTests
from review_gui import ReviewSession,ReviewWindow
from video_label_review import verify,parse

def main():
    fixture=LabelReviewTests();fixture.setUp();window=None
    try:
        fixture.initialize();s=ReviewSession(fixture.r,'review',fixture.plan,None,'gui-fixture');window=tk.Tk();ui=ReviewWindow(window,s);window.update()
        # No simulated human consent: all data synthetic, no GUI modal bypass in production.
        errors=[];ui.messagebox.showerror=lambda *a,**k:errors.append(a)
        ui.messagebox.askyesno=lambda *a,**k:True;ui.messagebox.showinfo=lambda *a,**k:None
        assert ui.images[0].width()==4 and ui.images[1].height()==4
        ui.scale(4);window.update();assert ui.images[1].width()==16
        ui.canvases[1].event_generate('<Button-1>',x=7,y=11);window.update();assert s.points==[[1,2]],s.points
        assert len(ui.canvases[1].find_withtag('points'))==1
        window.focus_force();window.update();window.event_generate('<KeyPress-a>');window.update()
        assert s.labels[s.item()['id']]['points_xy']==[[1,2]],s.labels
        # A failed rerender must not permit further decisions on stale pixels.
        original=s.frame; s.frame=lambda side: (_ for _ in ()).throw(ValueError('fixture image unavailable'))
        ui.scale(2);assert not ui.ready;ui.decide('MISS');assert len(errors)==2
        assert s.labels[s.item()['id']]['state']=='VISIBLE_CONTACT'
        s.frame=original;ui.scale(4);assert ui.ready;errors.clear()
        ui.commit();window=None
        folder,_,head,n=verify(fixture.r,'review',fixture.plan);assert n==1 and not errors
        doc=parse(next((folder/'revisions').iterdir()).read_bytes());assert doc['annotation_origin']=='synthetic-fixture'
        print(json.dumps(dict(status='GUI_SYNTHETIC_SMOKE_PASS',review_head=head,original_pixel=[1,2],zoom=4,keyboard=True,training_permitted=False)))
    finally:
        if window is not None:window.destroy()
        fixture.doCleanups()
if __name__=='__main__':main()
