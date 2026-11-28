import sys,zipfile
from pathlib import Path
import pytest
sys.path.insert(0,str(Path(__file__).resolve().parents[1]))
from launcher import unpack,checked_originals

def test_unpack_and_no_overwrite(tmp_path):
    a=tmp_path/'a.zip';d=tmp_path/'out'
    with zipfile.ZipFile(a,'w') as z:z.writestr('abc/a.txt','DartVision')
    unpack(a,d);assert (d/'abc/a.txt').read_text()=='DartVision'
    with pytest.raises(FileExistsError):unpack(a,d)
@pytest.mark.parametrize('bad',['../escape.txt','/escape.txt','C:/escape.txt','a\\..\\escape.txt'])
def test_bad_paths(tmp_path,bad):
    a=tmp_path/'a.zip';d=tmp_path/'out'
    with zipfile.ZipFile(a,'w') as z:z.writestr(bad,'bad')
    with pytest.raises(ValueError):unpack(a,d)
    assert not d.exists()

def test_originals():
    results=checked_originals();assert len(results)==23;assert all(ok for _,ok in results)

def test_game_scenes():
    import json,hashlib
    root=Path(__file__).resolve().parents[1]
    text=(root/'Docs/game-scenes.js').read_text(encoding='utf-8').strip()
    scenes=json.loads(text.removeprefix('window.GAME_SCENES=').removesuffix(';'))
    assert len(scenes)==17 and len({s['mode'] for s in scenes})==17
    for s in scenes:
        steps=s['steps']; assert steps[0]['event']=='start' and (steps[-1]['winner'] is not None or steps[-1]['drawn'])
        for step in steps:
            assert all(p['score']>=0 for p in step['players'])
            assert 0<=step['active']<len(step['players'])
    p=next((root/'Originale/Android').glob('*Projektstand*'))
    with zipfile.ZipFile(p) as z:
        n=next(n for n in z.namelist() if n.endswith('DartsCore.kt'))
        assert z.read(n)==(root/'Build/scenes/DartsCore.kt').read_bytes()

def test_build_script_pins_python_and_refreshes_stale_venv():
    text = (Path(__file__).resolve().parents[1] / "BUILD-UND-SETUP.bat").read_text(encoding="utf-8")
    assert "py -3.12" in text and "py -3.13" in text
    assert "(3,12)<=sys.version_info[:2]<=(3,13)" in text
    assert "wird neu erzeugt" in text
    assert 'if /I "%DV_BUILD_ONLY%"=="1" goto :done' in text
    assert "Inno Setup 6" in text


def test_original_video_bytes():
    import hashlib
    root=Path(__file__).resolve().parents[1]
    for p in (root/'Originale/Training').glob('*.zip'):
        with zipfile.ZipFile(p) as z:
            n=z.namelist()[0]
            with z.open(n) as a,(root/'Docs/media'/Path(n).name).open('rb') as b:
                assert hashlib.file_digest(a,'sha256').digest()==hashlib.file_digest(b,'sha256').digest()
