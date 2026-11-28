#!/usr/bin/env python3
"""Replay a pinned sample of Dartscribe still images and compare named board crossings."""
from instrumentation_result import parse_raw, require_success
import argparse
from collections import Counter
from datetime import datetime
from hashlib import sha1, sha256
import json
from math import ceil, dist, floor, isfinite
from pathlib import Path
import re
from statistics import median
from urllib.request import Request, urlopen
from uuid import uuid4
from zipfile import ZIP_STORED, ZipFile, ZipInfo

from recorded_board_replay import APP_ID, ROOT, emulator_invoker, hash_path, upload_replay, verified_build

REPOSITORY = "geforcefan/dartscribe"
REVISION = "5d34cb7ee64501d13192faa24b49db791c3f5ac5"
CARD = f"https://huggingface.co/datasets/{REPOSITORY}"
API = f"https://huggingface.co/api/datasets/{REPOSITORY}"
LICENSE = "https://creativecommons.org/licenses/by-sa/4.0/"
CACHE = ROOT / ".local-tools/dartscribe"
KIND = "dartscribe-publisher-still-image-development"
CROP_KIND = "dartscribe-label-informed-crop-diagnostic"
REPLAY_TEST = "de.dartvision.neo.LabeledBoardReplayDeviceTest#reportImageGeometryForExternalComparison"
SECTORS = (20, 1, 18, 4, 13, 6, 10, 15, 2, 17, 3, 19, 7, 16, 8, 11, 14, 9, 12, 5)
BOUNDARIES = {f"Between{a}And{b}": index for index, (a, b) in enumerate(zip(SECTORS, SECTORS[1:] + SECTORS[:1]))}
RINGS = ("DoubleOuter", "DoubleInner", "TrebleOuter", "TrebleInner")
MEASUREMENTS = ("board_diameter", "double_outer_diameter", "double_bed_size", "treble_outer_diameter",
                "treble_bed_size", "bull_outer_diameter", "bull_inner_diameter")
BOARD_INDEXES = (0, 29, 58, 87, 116, 145, 174, 203)
SESSION_INDEXES = (0, 8, 17, 26)


def require(condition, message):
    if not condition:
        raise ValueError(message)


def image_point(point, width, height):
    x, y = point["x"], point["y"]
    require(type(x) in (float, int) and type(y) in (float, int) and 0 <= x <= width and 0 <= y <= height,
            "Reference point outside the source image")
    return [x, y]


def read_board_reference(data, camera_name):
    board = {key: data["board"][key] for key in MEASUREMENTS}
    require(all(type(n) in (int, float) and isfinite(n) and n > 0 for n in board.values()),
            "Invalid reference measurements")
    radii = (board["bull_inner_diameter"] / 2, board["bull_outer_diameter"] / 2,
             board["treble_outer_diameter"] / 2 - board["treble_bed_size"], board["treble_outer_diameter"] / 2,
             board["double_outer_diameter"] / 2 - board["double_bed_size"], board["double_outer_diameter"] / 2,
             board["board_diameter"] / 2)
    require(all(a < b for a, b in zip(radii, radii[1:])), "Reference rings are not ordered")
    matching = [camera for camera in data["cameras"] if camera["name"] == camera_name]
    require(len(matching) == 1, "Expected one matching camera annotation")
    camera = matching[0]
    width, height = (camera["resolution"][key] for key in ("width", "height"))
    require(all(type(n) is int and 0 < n <= 4096 for n in (width, height)) and width * height <= 8_000_000,
            "Reference image dimensions exceed replay limits")
    source = camera["board_points"]
    crossings = {}
    for wire in source["crossings"]:
        ring, boundary = wire["ring_wire"], wire["radial_wire"]
        require(ring in RINGS and boundary in BOUNDARIES, "Unknown ring or sector boundary")
        slot = str(BOUNDARIES[boundary])
        points = crossings.setdefault(ring, {})
        require(slot not in points, "Duplicate reference crossing")
        points[slot] = image_point(wire["position"], width, height)
    require(bool(crossings), "Reference has no marked crossings")
    return dict(width=width, height=height, board=board, bull=image_point(source["bull"], width, height), crossings=crossings)


