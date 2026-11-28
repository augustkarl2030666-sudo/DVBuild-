"""Run the launch portion of A04 on an explicitly authorized USB Galaxy A55."""

import argparse
from datetime import datetime, timezone
from pathlib import Path
import re
import subprocess
from time import sleep
from uuid import uuid4

from build_binding import publish_receipt, verified_build
from diagnostic_usb import copy_sequence, list_sequences, validator
from emulator_target import protect_install
from project_operation import guarded_call


ROOT = Path(__file__).resolve().parents[1]
PACKAGE = "de.dartvision.neo.dev"


def select_transport(inventory, serial):
    if not re.fullmatch(r"[A-Za-z0-9][A-Za-z0-9._-]*", serial) or serial.startswith("emulator-"):
        raise ValueError("Expected a physical USB device serial")
    matches = [row.split() for row in inventory.splitlines() if row.split()[:1] == [serial]]
    if len(matches) != 1 or matches[0][1:2] != ["device"]:
        raise ValueError("Selected serial must be connected and authorized in ADB")
    details = matches[0][2:]
    ids = [value.removeprefix("transport_id:") for value in details if value.startswith("transport_id:")]
    if len(ids) != 1 or not re.fullmatch(r"[1-9][0-9]*", ids[0]):
        raise ValueError("ADB did not identify one transport for the selected serial")
    return ids[0]


def preflight(run, serial, expected):
    if run("get-serialno").strip() != serial:
        raise ValueError("ADB transport identity changed")
    if run("shell", "getprop", "ro.kernel.qemu").strip() not in ("", "0"):
        raise ValueError("Physical A55 required")
    model = run("shell", "getprop", "ro.product.model").strip()
    manufacturer = run("shell", "getprop", "ro.product.manufacturer").strip().casefold()
    if manufacturer != "samsung" or not re.fullmatch(r"SM-A556[A-Z0-9]+", model):
        raise ValueError("Selected USB device is outside the A55 test scope")
    if run("shell", "getprop", "sys.boot_completed").strip() != "1":
        raise ValueError("Selected device is still booting")
    if run("shell", "am", "get-current-user").strip() != "0":
        raise ValueError("The device must show its primary Android user")
    return model, protect_install(run, PACKAGE, expected)


def launch(run, apk, expected, already_installed, wait=sleep):
    if not already_installed:
        result = run("install", "-R", "--user", "0", str(apk))
        if result.strip().splitlines()[-1:] != ["Success"]:
            raise RuntimeError("ADB install did not confirm success")
    if not protect_install(run, PACKAGE, expected):
        raise RuntimeError("Expected APK is absent after installation check")
    result = run("shell", "am", "start", "-W", "--user", "0", "-n", f"{PACKAGE}/{PACKAGE.removesuffix('.dev')}.NeoActivity")
    if "Status: ok" not in [line.strip() for line in result.splitlines()]:
        raise RuntimeError("ADB did not confirm activity launch")
    wait(4)
    pid = run("shell", "pidof", PACKAGE).strip()
    if not re.fullmatch(r"[1-9][0-9]*", pid):
        raise RuntimeError("App process could not be confirmed after launch")
    return pid


def prepare_launch(command, serial, expected, authorize, action="install/start"):
    def check_target(previous_transport=None):
        transport = select_transport(command("devices", "-l"), serial)
        if previous_transport is not None and transport != previous_transport:
            raise ValueError("USB transport changed during authorization")
        if command("-d", "get-serialno").strip() != serial:
            raise ValueError("Selected serial is not the single authorized USB target")

        def target(*arguments, **options):
            return command("-t", transport, *arguments, **options)

        model, installed = preflight(target, serial, expected)
        return transport, target, model, installed

    transport, _, model, _ = check_target()
    if authorize(f"Owner authorization for {action} on {model}, build {expected}: type JA to continue: ") != "JA":
        return None
    _, target, model, installed = check_target(transport)
    return target, model, installed


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--serial", required=True)
    parser.add_argument("--apk-sha256", required=True)
    diagnostics = parser.add_mutually_exclusive_group()
    diagnostics.add_argument("--list-sequences", action="store_true", help="List local diagnostic sequence IDs")
    diagnostics.add_argument("--copy-sequence", metavar="UUID", help="Copy one consented sequence to the local project cache")
    args = parser.parse_args()
    if args.copy_sequence and not validator.canonical_uuid(args.copy_sequence):
        parser.error("Expected a canonical diagnostic sequence UUID")
    diagnostic_action = args.list_sequences or args.copy_sequence is not None
    action = "install/start"
    if args.list_sequences:
        action = "list local diagnostic sequence IDs"
    elif args.copy_sequence:
        action = f"copy diagnostic sequence {args.copy_sequence} to this PC (board only, no persons)"

    def execute():
        receipt_path, build, apk, _ = verified_build(ROOT)
        expected = args.apk_sha256.lower()
        if build["application_id"] != PACKAGE or build["apk_sha256"] != expected:
            print("Expected hash must match the verified DartVision NEO build")
            return 2
        adb = Path(build["sdk"]) / "platform-tools/adb.exe"

        def command(*arguments, binary=False):
            response = subprocess.check_output([str(adb), *arguments], stderr=subprocess.PIPE, timeout=90)
            return response if binary else response.decode("utf-8")

        try:
            prepared = prepare_launch(command, args.serial, expected, input, action)
            if prepared is None:
                return 2
            if verified_build(ROOT)[:3] != (receipt_path, build, apk):
                raise ValueError("Verified build changed during authorization")
            target, model, installed = prepared
            if diagnostic_action:
                if not installed:
                    raise ValueError("Verified APK must already be installed for diagnostics")
                if args.list_sequences:
                    print("\n".join(list_sequences(target, PACKAGE)))
                else:
                    saved, summary = copy_sequence(target, PACKAGE, ROOT, args.copy_sequence, "android-device-unverified")
                    print(f"Copied {summary['frame_count']} verified diagnostic images: {saved}")
                return 0
        except (ValueError, RuntimeError, subprocess.SubprocessError, OSError, EOFError) as exc:
            print(f"A55 preflight stopped ({type(exc).__name__})")
            if type(exc) in (ValueError, RuntimeError):
                print(exc)
            return 2
        pid = launch(target, apk, expected, installed)
        now = datetime.now(timezone.utc)
        directory = ROOT / "evidence" / f"a55-launch-{now:%Y%m%dT%H%M%SZ}-{uuid4().hex[:8]}"
        directory.mkdir(parents=True, exist_ok=False)
        proof = dict(result="PROCESS_ALIVE_AFTER_4S", app_id=PACKAGE, apk_sha256=expected,
                     model=model, app_pid=pid, measured_at=now.isoformat(),
                     build_receipt=str(receipt_path.relative_to(ROOT)), installed_in_this_run=not installed,
                     camera_test="NOT_RUN", permission_test="NOT_RUN", resume_test="NOT_RUN")
        publish_receipt(directory / "receipt.json", proof)
        print(f"Launch receipt: {directory / 'receipt.json'}")
        return 0

    try:
        operation = "authorized-a55-diagnostic-read" if diagnostic_action else "authorized-a55-launch-smoke"
        return guarded_call(ROOT, operation, execute)
    except (OSError, ValueError, RuntimeError, subprocess.SubprocessError) as exc:
        print(f"A55 smoke stopped ({type(exc).__name__}); check project pending marker")
        return 2


if __name__ == "__main__":
    raise SystemExit(main())
