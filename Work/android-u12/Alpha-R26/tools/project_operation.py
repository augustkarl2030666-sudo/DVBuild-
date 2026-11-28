"""Cooperative, project-local exclusion for build and device/replay CLIs.

An unclean exit leaves a durable fail-closed marker. Never unlink the lock file.
This is not an OS sandbox and does not serialize external Gradle or ADB commands.
"""
from contextlib import contextmanager
from contextvars import ContextVar
import subprocess
import json
import os
from pathlib import Path
import stat
import sys
from datetime import datetime, timezone

LOCK = '.recovery-operation.lock'
PENDING = '.recovery-operation.pending.json'
_ACTIVE = ContextVar('recovery_operation', default=None)

class OperationBlocked(RuntimeError):
    pass


def _regular(path):
    info = path.lstat()
    if not stat.S_ISREG(info.st_mode) or getattr(info, 'st_file_attributes', 0) & 0x400 or info.st_nlink != 1:
        raise OperationBlocked(f'Unsafe operation file: {path.name}')
    return info


@contextmanager
def project_operation(root, action):
    root = Path(root).resolve(strict=True)
    lock, pending = root / LOCK, root / PENDING
    if os.path.lexists(lock):
        _regular(lock)
    flags = os.O_RDWR | os.O_CREAT | getattr(os, 'O_BINARY', 0) | getattr(os, 'O_NOFOLLOW', 0)
    fd = os.open(lock, flags, 0o600)
    try:
        info = _regular(lock)
        if not os.path.samestat(info, os.fstat(fd)):
            raise OperationBlocked('Operation lock changed while opening')
        try:
            if os.name == 'nt':
                import msvcrt
                os.lseek(fd, 0, os.SEEK_SET)
                msvcrt.locking(fd, msvcrt.LK_NBLCK, 1)
            elif os.name == 'posix':
                import fcntl
                fcntl.flock(fd, fcntl.LOCK_EX | fcntl.LOCK_NB)
            else:
                raise OperationBlocked('Unsupported OS locking')
        except OSError as exc:
            raise OperationBlocked('Project operation already active or locking unavailable') from exc
        if os.path.lexists(pending):
            raise OperationBlocked('Previous operation did not finish cleanly; inspect pending marker and child processes before recovery')
        # Exclusive creation prevents accidentally replacing a previous crash marker.
        with pending.open('x', encoding='utf-8') as marker:
            json.dump({'schema': 1, 'action': action, 'pid': os.getpid(),
                       'started_utc': datetime.now(timezone.utc).isoformat()}, marker)
            marker.write('\n')
            marker.flush()
            os.fsync(marker.fileno())
        # Deliberately no finally unlink: an unhandled exception or kill is uncertain.
        state = {'uncertain': False}
        token = _ACTIVE.set(state)
        try:
            yield
            if state['uncertain']:
                raise OperationBlocked('Uncertain ADB completion; pending marker retained')
            pending.unlink()
        finally:
            _ACTIVE.reset(token)
    finally:
        # Closing the file releases the kernel lock, including on process death.
        os.close(fd)


def guarded_call(root, action, fn):
    try:
        with project_operation(root, action):
            return fn()
    except OperationBlocked as exc:
        print(f'BLOCKED: {exc}', file=sys.stderr)
        return 2


def guarded_adb_run(invocation, **kwargs):
    """Do not retry or issue cleanup commands after uncertain ADB completion.

    The durable pending marker already exists before the command starts. A failed
    or interrupted ADB client does not prove that its remote action stopped.
    Preserve normal CompletedProcess/TimeoutExpired behavior for caller logging.
    """
    from emulator_target import SERIAL
    state = _ACTIVE.get()
    if state is None or state['uncertain']:
        raise OperationBlocked('No clean active device operation; inspect device and pending marker')
    if (not isinstance(invocation, (list, tuple)) or len(invocation) < 4
            or Path(invocation[0]).name.lower() not in ('adb', 'adb.exe')
            or tuple(invocation[1:3]) != ('-s', SERIAL)
            or kwargs.get('shell') or kwargs.get('check')):
        raise OperationBlocked('Invalid guarded ADB invocation')
    try:
        result = subprocess.run(invocation, **kwargs)
    except BaseException:
        state['uncertain'] = True
        raise
    if result.returncode != 0:
        state['uncertain'] = True
    return result
