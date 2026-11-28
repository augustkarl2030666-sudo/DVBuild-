"""Exact TL022J build-input set binding for fresh builds and replay consumers.

This is an integrity check against a trusted receipt, not authentication or
proof of an actual build. No SDK/device/network operations are performed here.
"""
import hashlib
import json
import os
import tempfile
from pathlib import Path
import stat

FIXED_INPUTS = (
    'build.gradle.kts', 'settings.gradle.kts', 'gradle.properties',
    'app/build.gradle.kts', 'engine/build.gradle.kts',
    'tools/opencv.lock.properties', 'tools/prepare_opencv.py',
    'tools/opencv-notices.lock.json', '.gitattributes',
)
SOURCE_DIRS = ('app/src', 'engine/src')


def _mode(path):
    info = path.lstat()
    if stat.S_ISLNK(info.st_mode) or getattr(info, 'st_file_attributes', 0) & 0x400:
        raise ValueError(f'Link or reparse point in build input: {path.name}')
    return info.st_mode


def _checked_path(root, relative):
    path = root
    for part in Path(relative).parts:
        path = path / part
        _mode(path)
    return path


def _digest(path):
    if not stat.S_ISREG(_mode(path)):
        raise ValueError(f'Not a regular build input: {path.name}')
    with path.open('rb') as f:
        return hashlib.file_digest(f, 'sha256').hexdigest()


def collect_sources(root):
    root = Path(root).resolve(strict=True)
    result = {name: _digest(_checked_path(root, name)) for name in FIXED_INPUTS}
    for name in SOURCE_DIRS:
        directory = _checked_path(root, name)
        if not stat.S_ISDIR(_mode(directory)):
            raise ValueError(f'Not a source directory: {name}')
        count = 0
        pending = [directory]
        while pending:
            current = pending.pop()
            for path in current.iterdir():
                mode = _mode(path)
                if stat.S_ISDIR(mode):
                    pending.append(path)
                elif stat.S_ISREG(mode):
                    result[path.relative_to(root).as_posix()] = _digest(path)
                    count += 1
                else:
                    raise ValueError(f'Unsupported source input: {path.name}')
        if not count:
            raise ValueError(f'Empty source directory: {name}')
    return dict(sorted(result.items()))


def require_exact_sources(root, expected):
    if not isinstance(expected, dict):
        raise ValueError('Build source inventory must be an object')
    current = collect_sources(root)
    if current != expected:
        added = sorted(current.keys() - expected.keys())
        missing = sorted(expected.keys() - current.keys())
        changed = sorted(p for p in current.keys() & expected.keys() if current[p] != expected[p])
        raise ValueError(f'Build inputs differ: added={added}, missing={missing}, changed={changed}')
    return current


def require_artifact(root, name, expected):
    root = Path(root).resolve(strict=True)
    if not isinstance(name, str) or not name or '\\' in name or ':' in name:
        raise ValueError('Invalid artifact path')
    relative = Path(name)
    if relative.is_absolute() or '..' in relative.parts or relative.as_posix() != name:
        raise ValueError('Invalid artifact path')
    target = _checked_path(root, relative)
    if _digest(target) != expected:
        raise ValueError(f'Artifact hash differs: {name}')
    return target


ENGINE_CLASSES = 'engine/build/classes/kotlin/main'

def collect_engine_classes(root):
    """Bind every byte on the engine main classpath, including nested classes and metadata."""
    root = Path(root).resolve(strict=True)
    directory = _checked_path(root, ENGINE_CLASSES)
    if not stat.S_ISDIR(_mode(directory)):
        raise ValueError('Engine classpath is not a directory')
    result = {}
    pending = [directory]
    while pending:
        current = pending.pop()
        for path in current.iterdir():
            mode = _mode(path)
            if stat.S_ISDIR(mode):
                pending.append(path)
            elif stat.S_ISREG(mode):
                result[path.relative_to(directory).as_posix()] = _digest(path)
            else:
                raise ValueError('Unsupported classpath entry')
    if not any(name.endswith('.class') for name in result):
        raise ValueError('No compiled engine classes')
    return dict(sorted(result.items()))


def require_engine_classes(root, expected):
    if not isinstance(expected, dict) or not expected:
        raise ValueError('Fresh build with engine classpath manifest required')
    current = collect_engine_classes(root)
    if current != expected:
        raise ValueError('Engine classpath differs from build receipt')
    return current


