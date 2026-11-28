#!/usr/bin/env python3
"""Prepare and score local contact annotations for consented diagnostic sequences."""
import argparse
from collections import Counter
from hashlib import sha256, file_digest
import json
from math import dist
from pathlib import Path

from board_replay import SPACE, captures, fields, number, require, sha, token

LABELS = ("VISIBLE_CONTACT", "NO_NEW_CONTACT", "OCCLUDED_CONTACT", "OUTSIDE_FRAME", "UNASSESSABLE")
PREDICTIONS = ("FOUND", "NO_CONTACT", "UNCERTAIN")


def view_of(sequence, first):
    path = sequence / ("capture-" + first["capture_id"]) / "manifest.json"
    frame, payload = captures.read_manifest(path)
    require(sha256(payload).hexdigest() == first["manifest_sha256"], "View metadata changed during review preparation")
    return {key: frame[key] for key in ("width", "height", "crop", "rotation_degrees")}


def make_plan(sequence, max_error_px):
    require(number(max_error_px) and max_error_px > 0, "Localization tolerance must be positive and finite")
    sequence = captures.project_path(sequence)
    info = captures.validate_sequence(sequence)
    frame_index = []
    for row in info["frames"]:
        cid = row["capture_id"]
        frame_index.append(dict(capture_id=cid, frame_id=row["frame_id"], timestamp_ns=row["timestamp_ns"],
                                manifest_sha256=row["manifest_sha256"], image_sha256=row["image_sha256"],
                                image_path=f"capture-{cid}/image.png"))
    transitions = [dict(id=index, before_capture_id=a["capture_id"], after_capture_id=b["capture_id"])
                   for index, (a, b) in enumerate(zip(frame_index, frame_index[1:]), start=1)]
    return dict(schema=1, kind="dart-contact-review-plan", sequence_id=info["sequence_id"],
                sequence_sha256=sha(sequence / "manifest.json"), source_kind=info["source_kind"],
                coordinate_space=SPACE, max_error_px=max_error_px, view=view_of(sequence, info["frames"][0]),
                frames=frame_index, transitions=transitions)


def label_template(plan, plan_sha256):
    return dict(schema=1, kind="dart-contact-review-labels", plan_sha256=plan_sha256, reviewer_id=None,
                annotation_origin=None,
                labels=[dict(id=transition["id"], state="UNREVIEWED", point_xy=None) for transition in plan["transitions"]])


def validate_rows(rows, ids, vocabulary, localized_state, view):
    require(type(rows) is list and len(rows) <= len(ids), "Invalid number of result rows")
    by_id = {}
    crop = view["crop"]
    for row in rows:
        fields(row, "id state point_xy")
        identifier, state, point = (row[key] for key in ("id", "state", "point_xy"))
        require(type(identifier) is int and identifier in ids and identifier not in by_id, "Unknown or duplicate transition")
        require(state in vocabulary, "Unknown state or unfinished review")
        if state == localized_state:
            require(type(point) is list and len(point) == 2 and all(number(coordinate) for coordinate in point),
                    "Visible contact needs finite pixel coordinates")
            require(crop["left"] <= point[0] < crop["right"] and crop["top"] <= point[1] < crop["bottom"],
                    "Contact pixel outside analysis crop")
        else:
            require(point is None, "Unlocalized contacts and negative frames cannot contain guessed coordinates")
        by_id[identifier] = row
    return by_id


def validate_labels(plan, plan_hash, labels):
    fields(labels, "schema kind plan_sha256 reviewer_id annotation_origin labels")
    require(type(labels["schema"]) is int and labels["schema"] == 1 and labels["kind"] == "dart-contact-review-labels",
            "Unsupported contact label schema")
    require(labels["plan_sha256"] == plan_hash, "Plan checksum mismatch in contact review")
    expected = "synthetic-fixture" if plan["source_kind"] == "synthetic-test" else "human-observation"
    require(labels["annotation_origin"] == expected and token(labels["reviewer_id"]), "Unexpected review origin or reviewer identifier")
    ids = {row["id"] for row in plan["transitions"]}
    result = validate_rows(labels["labels"], ids, LABELS, "VISIBLE_CONTACT", plan["view"])
    require(set(result) == ids, "Every transition needs an explicit review state")
    return result


