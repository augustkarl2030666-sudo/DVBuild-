#!/usr/bin/env python3
"""Train and compare an offline dart-contact ranker on weak publisher coordinates."""
import argparse
from dataclasses import dataclass
from hashlib import sha256
import json
import re
from pathlib import Path
from statistics import median

import numpy as np

from dartscribe_contact_reference import FFMPEG_SHA256, camera_projection, load_group_assets, project, read_luma
from dartscribe_geometry import CARD, LICENSE, REVISION, read_board_reference, require
from recorded_board_replay import ROOT, hash_path

FEATURE_NAMES = (
    "center_contrast", "contrast_mean_3", "contrast_mean_7", "contrast_mean_13", "contrast_mean_25",
    "strongest_ray", "opposite_ray", "ray_asymmetry", "mean_ray", "ray_std", "prior_luma", "center_signed_change",
)
DIRECTIONS = ((1, 0), (1, 1), (0, 1), (-1, 1), (-1, 0), (-1, -1), (0, -1), (1, -1))
LOCAL_OFFSETS = (-2, 0, 2)


@dataclass(frozen=True)
class Transition:
    group: str
    camera: str
    ordinal: int
    coordinates: np.ndarray
    features: np.ndarray
    publisher_point: tuple[float, float]


@dataclass(frozen=True)
class Ranker:
    center: np.ndarray
    scale: np.ndarray
    coefficients: np.ndarray

    def score(self, features):
        return ((features - self.center) / self.scale) @ self.coefficients


def window_mean(integral, x, y, radius):
    height, width = np.asarray(integral.shape) - 1
    left, right = (x - radius).clip(0, width - 1), (x + radius + 1).clip(1, width)
    top, bottom = (y - radius).clip(0, height - 1), (y + radius + 1).clip(1, height)
    return (integral[bottom, right] - integral[top, right] - integral[bottom, left] + integral[top, left]) / ((right - left) * (bottom - top))


def motion_candidates(before, after, board_to_buffer):
    require(before.ndim == 2 and before.shape == after.shape, "Luma frame dimensions differ")
    height, width = before.shape
    raw_delta = after.astype(np.int16) - before
    offset = int(np.median(raw_delta))
    contrast = raw_delta - offset
    motion = np.abs(contrast)
    seeds_y, seeds_x = np.nonzero(motion >= 24)
    empty = np.empty((0, 2)), np.empty((0, len(FEATURE_NAMES)))
    if not len(seeds_x) or abs(offset) > 25 or len(seeds_x) > before.size * .12:
        return empty

    raw_indices = [(seeds_y + dy).clip(0, height - 1) * width + (seeds_x + dx).clip(0, width - 1)
                   for dy in LOCAL_OFFSETS for dx in LOCAL_OFFSETS]
    y, x = np.divmod(np.unique(np.concatenate(raw_indices)), width)
    pixel_centers = np.column_stack((x + .5, y + .5))
    raw = np.column_stack((pixel_centers, np.ones(len(x)))) @ np.linalg.inv(board_to_buffer).T
    inside = (raw[:, 2] > 0) & (np.hypot(raw[:, 0], raw[:, 1]) <= 1.02 * raw[:, 2])
    if not inside.any():
        return empty
    x, y = x[inside], y[inside]

    integral = np.pad(motion.cumsum(axis=0).cumsum(axis=1), ((1, 0), (1, 0)))
    local_means = [window_mean(integral, x, y, radius) for radius in (1, 3, 6, 12)]
    rays = np.column_stack([
        np.mean([window_mean(integral, x + dx * length, y + dy * length, 1)
                 for length in (2, 4, 8, 16)], axis=0)
        for dx, dy in DIRECTIONS
    ])
    strongest = rays.argmax(axis=1)
    row = np.arange(len(x))
    peak = rays[row, strongest]
    opposite = rays[row, (strongest + 4) % len(DIRECTIONS)]
    features = np.column_stack((motion[y, x], *local_means, peak, opposite, peak - opposite,
                                rays.mean(axis=1), rays.std(axis=1), before[y, x], contrast[y, x]))
    return pixel_centers[inside], features / 255.0


