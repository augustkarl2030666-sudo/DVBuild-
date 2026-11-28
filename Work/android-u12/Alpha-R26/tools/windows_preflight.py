#!/usr/bin/env python3
"""Read-only Windows resource inventory and advisory offline plan; never launches tools.

Presence is not dependency resolution, executable attestation or device readiness.
Run with python -B to avoid Python bytecode cache creation.
"""
import argparse
import hashlib
import json
import os
from pathlib import Path
import re
import stat
import sys

ROOT = Path(__file__).resolve().parents[1]
GRADLE_SHA = '20f1b1176237254a6fc204d8434196fa11a4cfb387567519c61556e8710aed78'
PROTECTED = {'dartvision-neo-codex-ultimate', 'dartvision-neo-gemini-testlab'}
IMAGE = '.local-tools/android-sdk/system-images/android-36/default/x86_64'
DEPENDENCIES = (
    ('com.android.tools.build', 'gradle', '8.11.1'),
    ('org.jetbrains.kotlin', 'kotlin-gradle-plugin', '2.2.21'),
    ('androidx.camera', 'camera-camera2', '1.6.2'),
    ('androidx.camera', 'camera-lifecycle', '1.6.2'),
    ('androidx.camera', 'camera-view', '1.6.2'),
    ('junit', 'junit', '4.13.2'),
    ('androidx.core', 'core-ktx', '1.16.0'),
    ('androidx.activity', 'activity-ktx', '1.10.1'),
    ('androidx.test.ext', 'junit', '1.2.1'),
    ('androidx.test', 'runner', '1.6.2'),
    ('org.jetbrains.kotlin', 'kotlin-test-junit', '2.2.21'),
)


def safe(path):
    """Reject links/reparse points including ancestors; do not follow them."""
    path = Path(path)
    if not path.is_absolute() or '..' in path.parts:
        raise ValueError('Absolute non-traversing path required')
    for part in reversed((path, *path.parents)):
        try:
            info = part.lstat()
        except FileNotFoundError:
            continue
        if stat.S_ISLNK(info.st_mode) or getattr(info, 'st_file_attributes', 0) & 0x400:
            raise ValueError(f'Link/reparse path: {part}')
    return path


def props(path):
    if path.stat().st_size > 256 * 1024:
        raise ValueError('Metadata size limit')
    result = {}
    for line in path.read_text(encoding='utf-8-sig').splitlines():
        if not line.strip() or line.lstrip().startswith(('#', ';')):
            continue
        key, sep, value = line.partition('=')
        if not sep or key.strip() in result:
            raise ValueError('Malformed or duplicate metadata key')
        result[key.strip()] = value.strip()
    return result


def same(a, b):
    return os.path.normcase(os.path.normpath(str(a))) == os.path.normcase(os.path.normpath(str(b)))


