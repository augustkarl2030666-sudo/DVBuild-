"""Fail-first: source-level and byte-level isolation of research partitions."""
import importlib.util
import unittest
from pathlib import Path
from tempfile import TemporaryDirectory
from unittest.mock import patch


@unittest.skipUnless(importlib.util.find_spec('numpy') is not None, 'Scientific NumPy environment required')
class ContactPartitionGuardTest(unittest.TestCase):
    def setUp(self):
        from dartscribe_contact_model import validate_contact_partitions
        self.validate = validate_contact_partitions

    @staticmethod
    def manifest(*rows):
        return {'source_groups': [{'group': 'throws/'+source+'/'+session,
                                  'assets': [{'sha256': digest} for digest in digests]}
                                 for source, session, digests in rows]}

    def test_disjoint_sources_and_pixels(self):
        self.validate(self.manifest(('abc','2026-01-01',['a'*64]), ('def','2026-01-01',['b'*64])),
                      self.manifest(('fed','2026-01-02',['c'*64])))

    def test_repeat_source_inside_training(self):
        with self.assertRaisesRegex(ValueError, 'source'):
            self.validate(self.manifest(('abc','2026-01-01',['a'*64]), ('abc','2026-01-02',['b'*64])))

    def test_repeat_source_across_partitions(self):
        with self.assertRaisesRegex(ValueError, 'source'):
            self.validate(self.manifest(('abc','2026-01-01',['a'*64])), self.manifest(('abc','2026-01-02',['b'*64])))

    def test_same_pixels_under_different_source(self):
        with self.assertRaisesRegex(ValueError, 'image'):
            self.validate(self.manifest(('abc','2026-01-01',['a'*64])), self.manifest(('def','2026-01-02',['a'*64])))

    def test_same_pixels_in_two_training_folds(self):
        with self.assertRaisesRegex(ValueError, 'image'):
            self.validate(self.manifest(('abc','2026-01-01',['a'*64]), ('def','2026-01-02',['a'*64])))

    def test_duplicate_group(self):
        with self.assertRaisesRegex(ValueError, 'group'):
            self.validate(self.manifest(('abc','2026-01-01',['a'*64]), ('abc','2026-01-01',['b'*64])))

    def test_duplicate_bytes_in_same_group_permitted(self):
        self.validate(self.manifest(('abc','2026-01-01',['a'*64,'a'*64]), ('def','2026-01-01',['b'*64])))

    def test_missing_or_malformed_hash(self):
        for hashes in ([], ['not-a-sha256']):
            with self.subTest(hashes=hashes), self.assertRaisesRegex(ValueError, 'image'):
                self.validate(self.manifest(('abc','2026-01-01',hashes)))

    def test_malformed_group(self):
        with self.assertRaisesRegex(ValueError, 'group'):
            self.validate({'source_groups':[{'group':'unexpected','assets':[{'sha256':'a'*64}]}]})

    def test_main_rejects_leak_before_decoding_or_fitting(self):
        import dartscribe_contact_model as target
        training = self.manifest(('abc','2026-01-01',['a'*64]))
        evaluation = self.manifest(('def','2026-01-02',['a'*64]))
        with TemporaryDirectory() as tmp:
            root = Path(tmp)
            (root/'evidence').mkdir()
            (root/'.local-tools/dartscribe').mkdir(parents=True)
            report = root/'evidence/report.json'
            weights = root/'.local-tools/dartscribe/weights.json'
            argv = ['ranker','--manifest','a','--manifest-sha256','a','--projections','b','--projections-sha256','b',
                    '--output',str(report),'--local-model',str(weights),'--evaluation-manifest','c',
                    '--evaluation-manifest-sha256','c','--evaluation-projections','d','--evaluation-projections-sha256','d']
            with patch.object(target,'ROOT',root), patch('sys.argv',argv), \
                 patch.object(target,'hash_path',return_value=target.FFMPEG_SHA256), \
                 patch.object(target,'load_inputs',side_effect=[(training,{}),(evaluation,{})]), \
                 patch.object(target,'dataset_transitions') as decode, patch.object(target,'fit_ranker') as fit:
                with self.assertRaisesRegex(ValueError,'image'):
                    target.main()
                decode.assert_not_called()
                fit.assert_not_called()
            self.assertFalse(report.exists())
            self.assertFalse(weights.exists())