def rectified_pair(before, after, board_to_buffer, side=384):
    require(before.ndim == 2 and before.shape == after.shape and side > 8, "Invalid rectification dimensions")
    center, radius = side / 2, side / 2.2
    rectified_to_board = np.array([[1 / radius, 0, -center / radius],
                                  [0, -1 / radius, center / radius], [0, 0, 1]])
    rectified_to_buffer = board_to_buffer @ rectified_to_board
    yy, xx = np.indices((side, side), dtype=np.float64)
    homogeneous = np.stack((xx + .5, yy + .5, np.ones_like(xx)), axis=-1) @ rectified_to_buffer.T
    denominator = homogeneous[..., 2]
    valid = denominator > 1e-8
    pixel = homogeneous[..., :2] / np.where(valid, denominator, 1)[..., None]
    height, width = before.shape
    x, y = pixel[..., 0] - .5, pixel[..., 1] - .5
    valid &= (x >= -1e-8) & (x <= width - 1 + 1e-8) & (y >= -1e-8) & (y <= height - 1 + 1e-8)
    x, y = x.clip(0, width - 1), y.clip(0, height - 1)
    left, top = x.astype(np.int32), y.astype(np.int32)
    right, bottom = (left + 1).clip(0, width - 1), (top + 1).clip(0, height - 1)
    dx, dy = x - left, y - top

    def resample(image):
        high = image[top, left] * (1 - dx) + image[top, right] * dx
        low = image[bottom, left] * (1 - dx) + image[bottom, right] * dx
        return np.where(valid, np.rint(high * (1 - dy) + low * dy), 128).astype(np.uint8)

    return resample(before), resample(after), rectified_to_buffer


def rectified_candidates(before, after, board_to_buffer):
    a, b, rectified_to_buffer = rectified_pair(before, after, board_to_buffer)
    center, radius = a.shape[0] / 2, a.shape[0] / 2.2
    board_to_rectified = np.array([[radius, 0, center], [0, -radius, center], [0, 0, 1]])
    candidates, features = motion_candidates(a, b, board_to_rectified)
    return project(rectified_to_buffer, candidates), features


def fit_ranker(train):
    features, targets, weights = [], [], []
    for transition in train:
        distances = np.linalg.norm(transition.coordinates - transition.publisher_point, axis=1)
        nearby, separate = distances <= 4, distances >= 12
        positives, negatives = int(nearby.sum()), int(separate.sum())
        if not positives or not negatives:
            continue
        features.append(transition.features[nearby | separate])
        targets.append(np.where(nearby[nearby | separate], 1.0, -1.0))
        weights.append(np.where(nearby[nearby | separate], 0.5 / positives, 0.5 / negatives))
    require(bool(features), "No training transitions with both near and separated candidates")
    rows = np.concatenate(features)
    goal = np.concatenate(targets)
    weight = np.concatenate(weights)
    weight /= weight.sum()
    center = (rows * weight[:, None]).sum(axis=0)
    scale = np.sqrt(((rows - center) ** 2 * weight[:, None]).sum(axis=0)).clip(1e-6)
    normalized = (rows - center) / scale
    weighted = normalized * np.sqrt(weight[:, None])
    penalty = np.eye(rows.shape[1]) * .15
    coefficients = np.linalg.solve(weighted.T @ weighted + penalty, normalized.T @ (weight * goal))
    return Ranker(center, scale, coefficients)


def session_folds(transitions):
    groups = sorted({t.group for t in transitions})
    require(len(groups) >= 2, "At least two separate source groups required")
    for group in groups:
        yield group, [t for t in transitions if t.group != group], [t for t in transitions if t.group == group]


def validate_contact_partitions(training, evaluation=None):
    """Reject leakage before decoding images or fitting a research model.

    Existing folds hold out one complete group. For this experiment, each
    source identifier must therefore occur in only one group. A future
    multi-session experiment must hold out whole source identifiers instead.
    SHA-256 detects exact reused image bytes, not perceptual near-duplicates.
    """
    groups, sources, images = set(), {}, {}
    for manifest in (training,) if evaluation is None else (training, evaluation):
        rows = manifest.get("source_groups")
        require(isinstance(rows, list) and bool(rows), "Missing source groups")
        for row in rows:
            group = row.get("group")
            require(isinstance(group, str) and re.fullmatch(r"throws/[0-9a-f-]+/[0-9T-]+", group) is not None,
                    "Invalid group identity")
            require(group not in groups, "Duplicate group identity")
            groups.add(group)
            source = group.split("/")[1]
            require(source not in sources, "Repeated source identifier across research groups")
            sources[source] = group
            assets = row.get("assets")
            require(isinstance(assets, list) and bool(assets), "Missing image assets")
            for asset in assets:
                digest = asset.get("sha256")
                require(isinstance(digest, str) and re.fullmatch(r"[0-9a-f]{64}", digest) is not None,
                        "Invalid image SHA-256")
                require(digest not in images or images[digest] == group, "Repeated image bytes across research groups")
                images[digest] = group


