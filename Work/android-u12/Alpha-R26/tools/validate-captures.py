#!/usr/bin/env python3
"""Read-only validation of local diagnostic images and image sequences."""
import argparse
from datetime import datetime, timezone
import hashlib
import json
import math
from pathlib import Path
import re
import struct
import uuid
import zlib

ROOT = Path(__file__).resolve().parents[1]
MAX_BYTES = 50 * 1024 * 1024
FIELDS = set('schema kind capture_id capture_group_id captured_at_utc source_kind consent_local_diagnostic pixel_origin image_file image_sha256 image_bytes width height rotation_degrees crop camera_id timestamp_ns frame_id generation_id zoom_state_ratio board_profile annotation_status split_group training_permitted physical_validation_proof'.split())
SEQUENCE_FIELDS = set('schema kind sequence_id saved_at_utc source_kind consent_local_diagnostic frames training_permitted physical_validation_proof'.split())
SEQUENCE_FRAME_FIELDS = set('capture_id manifest_sha256 timestamp_ns frame_id'.split())
SOURCES = ('android-emulator', 'android-device-unverified', 'synthetic-test')


def require(ok, message):
    if not ok:
        raise ValueError(message)


def unique_object(pairs):
    result = {}
    for key, value in pairs:
        require(key not in result, 'Duplicate JSON key')
        result[key] = value
    return result


def integer(value, minimum=0):
    return type(value) is int and value >= minimum


def canonical_uuid(value):
    try:
        return type(value) is str and str(uuid.UUID(value)) == value
    except (ValueError, AttributeError):
        return False


def png_dimensions(data):
    require(data[:8] == b'\x89PNG\r\n\x1a\n', 'Invalid PNG signature')
    offset = 8
    dimensions = None
    has_data = False
    while offset + 12 <= len(data):
        length = struct.unpack('>I', data[offset:offset+4])[0]
        kind = data[offset+4:offset+8]
        end = offset + 12 + length
        require(end <= len(data), 'Truncated PNG chunk')
        payload = data[offset+8:offset+8+length]
        crc = struct.unpack('>I', data[end-4:end])[0]
        require(zlib.crc32(kind + payload) & 0xffffffff == crc, 'PNG CRC mismatch')
        if offset == 8:
            require(kind == b'IHDR' and length == 13, 'Missing PNG IHDR')
            dimensions = struct.unpack('>II', payload[:8])
            require(all(0 < d <= 32768 for d in dimensions) and math.prod(dimensions) <= 64_000_000, 'PNG dimensions exceed diagnostic limit')
        elif kind == b'IHDR':
            raise ValueError('Duplicate PNG IHDR')
        has_data |= kind == b'IDAT' and length > 0
        if kind == b'IEND':
            require(length == 0 and end == len(data) and has_data, 'Invalid PNG end/data')
            return dimensions
        offset = end
    raise ValueError('Incomplete PNG')


def read_manifest(path):
    require(path.is_file() and not path.is_symlink(), 'Missing or linked manifest')
    require(path.stat().st_size <= 16384, 'Manifest too large')
    payload = path.read_bytes()
    return json.loads(payload.decode('utf-8'), object_pairs_hook=unique_object), payload


def require_utc(value):
    require(type(value) is str, 'Capture time must be UTC')
    when = datetime.fromisoformat(value.replace('Z', '+00:00'))
    require(when.tzinfo is not None and when.utcoffset() == timezone.utc.utcoffset(when), 'Capture time must be UTC')


def validate_capture(directory):
    return validated_capture(directory)[0]


