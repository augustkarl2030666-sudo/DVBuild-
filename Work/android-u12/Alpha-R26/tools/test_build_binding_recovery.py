"""Synthetic regression: old build receipts must not authorize changed input sets."""
import hashlib
import json
from pathlib import Path
import tempfile
import unittest
from unittest.mock import patch
import recorded_board_replay as replay

FIXED = ('build.gradle.kts', 'settings.gradle.kts', 'gradle.properties',
         'app/build.gradle.kts', 'engine/build.gradle.kts',
         'tools/opencv.lock.properties', 'tools/prepare_opencv.py',
         'tools/opencv-notices.lock.json', '.gitattributes',
         'app/src/Main.kt', 'engine/src/Core.kt')

def digest(p):
    return hashlib.sha256(p.read_bytes()).hexdigest()

class ReplayBindingTest(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.addCleanup(self.tmp.cleanup)
        self.root = Path(self.tmp.name).resolve()
        for name in FIXED + ('debug.apk','test.apk'):
            p = self.root / name
            p.parent.mkdir(parents=True, exist_ok=True)
            p.write_text(name, encoding='utf-8')
        self.build = dict(result='PASS', sources_sha256={n:digest(self.root/n) for n in FIXED},
                          apk='debug.apk', test_apk='test.apk', apk_sha256=digest(self.root/'debug.apk'),
                          test_apk_sha256=digest(self.root/'test.apk'))
        self.receipt = self.root / 'evidence/day/build-1/receipt.json'
        self.receipt.parent.mkdir(parents=True)
        self.addCleanup(patch.stopall)
        patch.object(replay, 'ROOT', self.root).start()

    def verify(self):
        self.receipt.write_text(json.dumps(self.build), encoding='utf-8')
        return replay.verified_build()

    def test_exact_inputs_accepted(self):
        self.assertEqual(self.verify()[2], self.root/'debug.apk')

    def test_new_source_rejected(self):
        (self.root/'engine/src/Added.kt').write_text('new')
        with self.assertRaises((ValueError, RuntimeError)):
            self.verify()

    def test_omitted_source_rejected(self):
        self.build['sources_sha256'].pop('engine/src/Core.kt')
        with self.assertRaises((ValueError, RuntimeError)):
            self.verify()

    def test_changed_source_rejected(self):
        (self.root/'engine/src/Core.kt').write_text('changed')
        with self.assertRaises((ValueError, RuntimeError)):
            self.verify()

    def test_missing_source_rejected(self):
        (self.root/'engine/src/Core.kt').unlink()
        with self.assertRaises((ValueError, RuntimeError, OSError)):
            self.verify()

    def test_changed_apk_rejected(self):
        (self.root/'test.apk').write_text('changed')
        with self.assertRaises((ValueError, RuntimeError)):
            self.verify()

    def test_unexpected_receipt_path_rejected(self):
        self.build['sources_sha256']['debug.apk'] = digest(self.root/'debug.apk')
        with self.assertRaises((ValueError, RuntimeError)):
            self.verify()