def dataset_transitions(manifest, projections, ffmpeg, find_candidates):
    projections_by_group = {row["group"]: row for row in projections["groups"]}
    for group in manifest["source_groups"]:
        relative = group["group"]
        source, assets, cameras = load_group_assets(group)
        references = {row["camera"]: row["throws"] for row in projections_by_group[relative]["cameras"]}
        for camera in cameras:
            board = read_board_reference(source, camera)
            mapping, _ = camera_projection(board)
            size = (board["width"], board["height"])
            previous_path, previous_sha = assets[f"throw-0-{camera}.jpg"]
            before = read_luma(ffmpeg, previous_path, *size)
            for expected in references[camera]:
                ordinal = expected["ordinal"]
                current_path, current_sha = assets[f"throw-{ordinal}-{camera}.jpg"]
                require(expected["before_sha256"] == previous_sha and expected["after_sha256"] == current_sha,
                        "Projection belongs to different camera pixels")
                after = read_luma(ffmpeg, current_path, *size)
                coordinates, features = find_candidates(before, after, mapping)
                yield Transition(relative, camera, ordinal, coordinates, features, tuple(expected["projected_pixel_xy"]))
                before, previous_sha = after, current_sha


def evaluate_ranker(model, held):
    results = []
    for case in held:
        if len(case.coordinates):
            sharpest = int(case.features[:, 0].argmax())
            scores = model.score(case.features)
            winner = int(scores.argmax())
            baseline = case.coordinates[sharpest].tolist()
            ranked = case.coordinates[winner].tolist()
            nearest = float(np.linalg.norm(case.coordinates - case.publisher_point, axis=1).min())
        else:
            baseline = ranked = nearest = None
        def error(point):
            return float(np.linalg.norm(np.asarray(point) - case.publisher_point)) if point is not None else None
        results.append(dict(camera=case.camera, ordinal=case.ordinal, candidates=len(case.coordinates),
                            contrast_xy=baseline, contrast_error_px=error(baseline),
                            ranker_xy=ranked, ranker_error_px=error(ranked), best_candidate_possible_px=nearest))
    return results


def read_evidence(path, checksum):
    resolved = path.resolve()
    require(resolved.is_relative_to(ROOT / "evidence"), "Input must be project evidence")
    raw = resolved.read_bytes()
    require(sha256(raw).hexdigest() == checksum, "Evidence checksum mismatch")
    return json.loads(raw)


def load_inputs(manifest_path, manifest_sha, projections_path, projections_sha):
    manifest = read_evidence(manifest_path, manifest_sha)
    projections = read_evidence(projections_path, projections_sha)
    require(manifest["version"] == REVISION and manifest["dataset"] == CARD and manifest["license"] == LICENSE
            and projections["manifest_sha256"] == manifest_sha and not projections["independent_contact_annotations"],
            "Unexpected publisher inputs")
    return manifest, projections


