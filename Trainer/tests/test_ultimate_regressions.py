from types import SimpleNamespace
from trainer.board import BoardModel, Calibration
from trainer.cache import OfflineCache
from trainer.gui import TrainerApp
from trainer.scoring import Throw, create_game
from trainer.simulation import aim_point
from trainer.render import render_board

def test_rotated_calibration_roundtrip_and_sector():
    c=Calibration(500,400,2,-23)
    p=c.to_image_px(0,-103)
    assert p[0]<500
    assert BoardModel().score_at(*c.to_board_mm(*p)) == ('T',60)

def test_display_scale_click_mapping():
    canvas=object()
    obj=SimpleNamespace(display_scales={canvas:(.5,.25,400,200)})
    assert TrainerApp._canvas_point(obj,canvas,SimpleNamespace(x=100,y=50)) == (200,200)
    assert TrainerApp._canvas_point(obj,canvas,SimpleNamespace(x=400,y=50)) is None

def test_outer_bull_not_double_out_and_restore_whole_turn():
    g=create_game('501',['A'],{'target':45})
    g.throw(Throw('1',20)); e=g.throw(Throw('B',25))
    assert e.busted and g.players[0].score==45 and not g.finished

def test_inner_bull_double_out():
    g=create_game('501',['A'],{'target':50})
    assert g.throw(Throw('B',50)).won

def test_wrong_single_checkout_restores_turn():
    g=create_game('501',['A'],{'target':40})
    g.throw(Throw('1',20)); e=g.throw(Throw('1',20))
    assert e.busted and g.players[0].score==40

def test_outer_bull_aim():
    b=BoardModel(); assert b.score_at(*aim_point(b,'B',25))==('B',25)

def test_cache_same_name_different_bytes(tmp_path):
    c=OfflineCache(tmp_path); a=c.put_bytes('calibration',b'a','calibration.json'); b=c.put_bytes('calibration',b'b','calibration.json')
    assert a.path!=b.path and c.verify()=={'ok':2,'bad':0,'missing':0}

def test_render_opaque_scoring_fields():
    b=BoardModel(); im=render_board(b,800); s=400*.84/b.r_board_edge
    for r in (30,103,130,166):
        assert im.getpixel((400,round(400-r*s)))[3]==255
