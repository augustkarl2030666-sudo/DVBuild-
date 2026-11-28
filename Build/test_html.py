"""Browserprüfung der lokalen Anleitung mit installiertem Edge. Keine Sicherheitsrichtlinie wird abgeschaltet."""
import json
import sys
from functools import partial
from http.server import SimpleHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
from threading import Thread

from playwright.sync_api import sync_playwright

ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT / "Build"))
from mp4info import inspect_mp4

EDGE = Path(r"C:\Program Files (x86)\Microsoft\Edge\Application\msedge.exe")


class QuietHandler(SimpleHTTPRequestHandler):
    def copyfile(self, source, outputfile):
        try:
            super().copyfile(source, outputfile)
        except (ConnectionResetError, BrokenPipeError, ConnectionAbortedError):
            pass

    def log_message(self, fmt, *args):
        if args and str(args[1]).startswith("4"):
            return
        print(fmt % args)


def launch(playwright):
    if sys.platform == "win32":
        if not EDGE.is_file():
            raise SystemExit(f"Microsoft Edge fehlt: {EDGE}")
        return playwright.chromium.launch(executable_path=str(EDGE))
    return playwright.chromium.launch(executable_path="/usr/bin/chromium")


def exercise(page, url):
    errors = []
    page.on("pageerror", lambda exc: errors.append(str(exc)))
    page.goto(url)
    assert page.locator("#mode option").count() == 17
    assert "Simulation – kein realer Kamera-/Modellnachweis" in page.locator("#simNotice").inner_text()
    for zoom in ("1", "1.25", "1.5"):
        page.evaluate("value => { document.body.style.zoom = value }", zoom)
        assert page.locator("h1").is_visible()
        assert page.locator("#mode").is_visible()
        assert page.locator("#ablauf").is_visible()
    page.evaluate("() => { document.body.style.zoom = '1' }")
    for index in range(17):
        page.select_option("#mode", str(index))
        page.eval_on_selector("#seek", "element => { element.value = element.max; element.dispatchEvent(new Event('input')) }")
        assert page.locator("#gameStatus").inner_text() in ["SPIEL BEENDET", "UNENTSCHIEDEN"]
    count = page.locator("#scenario option").count()
    assert count >= 23
    for index in range(count):
        page.select_option("#scenario", str(index))
        while page.locator("#scNext").is_enabled():
            page.click("#scNext")
        assert page.locator("#scCount").inner_text().endswith("nicht als real getestet")
    page.wait_for_function(
        "Array.from(document.querySelectorAll('#movies video')).every(video => video.readyState >= 1)",
        timeout=20000,
    )
    browser_meta = page.locator("#movies video").evaluate_all(
        "videos => videos.map(video => [video.duration, video.videoWidth, video.videoHeight])"
    )
    files = [ROOT / "Docs/media/Szenenfilm.mp4", ROOT / "Docs/media/Wertungsflaeche_2mm.mp4"]
    parsed = [inspect_mp4(path) for path in files]
    for meta, info in zip(browser_meta, parsed):
        assert abs(meta[0] - info["duration_seconds"]) < 0.05
        assert [meta[1], meta[2]] == [info["width"], info["height"]]
    page.evaluate(
        """() => {
            document.querySelectorAll('#movies video').forEach(video => {
                video.pause();
                video.removeAttribute('src');
                video.load();
            });
        }"""
    )
    page.locator("#videoFile").set_input_files(str(files[0]))
    page.wait_for_function("document.getElementById('annotationVideo').readyState >= 2", timeout=20000)
    page.click("#capture")
    mapped = page.evaluate(
        """() => {
            const canvas = document.getElementById('annotationCanvas');
            const rect = canvas.getBoundingClientRect();
            const clientX = Math.round(rect.left + 120);
            const clientY = Math.round(rect.top + 80);
            const offsetX = clientX - rect.left;
            const offsetY = clientY - rect.top;
            canvas.dispatchEvent(new MouseEvent('click', {
                bubbles: true, cancelable: true, clientX, clientY
            }));
            return {
                x: Math.min(canvas.width - 1, Math.max(0, Math.floor(offsetX * canvas.width / rect.width))),
                y: Math.min(canvas.height - 1, Math.max(0, Math.floor(offsetY * canvas.height / rect.height))),
                cssWidth: rect.width, cssHeight: rect.height, offsetX, offsetY
            };
        }"""
    )
    page.fill("#session", "test-session")
    with page.expect_download() as download:
        page.click("#exportLabel")
    exported = json.loads(download.value.path().read_text(encoding="utf-8"))
    assert len(exported["points"]) == 1 and exported["frame_png"].startswith("data:image/png;base64,")
    assert exported["label_origin"] == "manual" and exported["quality_status"] == "unreviewed"
    assert exported["reviewer"] == "" and exported["calibration"] is None
    assert exported["width"] == parsed[0]["width"] and exported["height"] == parsed[0]["height"]
    point = exported["points"][0]
    assert point == {"x": mapped["x"], "y": mapped["y"]}, (point, mapped)
    assert 0 <= point["x"] < exported["width"] and 0 <= point["y"] < exported["height"]
    assert mapped["cssWidth"] < exported["width"] and point["x"] > 120, (point, mapped)
    page.check("#uncertain")
    with page.expect_download() as download:
        page.click("#exportLabel")
    exported = json.loads(download.value.path().read_text(encoding="utf-8"))
    assert exported["uncertain"] and not exported["points"]
    assert not errors, errors
    print(
        f"17/17 Endzustände, {count}/{count} Kamera-Sollabläufe, "
        f"{len(parsed)}/{len(parsed)} Filme, Annotation und Wiedergabe; keine JavaScript-Ausnahme."
    )
    print("Video:", browser_meta)


