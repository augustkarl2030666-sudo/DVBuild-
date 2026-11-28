"""Read copies of one consented diagnostic sequence in the project cache."""
from hashlib import sha256
from importlib import import_module
import json
from pathlib import Path
from tempfile import TemporaryDirectory

from recovery_scheduler import safe_path


validator = import_module("validate-captures")
DIAGNOSTICS = "files/diagnostics"
DESTINATION = ".local-tools/usb-diagnostics"
MANIFEST_LIMIT = 16_384


def list_sequences(target, package):
    response = target("shell", "run-as", package, "ls", "-1", DIAGNOSTICS)
    return sorted(name for name in response.splitlines()
                  if name.startswith("sequence-") and validator.canonical_uuid(name.removeprefix("sequence-")))


def copy_sequence(target, package, root, sequence, source):
    if not validator.canonical_uuid(sequence):
        raise ValueError("Expected a canonical diagnostic sequence UUID")
    name = f"sequence-{sequence}"
    destination = safe_path(root, DESTINATION, missing=True)
    final = safe_path(root, f"{DESTINATION}/{name}", missing=True)
    if final.exists():
        raise FileExistsError("This diagnostic sequence is already present")

    remaining = validator.MAX_BYTES

    def read(relative, limit):
        nonlocal remaining
        allowed = min(remaining, limit)
        if allowed <= 0:
            raise ValueError("Diagnostic byte budget exhausted")
        # Windows ADB shell can rewrite line endings even with a pipe and no TTY.
        payload = target("exec-out", "run-as", package, "head", "-c", str(allowed + 1),
                         f"{DIAGNOSTICS}/{name}/{relative}", binary=True)
        if not 0 < len(payload) <= allowed:
            raise ValueError("Empty or oversized diagnostic file")
        remaining -= len(payload)
        return payload

    destination.mkdir(parents=True, exist_ok=True)
    with TemporaryDirectory(prefix="incoming-", dir=destination) as staging:
        directory = Path(staging) / name
        directory.mkdir()
        manifest = read("manifest.json", MANIFEST_LIMIT)
        metadata = json.loads(manifest, object_pairs_hook=validator.unique_object)
        frames = validator.validate_sequence_index(metadata, name)
        if metadata["source_kind"] != source:
            raise ValueError("Unexpected diagnostic origin for this target")
        (directory / "manifest.json").write_bytes(manifest)

        for frame in frames:
            stem = "capture-" + frame["capture_id"]
            child = read(f"{stem}/manifest.json", MANIFEST_LIMIT)
            if sha256(child).hexdigest() != frame["manifest_sha256"]:
                raise ValueError("Diagnostic frame manifest SHA-256 mismatch")
            metadata = json.loads(child, object_pairs_hook=validator.unique_object)
            size = metadata.get("image_bytes") if isinstance(metadata, dict) else None
            if not validator.integer(size, 1) or size > remaining:
                raise ValueError("Invalid diagnostic image byte count")
            image = read(f"{stem}/image.png", size)
            child_path = directory / stem
            child_path.mkdir()
            (child_path / "manifest.json").write_bytes(child)
            (child_path / "image.png").write_bytes(image)

        summary = validator.validate_sequence(directory)
        if final.exists():
            raise FileExistsError("This diagnostic sequence is already present")
        directory.rename(final)
    return final, summary