def validated_capture(directory):
    require(directory.is_dir() and not directory.is_symlink(), 'Capture directory is missing or linked')
    entries = list(directory.iterdir())
    require({p.name for p in entries} == {'manifest.json', 'image.png'}, 'Capture must contain exactly manifest.json and image.png')
    require(all(p.is_file() and not p.is_symlink() for p in entries), 'Capture files must be regular, unlinked files')
    require(sum(p.stat().st_size for p in entries) <= MAX_BYTES, 'Capture exceeds diagnostic byte limit')
    m, manifest = read_manifest(directory / 'manifest.json')
    require(type(m) is dict and set(m) == FIELDS, 'Unknown or missing manifest fields')
    require(type(m['schema']) is int and m['schema'] == 1 and m['kind'] == 'local-diagnostic-capture', 'Unsupported capture schema')
    require(canonical_uuid(m['capture_id']) and directory.name == 'capture-' + m['capture_id'], 'Capture ID/directory mismatch')
    require(canonical_uuid(m['capture_group_id']), 'Invalid capture group ID')
    require_utc(m['captured_at_utc'])
    require(m['source_kind'] in SOURCES, 'Unsupported source provenance')
    require(m['consent_local_diagnostic'] is True, 'Local diagnostic consent missing')
    require(m['pixel_origin'] == 'imageproxy-buffer-unrotated' and m['image_file'] == 'image.png', 'Unsupported pixel origin or image path')
    require(m['board_profile'] == 'UNKNOWN' and m['annotation_status'] == 'UNLABELLED' and m['split_group'] is None, 'Schema1 has no validated annotations/split')
    require(m['training_permitted'] is False and m['physical_validation_proof'] is False, 'Diagnostic capture cannot assert training or physical validation')
    require(all(integer(m[k], 1) for k in ('width', 'height', 'frame_id', 'generation_id')), 'Invalid dimensions or frame/generation IDs')
    require(integer(m['timestamp_ns']), 'Invalid monotonic timestamp')
    require(type(m['rotation_degrees']) is int and m['rotation_degrees'] in (0,90,180,270), 'Invalid rotation')
    require(type(m['camera_id']) is str and 0 < len(m['camera_id']) <= 128, 'Invalid camera ID')
    zoom = m['zoom_state_ratio']
    require(zoom is None or (type(zoom) in (int,float) and math.isfinite(zoom) and zoom > 0), 'Invalid zoom')
    crop = m['crop']
    require(type(crop) is dict and set(crop) == {'left','top','right','bottom'} and all(integer(v) for v in crop.values()), 'Invalid crop fields')
    require(0 <= crop['left'] < crop['right'] <= m['width'] and 0 <= crop['top'] < crop['bottom'] <= m['height'], 'Crop outside image')
    image = (directory / 'image.png').read_bytes()
    require(integer(m['image_bytes'], 1) and len(image) == m['image_bytes'], 'Image byte count mismatch')
    require(type(m['image_sha256']) is str and re.fullmatch('[0-9a-f]{64}', m['image_sha256']) is not None, 'Invalid image hash')
    require(hashlib.sha256(image).hexdigest() == m['image_sha256'], 'Image SHA256 mismatch')
    require(png_dimensions(image) == (m['width'], m['height']), 'PNG/manifest dimensions differ')
    result = dict(capture_id=m['capture_id'], capture_group_id=m['capture_group_id'], source_kind=m['source_kind'],
                  width=m['width'], height=m['height'], image_sha256=m['image_sha256'], diagnostic_integrity='PASS',
                  real_ground_truth_ready=False, training_permitted=False)
    return result, m, hashlib.sha256(manifest).hexdigest(), len(manifest) + len(image)


def validate_sequence_index(sequence, directory_name):
    require(type(sequence) is dict and set(sequence) == SEQUENCE_FIELDS, 'Unknown or missing sequence fields')
    require(type(sequence['schema']) is int and sequence['schema'] == 1 and sequence['kind'] == 'local-diagnostic-sequence',
            'Unsupported sequence schema')
    sequence_id = sequence['sequence_id']
    require(canonical_uuid(sequence_id) and directory_name == 'sequence-' + sequence_id, 'Sequence ID/directory mismatch')
    require_utc(sequence['saved_at_utc'])
    source = sequence['source_kind']
    require(source in SOURCES and sequence['consent_local_diagnostic'] is True, 'Sequence source or consent invalid')
    require(sequence['training_permitted'] is False and sequence['physical_validation_proof'] is False,
            'Diagnostic sequence cannot assert training or physical validation')
    rows = sequence['frames']
    require(type(rows) is list and len(rows) == 12, 'Sequence must have 12 frames')
    for row in rows:
        require(type(row) is dict and set(row) == SEQUENCE_FRAME_FIELDS and canonical_uuid(row['capture_id'])
                and integer(row['timestamp_ns']) and integer(row['frame_id'], 1), 'Malformed sequence frame index')
    require(len({row['capture_id'] for row in rows}) == len(rows), 'Duplicated sequence frame')
    return rows


