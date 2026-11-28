#!/usr/bin/env python3
"""Replay publisher throw and takeout stills through the compiled optical tracker."""
import argparse
import hashlib
import json
import os
from pathlib import Path
import shutil
import struct
import subprocess
import tempfile

import numpy as np

from dartscribe_contact_reference import FFMPEG_SHA256, camera_projection, load_group_assets, project, read_luma
from dartscribe_geometry import CARD, LICENSE, REVISION, require, read_board_reference
from recorded_board_replay import ROOT, hash_path
from build_binding import ENGINE_CLASSES, require_engine_classes, require_exact_sources, require_artifact, verified_build


STAGES = ("throw-0", "throw-1", "throw-2", "throw-3", "takeout-0", "takeout-1", "takeout-2")
BOARD_SIDE = 160
KOTLIN_VERSION = "2.2.21"
KOTLIN_SHA256 = "6558a3d233da56a20934b32159f9db5f86ed5816ef098f78a2c223dc6abb79dd"
TOOLS = ROOT / ".local-tools"
JAVA_SOURCE = ROOT / "tools/BoardRemovalReplay.java"


def evidence_path(path, exists):
    absolute = path.resolve()
    require(absolute.is_relative_to(ROOT / "evidence") and absolute.parent.is_dir() and
            (absolute.is_file() if exists else not absolute.exists()), "Invalid project evidence path")
    return absolute


def checked_json(path, digest):
    encoded = path.read_bytes()
    require(hashlib.sha256(encoded).hexdigest() == digest, f"Unexpected bytes: {path.name}")
    return json.loads(encoded)


def sample_coordinates():
    axis = (np.arange(BOARD_SIDE) + 0.5) * 2 / BOARD_SIDE - 1
    y, x = np.meshgrid(axis, axis, indexing="ij")
    inside = x * x + y * y <= 1
    # Publisher normalized y points up. The JVM sampler's row index increases downward.
    normalized = np.column_stack((x[inside], -y[inside]))
    return inside, normalized


def encode_views(dataset, ffmpeg):
    inside, coordinates = sample_coordinates()
    views, payloads = [], []
    require(len({group["group"] for group in dataset["source_groups"]}) == len(dataset["source_groups"]),
            "Duplicate publisher group")
    for group in dataset["source_groups"]:
        data, assets, cameras = load_group_assets(group)
        for camera in cameras:
            filenames = [f"{stage}-{camera}.jpg" for stage in STAGES]
            if not all(name in assets for name in filenames):
                continue
            reference = read_board_reference(data, camera)
            matrix, residuals = camera_projection(reference)
            width, height = reference["width"], reference["height"]
            px, py = np.floor(project(matrix, coordinates)).astype(int).T
            require(np.all((px >= 0) & (px < width) & (py >= 0) & (py < height)), "Board aperture leaves the camera image")
            image_records = []
            for name in filenames:
                path, source_sha256 = assets[name]
                luma = read_luma(ffmpeg, path, width, height)
                board = np.zeros((BOARD_SIDE, BOARD_SIDE), dtype=np.uint8)
                board[inside] = luma[py, px]
                pixels = board.tobytes()
                payloads.append(pixels)
                image_records.append(dict(name=name, sha256=source_sha256,
                                          luma_sha256=hashlib.sha256(pixels).hexdigest()))
            views.append(dict(group=group["group"], camera=camera, projection=residuals, sources=image_records))
    require(0 < len(views) <= 200, "No complete takeout views or replay too large")
    return views, struct.pack(">HB", len(views), len(STAGES)) + b"".join(payloads)


