#!/usr/bin/env python3
"""Install Google's pinned API36 AOSP test image inside this project only."""
from pathlib import Path
from datetime import datetime
import hashlib
import json
import shutil
import urllib.request
import zipfile

ROOT=Path(__file__).resolve().parents[1]
URL="https://dl.google.com/android/repository/sys-img/android/x86_64-36_r02.zip"
EXPECTED_SHA1="829c076e8ff448a336097ae25a355b495ba36e2c"
EXPECTED_SIZE=844217077
archive=ROOT/".local-tools/x86_64-36_r02.zip"
destination=ROOT/".local-tools/android-sdk/system-images/android-36/default"
archive.parent.mkdir(exist_ok=True)
receipt=dict(type="tool-install",source=URL,package="system-images;android-36;default;x86_64",revision=2,
             metadata_source="https://dl.google.com/android/repository/sys-img/android/sys-img2-3.xml",
             publisher_checksum_type="sha1",publisher_checksum=EXPECTED_SHA1,
             license="Android SDK License Agreement; local Android application development only",
             license_evidence="evidence/2026-11-22/android-sdk-license.txt",publisher_sha256_available=False,
             started=datetime.now().astimezone().isoformat(),result="FAIL")
try:
    if not archive.exists():
        partial=archive.with_suffix(".zip.part")
        print("DOWNLOAD",URL,flush=True)
        with urllib.request.urlopen(URL,timeout=120) as src,partial.open("wb") as dst:
            size=0;reported=0
            while chunk:=src.read(8*1024*1024):
                dst.write(chunk);size+=len(chunk)
                if size-reported>=100*1024*1024:print("Downloaded bytes",size,flush=True);reported=size
        partial.rename(archive)
    if archive.stat().st_size!=EXPECTED_SIZE:raise RuntimeError("Unexpected archive size; retained, never extracted")
    with archive.open("rb") as stream:actual_sha1=hashlib.file_digest(stream,"sha1").hexdigest()
    with archive.open("rb") as stream:actual_sha256=hashlib.file_digest(stream,"sha256").hexdigest()
    receipt.update(actual_sha1=actual_sha1,archive_sha256=actual_sha256,bytes=archive.stat().st_size)
    if actual_sha1!=EXPECTED_SHA1:raise RuntimeError("Official repository checksum mismatch; retained, never extracted")
    lock=ROOT/"tools/emulator-image-api36.lock.json"
    if lock.exists() and json.loads(lock.read_text(encoding="utf-8"))["archive_sha256"]!=actual_sha256:
        raise RuntimeError("Project SHA256 lock mismatch; retained, never extracted")
    print("Official SHA1 verified; SHA256",actual_sha256,flush=True)
    destination.mkdir(parents=True,exist_ok=True)
    with zipfile.ZipFile(archive) as bundle:
        for entry in bundle.infolist():
            if not (destination/entry.filename).resolve().is_relative_to(destination.resolve()):
                raise RuntimeError("Unsafe archive path")
        bundle.extractall(destination)
    image=destination/"x86_64"
    if not (image/"system.img").is_file():raise RuntimeError("Expected system image missing")
    receipt.update(result="PASS",image=str(image.relative_to(ROOT)),source_properties=(image/"source.properties").read_text())
    lock.write_text(json.dumps({k:receipt[k] for k in ("source","package","revision","publisher_checksum_type","publisher_checksum","archive_sha256","bytes")},indent=2)+"\n",encoding="utf-8")
finally:
    receipt["finished"]=datetime.now().astimezone().isoformat()
    out=ROOT/"evidence/2026-11-22/sdk-image-api36-install.json"
    out.write_text(json.dumps(receipt,indent=2,ensure_ascii=False),encoding="utf-8")
    print(json.dumps(receipt,indent=2),flush=True)
