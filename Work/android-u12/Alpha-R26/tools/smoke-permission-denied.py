#!/usr/bin/env python3
"""Verify denied-camera Alpha fallback on a project AVD; restore permission afterwards."""
from datetime import datetime
from pathlib import Path
import hashlib
import json
import os
import re
import sqlite3
import subprocess
import sys
import time
import xml.etree.ElementTree as ET
from project_operation import guarded_adb_run
from emulator_target import SERIAL, require_target, require_installed_package
from build_binding import verified_build

ROOT = Path(__file__).resolve().parents[1]
PACKAGE = "de.dartvision.neo.dev"
DENY_IDS = {"com.android.permissioncontroller:id/permission_deny_button",
            "com.android.permissioncontroller:id/permission_deny_and_dont_ask_again_button"}


def main():
    env = os.environ.copy()
    env["ANDROID_USER_HOME"] = str(ROOT / ".local-tools/android")
    sdk = Path(env.get("ANDROID_HOME") or env.get("ANDROID_SDK_ROOT") or str(Path(env["LOCALAPPDATA"]) / "Android/Sdk"))
    adb = str(sdk / "platform-tools/adb.exe")
    now = datetime.now().astimezone()
    evidence = ROOT / "evidence" / now.strftime("%Y-%m-%d") / now.strftime("camera-denied-%H%M%S-%f")
    evidence.mkdir(parents=True)
    receipt = dict(type="android-emulator", result="FAIL", started=now.isoformat(),
                   package=PACKAGE, physical_device_test=False, automatic_scoring_verified=False, serial=SERIAL)
    log = (evidence / "commands.log").open("w", encoding="utf-8", buffering=1)
    guarded = False
    index = 0

    def run(*args):
        invocation = [adb, "-s", SERIAL, *args]
        log.write("COMMAND " + subprocess.list2cmdline(invocation) + "\n")
        p = guarded_adb_run(invocation, env=env, capture_output=True, timeout=45)
        if args[:2] != ("exec-out", "screencap") and args[:4] != ("exec-out", "run-as", PACKAGE, "cat"):
            log.write(p.stdout.decode("utf-8", errors="replace") + p.stderr.decode("utf-8", errors="replace") + "\n")
        if p.returncode:
            raise RuntimeError(f"ADB failed ({p.returncode}): {args}")
        return p.stdout

    def dump():
        nonlocal index
        run("shell", "uiautomator", "dump", "/sdcard/neo-permission.xml")
        data = run("exec-out", "cat", "/sdcard/neo-permission.xml")
        index += 1
        (evidence / f"ui-{index:02d}.xml").write_bytes(data)
        return ET.fromstring(data)

    def wait_for(predicate):
        deadline = time.monotonic() + 20
        while True:
            root = dump()
            if predicate(root):
                return root
            if time.monotonic() >= deadline:
                raise RuntimeError("Expected visible UI state not reached; see last XML")
            time.sleep(.1)

    def tap(node):
        bounds = list(map(int, re.findall(r"\d+", node.get("bounds"))))
        run("shell", "input", "tap", str((bounds[0]+bounds[2])//2), str((bounds[1]+bounds[3])//2))

    def click(text):
        root = wait_for(lambda r: any(n.get("text")==text and n.get("clickable")=="true" and n.get("enabled")=="true" for n in r.iter("node")))
        nodes = [n for n in root.iter("node") if n.get("text")==text and n.get("clickable")=="true"]
        if len(nodes) != 1:
            raise RuntimeError(f"Ambiguous control: {text}")
        tap(nodes[0])

    def database(label):
        directory = ROOT / ".local-tools" / evidence.name / label
        directory.mkdir(parents=True)
        listing = run("shell", "run-as", PACKAGE, "ls", "databases").decode().splitlines()
        for name in ("neo_games.db", "neo_games.db-wal", "neo_games.db-shm"):
            if name in listing:
                (directory / name).write_bytes(run("exec-out", "run-as", PACKAGE, "cat", "databases/"+name))
        with sqlite3.connect(directory / "neo_games.db") as db:
            data = dict(sessions=db.execute("SELECT id,payload,modified FROM sessions ORDER BY id").fetchall(),
                        events=db.execute("SELECT id,session_id,action,payload,created FROM events ORDER BY id").fetchall(),
                        drafts=db.execute("SELECT id,payload FROM setup_drafts ORDER BY id").fetchall())
        (evidence / f"{label}-database.json").write_text(json.dumps(data, indent=2, ensure_ascii=False), encoding="utf-8")
        return data

    try:
        receipt["avd"] = require_target(run)
        build_path, build, _, _ = verified_build(ROOT)
        require_installed_package(run, "de.dartvision.neo.dev", build["apk_sha256"])
        receipt.update(build_receipt=build_path.relative_to(ROOT).as_posix(), apk_sha256=build["apk_sha256"])
        guarded = True
        run("shell", "pm", "revoke", PACKAGE, "android.permission.CAMERA")
        run("shell", "am", "force-stop", PACKAGE)
        before = database("before")
        latest = json.loads(max(before["sessions"], key=lambda r:r[2])[1])
        if latest["mode"]!="COUNT_UP" or latest["snapshot"]["darts"]!=0 or any(p["score"]!=0 for p in latest["snapshot"]["players"]):
            raise RuntimeError("Expected the fresh zero-score Count-Up from smoke-process-recovery.py")
        run("shell", "am", "start", "-W", "-n", PACKAGE+"/de.dartvision.neo.NeoActivity")
        click("SPIEL FORTSETZEN")
        denied = "Erlaube die Kamera in den App-Einstellungen."
        root = wait_for(lambda r: any(n.get("resource-id") in DENY_IDS or n.get("text")==denied for n in r.iter("node")))
        buttons = [n for n in root.iter("node") if n.get("resource-id") in DENY_IDS]
        if buttons:
            tap(buttons[0])
        root = wait_for(lambda r: any(n.get("text")==denied for n in r.iter("node")))
        texts = [n.get("text", "") for n in root.iter("node")]
        if "0" not in texts or not any(t.startswith("Count-Up · 8 Runden · Runde 1 · Dart 0/3") for t in texts):
            raise RuntimeError("Zero score and separate round/dart status must remain visible beside the camera error")
        click("TREFFER EINTRAGEN")
        root = wait_for(lambda r: all(any(n.get("text")==str(i) and n.get("clickable")=="true" for n in r.iter("node")) for i in range(1,21)))
        screenshot = run("exec-out", "screencap", "-p")
        if not screenshot.startswith(b"\x89PNG"):
            raise RuntimeError("Screenshot is not PNG")
        (evidence / "manual-without-camera.png").write_bytes(screenshot)
        run("shell", "input", "keyevent", "4")
        root = wait_for(lambda r: any(n.get("text")=="TREFFER EINTRAGEN" for n in r.iter("node")))
        texts = [n.get("text", "") for n in root.iter("node")]
        if "0" not in texts or not any(t.startswith("Count-Up · 8 Runden · Runde 1 · Dart 0/3") for t in texts):
            raise RuntimeError("Score or round/dart status changed after closing the uncommitted correction dialog")
        run("shell", "am", "force-stop", PACKAGE)
        if database("after") != before:
            raise RuntimeError("Camera denial or the uncommitted dialog changed persisted data")
        receipt.update(result="PASS", denied_status_visible=True, all_twenty_correction_controls_reachable=True,
                       score_before=0, score_after=0, manual_hit_committed=False, persisted_journal_and_draft_unchanged=True,
                       separate_round_and_dart_status_preserved=True)
    except Exception as exc:
        receipt["error"] = str(exc)
    finally:
        if guarded:
            try:
                run("shell", "pm", "grant", PACKAGE, "android.permission.CAMERA")
                receipt["camera_permission_restored"] = True
            except Exception as exc:
                receipt.update(result="FAIL", restore_error=str(exc))
        receipt["finished"] = datetime.now().astimezone().isoformat()
        log.close()
        (evidence / "receipt.json").write_text(json.dumps(receipt, indent=2, ensure_ascii=False), encoding="utf-8")
        print(json.dumps(receipt, indent=2, ensure_ascii=False), flush=True)
        print(f"Evidence: {evidence}", flush=True)
    return 0 if receipt["result"]=="PASS" else 1


from project_operation import guarded_call

if __name__ == "__main__":
    sys.exit(guarded_call(ROOT, 'smoke-permission-denied.py', main))
