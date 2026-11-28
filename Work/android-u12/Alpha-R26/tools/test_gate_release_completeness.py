"""Synthetic gate completeness regression tests; no product release evidence."""
import hashlib
import json
from pathlib import Path
import subprocess
import sys
import tempfile
import unittest

CLI = Path(__file__).resolve().with_name("codex_gate_check.py")

class ReleaseCompletenessTest(unittest.TestCase):
    def check_gate(self, modify, expected):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            (root / "tools").mkdir()
            (root / "tracking").mkdir()
            (root / "tools" / CLI.name).write_bytes(CLI.read_bytes())
            proof = b"Synthetic test fixture; not product evidence."
            (root / "proof.txt").write_bytes(proof)
            rows = [dict(id=f"G{i:02d}", status="PASS", evidence_path="proof.txt",
                         evidence_sha256=hashlib.sha256(proof).hexdigest(),
                         last_checked="2026-11-25T00:00:00Z", notes="Synthetic fixture")
                    for i in range(25)]
            scope = json.dumps(dict(type="scope-change", authorized_by="user", gate_ids=["G20"],
                                    recorded_at_local="2026-11-24T08:00:00+01:00",
                                    user_instruction="Synthetic scope decision", decision="Synthetic G20 retirement")).encode()
            (root / "scope.json").write_bytes(scope)
            rows[20].update(status="N/A", evidence_path="scope.json", evidence_sha256=hashlib.sha256(scope).hexdigest())
            # These are explicitly synthetic fixtures, not actual APKs or evidence.
            for name in ("build.gradle.kts", "settings.gradle.kts", "gradle.properties", "app/build.gradle.kts",
                         "engine/build.gradle.kts", "tools/opencv.lock.properties", "tools/prepare_opencv.py",
                         "tools/opencv-notices.lock.json", ".gitattributes", "app/src/Main.kt", "engine/src/Core.kt"):
                path=root/name; path.parent.mkdir(parents=True,exist_ok=True); path.write_text("fixture: "+name)
            sources={name:hashlib.sha256((root/name).read_bytes()).hexdigest() for name in (
                "build.gradle.kts", "settings.gradle.kts", "gradle.properties", "app/build.gradle.kts",
                "engine/build.gradle.kts", "tools/opencv.lock.properties", "tools/prepare_opencv.py",
                "tools/opencv-notices.lock.json", ".gitattributes", "app/src/Main.kt", "engine/src/Core.kt")}
            (root/"debug.apk").write_bytes(b"synthetic debug artifact")
            (root/"test.apk").write_bytes(b"synthetic test artifact")
            build=dict(type="build",result="PASS",gradle_exit_code=0,sources_sha256=sources,
                       engine_junit=dict(tests=1,failures=0,errors=0,skipped=0),apk="debug.apk",test_apk="test.apk",
                       apk_sha256=hashlib.sha256((root/"debug.apk").read_bytes()).hexdigest(),
                       test_apk_sha256=hashlib.sha256((root/"test.apk").read_bytes()).hexdigest())
            emulator=dict(type="android-emulator",result="PASS",tests=1,build_receipt="build.json",
                          apk_sha256=build["apk_sha256"],test_apk_sha256=build["test_apk_sha256"])
            for name,content,indices in (("build.json",build,(1,2)),("emulator.json",emulator,(3,))):
                blob=json.dumps(content).encode();(root/name).write_bytes(blob)
                for i in indices:rows[i].update(evidence_path=name,evidence_sha256=hashlib.sha256(blob).hexdigest())
            data = dict(market_release="GRUEN", gates=rows)
            modify(data)
            if hasattr(self,"change_root"): self.change_root(root,data)
            (root / "tracking" / "ZIELE_STATUS.json").write_text(json.dumps(data), encoding="utf-8")
            result = subprocess.run([sys.executable, "-B", str(root / "tools" / CLI.name)],
                                    capture_output=True, text=True, timeout=10)
            self.assertEqual(expected, result.returncode, result.stdout + result.stderr)

    def test_complete_release(self):
        self.check_gate(lambda d: None, 0)

    def test_active_rejected(self):
        self.check_gate(lambda d: d["gates"][9].update(status="ACTIVE"), 1)

    def test_missing_gate_rejected(self):
        self.check_gate(lambda d: d["gates"].pop(9), 1)

    def test_empty_gates_rejected(self):
        self.check_gate(lambda d: d.update(gates=[]), 1)

    def test_unknown_gate_rejected(self):
        self.check_gate(lambda d: d["gates"][9].update(id="G99"), 1)

    def test_extra_gate_rejected(self):
        self.check_gate(lambda d: d["gates"].append(dict(d["gates"][9], id="G99")), 1)

    def test_duplicate_rejected(self):
        self.check_gate(lambda d: d["gates"].append(d["gates"][9].copy()), 1)

    def test_other_unfinished_states_rejected(self):
        for status in ("OPEN", "BLOCKED", "FAIL"):
            with self.subTest(status=status):
                self.check_gate(lambda d: d["gates"][9].update(status=status), 1)

    def test_bad_hash_rejected(self):
        self.check_gate(lambda d: d["gates"][9].update(evidence_sha256="0"*64), 1)

    def test_red_active_valid(self):
        def change(d):
            d["market_release"] = "ROT"
            d["gates"][9]["status"] = "ACTIVE"
        self.check_gate(change, 0)

    def test_changed_build_source_rejected(self):
        self.change_root=lambda root,data:(root/"engine/src/Core.kt").write_text("changed")
        self.check_gate(lambda d:None,1)

    def test_added_build_source_rejected(self):
        self.change_root=lambda root,data:(root/"app/src/New.kt").write_text("new")
        self.check_gate(lambda d:None,1)

    def test_removed_build_source_rejected(self):
        self.change_root=lambda root,data:(root/"engine/src/Core.kt").unlink()
        self.check_gate(lambda d:None,1)

    def test_changed_apk_rejected(self):
        self.change_root=lambda root,data:(root/"debug.apk").write_bytes(b"different")
        self.check_gate(lambda d:None,1)

    def test_generic_text_is_not_build_receipt(self):
        def change(d):
            d["gates"][1].update(evidence_path="proof.txt",evidence_sha256=d["gates"][0]["evidence_sha256"])
        self.check_gate(change,1)

    def test_emulator_receipt_bound_to_build(self):
        def change(root,data):
            path=root/"emulator.json";value=json.loads(path.read_text());value["apk_sha256"]="0"*64
            blob=json.dumps(value).encode();path.write_bytes(blob);data["gates"][3]["evidence_sha256"]=hashlib.sha256(blob).hexdigest()
        self.change_root=change
        self.check_gate(lambda d:None,1)