def compare_proposal(reference, prediction):
    if prediction is None:
        return None
    residuals = []
    annotated = sum(len(points) for points in reference["crossings"].values())
    for ring, points in reference["crossings"].items():
        proposed = prediction["crossings"].get(ring, [None] * 20)
        require(len(proposed) == 20, "Invalid predicted sector grid")
        for slot, point in points.items():
            estimate = proposed[int(slot)]
            if estimate is not None:
                residuals.append(dist(point, estimate))
    residuals.sort()
    return dict(annotated_crossings=annotated, mapped_crossings=len(residuals),
                bull_px=dist(reference["bull"], prediction["bull"]) if prediction["bull"] is not None else None,
                median_crossing_px=median(residuals) if residuals else None,
                p95_crossing_px=residuals[ceil(len(residuals) * .95) - 1] if residuals else None)


def marked_crop(reference):
    points = reference["crossings"].get("DoubleOuter", {})
    require(len(points) >= 12, "Too few marked outer crossings for the diagnostic crop")
    xs, ys = zip(*points.values())
    left, right = min(xs), max(xs)
    top, bottom = min(ys), max(ys)
    margin_x = (right - left) * .35
    margin_y = (bottom - top) * .35
    require(margin_x > 0 and margin_y > 0, "Degenerate diagnostic crop")
    return [max(0, floor(left - margin_x)), max(0, floor(top - margin_y)),
            min(reference["width"], ceil(right + margin_x)), min(reference["height"], ceil(bottom + margin_y))]


def fetch(url, limit):
    request = Request(url, headers={"User-Agent": "DartVision-NEO-reference-replay"})
    with urlopen(request, timeout=25) as response:
        payload = response.read(limit + 1)
    require(len(payload) <= limit, "Publisher resource exceeds the expected size")
    return payload


def tree(folder):
    return json.loads(fetch(f"{API}/tree/{REVISION}/{folder}?recursive=false", 400_000))


def source_file(entry):
    relative = entry["path"]
    require(re.fullmatch(r"(?:boards|throws)/[0-9a-fT-]+(?:/[0-9T-]+)?/(?:data\.yaml|[a-z0-9-]+\.jpg)", relative),
            "Unexpected publisher path")
    target = cache_file(CACHE / REVISION / relative)
    size = entry["size"]
    require(type(size) is int and 0 < size <= 4_000_000, "Publisher asset size out of range")
    url = f"{CARD}/resolve/{REVISION}/{relative}"
    payload = target.read_bytes() if target.is_file() else fetch(url, size)
    digest = sha256(payload).hexdigest()
    if "lfs" in entry:
        expected = entry["lfs"]["oid"]
        require(digest == expected, f"Publisher LFS SHA-256 mismatch for {relative}")
    else:
        git_blob = f"blob {len(payload)}\0".encode() + payload
        require(sha1(git_blob).hexdigest() == entry["oid"], f"Publisher Git object hash mismatch for {relative}")
    require(len(payload) == size, f"Publisher byte count mismatch for {relative}")
    if not target.is_file():
        target.parent.mkdir(parents=True, exist_ok=True)
        with target.open("xb") as stream:
            stream.write(payload)
    return payload, digest


def selected_groups():
    boards = sorted(row["path"] for row in tree("boards") if row["type"] == "directory")
    sessions = sorted(row["path"] for row in tree("throws") if row["type"] == "directory")
    require(len(boards) == 204 and len(sessions) == 27, "Pinned publisher tree changed")
    for index in BOARD_INDEXES:
        yield boards[index], "board-photo", ("device-0",)
    for index in SESSION_INDEXES:
        groups = sorted(row["path"] for row in tree(sessions[index]) if row["type"] == "directory")
        yield groups[0], "throw-session-empty-board", ("device-0", "device-1", "device-2")


def cache_file(path):
    resolved = path.resolve()
    cache = CACHE.resolve()
    require(cache.is_relative_to(ROOT.resolve()) and resolved.is_relative_to(cache),
            "Replay files belong in the ignored Dartscribe cache")
    return resolved