def receipt_relative(root, path):
    """Canonical project-relative serialized path, including on Windows."""
    relative = path.relative_to(root)
    if not relative.parts or '..' in relative.parts:
        raise ValueError('Receipt artifact outside project')
    return relative.as_posix()


def publish_receipt(path, data):
    """Publish complete JSON atomically; directory/power-loss durability not claimed."""
    fd, name = tempfile.mkstemp(prefix='.receipt-', dir=path.parent)
    try:
        with os.fdopen(fd, 'w', encoding='utf-8') as stream:
            json.dump(data, stream, indent=2, ensure_ascii=False, allow_nan=False)
            stream.write('\n')
            stream.flush()
            os.fsync(stream.fileno())
        os.replace(name, path)
    finally:
        if os.path.exists(name):
            os.unlink(name)


def _unique_keys(pairs):
    result = {}
    for key, value in pairs:
        if key in result:
            raise ValueError('Duplicate build receipt key: ' + key)
        result[key] = value
    return result


LATEST_ATTEMPT = '.latest-build-attempt.json'


def begin_build_attempt(root, attempt):
    root = Path(root).resolve(strict=True)
    relative = receipt_relative(root, attempt)
    parts = Path(relative).parts
    if len(parts) != 3 or parts[0] != 'evidence' or not parts[2].startswith('build-'):
        raise ValueError('Invalid build attempt location')
    evidence = root / 'evidence'
    evidence.mkdir(exist_ok=True)
    _checked_path(root, 'evidence')
    if os.path.lexists(attempt.parent):
        if not stat.S_ISDIR(_mode(attempt.parent)):
            raise ValueError('Invalid build attempt day')
    if os.path.lexists(attempt):
        raise ValueError('Build attempt already exists')
    # Publish the intent before creating the directory. A crash cannot expose an older receipt.
    publish_receipt(evidence / LATEST_ATTEMPT, {'schema': 1, 'attempt': relative})
    attempt.mkdir(parents=True, exist_ok=False)


def verified_build(root):
    """Latest attempt, not latest completed receipt. Never fall back on failure."""
    root = Path(root).resolve(strict=True)
    evidence = _checked_path(root, 'evidence')
    attempts = []
    for day in evidence.iterdir():
        if not stat.S_ISDIR(_mode(day)):
            continue
        for attempt in day.iterdir():
            if attempt.name.startswith('build-'):
                if not stat.S_ISDIR(_mode(attempt)):
                    raise ValueError('Invalid build attempt directory')
                attempts.append(attempt)
    if not attempts:
        raise ValueError('No build attempt')
    pointer = evidence / LATEST_ATTEMPT
    if os.path.lexists(pointer):
        if not stat.S_ISREG(_mode(pointer)) or pointer.stat().st_size > 4096:
            raise ValueError('Invalid build attempt pointer')
        record = json.loads(pointer.read_bytes(), object_pairs_hook=_unique_keys)
        if not isinstance(record, dict) or set(record) != {'schema', 'attempt'} or type(record['schema']) is not int or record['schema'] != 1:
            raise ValueError('Invalid build attempt pointer schema')
        relative = record['attempt']
        if not isinstance(relative, str) or '\\' in relative or ':' in relative:
            raise ValueError('Invalid build attempt pointer path')
        selected = root / relative
        if selected not in attempts or receipt_relative(root, selected) != relative:
            raise ValueError('Latest build attempt is absent or invalid')
    else:
        selected = max(attempts)
    path = selected / 'receipt.json' 
    if not path.exists():
        raise ValueError('Latest build attempt has no completed receipt')
    path = _checked_path(root, path.relative_to(root))
    if not stat.S_ISREG(_mode(path)) or path.stat().st_size > 8*1024*1024:
        raise ValueError('Invalid build receipt file')
    build = json.loads(path.read_bytes(), object_pairs_hook=_unique_keys)
    if not isinstance(build, dict) or build.get('result') != 'PASS':
        raise ValueError('Latest build did not pass')
    require_exact_sources(root, build['sources_sha256'])
    apk = require_artifact(root, build['apk'], build['apk_sha256'])
    test_apk = require_artifact(root, build['test_apk'], build['test_apk_sha256'])
    return path, build, apk, test_apk
