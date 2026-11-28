#!/usr/bin/env python3
"""Verified, project-local Windows build. No policy changes or global Gradle needed."""
from pathlib import Path
from datetime import datetime
import argparse
import hashlib
import json
import os
import shutil
import subprocess
import sys
import urllib.request
import zipfile
import time
from uuid import uuid4
from build_reports import verify_task, collect_junit
from prepare_opencv import prepare as prepare_opencv
from build_binding import collect_sources, require_exact_sources, collect_engine_classes, receipt_relative, publish_receipt, begin_build_attempt

ROOT = Path(__file__).resolve().parents[1]
VERSION = "8.13"
GRADLE_SHA256 = "20f1b1176237254a6fc204d8434196fa11a4cfb387567519c61556e8710aed78"
GRADLE_URL = f"https://services.gradle.org/distributions/gradle-{VERSION}-bin.zip"
TOOLS = ROOT / ".local-tools"


def sha256(path):
    with path.open("rb") as stream:
        return hashlib.file_digest(stream, "sha256").hexdigest()


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--rerun-tasks", action="store_true")
    parser.add_argument("--offline", action="store_true", help="Require cached dependencies; Gradle offline mode")
    args = parser.parse_args()
    return guarded_call(ROOT, 'build-apk.py', lambda: execute(args))