def prepare(output, use_marked_crop):
    import yaml  # The pinned MIT-licensed parser is needed only for preparing publisher annotations.

    archive = cache_file(output)
    annotations = archive.with_suffix(".references.json")
    require(archive.suffix == ".zip" and not archive.exists() and not annotations.exists(), "Expected new replay paths")
    board_images, references, originals = [], [], []
    for group, source, cameras in selected_groups():
        entries = {entry["path"].rsplit("/", 1)[-1]: entry for entry in tree(group) if entry["type"] == "file"}
        label_bytes, label_hash = source_file(entries["data.yaml"])
        data = yaml.safe_load(label_bytes)
        for camera in cameras:
            image_name = f"{camera}.jpg" if source == "board-photo" else f"throw-0-{camera}.jpg"
            entry = entries[image_name]
            jpeg, image_hash = source_file(entry)
            require(jpeg.startswith(b"\xff\xd8") and jpeg.endswith(b"\xff\xd9"), "Expected original JPEG")
            reference = read_board_reference(data, camera)
            index = len(board_images)
            image_row = dict(index=index, name=f"{index:04d}.jpg", image_sha256=image_hash,
                             width=reference["width"], height=reference["height"])
            if use_marked_crop:
                image_row["analysis_crop"] = marked_crop(reference)
            board_images.append(image_row)
            references.append(dict(index=index, image_sha256=image_hash, annotation_sha256=label_hash,
                                   source_path=entry["path"], source_group=group, source_kind=source, camera=camera,
                                   **reference))
            originals.append(jpeg)
    kind = CROP_KIND if use_marked_crop else KIND
    manifest = dict(schema=1, kind=kind, revision=REVISION, images=board_images)
    with ZipFile(archive, "x", compression=ZIP_STORED) as bundle:
        bundle.writestr(ZipInfo("manifest.json"), json.dumps(manifest, indent=2) + "\n")
        for item, jpeg in zip(board_images, originals):
            bundle.writestr(ZipInfo(item["name"]), jpeg)
    selection = "fixed geometry development sample with label-informed crops" if use_marked_crop else "fixed geometry development sample"
    reference_data = dict(schema=1, revision=REVISION, license=LICENSE, source=CARD, author="Ercan Akyürek",
                          archive_sha256=hash_path(archive), selection=selection, images=references)
    with annotations.open("x", encoding="utf-8") as stream:
        json.dump(reference_data, stream, ensure_ascii=False, indent=2)
        stream.write("\n")
    print(json.dumps(dict(archive=archive.relative_to(ROOT).as_posix(), archive_sha256=reference_data["archive_sha256"],
                          reference=annotations.relative_to(ROOT).as_posix(), reference_sha256=hash_path(annotations),
                          images=len(board_images)), indent=2))


def evaluate(reference, predictions):
    require(len(reference["images"]) == len(predictions["images"]), "Prediction image count differs")
    results = []
    for source, predicted in zip(reference["images"], predictions["images"]):
        require(all(source[key] == predicted[key] for key in ("index", "image_sha256", "width", "height")),
                "Prediction image identity or geometry differs")
        count = sum(len(points) for points in source["crossings"].values())
        results.append(dict(index=source["index"], source_path=source["source_path"], group=source["source_group"],
                            source_kind=source["source_kind"], camera=source["camera"], annotation_sha256=source["annotation_sha256"],
                            image_sha256=source["image_sha256"], board=source["board"], annotated_crossings=count,
                            board_state=predicted["board_state"], ring_state=predicted["ring_state"],
                            sector_state=predicted["sector_state"], orientation_state=predicted["orientation_state"],
                            calibration_metrics=compare_proposal(source, predicted["calibration"])))
    return dict(selection=reference["selection"], image_count=len(results), source_kind_counts=dict(Counter(x["source_kind"] for x in results)),
                source_groups=len({r["group"] for r in results}), board_states=dict(Counter(x["board_state"] for x in results)),
                calibration_proposals=sum(x["calibration_metrics"] is not None for x in results),
                independently_verified_contact_points=False, physical_app_validation=False, images=results)


