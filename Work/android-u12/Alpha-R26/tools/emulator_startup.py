"""Bounded read-only startup probes; identity is logical, not OS process ownership."""
import subprocess
import time
from emulator_target import SERIAL, AVD, API


def await_ready(process, adb, env, *, timeout=240, interval=2, clock=time.monotonic, sleep=time.sleep):
    if not 0 < timeout <= 600 or not 0 < interval <= 10:
        raise ValueError('Invalid startup time budget')
    start = clock()
    deadline = start + timeout

    def live():
        if process.poll() is not None:
            raise RuntimeError('Launched emulator process exited before readiness')
        if clock() >= deadline:
            raise TimeoutError('Emulator startup readiness deadline exceeded')

    def probe(*args):
        live()
        remaining = deadline - clock()
        if remaining <= 0:
            raise TimeoutError('Emulator startup readiness deadline exceeded')
        value = subprocess.check_output([adb, *args], env=env, timeout=min(20, remaining))
        live()
        # The Windows ADB console can emit a second carriage return before each newline.
        return value.decode('utf-8', errors='strict').replace('\r\r\n', '\r\n').strip()

    def target(*args):
        return probe('-s', SERIAL, *args)

    def transport():
        lines = probe('devices').splitlines()
        if not lines or lines[0].strip() != 'List of devices attached':
            raise RuntimeError('Unrecognized ADB device inventory')
        rows = [line.split() for line in lines[1:] if line.split() and line.split()[0] == SERIAL]
        if not rows:
            return 'absent'
        if len(rows) != 1 or len(rows[0]) != 2 or rows[0][1] not in ('device', 'offline'):
            raise RuntimeError('Unexpected or ambiguous target transport')
        return rows[0][1]

    while True:
        live()
        if transport() == 'device':
            name = target('emu', 'avd', 'name').splitlines()
            if name != [AVD, 'OK']:
                raise RuntimeError('Unexpected emulator AVD response')
            if target('shell', 'getprop', 'ro.kernel.qemu') != '1':
                raise RuntimeError('Unexpected emulator kernel property')
            if target('shell', 'getprop', 'ro.build.version.sdk') != API:
                raise RuntimeError('Unexpected emulator API')
            boot = target('shell', 'getprop', 'sys.boot_completed')
            if boot not in ('', '0', '1'):
                raise RuntimeError('Unexpected emulator boot property')
            if boot == '1':
                if transport() != 'device':
                    raise RuntimeError('Target transport changed during confirmation')
                live()
                return {'serial': SERIAL, 'avd': AVD, 'api': API, 'boot_completed': True,
                        'launcher_alive': True, 'elapsed_seconds': clock() - start,
                        'os_process_ownership_verified': False}
        live()
        sleep(min(interval, deadline - clock()))
