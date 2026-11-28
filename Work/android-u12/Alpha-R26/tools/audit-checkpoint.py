#!/usr/bin/env python3
"""Compare a successful build with current sources and protected project originals."""
from datetime import datetime
from pathlib import Path
import argparse
import hashlib
import json
import os
import subprocess
import sys

ROOT = Path(__file__).resolve().parents[1]


def digest(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


def project_path(value):
    path = (ROOT / value).resolve()
    if not path.is_relative_to(ROOT):
        raise ValueError("Path must stay within the project")
    return path


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--build-receipt", required=True)
    parser.add_argument("--output", required=True)
    args = parser.parse_args()
    output = project_path(args.output)
    if not output.is_relative_to(ROOT / "evidence") or output.exists():
        raise ValueError("Output must be a new evidence file")
    build_path = project_path(args.build_receipt)
    build = json.loads(build_path.read_text(encoding="utf-8"))
    protected = json.loads((ROOT / "evidence/2026-11-22/protected-final.json").read_text(encoding="utf-8"))
    sources = [ROOT / name for name in ("build.gradle.kts", "settings.gradle.kts", "gradle.properties", "app/build.gradle.kts", "engine/build.gradle.kts", "tools/opencv.lock.properties", "tools/prepare_opencv.py", "tools/opencv-notices.lock.json", ".gitattributes")]
    sources += [p for folder in ("app/src", "engine/src") for p in (ROOT / folder).rglob("*") if p.is_file()]
    actual = {p.relative_to(ROOT).as_posix(): digest(p) for p in sources}
    protected_rows = [dict(path=row["path"], sha256=digest(project_path(row["path"])),
                           match=digest(project_path(row["path"]))==row["sha256"]) for row in protected["protected_files"]]
    git_root = subprocess.check_output(["git", "rev-parse", "--show-toplevel"], cwd=ROOT, text=True).strip()
    remotes = subprocess.check_output(["git", "remote"], cwd=ROOT, text=True).splitlines()
    env = os.environ.copy()
    env["ANDROID_USER_HOME"] = str(ROOT / ".local-tools/android")
    sdk = Path(env.get("ANDROID_HOME") or env.get("ANDROID_SDK_ROOT") or str(Path(env["LOCALAPPDATA"]) / "Android/Sdk"))
    devices = subprocess.check_output([str(sdk / "platform-tools/adb.exe"), "devices"], env=env, text=True)
    # Device identifiers never enter the public report.
    physical_states = [line.split()[1] for line in devices.splitlines()[1:]
                       if len(line.split())>=2 and not line.split()[0].startswith("emulator-")]
    apk_path = project_path(build["apk"])
    test_path = project_path(build["test_apk"])
    checks = dict(successful_build=build["result"]=="PASS", all_sources_exact=actual==build["sources_sha256"],
                  apk_exact=digest(apk_path)==build["apk_sha256"], test_apk_exact=digest(test_path)==build["test_apk_sha256"],
                  protected_originals_exact=all(r["match"] for r in protected_rows),
                  project_git_root=Path(git_root).resolve()==ROOT, no_remotes=not remotes)
    receipt = dict(type="static", checked=datetime.now().astimezone().isoformat(),
                   result="PASS" if all(checks.values()) else "FAIL", checks=checks,
                   build_receipt=build_path.relative_to(ROOT).as_posix(), sources_checked=len(actual),
                   apk_sha256=digest(apk_path), protected_files=protected_rows, git_root=git_root,
                   remotes=remotes, physical_device_count=len(physical_states), physical_device_states=physical_states)
    output.parent.mkdir(parents=True, exist_ok=True)
    output.write_text(json.dumps(receipt, indent=2, ensure_ascii=False), encoding="utf-8")
    print(json.dumps({k:v for k,v in receipt.items() if k!="protected_files"}, indent=2, ensure_ascii=False))
    print(f"Evidence: {output}")
    return 0 if receipt["result"]=="PASS" else 1


if __name__ == "__main__":
    sys.exit(main())