def validate_sequence(directory):
    require(directory.is_dir() and not directory.is_symlink(), 'Sequence directory is missing or linked')
    sequence, manifest = read_manifest(directory / 'manifest.json')
    rows = validate_sequence_index(sequence, directory.name)
    sequence_id = sequence['sequence_id']
    source = sequence['source_kind']
    names = {'capture-' + row['capture_id'] for row in rows}
    require({entry.name for entry in directory.iterdir()} == names | {'manifest.json'},
            'Incomplete or unexpected sequence entries')
    frames, timestamps = [], []
    size = len(manifest)
    previous_id = 0
    configuration = None
    for row in rows:
        summary, entry, digest, frame_bytes = validated_capture(directory / ('capture-' + row['capture_id']))
        require(entry['capture_group_id'] == sequence_id and entry['source_kind'] == source, 'Sequence membership mismatch')
        require(digest == row['manifest_sha256'], 'Sequence frame manifest SHA256 mismatch')
        require(entry['frame_id'] == row['frame_id'] and entry['timestamp_ns'] == row['timestamp_ns'], 'Sequence frame index mismatch')
        current = tuple(entry[key] for key in ('camera_id', 'generation_id', 'width', 'height', 'crop', 'rotation_degrees', 'zoom_state_ratio'))
        if configuration is None:
            configuration = current
        require(current == configuration and entry['width'] * entry['height'] <= 1_000_000, 'Sequence camera configuration changed or unsupported')
        require(row['frame_id'] > previous_id, 'Sequence frame IDs are not increasing')
        if timestamps:
            require(150_000_000 <= row['timestamp_ns'] - timestamps[-1] <= 450_000_000, 'Sequence camera time gap out of range')
        previous_id = row['frame_id']
        timestamps.append(row['timestamp_ns'])
        frames.append({**summary, **row})
        size += frame_bytes
        require(size <= MAX_BYTES, 'Sequence exceeds diagnostic byte limit')
    gaps = [b - a for a, b in zip(timestamps, timestamps[1:])]
    return dict(sequence_id=sequence_id, source_kind=source, diagnostic_integrity='PASS',
                frame_count=len(frames), duration_ns=timestamps[-1] - timestamps[0],
                min_gap_ns=min(gaps), max_gap_ns=max(gaps), frames=frames,
                real_ground_truth_ready=False, training_permitted=False)


def project_path(value):
    path = Path(value).absolute()
    require(path.resolve().is_relative_to(ROOT), 'Path must remain inside this project')
    require(not any(p.is_symlink() for p in (path, *path.parents)), 'Linked paths are not accepted')
    return path


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--input', required=True, help='Project-local directory with capture-UUID or sequence-UUID directories')
    parser.add_argument('--output', help='Optional NEW project-local JSON receipt; never overwritten')
    args = parser.parse_args()
    report = dict(type='diagnostic-integrity', result='FAIL', real_ground_truth_ready=False, training_permitted=False)
    try:
        root = project_path(args.input)
        require(root.is_dir(), 'Input directory missing')
        entries = sorted(root.iterdir())
        require(bool(entries), 'No captures supplied')
        require(all(p.name.startswith(('capture-', 'sequence-')) for p in entries), 'Incomplete or unexpected capture entries')
        report['captures'] = [validate_capture(p) for p in entries if p.name.startswith('capture-')]
        sequences = [validate_sequence(p) for p in entries if p.name.startswith('sequence-')]
        if sequences:
            report['sequences'] = sequences
        report['result'] = 'PASS'
    except (ValueError, TypeError, KeyError, AttributeError, OSError) as exc:
        report['error'] = str(exc)
    rendered = json.dumps(report, indent=2)
    if args.output:
        output = project_path(args.output)
        output.parent.mkdir(parents=True, exist_ok=True)
        with output.open('x', encoding='utf-8') as stream:
            stream.write(rendered + '\n')
    print(rendered)
    return 0 if report['result'] == 'PASS' else 1


if __name__ == '__main__':
    raise SystemExit(main())
