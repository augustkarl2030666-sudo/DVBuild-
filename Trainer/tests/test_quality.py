import pytest

from trainer.quality import (
    SplitLeakage,
    assert_independent_ground_truth,
    check_splits,
    label_origin,
    normalize_manual,
)


def _manual(**overrides):
    label = {
        "schema": "dartvision-manual-video-frame-v1",
        "source": "Szenenfilm.mp4",
        "source_bytes": 10,
        "source_sha256": None,
        "session": "raum1-kamera1",
        "split": "train",
        "time_seconds": 1.25,
        "width": 100,
        "height": 80,
        "uncertain": False,
        "points": [{"x": 4, "y": 5}],
        "label_origin": "manual",
        "created_at": "2026-11-28T00:00:00Z",
        "reviewer": "ada",
        "quality_status": "accept",
        "calibration": None,
    }
    label.update(overrides)
    return label


def test_origins_stay_distinct():
    assert label_origin(_manual()) == "manual"
    assert label_origin({"camera": {"source": "synthetic"}}) == "synthetic-soll"
    assert label_origin({"camera": {"source": "pseudo"}}) == "unknown"
    assert_independent_ground_truth(_manual())
    with pytest.raises(ValueError):
        assert_independent_ground_truth({"camera": {"source": "synthetic"}})
    with pytest.raises(ValueError):
        assert_independent_ground_truth(_manual(uncertain=True, points=[], quality_status="unreviewed"))


def test_manual_schema_bounds_and_uncertainty():
    assert normalize_manual(_manual())["points"] == [{"x": 4, "y": 5}]
    with pytest.raises(ValueError):
        normalize_manual(_manual(points=[{"x": 100, "y": 0}]))
    with pytest.raises(ValueError):
        normalize_manual(_manual(uncertain=True, points=[{"x": 1, "y": 1}]))
    with pytest.raises(ValueError):
        normalize_manual(_manual(calibration={"scale_px_per_mm": 0}))


def test_same_capture_cannot_cross_splits():
    check_splits([
        {"capture_id": "a", "split": "train", "frame_index": 1},
        {"capture_id": "a", "split": "train", "frame_index": 2},
        {"capture_id": "a-aug", "split": "test", "frame_index": 1},
    ])
    with pytest.raises(SplitLeakage):
        check_splits([
            {"capture_id": "a", "split": "train", "frame_index": 1},
            {"capture_id": "a", "split": "test", "frame_index": 2},
        ])
