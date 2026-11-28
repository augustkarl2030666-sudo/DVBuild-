"""Herkunft und Split-Regeln für Trainingslabels.

Synthetische Soll-Labels und manuelle Kontaktpunkte bleiben getrennte
Quellen. Pseudolabels sind keine unabhängige Ground Truth.
"""
from __future__ import annotations

MANUAL_SCHEMA = "dartvision-manual-video-frame-v1"
MANUAL_FIELDS = (
    "schema", "source", "source_bytes", "session", "split", "time_seconds",
    "width", "height", "uncertain", "points", "label_origin", "created_at",
    "reviewer", "quality_status", "calibration", "source_sha256",
)
SPLITS = {"train", "validation", "test"}


class SplitLeakage(ValueError):
    """Dieselbe Aufnahme oder ihre Ableitung liegt in mehr als einem Split."""


def label_origin(label: dict) -> str:
    """Liefert manual, synthetic-soll oder unknown."""
    if label.get("schema") == MANUAL_SCHEMA:
        if label.get("label_origin") not in (None, "manual"):
            raise ValueError("Manuelles Schema mit anderer Herkunft")
        return "manual"
    camera = label.get("camera") or {}
    if camera.get("source") == "synthetic":
        return "synthetic-soll"
    return "unknown"


def assert_independent_ground_truth(label: dict) -> None:
    """Nur ein manuelles Label darf als unabhängige Ground Truth gelten."""
    origin = label_origin(label)
    if origin != "manual":
        raise ValueError(f"{origin} ist keine unabhängige Ground Truth")
    if label.get("uncertain"):
        raise ValueError("Unsicheres Label ist keine Ground Truth")
    if label.get("quality_status") != "accept":
        raise ValueError("Ground Truth braucht Qualität accept")


def normalize_manual(label: dict) -> dict:
    """Prüft das Exportschema der Video-Annotation."""
    missing = [name for name in MANUAL_FIELDS if name not in label]
    if missing:
        raise ValueError("Pflichtfeld fehlt: " + ",".join(missing))
    if label["schema"] != MANUAL_SCHEMA or label_origin(label) != "manual":
        raise ValueError("Keine manuelle Video-Annotation")
    if label["split"] not in SPLITS:
        raise ValueError("Unbekannter Split")
    width, height = int(label["width"]), int(label["height"])
    if width < 1 or height < 1:
        raise ValueError("Ungültige Abmessung")
    points = label["points"]
    if label["uncertain"]:
        if points:
            raise ValueError("Unsicher und trotzdem Punkte")
    else:
        if not points:
            raise ValueError("Sicheres Label ohne Kontaktpunkt")
        for point in points:
            x, y = point["x"], point["y"]
            if not (0 <= x < width and 0 <= y < height):
                raise ValueError("Kontaktpunkt liegt außerhalb des Frames")
    calibration = label["calibration"]
    if calibration is not None:
        scale = float(calibration["scale_px_per_mm"])
        if not scale > 0:
            raise ValueError("Kalibrierung ohne positive Skalierung")
    return {
        "origin": "manual",
        "session": label["session"],
        "capture_id": label["session"],
        "split": label["split"],
        "reviewer": label["reviewer"],
        "quality_status": label["quality_status"],
        "time_seconds": label["time_seconds"],
        "width": width,
        "height": height,
        "points": list(points),
        "uncertain": bool(label["uncertain"]),
        "source_sha256": label["source_sha256"],
    }


def check_splits(rows: list[dict]) -> None:
    """Nachbarframes und Ableitungen einer Aufnahme bleiben im selben Split."""
    seen: dict[str, set[str]] = {}
    for row in rows:
        capture = str(row["capture_id"])
        split = row["split"]
        if split not in SPLITS:
            raise ValueError(f"Unbekannter Split: {split}")
        seen.setdefault(capture, set()).add(split)
    leaked = sorted(capture for capture, splits in seen.items() if len(splits) > 1)
    if leaked:
        raise SplitLeakage("Aufnahme in mehreren Splits: " + ", ".join(leaked))