def inventory(root, env, host, executable, *, owned_operation=False):
    checks = []
    def add(scope, name, fn):
        try:
            detail = fn()
            checks.append(dict(scope=scope, id=name, status='PRESENT_OR_CHECKED', detail=detail))
        except (OSError, ValueError, KeyError, UnicodeError) as exc:
            checks.append(dict(scope=scope, id=name, status='BLOCKED', detail=str(exc)))
    def require(condition, message):
        if not condition:
            raise ValueError(message)
    def file(path, expected=None):
        p = safe(path)
        require(p.is_file() and p.stat().st_size > 0, f'Missing or empty file: {p}')
        require(p.stat().st_nlink == 1, f'Hard-linked resource: {p}')
        if expected is not None:
            require(isinstance(expected,str) and re.fullmatch('[0-9a-f]{64}', expected), 'Invalid checksum lock')
            with p.open('rb') as f:
                require(hashlib.file_digest(f, 'sha256').hexdigest() == expected, f'Hash mismatch: {p}')
        return str(p)
    def directory(path):
        p = safe(path)
        require(p.is_dir(), f'Missing directory: {p}')
        return p
    def root_check():
        safe(root)
        require(root.is_dir(), 'Project root missing')
        require(not any(p.lower() in PROTECTED for p in root.parts), 'Protected original project path')
        for name in ('tools/build-apk.py','tools/start-emulator.py','tools/run-emulator-tests.py','settings.gradle.kts'):
            file(root/name)
        return str(root)
    root = Path(root)
    add('common','isolated_project',root_check)
    if checks[-1]['status'] == 'BLOCKED':
        return finish(checks,root,executable)
    add('common','windows_host',lambda: require(host == 'nt','Windows execution required') or host)
    add('common','operation_pending',lambda: require(owned_operation or not os.path.lexists(root/'.recovery-operation.pending.json'),'Pending operation; manual inspection required') or ('Caller holds operation lock' if owned_operation else 'No pending marker observed; no lock acquired'))
    def java_check():
        p = Path(env.get('JAVA_HOME',''))
        file(p/'bin/java.exe'); file(p/'bin/javac.exe'); file(p/'release')
        version = props(p/'release').get('JAVA_VERSION','').strip('"')
        require(re.fullmatch(r'17(?:[.+_-][A-Za-z0-9.+_-]+)?',version), 'JAVA_HOME must declare JDK 17')
        return {'home':str(p),'declared_version':version,'executed':False}
    add('build','jdk17',java_check)
    sdk = None
    def sdk_check():
        nonlocal sdk
        home, old = env.get('ANDROID_HOME'), env.get('ANDROID_SDK_ROOT')
        require(not (home and old and not same(home,old)), 'ANDROID_HOME and ANDROID_SDK_ROOT conflict')
        require(home or old or env.get('LOCALAPPDATA'), 'Android SDK path unavailable')
        candidate = Path(home or old or str(Path(env['LOCALAPPDATA'])/'Android/Sdk'))
        directory(candidate)
        sdk = candidate
        return str(sdk)
    add('common','sdk_root',sdk_check)
    # local.properties can override the SDK selected by the verified Python entrypoint.
    add('build','local_properties',lambda: require(not os.path.lexists(root/'local.properties'),'local.properties present: inspect SDK override before offline build') or 'No local.properties override')
    if sdk is not None:
        for name in ('platforms/android-36/android.jar','build-tools/35.0.0/aapt2.exe','build-tools/35.0.0/zipalign.exe','build-tools/35.0.0/apksigner.bat'):
            add('build',name,lambda n=name:file(sdk/n))
        for name in ('platform-tools/adb.exe','emulator/emulator.exe'):
            add('emulator',name,lambda n=name:file(sdk/n))
    add('build','gradle_archive',lambda:file(root/'.local-tools/gradle-8.13-bin.zip',GRADLE_SHA))
    def opencv_check():
        lockpath=root/'tools/opencv.lock.properties';file(lockpath);lock=props(lockpath)
        require(lock.get('version')=='4.14.0','Unexpected OpenCV version')
        return [file(root/'.local-tools/opencv'/('opencv-4.14.0'+suffix),lock[kind+'.sha256']) for kind,suffix in (('aar','.aar'),('pom','.pom'),('license','-LICENSE.txt'))]
    add('build','opencv_artifacts',opencv_check)
    def notices_check():
        lockpath=root/'tools/opencv-notices.lock.json';file(lockpath)
        require(lockpath.stat().st_size<=256*1024,'Notice manifest exceeds limit')
        entries=json.loads(lockpath.read_text(encoding='utf-8'))
        require(isinstance(entries,list) and 0<len(entries)<=256,'Invalid notice inventory')
        names=set()
        for entry in entries:
            require(isinstance(entry,dict),'Invalid notice entry')
            name=entry.get('file_name','');expected=entry.get('sha256','')
            require(isinstance(name,str) and re.fullmatch(r'[A-Za-z0-9_.-]+',name) and name not in ('.','..') and name not in names,'Unsafe or duplicate notice name')
            names.add(name)
            cached=root/'.local-tools/opencv/notices'/name
            asset=root/'app/src/main/assets/licenses/OpenCV-upstream'/name
            for p in (cached,asset):safe(p)
            require(os.path.lexists(cached) or os.path.lexists(asset),f'Missing offline notice: {name}')
            for p in (cached,asset):
                if os.path.lexists(p):file(p,expected)
        return f'{len(names)} notices available as reviewed asset and/or cache'
    add('build','opencv_notices',notices_check)
    cache=root/'.local-tools/gradle-user-home/caches/modules-2/files-2.1'
    def cached(group,artifact,version):
        path=directory(cache/group/artifact/version)
        # Bound checks to one coordinate, not a recursive cache traversal.
        candidates=[]
        for child in path.iterdir():
            if len(candidates)>=128:raise ValueError('Cache coordinate inventory limit')
            directory(child);candidates.append(child)
        for child in candidates:
            for suffix in ('.jar','.aar','.pom','.module'):
                p=child/(artifact+'-'+version+suffix)
                if os.path.lexists(p):return file(p)
        raise ValueError(f'No expected coordinate artifact: {group}:{artifact}:{version}')
    for coordinate in DEPENDENCIES:
        add('build','cache:'+':'.join(coordinate),lambda c=coordinate:cached(*c))
    image=root/IMAGE
    def image_check():
        file(image/'system.img');file(image/'source.properties');p=props(image/'source.properties')
        require(p.get('AndroidVersion.ApiLevel')=='36' and p.get('Pkg.Revision')=='2' and p.get('SystemImage.Abi')=='x86_64' and p.get('SystemImage.TagId')=='default','Unexpected system image metadata')
        return 'API 36/default/x86_64 revision 2 metadata; installed image bytes not attested'
    add('emulator','image_metadata',image_check)
    def avd_check():
        avds=root/'.local-tools/avd';avd=avds/'neo-api36.avd';ini=avds/'neo-api36.ini';cfg=avd/'config.ini'
        safe(avds);safe(avd);safe(ini);safe(cfg)
        if not any(os.path.lexists(p) for p in (avd,ini,cfg)):
            return 'Dedicated AVD not yet created; existing guarded launcher may create it'
        file(ini);file(cfg);p=props(ini);c=props(cfg)
        require(same(p.get('path',''),avd) and p.get('target')=='android-36','AVD ini target mismatch')
        require(c.get('AvdId')=='neo-api36' and c.get('abi.type')=='x86_64' and c.get('tag.id')=='default' and same(c.get('image.sysdir.1',''),image),'AVD config target mismatch')
        return 'Existing dedicated AVD path and config consistent; no edits'
    add('emulator','avd_config',avd_check)
    return finish(checks,root,executable)


