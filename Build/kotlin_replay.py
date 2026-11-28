"""Unabhängiger Nachspieler der gespeicherten Kotlin-Regelszenen.

Die Regeln stammen aus Build/scenes/DartsCore.kt. Die gespeicherten
Schritte in Docs/game-scenes.js werden damit neu berechnet und verglichen.
"""
from __future__ import annotations

import json
import re
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
MODE_RE = re.compile(
    r'([A-Z][A-Z0-9_]*)\("([^"]+)",\s*Kind\.([A-Z0-9_]+)(?:,\s*(\d+))?\)'
)


def load_modes(kotlin_text: str) -> dict[str, tuple[str, int]]:
    modes = {}
    for _name, label, kind, start in MODE_RE.findall(kotlin_text):
        modes[label] = (kind, int(start or 0))
    if len(modes) != 17:
        raise ValueError(f"Erwartet 17 Modi, gefunden {len(modes)}")
    return modes


def load_scenes(text: str) -> list[dict]:
    payload = text.strip().removeprefix("window.GAME_SCENES=").removesuffix(";")
    return json.loads(payload)


class Hit:
    def __init__(self, number: int, ring: str):
        self.number = number
        self.ring = ring
        valid = {
            "MISS": number == 0,
            "OUTER_BULL": number == 25,
            "INNER_BULL": number == 25,
            "SINGLE": 1 <= number <= 20,
            "DOUBLE": 1 <= number <= 20,
            "TRIPLE": 1 <= number <= 20,
        }
        if ring not in valid or not valid[ring]:
            raise ValueError(f"Ungültiger Wurf {ring} {number}")

    @property
    def points(self) -> int:
        return {
            "MISS": 0, "OUTER_BULL": 25, "INNER_BULL": 50, "SINGLE": self.number,
            "DOUBLE": self.number * 2, "TRIPLE": self.number * 3,
        }[self.ring]

    @property
    def marks(self) -> int:
        return {
            "MISS": 0, "SINGLE": 1, "OUTER_BULL": 1, "DOUBLE": 2,
            "INNER_BULL": 2, "TRIPLE": 3,
        }[self.ring]

    @property
    def is_double(self) -> bool:
        return self.ring in ("DOUBLE", "INNER_BULL")

    @property
    def cricket_number(self) -> int:
        return 25 if self.ring in ("OUTER_BULL", "INNER_BULL") else self.number


class Game:
    CRICKET = (15, 16, 17, 18, 19, 20, 25)
    HALF = (20, 19, 18, 17, 16, 15, 25)

    def __init__(self, kind: str, start: int, around: str):
        self.kind = kind
        self.around = around
        self.players = [
            {"name": name, "score": start, "opened": True, "marks": {}, "target": 1}
            for name in ("Alex", "Robin")
        ]
        self.active = 0
        self.darts = 0
        self.turns = 0
        self.waiting = False
        self.winner = None
        self.drawn = False
        self.turn_score = start
        self.score_this_turn = 0
        self.shanghai: set[str] = set()

    @property
    def finished(self) -> bool:
        return self.winner is not None or self.drawn

    @property
    def round(self) -> int:
        return self.turns // len(self.players) + 1

    def current(self) -> dict:
        return self.players[self.active]

    def _end(self, index: int) -> None:
        self.winner = index
        self.waiting = False

    def throw(self, hit: Hit) -> None:
        if self.finished or self.waiting:
            raise RuntimeError("Wurf außerhalb der Aufnahme")
        player = self.current()
        if self.kind == "X01":
            remaining = player["score"] - hit.points
            finishing = hit.is_double
            bust = remaining < 0 or (remaining == 0 and not finishing) or remaining == 1
            if bust:
                player["score"] = self.turn_score
                self.waiting = True
            else:
                player["score"] = remaining
                player["opened"] = True
                if remaining == 0:
                    self._end(self.active)
        elif self.kind in ("CRICKET", "CUT_THROAT", "CRICKET_NO_SCORE"):
            target = hit.cricket_number
            if target in self.CRICKET and hit.marks > 0:
                owned = player["marks"].get(target, 0)
                overflow = max(0, owned + hit.marks - 3)
                player["marks"][target] = min(3, owned + hit.marks)
                if overflow > 0 and self.kind != "CRICKET_NO_SCORE":
                    reward = overflow * (25 if target == 25 else target)
                    if self.kind == "CRICKET":
                        if any(
                            other is not player and other["marks"].get(target, 0) < 3
                            for other in self.players
                        ):
                            player["score"] += reward
                    else:
                        for other in self.players:
                            if other is not player and other["marks"].get(target, 0) < 3:
                                other["score"] += reward
                closed = all(player["marks"].get(n, 0) >= 3 for n in self.CRICKET)
                if self.kind == "CRICKET":
                    leading = all(player["score"] >= other["score"] for other in self.players)
                else:
                    leading = all(player["score"] <= other["score"] for other in self.players)
                if closed and (self.kind == "CRICKET_NO_SCORE" or leading):
                    self._end(self.active)
        elif self.kind == "SHANGHAI":
            if hit.number == self.round and hit.ring in ("SINGLE", "DOUBLE", "TRIPLE"):
                player["score"] += hit.points
                self.shanghai.add(hit.ring)
                if len(self.shanghai) == 3:
                    self._end(self.active)
        elif self.kind == "HALF_IT":
            target = self.HALF[self.round - 1] if self.round - 1 < len(self.HALF) else 25
            if target == hit.cricket_number and hit.points > 0:
                player["score"] += hit.points
                self.score_this_turn += hit.points
        elif self.kind == "COUNT_UP":
            player["score"] += hit.points
        elif self.kind == "BASEBALL":
            if hit.number == self.round and hit.ring in ("SINGLE", "DOUBLE", "TRIPLE"):
                player["score"] += hit.marks
        elif self.kind == "BULL_CHALLENGE":
            if hit.cricket_number == 25:
                player["score"] += hit.points
        elif self.kind == "AROUND_CLOCK":
            target = player["target"]
            hit_ok = (
                (target == 21 and hit.cricket_number == 25)
                or (
                    1 <= target <= 20 and hit.number == target and (
                        (self.around == "double" and hit.ring == "DOUBLE")
                        or (self.around == "triple" and hit.ring == "TRIPLE")
                        or (self.around == "any" and hit.ring in ("SINGLE", "DOUBLE", "TRIPLE"))
                    )
                )
            )
            if hit_ok:
                if target == 21:
                    self._end(self.active)
                else:
                    player["target"] += 1
        else:
            raise ValueError(self.kind)
        self.darts += 1
        if not self.finished and self.darts >= 3:
            self.waiting = True

    def next_player(self) -> None:
        if self.finished or not (self.waiting or self.darts > 0):
            raise RuntimeError("Wechsel ohne offene Aufnahme")
        if self.kind == "HALF_IT" and self.score_this_turn == 0:
            self.current()["score"] //= 2
        self.turns += 1
        limits = {"SHANGHAI": 7, "HALF_IT": 7, "COUNT_UP": 8, "BULL_CHALLENGE": 8, "BASEBALL": 9}
        limit = limits.get(self.kind)
        if limit is not None and self.turns >= len(self.players) * limit:
            scores = [player["score"] for player in self.players]
            best = max(scores) if self.kind != "CUT_THROAT" else min(scores)
            leaders = [index for index, score in enumerate(scores) if score == best]
            if len(leaders) == 1:
                self._end(leaders[0])
            else:
                self.waiting = False
                self.drawn = True
            return
        self.active = (self.active + 1) % len(self.players)
        self.darts = 0
        self.waiting = False
        self.turn_score = self.current()["score"]
        self.score_this_turn = 0
        self.shanghai = set()