def run(path, reference_sha256, trace):
    archive = cache_file(path)
    reference_path = cache_file(archive.with_suffix(".references.json"))
    reference_bytes = reference_path.read_bytes()
    require(sha256(reference_bytes).hexdigest() == reference_sha256, "Expected reference SHA-256 differs")
    reference = json.loads(reference_bytes)
    digest = hash_path(archive)
    require(reference["revision"] == REVISION and reference["archive_sha256"] == digest, "Reference bundle does not match the archive")
    with ZipFile(archive) as bundle:
        manifest_bytes = bundle.read("manifest.json")
        manifest = json.loads(manifest_bytes)
        kind = manifest["kind"]
        require(kind in (KIND, CROP_KIND) and manifest["revision"] == REVISION, "Unexpected source manifest")
        images = manifest["images"]
        require(0 < len(images) == len(reference["images"]) <= 100, "Reference and replay image counts differ")
        require(bundle.namelist() == ["manifest.json"] + [row["name"] for row in images], "Unexpected archive entries")
        for row, ref in zip(images, reference["images"]):
            require(all(row[key] == ref[key] for key in ("index", "image_sha256", "width", "height")),
                    "Reference does not describe the selected original image")
            crop = row.get("analysis_crop")
            require(crop == (marked_crop(ref) if kind == CROP_KIND else None), "Unexpected analysis crop")
            require(sha256(bundle.read(row["name"])).hexdigest() == row["image_sha256"], "Replay JPEG SHA-256 mismatch")
    build_path, build, apk, test_apk = verified_build()
    now = datetime.now().astimezone()
    evidence = ROOT / "evidence" / now.strftime("%Y-%m-%d/dartscribe-replay-%H%M%S-%f")
    evidence.mkdir(parents=True)
    invoke = emulator_invoker(evidence / "instrumentation.log")
    receipt = dict(result="FAIL", checked=now.isoformat(), kind=kind, label_informed_crop=kind == CROP_KIND,
                   source=CARD, revision=REVISION, license=LICENSE,
                   archive_sha256=digest, reference_sha256=reference_sha256,
                   manifest_sha256=sha256(manifest_bytes).hexdigest(),
                   build_receipt=build_path.relative_to(ROOT).as_posix(), apk_sha256=build["apk_sha256"],
                   test_apk_sha256=build["test_apk_sha256"], physical_device_test=False)
    try:
        name = "dartscribe-replay-" + uuid4().hex
        upload_replay(invoke, apk, test_apk, archive, name, digest)
        arguments = ["-e", "class", REPLAY_TEST, "-e", "labeledBoardReplay", name,
                     "-e", "labeledBoardManifestSha256", receipt["manifest_sha256"]]
        if trace:
            arguments += ["-e", "labeledBoardTrace", "1"]
        output = invoke("shell", "am", "instrument", "-w", "-r", *arguments,
                        APP_ID + ".test/androidx.test.runner.AndroidJUnitRunner", timeout=300)
        marker = re.findall(rb"(?m)^INSTRUMENTATION_STATUS: neoLabeledReplaySha256=([a-f0-9]{64})\r?$", output)
        parsed = parse_raw(output)
        receipt["instrumentation"] = parsed
        require(len(marker) == 1, "Labeled replay instrumentation marker missing")
        require_success(parsed, REPLAY_TEST, 1, proof=("neoLabeledReplaySha256", marker[0].decode()))
        payload = invoke("exec-out", "run-as", APP_ID, "cat", f"cache/{name}.json")
        require(sha256(payload).hexdigest() == marker[0].decode(), "Native replay report SHA-256 mismatch")
        predictions = json.loads(payload)
        require(predictions["manifest_sha256"] == receipt["manifest_sha256"] and predictions["kind"] == kind,
                "Native replay report is not bound to input")
        for row, result in zip(images, predictions["images"]):
            expected_crop = row.get("analysis_crop", [0, 0, row["width"], row["height"]])
            require(result["analysis_crop"] == expected_crop, "Native report used a different analysis crop")
        scored = evaluate(reference, predictions)
        scored["label_informed_crop"] = kind == CROP_KIND
        (evidence / "manifest.json").write_bytes(manifest_bytes)
        (evidence / "predictions.json").write_bytes(payload)
        (evidence / "geometry-evaluation.json").write_text(json.dumps(scored, indent=2) + "\n", encoding="utf-8")
        receipt.update(result="PASS", predictor=predictions["predictor_id"], image_count=scored["image_count"],
                       calibration_proposals=scored["calibration_proposals"], report_sha256=sha256(payload).hexdigest())
    except Exception as error:
        receipt["error"] = str(error)
    finally:
        (evidence / "receipt.json").write_text(json.dumps(receipt, indent=2) + "\n", encoding="utf-8")
        print(json.dumps(receipt, indent=2))
        print(f"Evidence: {evidence}")
    return 0 if receipt["result"] == "PASS" else 1


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    sub = parser.add_subparsers(dest="action", required=True)
    prep = sub.add_parser("prepare")
    prep.add_argument("archive", type=Path)
    prep.add_argument("--marked-crop", action="store_true", help="Use publisher markings only for a diagnostic crop")
    replay = sub.add_parser("run")
    replay.add_argument("archive", type=Path)
    replay.add_argument("--reference-sha256", required=True, help="SHA-256 printed by prepare")
    replay.add_argument("--trace", action="store_true", help="Record intermediate detector observations")
    args = parser.parse_args()
    if args.action == "prepare":
        prepare(args.archive, args.marked_crop)
        return 0
    from project_operation import guarded_call
    return guarded_call(ROOT, 'dartscribe_geometry.py', lambda: run(args.archive, args.reference_sha256, args.trace))


if __name__ == "__main__":
    raise SystemExit(main())
