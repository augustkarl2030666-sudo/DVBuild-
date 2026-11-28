#!/usr/bin/env python3
"""Package or run a verified board video replay in the project emulator."""
import argparse
from datetime import datetime
from fractions import Fraction
from hashlib import file_digest, sha256
import json
import os
from pathlib import Path
import re
import subprocess
from tempfile import TemporaryDirectory
from time import monotonic, sleep
from uuid import uuid4
from zipfile import ZIP_STORED, ZipFile
from replay_timing import validate_timeline, audit_processing
from instrumentation_result import parse_raw, require_success
from build_binding import verified_build as verify_latest_build
from project_operation import guarded_adb_run
from emulator_target import SERIAL, require_target, protect_install, require_installed_package

ROOT = Path(__file__).resolve().parents[1]
CACHE = ROOT / ".local-tools/reference-video"
APP_ID = "de.dartvision.neo.dev"
REPLAY_TEST = "de.dartvision.neo.RecordedBoardReplayDeviceTest"
DIGEST = re.compile(r"[0-9a-f]{64}")


def parse_framehash(text, width, height):
    if "#hash: SHA256" not in text.splitlines() or f"#dimensions 0: {width}x{height}" not in text.splitlines():
        raise ValueError("Framehash format or dimensions do not match the video")
    header = re.search(r"(?m)^#tb 0: (\d+/\d+)\r?$", text)
    if not header:
        raise ValueError("Video time base missing")
    interval = Fraction(header[1]) * 1_000_000_000
    result = []
    for line in text.splitlines():
        if not line.strip() or line.startswith("#"):
            continue
        stream, _dts, pts, duration, size, digest = (v.strip() for v in line.split(","))
        index = len(result)
        timestamp = interval * int(pts)
        if (stream != "0" or int(pts) != index or int(duration) != 1 or int(size) != width * height
                or not DIGEST.fullmatch(digest) or timestamp.denominator != 1):
            raise ValueError(f"Unexpected decoded frame at index {index}")
        result.append(dict(index=index, timestamp_ns=int(timestamp), source_gray_sha256=digest))
    if not result or interval <= 0:
        raise ValueError("No valid decoded frames")
    return result


def hash_path(path):
    with path.open("rb") as stream:
        return file_digest(stream, "sha256").hexdigest()


def checked_file(path, expected, parent):
    target = (ROOT / path).resolve()
    if not target.is_relative_to(parent.resolve()) or hash_path(target) != expected:
        raise ValueError(f"Path or SHA-256 verification failed for {target.name}")
    return target


def verified_build():
    return verify_latest_build(ROOT)

def emulator_invoker(log):
    sdk = Path(os.environ.get("ANDROID_HOME") or os.environ.get("ANDROID_SDK_ROOT")
               or str(Path(os.environ["LOCALAPPDATA"]) / "Android/Sdk"))
    adb = [str(sdk / "platform-tools/adb.exe"), "-s", SERIAL]

    env = os.environ.copy()
    env["ANDROID_USER_HOME"] = str(ROOT / ".local-tools/android")

    def invoke(*command, input_stream=None, timeout=45):
        invocation = adb + list(command)
        try:
            proc = guarded_adb_run(invocation, stdin=input_stream, stdout=subprocess.PIPE,
                                  stderr=subprocess.PIPE, timeout=timeout, cwd=ROOT, env=env)
        except subprocess.TimeoutExpired as exc:
            with log.open("ab") as stream:
                stream.write(("$ " + subprocess.list2cmdline(invocation) + "\n").encode())
                if not command or command[0] != "exec-out":
                    stream.write(exc.stdout or b"")
                stream.write(exc.stderr or b"")
                stream.write(f"\nHOST_TIMEOUT seconds={timeout}\n".encode())
            raise
        with log.open("ab") as stream:
            stream.write(("$ " + subprocess.list2cmdline(adb + list(command)) + "\n").encode())
            if not command or command[0] != "exec-out":
                stream.write(proc.stdout)
            stream.write(proc.stderr + b"\n")
        proc.check_returncode()
        return proc.stdout

    return invoke