def execute(args):
    started = datetime.now().astimezone()
    evidence = ROOT / "evidence" / started.strftime("%Y-%m-%d") / (started.strftime("build-%H%M%S-%f") + "-" + uuid4().hex)
    begin_build_attempt(ROOT, evidence)
    receipt = {"type": "build", "started": started.isoformat(), "result": "FAIL",
               "gradle": VERSION, "distribution_sha256": GRADLE_SHA256,
               "distribution_source": GRADLE_URL, "gradle_license": "Apache-2.0"}
    log = (evidence / "build.log").open("w", encoding="utf-8", buffering=1)

    def write(text):
        print(text, flush=True)
        log.write(text + "\n")

    def run(command, env):
        write("COMMAND " + subprocess.list2cmdline([str(c) for c in command]))
        result = subprocess.run(command, cwd=ROOT, env=env, stdout=subprocess.PIPE,
                                stderr=subprocess.STDOUT, text=True, encoding="utf-8", errors="replace", timeout=120)
        write(result.stdout.rstrip())
        if result.returncode:
            raise RuntimeError(f"Command failed with exit code {result.returncode}")
        return result.stdout

    try:
        if os.name != "nt":
            raise RuntimeError("This entry point verifies the Windows build; use Gradle directly elsewhere")
        env = os.environ.copy()
        env["GRADLE_USER_HOME"] = str(TOOLS / "gradle-user-home")
        env["ANDROID_USER_HOME"] = str(TOOLS / "android")
        sdk = Path(env.get("ANDROID_HOME") or env.get("ANDROID_SDK_ROOT") or
                   str(Path(env["LOCALAPPDATA"]) / "Android/Sdk"))
        if not (sdk / "platforms/android-36/android.jar").is_file():
            raise RuntimeError(f"Android SDK Platform 36 missing: {sdk}")
        env["ANDROID_HOME"] = str(sdk)
        java = Path(env["JAVA_HOME"]) / "bin/java.exe" if env.get("JAVA_HOME") else shutil.which("java")
        java_version = run([str(java), "-version"], env)
        if 'version "17.' not in java_version:
            raise RuntimeError("Reproducible baseline requires JDK 17")
        receipt.update(java=java_version.strip(), sdk=str(sdk), compile_sdk=36, build_tools="35.0.0")
        receipt['opencv_dependency']=prepare_opencv(allow_network=not args.offline)
        write('OpenCV Android AAR/POM/license SHA-256 and native ELF alignment verified')
        receipt["sources_sha256"] = collect_sources(ROOT)
        TOOLS.mkdir(exist_ok=True)
        archive = TOOLS / f"gradle-{VERSION}-bin.zip"
        if not archive.exists():
            if args.offline:
                raise RuntimeError("Offline Gradle archive missing")
            write(f"DOWNLOAD {GRADLE_URL}")
            with urllib.request.urlopen(GRADLE_URL, timeout=120) as src, archive.open("wb") as dst:
                shutil.copyfileobj(src, dst)
        actual = sha256(archive)
        write(f"Gradle archive SHA-256: {actual}")
        if actual != GRADLE_SHA256:
            raise RuntimeError(f"SHA-256 MISMATCH: expected {GRADLE_SHA256}; archive retained, never executed")
        # Compare installed files against the verified archive. Keep unchanged JAR mtimes
        # so Gradle can reuse its compiled build scripts without trusting a stale binary.
        with zipfile.ZipFile(archive) as bundle:
            for name in bundle.namelist():
                if not (TOOLS / name).resolve().is_relative_to(TOOLS.resolve()):
                    raise RuntimeError("Unsafe archive entry")
            for entry in bundle.infolist():
                if entry.is_dir():
                    continue
                installed = TOOLS / entry.filename
                with bundle.open(entry) as stream:
                    expected_file_hash = hashlib.file_digest(stream, "sha256").hexdigest()
                if not installed.is_file() or sha256(installed) != expected_file_hash:
                    bundle.extract(entry, TOOLS)
        gradle = TOOLS / f"gradle-{VERSION}/bin/gradle.bat"
        tasks = [":engine:test", ":app:testDebugUnitTest", ":app:assembleDebug", ":app:assembleDebugAndroidTest"]
        command = [str(gradle), "--no-daemon", "--console=plain", *tasks]
        # A fresh receipt must not rely on Gradle task cache or stale XML.
        command.extend(["--rerun-tasks", "--no-build-cache"])
        if args.offline:
            command.append("--offline")
        receipt["command"] = command
        write("COMMAND " + subprocess.list2cmdline(command))
        gradle_start_ns = time.time_ns()
        # Direct output to the durable build log; no unbounded pipe buffering.
        log.flush()
        code = subprocess.run(command, cwd=ROOT, env=env, stdout=log,
                              stderr=subprocess.STDOUT, timeout=1800).returncode
        receipt["gradle_exit_code"] = code
        if code:
            raise RuntimeError(f"Gradle failed with exit code {code}")
        require_exact_sources(ROOT, receipt["sources_sha256"])
        console = (evidence / "build.log").read_text(encoding="utf-8", errors="replace")
        engine_task = verify_task(console, ":engine:test")
        # This baseline currently has no app/src/test suite. Distinguish NO_SOURCE from PASS.
        app_has_sources = any(p.is_file() and p.suffix in (".kt", ".java") for directory in (ROOT / "app/src/test", ROOT / "app/src/testDebug")
                              for p in directory.rglob("*"))
        app_task = verify_task(console, ":app:testDebugUnitTest", allow_no_source=not app_has_sources)
        counts, reports = collect_junit(ROOT / "engine/build/test-results/test", gradle_start_ns)
        receipt["engine_junit"] = counts
        receipt["junit_tasks"] = {"engine": engine_task, "app": app_task}
        receipt["junit_report_sha256"] = {}
        def preserve(module, paths):
            dest = evidence / module
            dest.mkdir(exist_ok=False)
            for report in paths:
                target = dest / report.name
                shutil.copy2(report, target)
                receipt["junit_report_sha256"][module + "/" + report.name] = sha256(target)
        preserve("engine-junit", reports)
        if app_task == "EXECUTED":
            app_counts, app_reports = collect_junit(ROOT / "app/build/test-results/testDebugUnitTest", gradle_start_ns)
            receipt["app_junit"] = app_counts
            receipt["app_jvm_test_reports"] = len(app_reports)
            preserve("app-junit", app_reports)
        else:
            receipt["app_junit"] = None
            receipt["app_jvm_test_reports"] = 0
        receipt["fresh_junit_checked"] = True
        receipt["offline_requested"] = args.offline
        apk = ROOT / "app/build/outputs/apk/debug/app-debug.apk"
        test_apk = ROOT / "app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk"
        # Verify the actual packaged ID, rather than trusting the Gradle source text.
        build_tools = sdk / "build-tools/35.0.0"
        badging = run([str(build_tools / "aapt2.exe"), "dump", "badging", str(apk)], env)
        if "package: name='de.dartvision.neo.dev'" not in badging:
            raise RuntimeError("Unexpected APK package ID")
        if any("name='android.permission."+permission+"'" in badging for permission in ('INTERNET','ACCESS_NETWORK_STATE','RECORD_AUDIO','READ_MEDIA_IMAGES','WRITE_EXTERNAL_STORAGE')):
            raise RuntimeError('Unexpected packaged network/audio/storage permission')
        run([str(build_tools / "zipalign.exe"), "-c", "-P", "16", "4", str(apk)], env)
        run([str(build_tools / "apksigner.bat"), "verify", "--verbose", str(apk)], env)
        output = ROOT / "DartVision-NEO-0.1-debug.apk"
        shutil.copy2(apk, output)
        receipt["engine_main_classes_sha256"] = collect_engine_classes(ROOT)
        require_exact_sources(ROOT, receipt["sources_sha256"])
        receipt.update(result="PASS", apk=receipt_relative(ROOT, output), apk_sha256=sha256(output),
                       test_apk=receipt_relative(ROOT, test_apk), test_apk_sha256=sha256(test_apk),
                       application_id="de.dartvision.neo.dev", hardware_validated=False)
        write(f"APK {output}\nSHA256 {receipt['apk_sha256']}\nJVM {counts}")
    except subprocess.TimeoutExpired as exc:
        receipt["error"] = str(exc)
        write(f"TIMEOUT: {exc}; external process state requires inspection")
        raise
    except Exception as exc:
        receipt["error"] = str(exc)
        write(f"FAILED: {exc}")
    finally:
        receipt["finished"] = datetime.now().astimezone().isoformat()
        publish_receipt(evidence / "receipt.json", receipt)
        write(f"Evidence: {evidence}")
        log.close()
    return 0 if receipt["result"] == "PASS" else 1


from project_operation import guarded_call

if __name__ == "__main__":
    sys.exit(main())
