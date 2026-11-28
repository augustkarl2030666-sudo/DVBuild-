#!/usr/bin/env python3
"""Project publisher detections into source pictures for a development-only comparison."""
import argparse
from datetime import datetime
from hashlib import sha256
import json
from math import cos, sin, tau
from pathlib import Path
import re
import subprocess

import numpy as np

from dartscribe_geometry import CARD, CACHE, LICENSE, REVISION, RINGS, cache_file, read_board_reference, require
from recorded_board_replay import ROOT, hash_path

FIT_RINGS = ("DoubleOuter", "TrebleInner")
FFMPEG_SHA256 = "ed8f66cb877087a96f5bbb40a2944f0e764f2ad8870d5cb647360d912e62bc07"
GROUP_PATH = re.compile(r"throws/[0-9a-f-]+/[0-9T-]+")
IMAGE_NAME = re.compile(r"(?:throw-[0-3]|takeout-[0-2])-(device-[0-2]|iphone-1)\.jpg")


def board_crossing(radius, boundary):
    angle = (boundary + 0.5) * tau / 20
    return (radius * sin(angle), radius * cos(angle))


def project(matrix, points):
    points = np.asarray(points, dtype=np.float64).reshape((-1, 2))
    homogeneous = np.column_stack((points, np.ones(len(points)))) @ matrix.T
    denominator = homogeneous[:, 2]
    require(np.isfinite(homogeneous).all() and (denominator > 1e-8).all(), "Invalid projectivity denominator")
    return homogeneous[:, :2] / denominator[:, None]


def fit_homography(points, pixels):
    points = np.asarray(points, dtype=np.float64)
    pixels = np.asarray(pixels, dtype=np.float64)
    require(points.shape == pixels.shape and points.ndim == 2 and points.shape[1] == 2 and len(points) >= 4,
            "Need corresponding planar coordinates")
    require(np.isfinite(points).all() and np.isfinite(pixels).all(), "Non-finite projectivity samples")
    origin = pixels.mean(axis=0)
    scale = np.linalg.norm(pixels - origin, axis=1).mean()
    require(scale > 0, "Insufficient pixel extent")
    target = (pixels - origin) / scale
    basis = np.column_stack((points, np.ones(len(points))))
    design = np.zeros((2 * len(points), 8))
    design[0::2, :3] = basis
    design[1::2, 3:6] = basis
    design[0::2, 6:] = -target[:, :1] * points
    design[1::2, 6:] = -target[:, 1:] * points
    coeffs, _, rank, _ = np.linalg.lstsq(design, target.reshape(-1), rcond=None)
    require(rank == 8, "Insufficient rank for a projectivity")
    to_pixels = np.array([[scale, 0, origin[0]], [0, scale, origin[1]], [0, 0, 1]])
    matrix = to_pixels @ np.append(coeffs, 1.0).reshape((3, 3))
    require(np.linalg.norm(matrix[2, :2]) < 1 - 1e-8, "Projectivity pole inside the scoring disk")
    return matrix


def camera_projection(reference):
    board = reference["board"]
    radius = board["double_outer_diameter"] / 2
    treble = board["treble_outer_diameter"] / 2
    ring_radii = dict(zip(RINGS, (1.0, (radius - board["double_bed_size"]) / radius,
                                 treble / radius, (treble - board["treble_bed_size"]) / radius)))
    pairs = {ring: [(board_crossing(ring_radii[ring], int(slot)), pixel)
                    for slot, pixel in sorted(reference["crossings"].get(ring, {}).items(), key=lambda item: int(item[0]))]
             for ring in RINGS}
    require(all(len(rows) >= 12 for rows in pairs.values()), "Too few points on a marked ring")
    fitting = [pair for ring in FIT_RINGS for pair in pairs[ring]]
    checking = [pair for ring in RINGS if ring not in FIT_RINGS for pair in pairs[ring]]
    fit_points, fit_pixels = zip(*fitting)
    test_points, test_pixels = zip(*checking)
    matrix = fit_homography(fit_points, fit_pixels)
    withheld = np.linalg.norm(project(matrix, test_points) - test_pixels, axis=1)
    bull = float(np.linalg.norm(project(matrix, [(0, 0)])[0] - reference["bull"]))
    diagnostics = dict(fit_rings=FIT_RINGS, fit_crossings=len(fitting), withheld_crossings=len(checking),
                       withheld_median_px=float(np.median(withheld)), withheld_p95_px=float(np.percentile(withheld, 95)),
                       withheld_max_px=float(withheld.max()), bull_residual_px=bull)
    return matrix, diagnostics


def nearby_changes(before, after, points):
    """Compare local changes after removing one signed offset from the whole frame."""
    require(before.shape == after.shape and before.ndim == 2, "Luma image dimensions differ")
    diff = after.astype(np.int16) - before
    offset = int(np.median(diff))
    relative = np.abs(diff - offset)
    return [change_near_point(relative, offset, point) for point in points]


def change_near_point(relative, offset, point):
    height, width = relative.shape
    x, y = point
    radius = 40
    left, top = max(0, int(x) - radius), max(0, int(y) - radius)
    right, bottom = min(width, int(x) + radius + 1), min(height, int(y) + radius + 1)
    local_y, local_x = np.nonzero(relative[top:bottom, left:right] >= 24)
    distances = np.hypot(local_x + left + 0.5 - x, local_y + top + 0.5 - y)
    contained = distances[distances <= radius]
    return dict(global_offset=offset, search_radius_px=radius, changed_pixels=int(len(contained)),
                nearest_changed_pixel_px=float(contained.min()) if len(contained) else None)