def upload_replay(invoke, apk, test_apk, archive, name, expected_hash):
    require_target(invoke)
    apk_hash, test_hash = hash_path(apk), hash_path(test_apk)
    existing_app = protect_install(invoke, APP_ID, apk_hash)
    existing_test = protect_install(invoke, APP_ID + '.test', test_hash)
    if not existing_app:
        invoke("install", str(apk))
    if not existing_test:
        invoke("install", "-t", str(test_apk))
    require_installed_package(invoke, APP_ID, apk_hash)
    require_installed_package(invoke, APP_ID + '.test', test_hash)
    remote = f"cache/{name}.zip"
    with archive.open("rb") as stream:
        invoke("exec-in", "run-as", APP_ID, "dd", f"of={remote}", "bs=65536", input_stream=stream, timeout=90)
    expected_bytes = archive.stat().st_size
    deadline = monotonic() + 15
    # The exec-in client can exit before the device has finished draining its input.
    while int(invoke("shell", "run-as", APP_ID, "stat", "-c", "%s", remote)) < expected_bytes:
        if monotonic() >= deadline:
            raise ValueError("Emulator replay ZIP did not finish writing")
        sleep(.25)
    device_hash = invoke("shell", "run-as", APP_ID, "sha256sum", remote).split()[0].decode()
    if device_hash != expected_hash:
        raise ValueError("Emulator replay ZIP hash changed during transfer")


def verify_number_windows(report, payload):
    side = report["side"]
    rows = report["windows"]
    if side != 48 or len(rows) != 40:
        raise ValueError("Unexpected number-window grid")
    size = side * side
    offset = 0
    for position, row in enumerate(rows):
        layout = "UPRIGHT" if position < 20 else "RADIAL"
        if row["layout"] != layout or row["slot"] != position % 20 or type(row["available"]) is not bool:
            raise ValueError("Number windows are out of slot order")
        if row["available"]:
            if row.get("byte_offset") != offset:
                raise ValueError("Noncontiguous number-window payload")
            offset += size
        elif "byte_offset" in row:
            raise ValueError("Unavailable number window has pixel bytes")
    if offset == 0 or len(payload) != offset or sha256(payload).hexdigest() != report["sha256"]:
        raise ValueError("Number-window bytes do not match the report")
    return offset // size


