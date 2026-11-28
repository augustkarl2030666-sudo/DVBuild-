from pathlib import Path
from playwright.sync_api import sync_playwright
root=Path(__file__).resolve().parents[1]
from http.server import ThreadingHTTPServer,SimpleHTTPRequestHandler
from functools import partial
from threading import Thread
server=ThreadingHTTPServer(('127.0.0.1',0),partial(SimpleHTTPRequestHandler,directory=str(root)))
Thread(target=server.serve_forever,daemon=True).start()
url=f'http://127.0.0.1:{server.server_port}/Docs/START-HIER.html'
with sync_playwright() as p:
    browser=p.chromium.launch(executable_path='/usr/bin/chromium',args=['--no-sandbox'])
    page=browser.new_page(accept_downloads=True)
    errors=[];page.on('pageerror',lambda e:errors.append(str(e)))
    page.goto(url)
    assert page.locator('#mode option').count()==17
    for i in range(17):
        page.select_option('#mode',str(i))
        page.eval_on_selector('#seek','e=>{e.value=e.max;e.dispatchEvent(new Event("input"))}')
        assert page.locator('#gameStatus').inner_text() in ['SPIEL BEENDET','UNENTSCHIEDEN']
    for i in range(8):
        page.select_option('#scenario',str(i))
        while page.locator('#scNext').is_enabled(): page.click('#scNext')
        assert page.locator('#scCount').inner_text().endswith('nicht als real getestet')
    page.wait_for_function("Array.from(document.querySelectorAll('#movies video')).every(v=>v.readyState>=1)",timeout=10000)
    print('Video-Metadaten:',page.locator('#movies video').evaluate_all('vs=>vs.map(v=>[v.duration,v.videoWidth,v.videoHeight])'))
    page.locator('#videoFile').set_input_files(str(root/'Docs/media/Szenenfilm.mp4'))
    page.wait_for_function("document.getElementById('annotationVideo').readyState>=2",timeout=10000)
    page.click('#capture');page.locator('#annotationCanvas').click(position={'x':120,'y':120});page.fill('#session','test-session')
    with page.expect_download() as dl:page.click('#exportLabel')
    import json
    d=json.loads(dl.value.path().read_text());assert len(d['points'])==1 and d['frame_png'].startswith('data:image/png;base64,')
    page.check('#uncertain')
    with page.expect_download() as dl:page.click('#exportLabel')
    d=json.loads(dl.value.path().read_text());assert d['uncertain'] and not d['points']
    assert not errors,errors
    print('17/17 Endzustände, 8/8 Kamera-Sollabläufe, 2/2 Videometadaten, 2/2 Annotationsexporte; keine JavaScript-Ausnahme.')
    page.goto(url);page.screenshot(path=str(root/'Evidence/HTML-Vorschau.png'),full_page=False)
    browser.close()