def jvm_replay(payload, path, build):
    counts = build.get("engine_junit", {})
    require(build.get("result") == "PASS" and type(build.get("gradle_exit_code")) is int and
            build["gradle_exit_code"] == 0 and type(counts.get("tests")) is int and counts["tests"] > 0 and
            all(type(counts.get(key)) is int and counts[key] == 0 for key in ("failures", "errors", "skipped")),
            "Build does not prove complete JVM execution")
    receipt_bytes = path.read_bytes()
    require(json.loads(receipt_bytes) == build, "Build receipt changed")
    receipt_digest = hashlib.sha256(receipt_bytes).hexdigest()
    require_exact_sources(ROOT, build["sources_sha256"])
    require_artifact(ROOT, build["apk"], build["apk_sha256"])
    require_artifact(ROOT, build["test_apk"], build["test_apk_sha256"])
    classes = ROOT / ENGINE_CLASSES
    class_sha256 = require_engine_classes(ROOT, build.get("engine_main_classes_sha256"))
    names = ("BoardImageChangeTracker", "BoardImageChangeObservation", "BoardLumaSample", "BoardLumaSampler")
    require(all(f"de/dartvision/neo/domain/{name}.class" in class_sha256 for name in names),
            "Required tracker classes missing")
    version_dir = TOOLS / "gradle-user-home/caches/modules-2/files-2.1/org.jetbrains.kotlin/kotlin-stdlib" / KOTLIN_VERSION
    libraries = sorted(version_dir.glob(f"*/kotlin-stdlib-{KOTLIN_VERSION}.jar"))
    require(len(libraries) == 1 and hash_path(libraries[0]) == KOTLIN_SHA256, "Unexpected Kotlin runtime")
    java = Path(os.environ["JAVA_HOME"]) / "bin/java.exe" if os.environ.get("JAVA_HOME") else shutil.which("java")
    require(java is not None, "Java is unavailable")
    with tempfile.TemporaryDirectory(dir=TOOLS) as directory:
        data = Path(directory) / "luma.bin"
        data.write_bytes(payload)
        # Execute private copies of precisely the verified bytes, not mutable build outputs.
        private = Path(directory)
        class_copy = private / "classes"
        for relative, digest in class_sha256.items():
            source = require_artifact(classes, relative, digest)
            target = class_copy / relative
            target.parent.mkdir(parents=True, exist_ok=True)
            shutil.copyfile(source, target)
            require(hash_path(target) == digest, "Class changed during snapshot")
        runtime = private / "kotlin-stdlib.jar"
        shutil.copyfile(libraries[0], runtime)
        require(hash_path(runtime) == KOTLIN_SHA256, "Runtime changed during snapshot")
        java_copy = private / JAVA_SOURCE.name
        java_bytes = JAVA_SOURCE.read_bytes()
        java_copy.write_bytes(java_bytes)
        java_digest = hashlib.sha256(java_bytes).hexdigest()
        require_engine_classes(ROOT, class_sha256)
        require_exact_sources(ROOT, build["sources_sha256"])
        require(hash_path(path) == receipt_digest, "Build receipt changed before launch")
        classpath = os.pathsep.join(map(str, (class_copy, runtime)))
        output = subprocess.check_output([str(java), "--class-path", classpath, str(java_copy), str(data)],
                                         cwd=ROOT, timeout=60, text=True, encoding="utf-8")
    return output, dict(source_build_receipt=path.relative_to(ROOT).as_posix(),
                        build_receipt_sha256=receipt_digest, class_sha256=class_sha256, kotlin_sha256=KOTLIN_SHA256,
                        replay_java_sha256=java_digest, replay_python_sha256=hash_path(Path(__file__)))


def decode_observations(text, views):
    records = text.splitlines()
    require(len(records) == len(views) * len(STAGES) * 3, "Incomplete tracker output")
    for index, line in enumerate(records):
        view, stage, sample, state, offset, regions, added, removed = line.split("\t")
        expected_view, remainder = divmod(index, len(STAGES) * 3)
        expected_stage, expected_sample = divmod(remainder, 3)
        require((int(view), int(stage), int(sample)) == (expected_view, expected_stage, expected_sample),
                "Unordered tracker output")
        observations = views[expected_view].setdefault("observations", {})
        observations.setdefault(STAGES[expected_stage], []).append(dict(state=state, global_offset=int(offset),
                                                                        regions=int(regions), added=int(added),
                                                                        removed=int(removed)))


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--manifest", required=True, type=Path)
    parser.add_argument("--manifest-sha256", required=True)
    parser.add_argument("--build-receipt", required=True, type=Path)
    parser.add_argument("--output", required=True, type=Path)
    args = parser.parse_args()
    return guarded_call(ROOT, 'dartscribe_takeout_replay.py', lambda: execute(args))


def execute(args):
    manifest = evidence_path(args.manifest, exists=True)
    build_path = evidence_path(args.build_receipt, exists=True)
    latest_path, latest_build, _, _ = verified_build(ROOT)
    require(build_path == latest_path, "Only the latest successful build receipt is permitted")
    output = evidence_path(args.output, exists=False)
    dataset = checked_json(manifest, args.manifest_sha256)
    require(dataset["dataset"] == CARD and dataset["version"] == REVISION and dataset["license"] == LICENSE,
            "Unexpected publisher revision or license")
    ffmpeg = TOOLS / "ffmpeg-9.1-essentials/ffmpeg.exe"
    require(hash_path(ffmpeg) == FFMPEG_SHA256, "Unexpected FFmpeg SHA-256")
    views, payload = encode_views(dataset, ffmpeg.resolve())
    observed, runtime = jvm_replay(payload, build_path, latest_build)
    decode_observations(observed, views)
    report = dict(result="PASS", type="publisher-still-tracker-replay", source=dataset["dataset"],
                  revision=REVISION, license=LICENSE, manifest_sha256=args.manifest_sha256, ffmpeg_sha256=FFMPEG_SHA256,
                  input_sha256=hashlib.sha256(payload).hexdigest(), jvm=runtime, camera_views=views,
                  repeated_still_samples_per_stage=3, synthetic_sample_interval_ns=80_000_000,
                  live_camera=False, physical_app_test=False, automatic_scoring_verified=False)
    with output.open("x", encoding="utf-8") as stream:
        stream.write(json.dumps(report, indent=2, allow_nan=False) + "\n")
    print(f"Replayed {len(views)} camera views of {len({v['group'] for v in views})} publisher sequences.")


from project_operation import guarded_call

if __name__ == "__main__":
    raise SystemExit(main())
