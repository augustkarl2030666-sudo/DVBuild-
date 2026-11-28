"""Minimale MP4-Metadaten ohne externe Programme. Dateien werden nicht verändert."""
from __future__ import annotations

from pathlib import Path


def _boxes(data: bytes, start: int, end: int):
    cursor = start
    while cursor + 8 <= end:
        size = int.from_bytes(data[cursor:cursor + 4], "big")
        kind = data[cursor + 4:cursor + 8]
        header = 8
        if size == 1:
            if cursor + 16 > end:
                break
            size = int.from_bytes(data[cursor + 8:cursor + 16], "big")
            header = 16
        elif size == 0:
            size = end - cursor
        if size < header or cursor + size > end:
            break
        yield kind, cursor + header, cursor + size
        cursor += size


def _walk(data: bytes, start: int, end: int, parents: tuple[bytes, ...] = ()):
    for kind, payload, stop in _boxes(data, start, end):
        yield parents, kind, payload, stop
        if kind == b"stsd":
            yield from _walk(data, payload + 8, stop, parents + (kind,))
        elif kind in (b"moov", b"trak", b"mdia", b"minf", b"stbl", b"edts"):
            yield from _walk(data, payload, stop, parents + (kind,))


def _mvhd_seconds(payload: bytes) -> float:
    version = payload[0]
    if version == 0:
        scale = int.from_bytes(payload[12:16], "big")
        duration = int.from_bytes(payload[16:20], "big")
    else:
        scale = int.from_bytes(payload[20:24], "big")
        duration = int.from_bytes(payload[24:32], "big")
    if scale <= 0:
        raise ValueError("MP4 ohne Zeitskala")
    return duration / scale


def _tkhd_size(payload: bytes) -> tuple[int, int]:
    version = payload[0]
    offset = 76 if version == 0 else 88
    width = int.from_bytes(payload[offset:offset + 4], "big") >> 16
    height = int.from_bytes(payload[offset + 4:offset + 8], "big") >> 16
    return width, height


def inspect_mp4(path: Path) -> dict:
    data = path.read_bytes()
    duration = None
    size = (0, 0)
    audio = 0
    codecs = []
    for _parents, kind, payload, _stop in _walk(data, 0, len(data)):
        if kind == b"mvhd" and duration is None:
            duration = _mvhd_seconds(data[payload:_stop])
        elif kind == b"tkhd":
            width, height = _tkhd_size(data[payload:_stop])
            if width * height > size[0] * size[1]:
                size = (width, height)
        elif kind == b"hdlr" and data[payload + 8:payload + 12] == b"soun":
            audio += 1
        elif kind in (b"avc1", b"hvc1", b"mp4a"):
            codecs.append(kind.decode("ascii"))
    if duration is None or size == (0, 0):
        raise ValueError(f"Unvollständige MP4-Metadaten: {path.name}")
    return {
        "name": path.name,
        "bytes": len(data),
        "duration_seconds": round(duration, 3),
        "width": size[0],
        "height": size[1],
        "audio_tracks": audio,
        "codecs": codecs,
    }
