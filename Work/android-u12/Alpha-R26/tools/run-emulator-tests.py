#!/usr/bin/env python3
"""Install the evidenced Dev APKs on the isolated emulator and verify JUnit results."""
from pathlib import Path
from datetime import datetime
import argparse
import hashlib
import json
import os
import re
import subprocess
import sys
from instrumentation_result import parse_raw, require_success
from build_binding import verified_build
from project_operation import guarded_adb_run
from emulator_target import SERIAL, PORT, require_target, protect_install

ROOT = Path(__file__).resolve().parents[1]

CAMERA_FIXTURE_TESTS = {
    "image": ("cameraImageFixtureProducesAStableLiveGeometryAndPreviewProjection", "neoBoardCameraFixture"),
    "video": ("cameraVideoFixtureInvalidatesAndReacquiresBoardGeometry", "neoBoardCameraVideo"),
}


def check_camera_fixture(start, sdk, api, env):
    fixture = start.get("virtual_camera_fixture")
    if start["api"] != api or not fixture or fixture["kind"] not in CAMERA_FIXTURE_TESTS:
        raise RuntimeError("Expected a verified virtual-camera input on the same project AVD")
    camera_file = (ROOT / fixture["path"]).resolve()
    if not camera_file.is_relative_to(ROOT / ".local-tools") or not camera_file.is_file():
        raise RuntimeError("Virtual-camera input is missing or escaped the project cache")
    with camera_file.open("rb") as stream:
        if hashlib.file_digest(stream, "sha256").hexdigest() != fixture["sha256"]:
            raise RuntimeError("Virtual-camera input changed since the emulator started")
    command = start["command"]
    expected_camera_arg = fixture["kind"] + "file:" + camera_file.as_posix()
    expected_options = dict(avd=f"neo-api{api}", port=str(PORT))
    if (Path(command[0]).resolve() != (sdk / "emulator/emulator.exe").resolve()
            or any(command[command.index("-" + key) + 1] != value for key, value in expected_options.items())
            or command[command.index("-camera-back") + 1] != expected_camera_arg):
        raise RuntimeError("The start receipt does not describe the expected emulator configuration")
    pid = start["pid"]
    if type(pid) is not int or pid <= 0:
        raise RuntimeError("Invalid emulator launcher process")
    process_command = subprocess.check_output(
        ["powershell", "-NoProfile", "-Command",
         f"(Get-CimInstance Win32_Process -Filter 'ProcessId = {pid}').CommandLine"],
        env=env, timeout=20, text=True, encoding="utf-8", errors="replace",
    ).strip()
    if process_command != subprocess.list2cmdline(command):
        raise RuntimeError("The declared emulator launcher is not running with the recorded camera input")
    return fixture


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--class", dest="test_class")
    parser.add_argument("--grant-camera", action="store_true", help="Virtual camera permission in the isolated emulator")
    parser.add_argument("--offline-speech-engine", choices=("com.reecedunn.espeak",),
                        help="Exercise the independently installed German TTS engine in the emulator")
    parser.add_argument("--camera-fixture-receipt", type=Path, help="Test the declared live virtual-camera fixture")
    args = parser.parse_args()
    return guarded_call(ROOT, 'run-emulator-tests.py', lambda: execute(args))