def rotated_controls(matrix, point, width, height):
    x, y = point
    angles = np.arange(20) * tau / 20
    comparison = np.column_stack((x * np.cos(angles) + y * np.sin(angles),
                                  y * np.cos(angles) - x * np.sin(angles)))
    pixels = project(matrix, comparison)
    return [(float(px), float(py)) for px, py in pixels[1:]
            if 0 <= px < width and 0 <= py < height and np.hypot(px - pixels[0, 0], py - pixels[0, 1]) >= 16]


def read_luma(ffmpeg, path, width, height):
    pgm = subprocess.check_output([str(ffmpeg), "-v", "error", "-nostdin", "-noautorotate", "-i", str(path),
                                   "-frames:v", "1", "-pix_fmt", "gray", "-c:v", "pgm", "-f", "image2pipe", "-"], timeout=30)
    magic, dimensions, maximum, luma = pgm.split(b"\n", 3)
    require(magic == b"P5" and dimensions == f"{width} {height}".encode() and maximum == b"255"
            and len(luma) == width * height, f"Decoded luma dimensions changed: {path.name}")
    return np.frombuffer(luma, dtype=np.uint8).reshape((height, width))


def load_group_assets(group):
    import yaml

    relative = group["group"]
    require(GROUP_PATH.fullmatch(relative) is not None, "Invalid publisher group path")
    folder = cache_file(CACHE / REVISION / relative)
    labels = (folder / "data.yaml").read_bytes()
    require(sha256(labels).hexdigest() == group["metadata_sha256"], "Publisher annotation bytes changed")
    data = yaml.safe_load(labels)
    assets, cameras = {}, set()
    for asset in group["assets"]:
        path = Path(asset["path"])
        match = IMAGE_NAME.fullmatch(path.name)
        require(path.parent.as_posix() == relative and match and path.name not in assets, "Invalid publisher asset identity")
        source = cache_file(folder / path.name)
        require(source.stat().st_size == asset["bytes"] and hash_path(source) == asset["sha256"], "Publisher asset hash changed")
        cameras.add(match[1])
        assets[path.name] = (source, asset["sha256"])
    return data, assets, sorted(cameras)


def inspect_group(group, ffmpeg):
    relative = group["group"]
    data, assets, cameras = load_group_assets(group)
    camera_results = []
    for camera in cameras:
        reference = read_board_reference(data, camera)
        matrix, residual = camera_projection(reference)
        width, height = reference["width"], reference["height"]
        before_path, before_digest = assets[f"throw-0-{camera}.jpg"]
        before = read_luma(ffmpeg, before_path, width, height)
        throws = []
        for ordinal, item in enumerate(data["dart_throws"], start=1):
            require(ordinal == item["throw_number"] and item["source"] in ("detected", "corrected"),
                    "Unrecognized throw order or coordinate provenance")
            hit = item["hit"]
            point = hit["board_position"]
            board_point = (point["x"], point["y"])
            x, y = project(matrix, [board_point])[0].tolist()
            path, digest = assets[f"throw-{ordinal}-{camera}.jpg"]
            after = read_luma(ffmpeg, path, width, height)
            within = 0 <= x < width and 0 <= y < height
            change, control_distances = None, []
            if within:
                control_points = rotated_controls(matrix, board_point, width, height)
                change, *control_changes = nearby_changes(before, after, [(x, y), *control_points])
                control_distances = [row["nearest_changed_pixel_px"] for row in control_changes]
            throws.append(dict(ordinal=ordinal, publisher_label_source=item["source"],
                               before_sha256=before_digest, after_sha256=digest, projected_pixel_xy=[x, y],
                               within_image=within, pixel_change=change, rotated_control_nearest_change_px=control_distances))
            before, before_digest = after, digest
        camera_results.append(dict(camera=camera, width=width, height=height, projection=residual, throws=throws))
    return dict(group=relative, files_verified=len(assets), cameras=camera_results)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--manifest", required=True, type=Path)
    parser.add_argument("--manifest-sha256", required=True)
    parser.add_argument("--output", required=True, type=Path)
    args = parser.parse_args()
    output = args.output.resolve()
    require(output.is_relative_to(ROOT / "evidence") and output.parent.is_dir() and not output.exists(),
            "Output must be a new project evidence file")
    manifest = args.manifest.resolve()
    require(manifest.is_relative_to(ROOT / "evidence"), "Manifest must be project evidence")
    payload = manifest.read_bytes()
    require(sha256(payload).hexdigest() == args.manifest_sha256, "Publisher manifest hash mismatch")
    dataset = json.loads(payload)
    require(dataset["dataset"] == CARD and dataset["version"] == REVISION and dataset["license"] == LICENSE,
            "Unexpected publisher data revision or license")
    ffmpeg = (ROOT / ".local-tools/ffmpeg-9.1-essentials/ffmpeg.exe").resolve()
    require(ffmpeg.is_relative_to(ROOT / ".local-tools") and hash_path(ffmpeg) == FFMPEG_SHA256, "FFmpeg hash mismatch")
    results = [inspect_group(group, ffmpeg) for group in dataset["source_groups"]]
    report = dict(result="PASS", checked=datetime.now().astimezone().isoformat(), manifest_sha256=args.manifest_sha256,
                  ffmpeg_sha256=FFMPEG_SHA256, publisher=CARD, license=LICENSE, revision=REVISION,
                  coordinate_hypothesis="publisher x-right/y-up and double outer radius as unit",
                  independent_contact_annotations=False, visible_tip_verified=False, scoring_validated=False, groups=results)
    with output.open("x", encoding="utf-8") as stream:
        stream.write(json.dumps(report, allow_nan=False, indent=2) + "\n")
    print(f"Computed development projections for {sum(len(row['cameras']) for row in results)} camera/group pairs.")


if __name__ == "__main__":
    main()