def prepare(args):
    evidence = args.source_evidence.resolve()
    if not evidence.is_relative_to((ROOT / "evidence").resolve()):
        raise ValueError("Source evidence must belong to this project")
    source = json.loads((evidence / "reference-video-download.json").read_bytes())
    decoded = json.loads((evidence / "reference-video-decode.json").read_bytes())
    tool = json.loads((evidence / "ffmpeg-tool-verification.json").read_bytes())
    record = next(item for item in source["videos"] if Path(item["local_ignored_file"]).stem == args.video)
    fixture = next(item for item in decoded["fixtures"] if item["source_sha256"] == record["sha256"])
    stream = fixture["ffprobe"]
    width, height = stream["width"], stream["height"]
    framehash = checked_file(evidence / fixture["framehash"], fixture["framehash_sha256"], evidence)
    frames = parse_framehash(framehash.read_text(encoding="utf-8"), width, height)
    if len(frames) != fixture["decoded_frames"] or len(frames) != record["declared_frames"]:
        raise ValueError("Frame totals disagree")
    end = len(frames) if args.count is None else args.start + args.count
    if not 0 <= args.start < end <= len(frames):
        raise ValueError("Requested frame range is outside the video")
    frames = frames[args.start:end]
    original = checked_file(record["local_ignored_file"], record["sha256"], CACHE)
    ffmpeg_entry = tool["files"]["ffmpeg.exe"]
    ffmpeg = checked_file(ffmpeg_entry["path"], ffmpeg_entry["sha256"], ROOT / ".local-tools")
    archive = args.output.resolve()
    if not archive.is_relative_to(CACHE.resolve()) or archive.suffix != ".zip" or archive.exists():
        raise ValueError("Output must be a new ZIP in the ignored reference-video cache")
    archive.parent.mkdir(parents=True, exist_ok=True)
    with TemporaryDirectory(prefix="board-replay-", dir=archive.parent) as temp:
        decoded_frames = Path(temp).resolve()
        if not decoded_frames.is_relative_to(CACHE.resolve()):
            raise ValueError("Decoded frame directory is outside the cache")
        command = [str(ffmpeg), "-v", "error", "-nostdin", "-threads", "1", "-i", str(original),
                   "-map", "0:v:0", "-vf", f"select=between(n\\,{args.start}\\,{end - 1})",
                   "-fps_mode", "passthrough", "-c:v", "png", "-threads:v", "1",
                   "-pix_fmt", "rgb24", "-frame_pts", "1", "-n", str(decoded_frames / "%04d.png")]
        subprocess.run(command, check=True, cwd=ROOT, timeout=120)
        pngs = [decoded_frames / f'{frame["index"]:04d}.png' for frame in frames]
        if set(decoded_frames.glob("*.png")) != set(pngs):
            raise ValueError("Decoded PNG timestamps do not match the source framehash")
        for frame, png in zip(frames, pngs):
            frame.update(name=f'{frame["index"]:05d}.png', png_sha256=hash_path(png))
        manifest = dict(schema=1, kind="external-recorded-video-development", source=record["source"],
                        source_video_sha256=record["sha256"], source_framehash_sha256=fixture["framehash_sha256"],
                        ffmpeg_sha256=ffmpeg_entry["sha256"], width=width, height=height, frames=frames,
                        ground_truth=False, physical_validation_proof=False)
        with ZipFile(archive, "x", compression=ZIP_STORED) as bundle:
            bundle.writestr("manifest.json", json.dumps(manifest, ensure_ascii=False, indent=2) + "\n")
            for frame, png in zip(frames, pngs):
                bundle.write(png, frame["name"])
    print(json.dumps(dict(archive=archive.relative_to(ROOT).as_posix(), archive_sha256=hash_path(archive),
                          frames=len(frames), start=args.start, end_exclusive=end), indent=2))


