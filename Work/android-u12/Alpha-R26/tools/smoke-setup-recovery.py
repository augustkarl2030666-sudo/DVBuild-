#!/usr/bin/env python3
"""Verify the eight-name fixture across a real process stop, only in the project AVD."""
from pathlib import Path
from datetime import datetime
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

ROOT=Path(__file__).resolve().parents[1]
PACKAGE="de.dartvision.neo.dev"
EXPECTED=[f"Prozess-{i}" for i in range(1,9)]


def main():
    now=datetime.now().astimezone()
    evidence=ROOT/"evidence"/now.strftime("%Y-%m-%d")/now.strftime("setup-recovery-%H%M%S-%f")
    evidence.mkdir(parents=True)
    temp=ROOT/".local-tools"/evidence.name;temp.mkdir()
    env=os.environ.copy();env["ANDROID_USER_HOME"]=str(ROOT/".local-tools/android")
    sdk=Path(env.get("ANDROID_HOME") or env.get("ANDROID_SDK_ROOT") or str(Path(env["LOCALAPPDATA"])/"Android/Sdk"))
    adb=str(sdk/"platform-tools/adb.exe")
    receipt=dict(type="android-emulator",started=now.isoformat(),result="FAIL",physical_device_test=False, serial=SERIAL)
    log=(evidence/"commands.log").open("w",encoding="utf-8",buffering=1)
    index=0

    def run(*args):
        invocation=[adb,"-s",SERIAL,*args]
        log.write("COMMAND "+subprocess.list2cmdline(invocation)+"\n")
        p=guarded_adb_run(invocation,env=env,capture_output=True,timeout=60)
        log.write(f"exit={p.returncode} stdout_bytes={len(p.stdout)} stdout_sha256={hashlib.sha256(p.stdout).hexdigest()}\n")
        if p.returncode:raise RuntimeError(p.stderr.decode(errors="replace") or repr(args))
        return p.stdout

    def dump():
        nonlocal index
        run("shell","uiautomator","dump","/sdcard/neo-setup-recovery.xml")
        x=run("exec-out","cat","/sdcard/neo-setup-recovery.xml");index+=1
        (evidence/f"ui-{index:02d}.xml").write_bytes(x)
        return ET.fromstring(x)

    def launch():
        run("shell","am","start","-W","-n",PACKAGE+"/de.dartvision.neo.NeoActivity")
        end=time.monotonic()+20
        while True:
            root=dump();texts={n.get("text") for n in root.iter("node")}
            if "SCHRITT 2 / 3" in texts and "Eingaben gespeichert" in texts:return
            if time.monotonic()>end:raise RuntimeError(f"Saved names page not restored: {texts}")

    def collect_names(label):
        found={}
        for _ in range(4):
            root=dump()
            for n in root.iter("node"):
                m=re.fullmatch(r"Name für Spieler ([1-8])",n.get("content-desc",""))
                if m and n.get("class")=="android.widget.EditText":found[int(m[1])]=n.get("text")
            if len(found)==8:break
            # Scroll only the setup page, never an active game or another package.
            if any(n.get("package") not in (PACKAGE,"android","") for n in root.iter("node")):
                raise RuntimeError("Unexpected overlay; refusing a blind scroll")
            run("shell","input","swipe","650","1100","650","400","300")
        values=[found.get(i) for i in range(1,9)]
        if values!=EXPECTED:raise RuntimeError(f"Visible raw names differ: {values}")
        (evidence/f"{label}-names.json").write_text(json.dumps(values,ensure_ascii=False),encoding="utf-8")
        image=run("exec-out","screencap","-p")
        if not image.startswith(b"\x89PNG"):raise RuntimeError("Screenshot missing")
        (evidence/f"{label}-names.png").write_bytes(image)
        return values

    def database(label):
        directory=temp/label;directory.mkdir()
        listing=run("shell","run-as",PACKAGE,"ls","databases").decode().splitlines()
        for name in ("neo_games.db","neo_games.db-wal","neo_games.db-shm"):
            if name in listing:(directory/name).write_bytes(run("exec-out","run-as",PACKAGE,"cat","databases/"+name))
        with sqlite3.connect(directory/"neo_games.db") as db:
            data=dict(user_version=db.execute("PRAGMA user_version").fetchone()[0],
                      sessions=db.execute("SELECT id,payload,modified FROM sessions ORDER BY id").fetchall(),
                      events=db.execute("SELECT id,session_id,action,payload,created FROM events ORDER BY id").fetchall(),
                      draft_payload=db.execute("SELECT payload FROM setup_drafts WHERE id=1").fetchone()[0])
        if data["user_version"]!=4:raise RuntimeError("Schema4 upgrade not proven")
        draft=json.loads(data["draft_payload"])
        if draft["count"]!=8 or draft["names"]!=EXPECTED or draft["step"]!="NAMES" or not draft["inProgress"]:
            raise RuntimeError("Unexpected persisted setup fixture")
        (evidence/f"{label}-database.json").write_text(json.dumps(data,indent=2,ensure_ascii=False),encoding="utf-8")
        return data

    try:
        receipt["avd"] = require_target(run)
        build_path, build, _, _ = verified_build(ROOT)
        require_installed_package(run, "de.dartvision.neo.dev", build["apk_sha256"])
        receipt.update(build_receipt=build_path.relative_to(ROOT).as_posix(), apk_sha256=build["apk_sha256"])
        launch();receipt["names_before"]=collect_names("before")
        before_pid=run("shell","pidof",PACKAGE).decode().strip()
        run("shell","am","force-stop",PACKAGE);before=database("before")
        launch();after_pid=run("shell","pidof",PACKAGE).decode().strip()
        if before_pid==after_pid:raise RuntimeError("A new process was not proven")
        receipt["names_after"]=collect_names("after")
        run("shell","am","force-stop",PACKAGE);after=database("after")
        if before!=after:raise RuntimeError("Restoring setup changed draft or game/event rows")
        legacy_path=ROOT/"evidence/2026-11-22/setup-draft-cycle/schema1-before-upgrade.json"
        legacy=json.loads(legacy_path.read_text(encoding="utf-8"))
        for table in ("sessions","events"):
            current={row[0]:list(row) for row in after[table]}
            if any(current.get(row[0])!=row for row in legacy[table]):raise RuntimeError(f"Legacy {table} changed")
        receipt.update(result="PASS",schema_after=after["user_version"],process_before=before_pid,process_after=after_pid,
                       all_game_and_event_rows_unchanged=True,draft_payload_unchanged=True,
                       legacy_sessions_preserved=len(legacy["sessions"]),legacy_events_preserved=len(legacy["events"]),
                       fixture="SetupDraftSmokeTest#prepareEightPlayerDraftForExternalProcessRestart")
    except Exception as exc:
        receipt["error"]=str(exc)
    finally:
        receipt["finished"]=datetime.now().astimezone().isoformat();log.close()
        (evidence/"receipt.json").write_text(json.dumps(receipt,indent=2,ensure_ascii=False),encoding="utf-8")
        print(json.dumps(receipt,indent=2,ensure_ascii=False),flush=True);print("Evidence:",evidence,flush=True)
    return 0 if receipt["result"]=="PASS" else 1


from project_operation import guarded_call

if __name__=="__main__":sys.exit(guarded_call(ROOT, 'smoke-setup-recovery.py', main))
