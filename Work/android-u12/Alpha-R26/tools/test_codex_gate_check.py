"""Exercise the real gate CLI in an isolated project fixture."""
from hashlib import sha256
import json
from pathlib import Path
import shutil
import subprocess
import sys
from tempfile import TemporaryDirectory
import unittest


ROOT = Path(__file__).resolve().parents[1]


class ScopeGateAuditTest(unittest.TestCase):
    def setUp(self):
        base = ROOT / '.local-tools' / 'gate-audit-tests'
        base.mkdir(parents=True, exist_ok=True)
        fixture = TemporaryDirectory(dir=base)
        self.addCleanup(fixture.cleanup)
        self.root = Path(fixture.name)
        (self.root / 'tools').mkdir()
        (self.root / 'tracking').mkdir()
        self.cli = self.root / 'tools' / 'codex_gate_check.py'
        shutil.copyfile(ROOT / 'tools' / self.cli.name, self.cli)
        self.decision = {
            'type': 'scope-change', 'authorized_by': 'user', 'gate_ids': ['G20'],
            'recorded_at_local': '2026-11-24T08:00:00+01:00',
            'user_instruction': 'Remove this planned gate.', 'decision': 'Retire G20.',
        }

    def audit(self, decision, expected_hash=None):
        evidence = self.root / 'scope.json'
        payload = json.dumps(decision).encode('utf-8')
        evidence.write_bytes(payload)
        data = {'market_release': 'ROT', 'gates': [dict(
            id='G20', status='N/A', evidence_path=evidence.name,
            evidence_sha256=expected_hash or sha256(payload).hexdigest(),
            last_checked='2026-11-24T08:00:00+01:00', notes='Recorded scope decision.',
        )]}
        (self.root / 'tracking' / 'ZIELE_STATUS.json').write_text(json.dumps(data), encoding='utf-8')
        return subprocess.run([sys.executable, str(self.cli)], capture_output=True, check=False)

    def test_matching_user_authorization_is_accepted(self):
        self.assertEqual(0, self.audit(self.decision).returncode)

    def test_wrong_gate_or_missing_user_authorization_is_rejected(self):
        for change in ({'authorized_by': 'agent'}, {'gate_ids': ['G21']}, {'user_instruction': ''}):
            with self.subTest(change=change):
                self.assertEqual(1, self.audit(self.decision | change).returncode)

    def test_altered_evidence_is_rejected(self):
        self.assertEqual(1, self.audit(self.decision, expected_hash='0' * 64).returncode)
