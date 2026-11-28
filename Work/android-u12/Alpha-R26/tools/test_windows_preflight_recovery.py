import hashlib
import json
import os
from pathlib import Path
import subprocess
import sys
import tempfile
import unittest
from unittest.mock import patch
import windows_preflight as pre


class WindowsPreflightTests(unittest.TestCase):
    def setUp(self):
        temp=tempfile.TemporaryDirectory();self.addCleanup(temp.cleanup)
        self.base=Path(temp.name);self.root=self.base/'recovery';self.root.mkdir()
        self.sdk=self.base/'sdk';self.java=self.base/'jdk';self.env={'JAVA_HOME':str(self.java),'ANDROID_HOME':str(self.sdk)}
        for name in ('tools/build-apk.py','tools/start-emulator.py','tools/run-emulator-tests.py','settings.gradle.kts'):
            self.put(self.root/name)
        for name in ('bin/java.exe','bin/javac.exe'):self.put(self.java/name)
        self.put(self.java/'release',b'JAVA_VERSION="17.0.21"\n')
        for name in ('platforms/android-36/android.jar','build-tools/35.0.0/aapt2.exe','build-tools/35.0.0/zipalign.exe','build-tools/35.0.0/apksigner.bat','platform-tools/adb.exe','emulator/emulator.exe'):
            self.put(self.sdk/name)
        self.archive=self.root/'.local-tools/gradle-8.13-bin.zip';self.put(self.archive)
        self.patch=patch.object(pre,'GRADLE_SHA',hashlib.sha256(b'x').hexdigest());self.patch.start();self.addCleanup(self.patch.stop)
        lines=['version=4.14.0']
        for kind,suffix in (('aar','.aar'),('pom','.pom'),('license','-LICENSE.txt')):
            self.put(self.root/'.local-tools/opencv'/('opencv-4.14.0'+suffix));lines.append(kind+'.sha256='+hashlib.sha256(b'x').hexdigest())
        self.put(self.root/'tools/opencv.lock.properties','\n'.join(lines).encode())
        self.notice=self.root/'app/src/main/assets/licenses/OpenCV-upstream/notice.txt';self.put(self.notice)
        self.put(self.root/'tools/opencv-notices.lock.json',json.dumps([{'file_name':'notice.txt','sha256':hashlib.sha256(b'x').hexdigest()}]).encode())
        for group,artifact,version in pre.DEPENDENCIES:
            self.put(self.root/'.local-tools/gradle-user-home/caches/modules-2/files-2.1'/group/artifact/version/'hash'/(artifact+'-'+version+'.jar'))
        self.image=self.root/pre.IMAGE;self.put(self.image/'system.img');self.put(self.image/'source.properties',b'AndroidVersion.ApiLevel=36\nPkg.Revision=2\nSystemImage.Abi=x86_64\nSystemImage.TagId=default\n')
    def put(self,path,content=b'x'):
        path.parent.mkdir(parents=True,exist_ok=True);path.write_bytes(content)
    def runcheck(self,host='nt'):
        return pre.inventory(self.root,self.env,host,'python.exe')
    def blocked(self,r,name):
        self.assertTrue(any(x['id']==name and x['status']=='BLOCKED' for x in r['checks']),r)
    def test_ready_is_only_candidate_and_readonly(self):
        before={str(p):hashlib.sha256(p.read_bytes()).hexdigest() for p in self.base.rglob('*') if p.is_file()}
        with patch('subprocess.run',side_effect=AssertionError),patch('subprocess.Popen',side_effect=AssertionError):r=self.runcheck()
        self.assertEqual(r['status'],'RESOURCE_CANDIDATES_ONLY');self.assertFalse(r['executed']);self.assertFalse(r['release_permitted'])
        self.assertEqual(r['plan'][0]['argv'][-1],'--offline');self.assertEqual(r['plan'][1]['argv'][-2:],['--api','36'])
        self.assertEqual(before,{str(p):hashlib.sha256(p.read_bytes()).hexdigest() for p in self.base.rglob('*') if p.is_file()})
    def test_linux_blocks_all(self):
        r=self.runcheck('posix');self.blocked(r,'windows_host');self.assertTrue(all(x['argv'] is None for x in r['plan']))
    def test_protected_root(self):
        self.root=self.base/'DartVision-NEO-Codex-Ultimate';self.root.mkdir();r=self.runcheck();self.blocked(r,'isolated_project')
    def test_pending_blocks_all(self):
        self.put(self.root/'.recovery-operation.pending.json');r=self.runcheck();self.blocked(r,'operation_pending');self.assertTrue(all(x['argv'] is None for x in r['plan']))
    def test_sdk_conflict(self):
        self.env['ANDROID_SDK_ROOT']=str(self.base/'wrong');self.blocked(self.runcheck(),'sdk_root')
    def test_missing_sdk_env(self):
        del self.env['ANDROID_HOME'];self.blocked(self.runcheck(),'sdk_root')
    def test_jdk_version(self):
        self.put(self.java/'release',b'JAVA_VERSION="21.0.1"');self.blocked(self.runcheck(),'jdk17')
    def test_jdk_missing(self):
        (self.java/'bin/javac.exe').unlink();self.blocked(self.runcheck(),'jdk17')
    def test_gradle_corrupt(self):
        self.put(self.archive,b'bad');self.blocked(self.runcheck(),'gradle_archive')
    def test_opencv_missing(self):
        (self.root/'.local-tools/opencv/opencv-4.14.0.aar').unlink();self.blocked(self.runcheck(),'opencv_artifacts')
    def test_missing_cache(self):
        group,artifact,version=pre.DEPENDENCIES[0];p=self.root/'.local-tools/gradle-user-home/caches/modules-2/files-2.1'/group/artifact/version/'hash'/(artifact+'-'+version+'.jar');p.unlink();self.blocked(self.runcheck(),'cache:'+':'.join(pre.DEPENDENCIES[0]))
    def test_missing_build_tool(self):
        (self.sdk/'build-tools/35.0.0/apksigner.bat').unlink();self.blocked(self.runcheck(),'build-tools/35.0.0/apksigner.bat')
    def test_sdk_override(self):
        self.put(self.root/'local.properties',b'sdk.dir=elsewhere');self.blocked(self.runcheck(),'local_properties')
    def test_wrong_image_keeps_build_candidate(self):
        self.put(self.image/'source.properties',b'AndroidVersion.ApiLevel=35');r=self.runcheck();self.blocked(r,'image_metadata');self.assertEqual(r['plan'][0]['status'],'CANDIDATE_ONLY');self.assertIsNone(r['plan'][1]['argv'])
    def test_existing_avd_correct_and_wrong(self):
        avds=self.root/'.local-tools/avd';avd=avds/'neo-api36.avd';ini=avds/'neo-api36.ini';cfg=avd/'config.ini'
        self.put(ini,f'path={avd}\ntarget=android-36\n'.encode());self.put(cfg,f'AvdId=neo-api36\nabi.type=x86_64\ntag.id=default\nimage.sysdir.1={self.image}/\n'.encode())
        self.assertEqual(self.runcheck()['status'],'RESOURCE_CANDIDATES_ONLY');self.put(ini,b'path=/other\ntarget=android-36\n');self.blocked(self.runcheck(),'avd_config')
    def test_partial_avd(self):
        (self.root/'.local-tools/avd/neo-api36.avd').mkdir(parents=True);self.blocked(self.runcheck(),'avd_config')
    def test_symlink_cache(self):
        target=self.base/'other';self.put(target);self.archive.unlink()
        try:self.archive.symlink_to(target)
        except OSError:self.skipTest('symlink unsupported')
        self.blocked(self.runcheck(),'gradle_archive')
    def test_duplicate_metadata(self):
        self.put(self.java/'release',b'JAVA_VERSION="17"\nJAVA_VERSION="21"\n');self.blocked(self.runcheck(),'jdk17')
    def test_missing_notice(self):
        self.notice.unlink();self.blocked(self.runcheck(),'opencv_notices')
    def test_bad_cached_notice_even_if_asset_valid(self):
        self.put(self.root/'.local-tools/opencv/notices/notice.txt',b'bad');self.blocked(self.runcheck(),'opencv_notices')
    def test_invalid_notice_path(self):
        self.put(self.root/'tools/opencv-notices.lock.json',b'[{"file_name":"../notice.txt","sha256":"bad"}]');self.blocked(self.runcheck(),'opencv_notices')