def _around(label: str) -> str:
    if "Doppel" in label:
        return "double"
    if "Triple" in label:
        return "triple"
    return "any"


def _view(game: Game) -> dict:
    return {
        "active": game.active,
        "darts": game.darts,
        "round": game.round,
        "waiting": game.waiting,
        "winner": game.winner,
        "drawn": game.drawn,
        "players": [
            {
                "score": player["score"],
                "target": player["target"],
                "marks": {str(key): value for key, value in sorted(player["marks"].items())},
            }
            for player in game.players
        ],
    }


def _stored(step: dict) -> dict:
    return {
        "active": step["active"],
        "darts": step["darts"],
        "round": step["round"],
        "waiting": step["waiting"],
        "winner": step["winner"],
        "drawn": step["drawn"],
        "players": [
            {
                "score": player["score"],
                "target": player["target"],
                "marks": {str(key): value for key, value in sorted(player["marks"].items())},
            }
            for player in step["players"]
        ],
    }


def replay(scene: dict, modes: dict[str, tuple[str, int]]) -> dict:
    kind, start = modes[scene["mode"]]
    game = Game(kind, start, _around(scene["mode"]))
    mismatches = []
    busts = checkouts = changes = 0
    for index, step in enumerate(scene["steps"]):
        event = step["event"]
        if event == "wurf":
            hit = step["hit"]
            thrown = Hit(hit["number"], hit["ring"])
            if thrown.points != hit["points"]:
                mismatches.append(f"{index}: Punkwert {thrown.points} != {hit['points']}")
            game.throw(thrown)
            if "BUST" in step["message"]:
                busts += 1
            if game.winner is not None and game.kind == "X01" and game.players[game.winner]["score"] == 0:
                checkouts += 1
        elif event == "wechsel":
            game.next_player()
            changes += 1
        elif event != "start":
            mismatches.append(f"{index}: unbekanntes Ereignis {event}")
        got, want = _view(game), _stored(step)
        if got != want:
            mismatches.append(f"{index}:{event}:{got}!={want}")
            break
    terminal = scene["steps"][-1]
    return {
        "mode": scene["mode"],
        "kind": kind,
        "steps": len(scene["steps"]),
        "mismatches": mismatches,
        "busts": busts,
        "checkouts": 1 if checkouts else 0,
        "player_changes": changes,
        "winner": terminal["winner"],
        "drawn": terminal["drawn"],
        "terminal_message": terminal["message"],
    }


def replay_all(root: Path = ROOT) -> dict:
    modes = load_modes((root / "Build/scenes/DartsCore.kt").read_text(encoding="utf-8"))
    scenes = load_scenes((root / "Docs/game-scenes.js").read_text(encoding="utf-8"))
    reports = [replay(scene, modes) for scene in scenes]
    return {"modes": list(modes), "reports": reports}