def summarize_rows(rows):
    def summarize(column):
        measured = [row[column] for row in rows if row[column] is not None]
        return dict(within_4_px=sum(err <= 4 for err in measured), within_12_px=sum(err <= 12 for err in measured),
                    reported=len(measured), median_px=median(measured) if measured else None)
    return dict(pairs=len(rows), greatest_contrast=summarize("contrast_error_px"), linear_ranker=summarize("ranker_error_px"),
                proposal_upper_bound=summarize("best_candidate_possible_px"))


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--manifest", required=True, type=Path)
    parser.add_argument("--manifest-sha256", required=True)
    parser.add_argument("--projections", required=True, type=Path)
    parser.add_argument("--projections-sha256", required=True)
    parser.add_argument("--output", required=True, type=Path)
    parser.add_argument("--local-model", required=True, type=Path)
    parser.add_argument("--rectified", action="store_true", help="Compute features at a fixed board-relative resolution")
    parser.add_argument("--evaluation-manifest", type=Path)
    parser.add_argument("--evaluation-manifest-sha256")
    parser.add_argument("--evaluation-projections", type=Path)
    parser.add_argument("--evaluation-projections-sha256")
    args = parser.parse_args()
    output = args.output.resolve()
    model_path = args.local_model.resolve()
    require(output.is_relative_to(ROOT / "evidence") and not output.exists() and output.parent.is_dir(),
            "Report must be new project evidence")
    require(model_path.is_relative_to(ROOT / ".local-tools/dartscribe") and not model_path.exists(),
            "Experimental weights must stay in the ignored Dartscribe cache")
    manifest, projections = load_inputs(args.manifest, args.manifest_sha256, args.projections, args.projections_sha256)
    ffmpeg = (ROOT / ".local-tools/ffmpeg-9.1-essentials/ffmpeg.exe").resolve()
    require(ffmpeg.is_relative_to(ROOT / ".local-tools") and hash_path(ffmpeg) == FFMPEG_SHA256, "FFmpeg hash mismatch")
    external = args.evaluation_manifest, args.evaluation_manifest_sha256, args.evaluation_projections, args.evaluation_projections_sha256
    require(not any(external) or all(external), "Supply both evaluation paths and their checksums")
    external_manifest, external_projections = load_inputs(*external) if all(external) else (None, None)
    validate_contact_partitions(manifest, external_manifest)
    find_candidates = rectified_candidates if args.rectified else motion_candidates
    cases = list(dataset_transitions(manifest, projections, ffmpeg, find_candidates))
    folders, parameters = [], []
    for group, train, held in session_folds(cases):
        model = fit_ranker(train)
        folders.append(dict(held_group=group, train_groups=sorted({t.group for t in train}), train_pairs=len(train),
                            held_pairs=len(held), results=evaluate_ranker(model, held)))
        parameters.append(dict(held_group=group, center=model.center.tolist(), scale=model.scale.tolist(),
                               coefficients=model.coefficients.tolist()))
    reserve = None
    if external_manifest is not None:
        train_groups = {case.group for case in cases}
        reserve_groups = {group["group"] for group in external_manifest["source_groups"]}
        require(not train_groups & reserve_groups and not ({p.split("/")[1] for p in train_groups} &
                    {p.split("/")[1] for p in reserve_groups}), "Evaluation overlaps a training session")
        evaluation = list(dataset_transitions(external_manifest, external_projections, ffmpeg, find_candidates))
        model = fit_ranker(cases)
        results = [dict(group=group, predictions=evaluate_ranker(model, [r for r in evaluation if r.group == group]))
                   for group in sorted(reserve_groups)]
        reserve = dict(manifest_sha256=args.evaluation_manifest_sha256, reference_sha256=args.evaluation_projections_sha256,
                       train_groups=sorted(train_groups), evaluation_groups=sorted(reserve_groups), results=results,
                       **summarize_rows([r for group in results for r in group["predictions"]]))
        parameters.append(dict(held_group=None, center=model.center.tolist(), scale=model.scale.tolist(),
                               coefficients=model.coefficients.tolist()))
    domain = "board-rectified-384" if args.rectified else "camera-buffer"
    weights = dict(feature_names=FEATURE_NAMES, publisher=manifest["dataset"], revision=manifest["version"],
                   source_data_license=LICENSE, feature_domain=domain, folds=parameters)
    payload = (json.dumps(weights, allow_nan=False, indent=2) + "\n").encode()
    with model_path.open("xb") as stream:
        stream.write(payload)
    report = dict(result="PASS", input_manifest_sha256=args.manifest_sha256, reference_sha256=args.projections_sha256,
                  model_sha256=sha256(payload).hexdigest(), feature_names=FEATURE_NAMES, feature_domain=domain,
                  folds=folders, reserve=reserve, **summarize_rows([item for fold in folders for item in fold["results"]]),
                  independent_contact_ground_truth=False, calibrations_from_publisher_geometry=True, apk_integration=False)
    with output.open("x", encoding="utf-8") as stream:
        stream.write(json.dumps(report, allow_nan=False, indent=2) + "\n")
    print(json.dumps({k: report[k] for k in ("pairs", "greatest_contrast", "linear_ranker", "proposal_upper_bound")}, indent=2))
    if reserve:
        print("Reserve:", json.dumps({k: reserve[k] for k in ("pairs", "greatest_contrast", "linear_ranker", "proposal_upper_bound")}))


if __name__ == "__main__":
    main()