def finish(checks,root,executable):
    common=any(c['status']=='BLOCKED' and c['scope']=='common' for c in checks)
    build=not common and not any(c['status']=='BLOCKED' and c['scope']=='build' for c in checks)
    emulator=not common and not any(c['status']=='BLOCKED' and c['scope']=='emulator' for c in checks)
    def step(name,allowed,script,*args):
        return dict(id=name,status='CANDIDATE_ONLY' if allowed else 'BLOCKED',argv=[executable,'-B',str(root/'tools'/script),*args] if allowed else None,cwd=str(root))
    return dict(schema=1,status='RESOURCE_CANDIDATES_ONLY' if build and emulator else 'BLOCKED',checks=checks,
                plan=[step('offline_build',build,'build-apk.py','--offline'),step('start_dedicated_emulator',build and emulator,'start-emulator.py','--api','36'),step('instrumentation',build and emulator,'run-emulator-tests.py')],
                executed=False,android_validated=False,release_permitted=False,
                limitations=['Read-only snapshot; rerun immediately before use. Existing guarded scripts enforce their own locks.','Cache samples are not complete transitive resolution, trusted executable verification or network isolation.','No ADB, Gradle, Java or network operation executed. Build success and emulator identity must be established by real runs.','No automatic changes, downloads or process termination.'])


def main():
    p=argparse.ArgumentParser(description=__doc__);p.parse_args()
    result=inventory(ROOT,os.environ,os.name,sys.executable)
    print(json.dumps(result,indent=2));return 0 if result['status']=='RESOURCE_CANDIDATES_ONLY' else 2


if __name__=='__main__':sys.exit(main())
