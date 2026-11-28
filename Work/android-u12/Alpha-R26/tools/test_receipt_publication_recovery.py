"""Regression for canonical Windows receipt paths and incomplete build attempts."""
import hashlib
import json
from pathlib import Path, PureWindowsPath
import tempfile
import unittest
from unittest.mock import patch
import build_binding as binding
import recorded_board_replay as replay

class ReceiptPublicationTests(unittest.TestCase):
    def setUp(self):
        self.tmp=tempfile.TemporaryDirectory(); self.addCleanup(self.tmp.cleanup)
        self.root=Path(self.tmp.name)
        for name in (*binding.FIXED_INPUTS,'app/src/Main.kt','engine/src/Core.kt','debug.apk','test.apk'):
            p=self.root/name; p.parent.mkdir(parents=True,exist_ok=True); p.write_text(name)
        self.build=dict(result='PASS',sources_sha256=binding.collect_sources(self.root),apk='debug.apk',test_apk='test.apk')
        for key in ('apk','test_apk'):self.build[key+'_sha256']=hashlib.sha256((self.root/self.build[key]).read_bytes()).hexdigest()
        self.old=self.root/'evidence/2026-11-24/build-100000-000001';self.old.mkdir(parents=True)
        (self.old/'receipt.json').write_text(json.dumps(self.build))
        self.new=self.root/'evidence/2026-11-24/build-100000-000002'
    def test_windows_serialization(self):
        root=PureWindowsPath(r'C:\Projekte\isolated')
        path=root/'app/build/outputs/test.apk'
        self.assertEqual(binding.receipt_relative(root,path),'app/build/outputs/test.apk')
    def test_outside_rejected(self):
        with self.assertRaises(ValueError):binding.receipt_relative(PureWindowsPath(r'C:\a'),PureWindowsPath(r'C:\b\x'))
    def test_complete_old_accepted(self):self.assertEqual(binding.verified_build(self.root)[0],self.old/'receipt.json')
    def test_incomplete_latest_rejected(self):
        self.new.mkdir()
        with self.assertRaises((ValueError,OSError)):binding.verified_build(self.root)
    def test_incomplete_latest_replay_rejected(self):
        self.new.mkdir()
        with patch.object(replay,'ROOT',self.root),self.assertRaises((ValueError,OSError)):replay.verified_build()
    def test_failed_latest_rejected(self):
        self.new.mkdir();(self.new/'receipt.json').write_text('{"result":"FAIL"}')
        with self.assertRaises(ValueError):binding.verified_build(self.root)
    def test_newest_complete_accepted(self):
        self.new.mkdir();(self.new/'receipt.json').write_text(json.dumps(self.build))
        self.assertEqual(binding.verified_build(self.root)[0],self.new/'receipt.json')
    def test_partial_json_rejected(self):
        self.new.mkdir();(self.new/'receipt.json').write_text('{')
        with self.assertRaises(ValueError):binding.verified_build(self.root)
    def test_duplicate_json_key_rejected(self):
        self.new.mkdir();(self.new/'receipt.json').write_text('{"result":"FAIL",'+json.dumps(self.build)[1:])
        with self.assertRaises(ValueError):binding.verified_build(self.root)
    def test_receipt_link_rejected(self):
        self.new.mkdir()
        try:(self.new/'receipt.json').symlink_to(self.old/'receipt.json')
        except OSError:self.skipTest('symlinks unavailable')
        with self.assertRaises(ValueError):binding.verified_build(self.root)
    def test_atomic_publish(self):
        self.new.mkdir();p=self.new/'receipt.json';binding.publish_receipt(p,self.build)
        self.assertEqual(json.loads(p.read_bytes()),self.build)
        self.assertEqual(list(self.new.iterdir()),[p])
    def test_publish_failure_keeps_previous(self):
        p=self.old/'receipt.json';previous=p.read_bytes()
        with patch('os.replace',side_effect=OSError('injected')),self.assertRaises(OSError):binding.publish_receipt(p,{'result':'FAIL'})
        self.assertEqual(p.read_bytes(),previous);self.assertEqual(list(self.old.iterdir()),[p])
