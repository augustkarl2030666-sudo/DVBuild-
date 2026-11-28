#!/usr/bin/env python3
"""Start an isolated headless AVD using the already installed official SDK image."""
from pathlib import Path
from datetime import datetime
import hashlib
import json
import os
import subprocess
import argparse
import sys
from project_operation import guarded_call
from emulator_target import PORT, require_free_target
from emulator_startup import await_ready

ROOT = Path(__file__).resolve().parents[1]
def main():
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--api",type=int,choices=(36,),default=36)
    parser.add_argument("--disable-file-backed-ram", action="store_true",
                        help="Use host memory instead of the Quick Boot RAM backing file")
    camera_inputs = parser.add_mutually_exclusive_group()
    camera_inputs.add_argument("--camera-image",type=Path,help="Feed a project-local PNG or JPEG into the virtual rear camera")
    camera_inputs.add_argument("--camera-video",type=Path,help="Feed a project-local MP4 into the virtual rear camera")
    parser.add_argument("--camera-sha256",help="Expected SHA-256 of the virtual camera input")
    args=parser.parse_args()
    return guarded_call(ROOT, 'start-emulator.py', lambda: execute(args, parser))


def execute(args, parser):
    api=args.api
    camera_mode="emulated"
    camera_fixture=None
    if args.camera_image or args.camera_video:
        fixture=(args.camera_image or args.camera_video).resolve()
        kind="image" if args.camera_image else "video"
        allowed_extensions=(".png",".jpg",".jpeg") if kind=="image" else (".mp4",)
        fixture_root=(ROOT/".local-tools").resolve()
        if not fixture_root.is_relative_to(ROOT.resolve()) or not fixture.is_relative_to(fixture_root):
            parser.error("Camera input must stay in the ignored project cache")
        if fixture.suffix.lower() not in allowed_extensions or not fixture.is_file() or not 0<fixture.stat().st_size<=100*1024*1024:
            parser.error("Camera input type or size is outside its bounds")
        with fixture.open("rb") as stream:
            digest=hashlib.file_digest(stream,"sha256").hexdigest()
        if args.camera_sha256!=digest:
            parser.error("Camera input does not match the expected SHA-256")
        camera_mode=kind+"file:"+fixture.as_posix()
        camera_fixture=dict(path=fixture.relative_to(ROOT).as_posix(),sha256=digest,kind=kind)
    elif args.camera_sha256:
        parser.error("A camera input path is required for a camera SHA-256")
    name=f"neo-api{api}"
    env = os.environ.copy()
    sdk = Path(env.get("ANDROID_HOME") or env.get("ANDROID_SDK_ROOT") or str(Path(env["LOCALAPPDATA"]) / "Android/Sdk"))
    avds = ROOT / ".local-tools/avd"
    user = ROOT / ".local-tools/android"
    avd = avds / f"{name}.avd"
    image = ROOT/".local-tools/android-sdk/system-images/android-36/default/x86_64" if api==36 else sdk / "system-images/android-37.0/google_apis_playstore/x86_64"
    tag="default" if api==36 else "google_apis_playstore"
    if not (image / "system.img").is_file():
        raise SystemExit(f"Installed system image missing: {image}")
    env.update(ANDROID_HOME=str(sdk), ANDROID_USER_HOME=str(user), ANDROID_AVD_HOME=str(avds))
    devices = subprocess.check_output([str(sdk / "platform-tools/adb.exe"), "devices"], env=env, timeout=20)
    require_free_target(devices)
    avd.mkdir(parents=True, exist_ok=True)
    user.mkdir(parents=True, exist_ok=True)
    env.update(ANDROID_HOME=str(sdk), ANDROID_USER_HOME=str(user), ANDROID_AVD_HOME=str(avds))
    config = avd / "config.ini"
    if not config.exists():
        config.write_text("\n".join([
            f"AvdId={name}", f"avd.ini.displayname=DartVision NEO isolated API {api}",
            "abi.type=x86_64", "hw.cpu.arch=x86_64", "hw.cpu.ncore=4", "hw.ramSize=4096",
            "hw.lcd.width=720", "hw.lcd.height=1280", "hw.lcd.density=320",
            "hw.gpu.enabled=yes", "hw.gpu.mode=host", "hw.keyboard=yes",
            "hw.camera.back=emulated", "hw.camera.front=none", "disk.dataPartition.size=2G",
            "showDeviceFrame=no", "fastboot.forceColdBoot=yes", "PlayStore.enabled=false",
            f"image.sysdir.1={image.as_posix()}/", f"tag.id={tag}",
            f"tag.display={tag}", "vm.heapSize=256", "hw.audioInput=no", "hw.audioOutput=no", ""
        ]), encoding="utf-8")
        (avds / f"{name}.ini").write_text(f"avd.ini.encoding=UTF-8\npath={avd}\ntarget=android-{api}\n", encoding="utf-8")
    evidence = ROOT / "evidence" / datetime.now().strftime("%Y-%m-%d")
    evidence.mkdir(parents=True, exist_ok=True)
    # Existing AVD configuration stays unchanged. A fresh dedicated AVD is preferred.
    stamp = datetime.now().strftime("%H%M%S-%f")
    command = [str(sdk / "emulator/emulator.exe"), "-avd", name, "-port", str(PORT), "-no-window",
               "-no-audio", "-no-snapshot", "-no-boot-anim", "-gpu", "host", "-show-kernel", "-camera-back", camera_mode, "-camera-front", "none"]
    if args.disable_file_backed_ram:
        command.extend(("-feature", "-QuickbootFileBacked"))
    with (evidence / f"emulator-{stamp}.log").open("w", encoding="utf-8") as log:
        process = subprocess.Popen(command, env=env, cwd=ROOT, stdout=log, stderr=subprocess.STDOUT,
                                   creationflags=subprocess.CREATE_NO_WINDOW)
    metadata = dict(type="android-emulator", pid=process.pid, command=command,
                    started=datetime.now().astimezone().isoformat(), avd=str(avd.relative_to(ROOT)),
                    startup_status="LAUNCHED_NOT_CONFIRMED", physical_camera_test=False, serial=f"emulator-{PORT}", api=api, cpu_cores=4, gpu="host", log=f"emulator-{stamp}.log",
                    virtual_camera_fixture=camera_fixture,
                    image_source_properties=(image / "source.properties").read_text(),
                    package_metadata_sha256=hashlib.sha256((image / ("package.xml" if (image/"package.xml").is_file() else "source.properties")).read_bytes()).hexdigest())
    (evidence / f"emulator-start-{stamp}.json").write_text(json.dumps(metadata, indent=2), encoding="utf-8")
    # The cooperative operation lock and durable pending marker remain active.
    # Never kill or restart a process automatically on an ambiguous startup.
    readiness = await_ready(process, str(sdk / "platform-tools/adb.exe"), env)
    ready = dict(metadata, startup_status="READY_TARGET_CONFIRMED", readiness=readiness)
    (evidence / f"emulator-ready-{stamp}.json").write_text(json.dumps(ready, indent=2), encoding="utf-8")
    print(json.dumps(ready, indent=2))

    return 0


if __name__ == "__main__":
    sys.exit(main())