def play_local_films(page):
    """Start, Pause, Sprung und Ende über die lokale Datei. Der Browser behält seine Richtlinien."""
    page.wait_for_function(
        "Array.from(document.querySelectorAll('#movies video')).every(video => video.readyState >= 1 && video.duration > 1)",
        timeout=20000,
    )
    playback = page.evaluate(
        """async () => {
            const seekTo = (video, time) => new Promise((resolve, reject) => {
                const timer = setTimeout(() => reject(new Error('Seek ' + time.toFixed(2) + ' blieb bei ' + video.currentTime.toFixed(3))), 20000);
                const finish = () => {
                    clearTimeout(timer);
                    video.removeEventListener('seeked', onSeeked);
                    resolve(video.currentTime);
                };
                const onSeeked = () => {
                    if (Math.abs(video.currentTime - time) > 0.75) return;
                    finish();
                };
                video.addEventListener('seeked', onSeeked);
                video.currentTime = time;
                if (!video.seeking && Math.abs(video.currentTime - time) <= 0.75) finish();
            });
            const results = [];
            for (const video of document.querySelectorAll('#movies video')) {
                video.muted = true;
                if (video.readyState < 1) {
                    await new Promise(resolve => video.addEventListener('loadedmetadata', resolve, {once: true}));
                }
                video.pause();
                const started = await seekTo(video, 0);
                const paused = video.paused;
                await video.play();
                await new Promise(resolve => setTimeout(resolve, 500));
                const played = video.currentTime;
                video.pause();
                const pausedAgain = video.paused;
                const jumped = await seekTo(video, Math.min(4, video.duration / 3));
                const ending = await seekTo(video, Math.max(0, video.duration - 0.2));
                video.pause();
                results.push({
                    src: video.currentSrc.split('/').pop(),
                    paused, pausedAgain, started, played, jumped, ending,
                    duration: video.duration, width: video.videoWidth, height: video.videoHeight
                });
            }
            return results;
        }"""
    )
    assert len(playback) == 2, playback
    for film in playback:
        assert film["paused"] and film["pausedAgain"], film
        assert film["played"] > film["started"], film
        assert film["jumped"] > 1, film
        assert film["ending"] > film["duration"] - 1, film
        assert film["width"] == 1920 and film["height"] == 1080, film
    print("Wiedergabe lokal:", [(film["src"], round(film["duration"], 1), round(film["played"], 3), round(film["jumped"], 3), round(film["ending"], 3)) for film in playback])
    return playback


def exercise_document(page, url):
    errors = []
    page.on("pageerror", lambda exc: errors.append(str(exc)))
    page.goto(url)
    assert page.locator("#mode option").count() == 17
    assert "Simulation – kein realer Kamera-/Modellnachweis" in page.locator("#simNotice").inner_text()
    for zoom in ("1", "1.25", "1.5"):
        page.evaluate("value => { document.body.style.zoom = value }", zoom)
        assert page.locator("h1").is_visible()
        assert page.locator("#mode").is_visible()
        assert page.locator("#ablauf li").count() >= 15
    page.evaluate("() => { document.body.style.zoom = '1' }")
    for index in range(17):
        page.select_option("#mode", str(index))
        page.eval_on_selector("#seek", "element => { element.value = element.max; element.dispatchEvent(new Event('input')) }")
        assert page.locator("#gameStatus").inner_text() in ["SPIEL BEENDET", "UNENTSCHIEDEN"]
    count = page.locator("#scenario option").count()
    assert count >= 23
    for index in range(count):
        page.select_option("#scenario", str(index))
        while page.locator("#scNext").is_enabled():
            page.click("#scNext")
        assert page.locator("#scCount").inner_text().endswith("nicht als real getestet")
    assert not errors, errors
    print(f"Dokument {url}: 17/17 Partien, {count}/{count} Sollabläufe")
    return errors


def main():
    server = ThreadingHTTPServer(("127.0.0.1", 0), partial(QuietHandler, directory=str(ROOT)))
    Thread(target=server.serve_forever, daemon=True).start()
    try:
        with sync_playwright() as playwright:
            browser = launch(playwright)
            page = browser.new_page(accept_downloads=True)
            exercise_document(page, (ROOT / "Docs/START-HIER.html").as_uri())
            play_local_films(page)
            exercise(page, f"http://127.0.0.1:{server.server_port}/Docs/START-HIER.html")
            page.screenshot(path=str(ROOT / "Evidence/HTML-Vorschau.png"), full_page=False)
            browser.close()
    finally:
        server.shutdown()


if __name__ == "__main__":
    main()