def run(args):
    archive = args.archive.resolve()
    if not archive.is_relative_to(CACHE.resolve()) or archive.suffix != ".zip":
        raise ValueError("Replay ZIP must belong to the ignored reference-video cache")
    with ZipFile(archive) as bundle:
        manifest_bytes = bundle.read("manifest.json")
        manifest = json.loads(manifest_bytes)
        validate_timeline(manifest["frames"])
        expected = ["manifest.json"] + [row["name"] for row in manifest["frames"]]
        if bundle.namelist() != expected or not manifest["frames"] or len(expected) > 601:
            raise ValueError("Unexpected replay ZIP contents")
        for row in manifest["frames"]:
            if sha256(bundle.read(row["name"])).hexdigest() != row["png_sha256"]:
                raise ValueError("Replay PNG SHA-256 mismatch")

    receipt_path, build, apk, test_apk = verified_build()

    now = datetime.now().astimezone()
    evidence = ROOT / "evidence" / now.strftime("%Y-%m-%d/recorded-board-replay-%H%M%S-%f")
    evidence.mkdir(parents=True)
    log = evidence / "instrumentation.log"
    receipt = dict(type="recorded-camera-replay", checked=now.isoformat(), result="FAIL",
                   physical_device_test=False, physical_camera_test=False, ground_truth=False,
                   archive_sha256=hash_path(archive), manifest_sha256=sha256(manifest_bytes).hexdigest(),
                   apk_sha256=build["apk_sha256"], test_apk_sha256=build["test_apk_sha256"],
                   build_receipt=receipt_path.relative_to(ROOT).as_posix())

    invoke = emulator_invoker(log)
    try:
        name = "board-replay-" + uuid4().hex
        upload_replay(invoke, apk, test_apk, archive, name, receipt["archive_sha256"])
        (evidence / "manifest.json").write_bytes(manifest_bytes)
        arguments = ["-e", "class", REPLAY_TEST, "-e", "boardReplay", name,
                     "-e", "boardReplayManifestSha256", receipt["manifest_sha256"]]
        if args.number_windows:
            arguments += ["-e", "boardReplayNumberWindows", "1"]
        output = invoke("shell", "am", "instrument", "-w", "-r", *arguments,
                        APP_ID + ".test/androidx.test.runner.AndroidJUnitRunner", timeout=900)
        parsed = parse_raw(output)
        receipt["instrumentation"] = parsed
        require_success(parsed, REPLAY_TEST + "#inspectRecordedBoardWithoutPublishingAnyScores", 1)
        predictions = invoke("exec-out", "run-as", APP_ID, "cat", f"cache/{name}.json")
        result = json.loads(predictions)
        recorded = result["frames"]
        if (result["manifest_sha256"] != receipt["manifest_sha256"]
                or result["source_video_sha256"] != manifest["source_video_sha256"]
                or result["source"] != "external-recorded-video-development" or result["physical_validation_proof"]
                or result["automatic_scoring"] or len(recorded) != len(manifest["frames"])):
            raise ValueError("Replay report does not match the no-scoring development contract")
        receipt["replay_timing"] = audit_processing(manifest["frames"], recorded)
        (evidence / "predictions.json").write_bytes(predictions)
        if args.number_windows:
            destination = (CACHE / "number-windows" / name).resolve()
            if not destination.is_relative_to(CACHE.resolve()):
                raise ValueError("Number windows escaped the project cache")
            captured = []
            for row in recorded:
                window_report = row.get("number_windows")
                if window_report is None:
                    continue
                filename = f'{name}-{row["index"]}-windows.bin'
                payload = invoke("exec-out", "run-as", APP_ID, "cat", f"cache/{filename}")
                count = verify_number_windows(window_report, payload)
                destination.mkdir(parents=True, exist_ok=True)
                local = destination / filename
                with local.open("xb") as stream:
                    stream.write(payload)
                captured.append(dict(index=row["index"], frames_sha256=row["png_sha256"], bytes=len(payload),
                                     sha256=window_report["sha256"], available_windows=count, path=local.relative_to(ROOT).as_posix()))
            receipt["number_window_exports"] = captured
        receipt.update(result="PASS", report_sha256=sha256(predictions).hexdigest(), frames=len(recorded))
    except Exception as exc:
        if isinstance(exc, subprocess.TimeoutExpired):
            receipt["timeout_seconds"] = exc.timeout
        receipt["error"] = str(exc)
    finally:
        (evidence / "receipt.json").write_text(json.dumps(receipt, indent=2) + "\n", encoding="utf-8")
        print(json.dumps(receipt, indent=2))
        print(f"Evidence: {evidence}")
    return 0 if receipt["result"] == "PASS" else 1


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    sub = parser.add_subparsers(dest="action", required=True)
    prep = sub.add_parser("prepare")
    prep.add_argument("--source-evidence", required=True, type=Path)
    prep.add_argument("--video", required=True)
    prep.add_argument("--start", default=0, type=int)
    prep.add_argument("--count", type=int)
    prep.add_argument("--output", required=True, type=Path)
    playback = sub.add_parser("run")
    playback.add_argument("archive", type=Path)
    playback.add_argument("--number-windows", action="store_true", help="Export decoded number windows to the ignored cache")
    args = parser.parse_args()
    if args.action == "prepare":
        prepare(args)
        return 0
    from project_operation import guarded_call
    return guarded_call(ROOT, 'recorded_board_replay.py', lambda: run(args))


if __name__ == "__main__":
    raise SystemExit(main())
