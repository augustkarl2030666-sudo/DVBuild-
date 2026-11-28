#!/usr/bin/env python3
"""Create an isolated AVD Count-Up fixture; verify score/Undo across process stops."""
from pathlib import Path
from datetime import datetime
import hashlib
import json
import os
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET
from project_operation import guarded_adb_run
from emulator_target import SERIAL, require_target, require_installed_package
from build_binding import verified_build

ROOT = Path(__file__).resolve().parents[1]


def main():
    env = os.environ.copy()
    env["ANDROID_USER_HOME"] = str(ROOT / ".local-tools/android")
    sdk = Path(env.get("ANDROID_HOME") or env.get("ANDROID_SDK_ROOT") or str(Path(env["LOCALAPPDATA"]) / "Android/Sdk"))
    adb = str(sdk / "platform-tools/adb.exe")
    now = datetime.now().astimezone()
    evidence = ROOT / "evidence" / now.strftime("%Y-%m-%d") / now.strftime("process-recovery-%H%M%S-%f")
    evidence.mkdir(parents=True)
    receipt = dict(type="android-emulator", result="FAIL", started=now.isoformat(),
                   package="de.dartvision.neo.dev", physical_device_test=False, serial=SERIAL)
    log = (evidence / "commands.log").open("w", encoding="utf-8", buffering=1)
    index = 0

    def run(*args, timeout=45):
        invocation = [adb, "-s", SERIAL, *args]
        log.write("COMMAND " + subprocess.list2cmdline(invocation) + "\n")
        p = guarded_adb_run(invocation, env=env, capture_output=True, timeout=timeout)
        if args[:2] != ("exec-out", "screencap"):
            log.write(p.stdout.decode("utf-8", errors="replace") + p.stderr.decode("utf-8", errors="replace") + "\n")
        if p.returncode:
            raise RuntimeError(f"ADB failed ({p.returncode}): {args}")
        return p.stdout

    def dump():
        nonlocal index
        run("shell", "uiautomator", "dump", "/sdcard/neo-recovery.xml")
        data = run("exec-out", "cat", "/sdcard/neo-recovery.xml")
        index += 1
        (evidence / f"ui-{index:02d}.xml").write_bytes(data)
        return ET.fromstring(data)

    def click(text, scroll=False):
        deadline=time.monotonic()+20
        scrolls=0
        while True:
            candidates = [n for n in dump().iter("node") if n.get("text","").removeprefix("✓  ") == text and n.get("clickable") == "true" and n.get("enabled")=="true"]
            if len(candidates)==1 or time.monotonic()>=deadline:
                break
            if scroll and scrolls<5:
                run("shell","input","swipe","650","1080","650","350","300");scrolls+=1
            time.sleep(.1)
        if len(candidates) != 1:
            raise RuntimeError(f"Expected one visible clickable control: {text}; got {len(candidates)}")
        bounds = list(map(int, re.findall(r"\d+", candidates[0].get("bounds"))))
        run("shell", "input", "tap", str((bounds[0] + bounds[2]) // 2), str((bounds[1] + bounds[3]) // 2))

    def assert_state(darts, score):
        deadline=time.monotonic()+20
        while True:
            texts = [n.get("text", "") for n in dump().iter("node")]
            valid=any(t.startswith(f"Count-Up · 8 Runden · Runde 1 · Dart {darts}/3") for t in texts) and str(score) in texts
            if valid or time.monotonic()>=deadline:
                break
            time.sleep(.1)
        if not valid:
            raise RuntimeError(f"Expected Count-Up dart={darts}, score={score}; texts={texts}")
        log.write(f"ASSERT PASS: Count-Up dart={darts}, score={score}\n")

    def launch():
        run("shell", "am", "start", "-W", "-n", "de.dartvision.neo.dev/de.dartvision.neo.NeoActivity")

    def prepare_count_up():
        launch()
        # A persisted unfinished setup may resume; cancel it via the normal back path.
        for _ in range(5):
            root=dump()
            if any(n.get("text")=="NEUES SPIEL" for n in root.iter("node")):break
            if any(n.get("package") not in ("de.dartvision.neo.dev","android","") for n in root.iter("node")):
                raise RuntimeError("Unexpected overlay; no blind back navigation")
            run("shell","input","keyevent","4")
        else:raise RuntimeError("Home was not reachable without data deletion")
        click("NEUES SPIEL");click("1");click("WEITER ZUR SPIELWAHL")
        click("Count-Up · 8 Runden",scroll=True)
        click("SPIEL STARTEN")

    def restart_and_resume():
        before = run("shell", "pidof", "de.dartvision.neo.dev").decode().strip()
        run("shell", "am", "force-stop", "de.dartvision.neo.dev")
        launch()
        after = run("shell", "pidof", "de.dartvision.neo.dev").decode().strip()
        if before == after:
            raise RuntimeError("A new process was not proven")
        receipt.setdefault("process_restarts", []).append(dict(before=before, after=after))
        click("SPIEL FORTSETZEN")

    try:
        receipt["avd"] = require_target(run)
        build_path, build, _, _ = verified_build(ROOT)
        require_installed_package(run, "de.dartvision.neo.dev", build["apk_sha256"])
        receipt.update(build_receipt=build_path.relative_to(ROOT).as_posix(), apk_sha256=build["apk_sha256"])
        prepare_count_up()
        assert_state(0, 0)
        click("TREFFER EINTRAGEN")
        click("20")
        assert_state(1, 20)
        restart_and_resume()
        assert_state(1, 20)
        click("UNDO")
        assert_state(0, 0)
        restart_and_resume()
        assert_state(0, 0)
        image = run("exec-out", "screencap", "-p")
        if not image.startswith(b"\x89PNG"):
            raise RuntimeError("Screenshot not valid PNG")
        (evidence / "game-after-recovery.png").write_bytes(image)
        receipt.update(result="PASS", score_before_restart=20, score_after_restart=20,
                       score_after_undo_and_second_restart=0, touches="explicit manual Alpha correction only")
    except Exception as exc:
        receipt["error"] = str(exc)
        print(f"FAILED: {exc}", flush=True)
    finally:
        receipt["finished"] = datetime.now().astimezone().isoformat()
        log.close()
        (evidence / "receipt.json").write_text(json.dumps(receipt, indent=2, ensure_ascii=False), encoding="utf-8")
        print(json.dumps(receipt, indent=2, ensure_ascii=False), flush=True)
        print(f"Evidence: {evidence}", flush=True)
    return 0 if receipt["result"] == "PASS" else 1


from project_operation import guarded_call

if __name__ == "__main__":
    sys.exit(guarded_call(ROOT, 'smoke-process-recovery.py', main))
