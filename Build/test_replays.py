import copy
import json
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
sys.path[:0] = [str(ROOT), str(ROOT / "Build"), str(ROOT / "Trainer")]
from kotlin_replay import load_modes, load_scenes, replay, replay_all
from trainer.scoring import GAME_MODES


def test_kotlin_replays_match_independent_rules():
    report = replay_all(ROOT)
    assert len(report["reports"]) == 17
    assert len({row["mode"] for row in report["reports"]}) == 17
    failed = [row for row in report["reports"] if row["mismatches"]]
    assert not failed, failed[0]["mismatches"][:3]
    for row in report["reports"]:
        assert row["winner"] is not None or row["drawn"]
        if row["kind"] == "X01" and row["winner"] is not None:
            assert row["checkouts"] == 1
    python_modes = set(GAME_MODES)
    assert python_modes == {
        "501", "301", "701", "Count-Up", "Around the Clock", "Cricket", "Shanghai", "Halve It",
    }
    assert not python_modes.issuperset(set(report["modes"]))
    destination = ROOT / "Evidence" / "windows-replay-report.json"
    destination.write_text(json.dumps(report, indent=2, ensure_ascii=False), encoding="utf-8")


def test_tampered_replay_is_rejected():
    modes = load_modes((ROOT / "Build/scenes/DartsCore.kt").read_text(encoding="utf-8"))
    scene = copy.deepcopy(load_scenes((ROOT / "Docs/game-scenes.js").read_text(encoding="utf-8"))[0])
    scene["steps"][1]["players"][0]["score"] += 7
    assert replay(scene, modes)["mismatches"]
