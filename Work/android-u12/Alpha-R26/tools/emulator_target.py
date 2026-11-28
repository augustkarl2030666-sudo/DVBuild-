"""V5 recovery target contract. No operations on the protected other emulator."""
import re
import socket

SERIAL = 'emulator-5556'
PORT = 5556
AVD = 'neo-api36'
API = '36'
PACKAGES = frozenset(('de.dartvision.neo.dev','de.dartvision.neo.dev.test'))


def _text(value):
    return value.decode('utf-8', errors='strict') if isinstance(value, bytes) else value


def require_serial(serial):
    if serial != SERIAL:
        raise RuntimeError('Only the V5 project emulator serial is permitted')


def require_target(run):
    name = _text(run('emu','avd','name')).splitlines()
    if not name or name[0].strip() != AVD:
        raise RuntimeError('Unexpected AVD')
    for prop, expected in (('ro.kernel.qemu','1'),('ro.build.version.sdk',API),('sys.boot_completed','1')):
        if _text(run('shell','getprop',prop)).strip() != expected:
            raise RuntimeError(f'Unexpected emulator property: {prop}')
    return AVD


def require_free_target(devices):
    if any(line.split() and line.split()[0] == SERIAL for line in _text(devices).splitlines()):
        raise RuntimeError('Project emulator serial is already occupied; no second launch')
    # Diagnostic bind probes, not reservations: the emulator must still acquire its own ports.
    for port in (PORT,PORT+1):
        try:
            with socket.socket(socket.AF_INET,socket.SOCK_STREAM) as sock:
                sock.bind(('127.0.0.1',port))
        except OSError as exc:
            raise RuntimeError(f'Project emulator port {port} unavailable') from exc


def protect_install(run, package, expected):
    """Allow absent packages or exact existing bytes only. No mutation here."""
    if package not in PACKAGES or not isinstance(expected,str) or not re.fullmatch('[0-9a-f]{64}',expected):
        raise RuntimeError('Invalid package or expected APK hash')
    packages = _text(run('shell','pm','list','packages','--user','0',package)).splitlines()
    if any(not re.fullmatch(r'package:[A-Za-z0-9_.]+',line.strip()) for line in packages if line.strip()):
        raise RuntimeError('Unexpected package listing')
    if f'package:{package}' not in [line.strip() for line in packages]:
        return False
    paths = _text(run('shell','pm','path','--user','0',package)).splitlines()
    if len(paths) != 1 or not re.fullmatch(r'package:/data/app/[A-Za-z0-9_./=~+\-]+/base\.apk',paths[0].strip()):
        raise RuntimeError('Unsupported installed APK layout; no overwrite')
    path = paths[0].strip().removeprefix('package:')
    if '..' in path.split('/'):
        raise RuntimeError('Unexpected installed APK path')
    actual = _text(run('shell','sha256sum',path)).strip().split()
    if len(actual) != 2 or actual[0] != expected or actual[1] != path:
        raise RuntimeError('Installed APK differs or cannot be verified; owner decision required')
    return True


def require_installed_package(run, package, expected):
    if not protect_install(run, package, expected):
        raise RuntimeError('Expected build is not installed; no smoke operations permitted')
