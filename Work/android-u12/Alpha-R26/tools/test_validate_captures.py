"""Adversarial local diagnostic interchange tests; fixtures are synthetic."""
import copy
import hashlib
import importlib.util
import json
from pathlib import Path
import struct
import tempfile
import unittest
import uuid
import zlib

from diagnostic_usb import DESTINATION, DIAGNOSTICS, copy_sequence, list_sequences

spec = importlib.util.spec_from_file_location('captures', Path(__file__).with_name('validate-captures.py'))
captures = importlib.util.module_from_spec(spec)
spec.loader.exec_module(captures)


class CaptureInterchangeTest(unittest.TestCase):
    def setUp(self):
        base = captures.ROOT / '.local-tools/capture-validator-tests'
        base.mkdir(parents=True, exist_ok=True)
        self.temp = tempfile.TemporaryDirectory(dir=base)
        self.addCleanup(self.temp.cleanup)
        self.root = Path(self.temp.name)
        self.id = str(uuid.uuid4())
        self.directory = self.root / ('capture-' + self.id)
        self.directory.mkdir()
        def chunk(kind, data):
            return struct.pack('>I', len(data)) + kind + data + struct.pack('>I', zlib.crc32(kind + data) & 0xffffffff)
        self.png = b'\x89PNG\r\n\x1a\n' + chunk(b'IHDR', struct.pack('>IIBBBBB', 1,1,8,2,0,0,0)) + chunk(b'IDAT', zlib.compress(b'\x00\xff\x00\x00')) + chunk(b'IEND', b'')
        self.metadata = dict(schema=1, kind='local-diagnostic-capture', capture_id=self.id,
            capture_group_id=str(uuid.uuid4()), captured_at_utc='2026-11-22T22:00:00Z',
            source_kind='synthetic-test', consent_local_diagnostic=True, pixel_origin='imageproxy-buffer-unrotated',
            image_file='image.png', image_sha256=hashlib.sha256(self.png).hexdigest(), image_bytes=len(self.png),
            width=1,height=1,rotation_degrees=90,crop=dict(left=0,top=0,right=1,bottom=1),
            camera_id='synthetic',timestamp_ns=100,frame_id=1,generation_id=1,zoom_state_ratio=1.0,
            board_profile='UNKNOWN',annotation_status='UNLABELLED',split_group=None,
            training_permitted=False,physical_validation_proof=False)
        (self.directory/'image.png').write_bytes(self.png)
        self.write()

    def write(self, metadata=None):
        (self.directory/'manifest.json').write_text(json.dumps(metadata or self.metadata), encoding='utf-8')

    def test_valid_integrity_never_implies_training_or_real_ground_truth(self):
        for source in ('synthetic-test','android-emulator','android-device-unverified'):
            self.metadata['source_kind'] = source
            self.write()
            report = captures.validate_capture(self.directory)
            self.assertEqual('PASS', report['diagnostic_integrity'])
            self.assertFalse(report['real_ground_truth_ready'])
            self.assertFalse(report['training_permitted'])

    def test_corrupt_bytes_and_forged_hash_with_invalid_png_are_rejected(self):
        bad = bytearray(self.png);bad[-5] ^= 1
        (self.directory/'image.png').write_bytes(bad)
        with self.assertRaisesRegex(ValueError, 'SHA256'): captures.validate_capture(self.directory)
        self.metadata['image_sha256'] = hashlib.sha256(bad).hexdigest();self.write()
        with self.assertRaisesRegex(ValueError, 'CRC'): captures.validate_capture(self.directory)

    def test_image_path_cannot_read_outside_capture(self):
        sentinel = self.root/'private.txt';sentinel.write_text('preserve')
        self.metadata['image_file'] = '../private.txt';self.write()
        with self.assertRaisesRegex(ValueError, 'image path'): captures.validate_capture(self.directory)
        self.assertEqual('preserve',sentinel.read_text())

    def test_claimed_training_physical_proof_and_personal_fields_are_rejected(self):
        for key, value in (('training_permitted',True),('physical_validation_proof',True),('names',['private']),('schema',True)):
            altered = copy.deepcopy(self.metadata);altered[key] = value;self.write(altered)
            with self.subTest(key=key), self.assertRaises(ValueError): captures.validate_capture(self.directory)

    def test_crop_dimensions_and_boolean_numbers_are_rejected(self):
        for key, value in (('crop',dict(left=0,top=0,right=2,bottom=1)),('width',2),('frame_id',True),('zoom_state_ratio',float('nan'))):
            altered=copy.deepcopy(self.metadata);altered[key]=value;self.write(altered)
            with self.subTest(key=key), self.assertRaises(ValueError): captures.validate_capture(self.directory)

    def test_duplicate_json_incomplete_and_unexpected_files_rejected(self):
        path=self.directory/'manifest.json';path.write_text(path.read_text()[:-1]+',"schema":1}')
        with self.assertRaisesRegex(ValueError,'Duplicate JSON'): captures.validate_capture(self.directory)
        self.write();(self.directory/'unexpected.txt').write_text('preserve')
        with self.assertRaisesRegex(ValueError,'exactly'): captures.validate_capture(self.directory)
        (self.directory/'unexpected.txt').unlink();(self.directory/'image.png').unlink()
        with self.assertRaisesRegex(ValueError,'exactly'): captures.validate_capture(self.directory)

    def make_sequence(self):
        identifier = str(uuid.uuid4())
        directory = self.root / ('sequence-' + identifier)
        directory.mkdir()
        index = []
        for position in range(12):
            capture_id = str(uuid.uuid4())
            child = directory / ('capture-' + capture_id)
            child.mkdir()
            data = dict(self.metadata, capture_id=capture_id, capture_group_id=identifier,
                        timestamp_ns=self.metadata['timestamp_ns'] + position * 160_000_000,
                        frame_id=1 + position * 5)
            (child / 'image.png').write_bytes(self.png)
            content = json.dumps(data).encode('utf-8')
            (child / 'manifest.json').write_bytes(content)
            index.append(dict(capture_id=capture_id, timestamp_ns=data['timestamp_ns'], frame_id=data['frame_id'],
                              manifest_sha256=hashlib.sha256(content).hexdigest()))
        manifest = directory / 'manifest.json'
        sequence = dict(schema=1, kind='local-diagnostic-sequence', sequence_id=identifier,
                        saved_at_utc='2026-11-24T10:00:00Z', source_kind='synthetic-test',
                        frames=index, consent_local_diagnostic=True, physical_validation_proof=False,
                        training_permitted=False)
        manifest.write_text(json.dumps(sequence), encoding='utf-8')
        return directory, sequence

    def test_sequence_bound_to_captured_frame_order_and_camera_clock(self):
        directory, source = self.make_sequence()
        result = captures.validate_sequence(directory)
        self.assertEqual('PASS', result['diagnostic_integrity'])
        self.assertEqual(1_760_000_000, result['duration_ns'])
        self.assertEqual(160_000_000, result['min_gap_ns'])
        self.assertEqual(160_000_000, result['max_gap_ns'])
        self.assertEqual([f['capture_id'] for f in source['frames']], [f['capture_id'] for f in result['frames']])
        self.assertFalse(result['real_ground_truth_ready'])
        self.assertFalse(result['training_permitted'])

    def test_sequence_rejects_manifest_tampering_and_even_rehashed_generation_changes(self):
        directory, sequence = self.make_sequence()
        row = sequence['frames'][2]
        child = directory / ('capture-' + row['capture_id']) / 'manifest.json'
        changed = json.loads(child.read_bytes())
        changed['generation_id'] += 1
        data = json.dumps(changed).encode('utf-8')
        child.write_bytes(data)
        with self.assertRaisesRegex(ValueError, 'manifest SHA256'):
            captures.validate_sequence(directory)
        row['manifest_sha256'] = hashlib.sha256(data).hexdigest()
        (directory / 'manifest.json').write_text(json.dumps(sequence), encoding='utf-8')
        with self.assertRaisesRegex(ValueError, 'camera configuration'):
            captures.validate_sequence(directory)

    def test_sequence_rejects_reordered_frames_missing_entries_and_forged_consent(self):
        directory, baseline = self.make_sequence()
        path = directory / 'manifest.json'
        changed = copy.deepcopy(baseline)
        changed['frames'].reverse()
        path.write_text(json.dumps(changed), encoding='utf-8')
        with self.assertRaisesRegex(ValueError, 'not increasing'):
            captures.validate_sequence(directory)
        changed = copy.deepcopy(baseline)
        changed['frames'].pop()
        path.write_text(json.dumps(changed), encoding='utf-8')
        with self.assertRaisesRegex(ValueError, '12 frames'):
            captures.validate_sequence(directory)
        changed = dict(baseline, consent_local_diagnostic=False)
        path.write_text(json.dumps(changed), encoding='utf-8')
        with self.assertRaisesRegex(ValueError, 'consent'):
            captures.validate_sequence(directory)

    def usb_target(self, directory, mutate=lambda name, data: data):
        def read(*arguments, binary=False):
            mode, run_as, package, head, count, limit, remote = arguments
            self.assertEqual((mode, run_as, package, head, count, binary),
                             ('exec-out', 'run-as', 'de.dartvision.neo.dev', 'head', '-c', True))
            prefix = DIAGNOSTICS + '/' + directory.name + '/'
            self.assertTrue(remote.startswith(prefix))
            name = remote.removeprefix(prefix)
            return mutate(name, (directory / name).read_bytes())[: int(limit)]
        return read

    def test_usb_copy_validates_all_bytes_and_refuses_existing_destination(self):
        original, sequence = self.make_sequence()
        target = self.usb_target(original)
        final, summary = copy_sequence(target, 'de.dartvision.neo.dev', self.root,
                                       sequence['sequence_id'], 'synthetic-test')
        self.assertEqual(self.root / DESTINATION / original.name, final)
        self.assertEqual(captures.validate_sequence(original), summary)
        for path in original.rglob('*'):
            if path.is_file():
                self.assertEqual(path.read_bytes(), (final / path.relative_to(original)).read_bytes())
        with self.assertRaises(FileExistsError):
            copy_sequence(target, 'de.dartvision.neo.dev', self.root, sequence['sequence_id'], 'synthetic-test')

    def test_usb_copy_wrong_origin_stops_before_reading_images(self):
        original, sequence = self.make_sequence()
        calls = []

        def record(name, data):
            calls.append(name)
            return data

        with self.assertRaisesRegex(ValueError, 'origin'):
            copy_sequence(self.usb_target(original, record), 'de.dartvision.neo.dev', self.root,
                          sequence['sequence_id'], 'android-device-unverified')
        self.assertEqual(['manifest.json'], calls)
        self.assertEqual([], list((self.root / DESTINATION).iterdir()))

    def test_usb_copy_corrupt_or_oversized_image_never_publishes(self):
        original, sequence = self.make_sequence()
        for image, message in ((b'X' + self.png[1:], 'SHA256'), (self.png + b'extra', 'oversized')):
            with self.subTest(message=message), self.assertRaisesRegex(ValueError, message):
                target = self.usb_target(original, lambda name, data: image if name.endswith('/image.png') else data)
                copy_sequence(target, 'de.dartvision.neo.dev', self.root, sequence['sequence_id'], 'synthetic-test')
            self.assertEqual([], list((self.root / DESTINATION).iterdir()))

    def test_usb_list_and_input_allow_only_canonical_sequence_ids(self):
        original, sequence = self.make_sequence()

        def list_target(*arguments):
            self.assertEqual(('shell', 'run-as', 'de.dartvision.neo.dev', 'ls', '-1', DIAGNOSTICS), arguments)
            return f"{original.name}\r\npending-123\nsequence-../settings\n{self.directory.name}\n"

        self.assertEqual([original.name], list_sequences(list_target, 'de.dartvision.neo.dev'))
        with self.assertRaisesRegex(ValueError, 'canonical'):
            copy_sequence(self.usb_target(original), 'de.dartvision.neo.dev', self.root,
                          sequence['sequence_id'] + '/../', 'synthetic-test')


if __name__ == '__main__':
    unittest.main(verbosity=2)