def execute(args):
    now = datetime.now().astimezone()
    evidence = ROOT / "evidence" / now.strftime("%Y-%m-%d") / now.strftime("emulator-tests-%H%M%S-%f")
    evidence.mkdir(parents=True)
    env = os.environ.copy()
    env["ANDROID_USER_HOME"] = str(ROOT / ".local-tools/android")
    sdk = Path(env.get("ANDROID_HOME") or env.get("ANDROID_SDK_ROOT") or str(Path(env["LOCALAPPDATA"]) / "Android/Sdk"))
    adb = str(sdk / "platform-tools/adb.exe")
    receipt = dict(type="android-emulator", serial=SERIAL, started=now.isoformat(), result="FAIL",
                   physical_camera_test=False, physical_device_test=False)
    log = (evidence / "instrumentation.log").open("w", encoding="utf-8", buffering=1)

    def run(*command, timeout=120):
        invocation = [adb, "-s", SERIAL, *command]
        log.write("COMMAND " + subprocess.list2cmdline(invocation) + "\n")
        try:
            p = guarded_adb_run(invocation, env=env, stdout=subprocess.PIPE, stderr=subprocess.STDOUT,
                               text=True, encoding="utf-8", errors="replace", timeout=timeout)
        except subprocess.TimeoutExpired as exc:
            partial = exc.stdout or b""
            log.write(partial.decode("utf-8", errors="replace") if isinstance(partial, bytes) else partial)
            log.write(f"\nHOST_TIMEOUT seconds={timeout}\n")
            receipt["timeout_seconds"] = timeout
            raise
        log.write(p.stdout + "\n")
        print(p.stdout, flush=True)
        if p.returncode:
            raise RuntimeError(f"ADB exit code {p.returncode}")
        return p.stdout

    try:
        receipt["avd"] = require_target(run)
        build_file, build, apk, test_apk = verified_build(ROOT)
        receipt.update(build_receipt=build_file.relative_to(ROOT).as_posix(), apk_sha256=build["apk_sha256"],
                       test_apk_sha256=build["test_apk_sha256"], api=run("shell", "getprop", "ro.build.version.sdk").strip(),
                       hardware=run("shell", "getprop", "ro.hardware").strip())
        fixture = None
        test_class = args.test_class
        if args.camera_fixture_receipt:
            start_path = args.camera_fixture_receipt.resolve()
            if not start_path.is_relative_to(ROOT / "evidence") or not args.grant_camera:
                raise RuntimeError("A project emulator-start receipt and camera grant are required for this test")
            start = json.loads(start_path.read_bytes())
            fixture = check_camera_fixture(start, sdk, int(receipt["api"]), env)
            method, fixture_arg = CAMERA_FIXTURE_TESTS[fixture["kind"]]
            if test_class is None:
                test_class = f"de.dartvision.neo.CameraFrameDeviceTest#{method}"
            receipt.update(virtual_camera_fixture=fixture, camera_start_receipt=start_path.relative_to(ROOT).as_posix(),
                           verified_launcher_pid=start["pid"])
        existing_app = protect_install(run, "de.dartvision.neo.dev", build["apk_sha256"])
        existing_test = protect_install(run, "de.dartvision.neo.dev.test", build["test_apk_sha256"])
        if not existing_app:
            run("install", str(apk))
        if not existing_test:
            run("install", "-t", str(test_apk))
        from emulator_target import require_installed_package
        require_installed_package(run, "de.dartvision.neo.dev", build["apk_sha256"])
        require_installed_package(run, "de.dartvision.neo.dev.test", build["test_apk_sha256"])
        if args.grant_camera:
            run("shell", "pm", "grant", "de.dartvision.neo.dev", "android.permission.CAMERA")
        receipt["virtual_camera_permission_granted"] = args.grant_camera
        command = ["shell", "am", "instrument", "-w", "-r"]
        if test_class:
            command += ["-e", "class", test_class]
        if args.offline_speech_engine:
            command += ["-e", "neoTtsEngine", args.offline_speech_engine]
            receipt["offline_speech_engine"] = args.offline_speech_engine
        if fixture:
            command += ["-e", fixture_arg, fixture["sha256"]]
        output = run(*command, "de.dartvision.neo.dev.test/androidx.test.runner.AndroidJUnitRunner", timeout=300)
        parsed = parse_raw(output)
        receipt["instrumentation"] = parsed
        require_success(parsed, test_class, proof=("neoLiveCameraProof", fixture["sha256"]) if fixture else None)
        receipt.update(result="PASS", tests=parsed["counts"]["PASS"])

    except Exception as exc:
        receipt["error"] = str(exc)
        print(f"FAILED: {exc}", flush=True)
    finally:
        receipt["finished"] = datetime.now().astimezone().isoformat()
        log.close()
        (evidence / "receipt.json").write_text(json.dumps(receipt, indent=2), encoding="utf-8")
        print(f"Evidence: {evidence}", flush=True)
    return 0 if receipt["result"] == "PASS" else 1


from project_operation import guarded_call

if __name__ == "__main__":
    sys.exit(main())