def evaluate_documents(plan, plan_hash, labels, predictions):
    truth = validate_labels(plan, plan_hash, labels)
    fields(predictions, "schema kind plan_sha256 predictor_id predictions")
    require(type(predictions["schema"]) is int and predictions["schema"] == 1 and
            predictions["kind"] == "dart-contact-review-predictions" and token(predictions["predictor_id"]),
            "Unsupported contact prediction schema")
    require(predictions["plan_sha256"] == plan_hash, "Plan checksum mismatch in contact predictions")
    by_id = validate_rows(predictions["predictions"], set(truth), PREDICTIONS, "FOUND", plan["view"])
    counts = Counter(total=len(truth), missing_predictions=len(truth) - len(by_id))
    distance_rows = []
    for identifier, target in truth.items():
        candidate = by_id.get(identifier)
        found = candidate is not None and candidate["state"] == "FOUND"
        state = target["state"]
        if state == "VISIBLE_CONTACT":
            counts["visible_contacts"] += 1
            if found:
                error = dist(target["point_xy"], candidate["point_xy"])
                counts["visible_localized" if error <= plan["max_error_px"] else "visible_wrong_location"] += 1
                distance_rows.append(dict(id=identifier, distance_px=error))
            else:
                counts["visible_without_position"] += 1
        elif state == "NO_NEW_CONTACT":
            counts["no_new_contact"] += 1
            counts["false_alarm_on_no_contact"] += found
            counts["correct_no_contact"] += candidate is not None and candidate["state"] == "NO_CONTACT"
        else:
            scenario = {"OCCLUDED_CONTACT": "occluded", "OUTSIDE_FRAME": "outside_frame", "UNASSESSABLE": "unassessable"}[state]
            counts[scenario] += 1
            counts["found_on_" + scenario] += found
    keys = ("total", "missing_predictions", "visible_contacts", "visible_localized", "visible_wrong_location",
            "visible_without_position", "no_new_contact", "false_alarm_on_no_contact", "correct_no_contact",
            "occluded", "found_on_occluded", "outside_frame", "found_on_outside_frame", "unassessable", "found_on_unassessable")
    return dict(schema=1, kind="dart-contact-review-evaluation", result="COMPUTED",
                plan_sha256=plan_hash, source_kind=plan["source_kind"], declared_annotation_origin=labels["annotation_origin"],
                predictor_id=predictions["predictor_id"], max_error_px=plan["max_error_px"],
                counts={key: counts[key] for key in keys}, visible_errors=distance_rows,
                physical_validation_proof=False, scoring_validated=False)


def write_new(path, value):
    with path.open("x", encoding="utf-8", newline="\n") as stream:
        stream.write(json.dumps(value, indent=2, allow_nan=False) + "\n")


def read_bound(path):
    value, payload = captures.read_manifest(captures.project_path(path))
    return value, sha256(payload).hexdigest()


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    commands = parser.add_subparsers(dest="command", required=True)
    prepare = commands.add_parser("prepare")
    prepare.add_argument("--sequence", type=Path, required=True)
    prepare.add_argument("--max-error-px", type=float, required=True)
    prepare.add_argument("--multi-contact", action="store_true", help="Use schema-2 multiple contact labels")
    prepare.add_argument("--output", type=Path, required=True, help="New folder for the plan and editable label template")
    evaluate = commands.add_parser("evaluate")
    evaluate.add_argument("--sequence", type=Path, required=True)
    evaluate.add_argument("--plan", type=Path, required=True)
    evaluate.add_argument("--labels", type=Path, required=True)
    evaluate.add_argument("--labels-sha256", required=True)
    evaluate.add_argument("--predictions", type=Path, required=True)
    evaluate.add_argument("--output", type=Path, required=True)
    evaluate.add_argument("--model", type=Path, help="Required model artifact for schema-2 evaluation")
    evaluate.add_argument("--board-reference", type=Path, help="Optional marked board for schema-2 projected metrics")
    evaluate.add_argument("--board-reference-sha256")
    args = parser.parse_args()
    target = captures.project_path(args.output)
    require(not target.exists() and target.parent.is_dir(), "Output must be new and in an existing project folder")
    if args.command == "prepare":
        plan = make_plan(args.sequence, args.max_error_px)
        target.mkdir()
        plan_path = target / "review-plan.json"
        write_new(plan_path, plan)
        template = label_template(plan, sha(plan_path))
        if args.multi_contact:
            template["schema"] = 2
            for row in template["labels"]:
                row.pop("point_xy")
                row["points_xy"] = []
        write_new(target / "label-template.json", template)
        print(f"Prepared {len(plan['transitions'])} adjacent-frame review cases in {target.relative_to(captures.ROOT)}")
        return
    plan, plan_hash = read_bound(args.plan)
    expected = make_plan(args.sequence, plan["max_error_px"])
    require(json.dumps(plan, sort_keys=True) == json.dumps(expected, sort_keys=True),
            "Review plan differs from the verified original sequence")
    labels, labels_hash = read_bound(args.labels)
    require(labels_hash == args.labels_sha256, "Reviewed label checksum mismatch")
    predictions, predictions_hash = read_bound(args.predictions)
    require((args.board_reference is None) == (args.board_reference_sha256 is None),
            "Supply the board reference and its SHA-256 together")
    if labels.get("schema") == 2 or predictions.get("schema") == 2:
        from multi_contact import evaluate_multi
        require(args.model is not None, "Schema 2 requires model artifact")
        model = captures.project_path(args.model)
        require(model.is_file(), "Model artifact missing")
        with model.open("rb") as stream:
            require(file_digest(stream, "sha256").hexdigest() == predictions.get("model_sha256"), "Model checksum mismatch")
        report = evaluate_multi(plan, plan_hash, labels, predictions)
        report["model_bytes_verified"] = True
        if args.board_reference is not None:
            from contact_board_metrics import compare_projected_contacts
            reference, reference_hash = read_bound(args.board_reference)
            require(reference_hash == args.board_reference_sha256, "Board reference checksum mismatch")
            compare_projected_contacts(report, plan, labels, predictions, reference, reference_hash)
    else:
        require(args.board_reference is None, "Board metrics require schema 2")
        report = evaluate_documents(plan, plan_hash, labels, predictions)
    report.update(labels_sha256=labels_hash, predictions_sha256=predictions_hash)
    write_new(target, report)
    print(json.dumps(report["counts"], indent=2))


if __name__ == "__main__":
    main()
