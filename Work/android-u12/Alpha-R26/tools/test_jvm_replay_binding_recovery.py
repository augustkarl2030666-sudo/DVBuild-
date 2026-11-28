"""Synthetic fixture: prove the replay cannot use unbound classpath bytes."""
import hashlib
import json
from pathlib import Path
import tempfile
import unittest
from unittest.mock import patch
import dartscribe_takeout_replay as replay
from build_binding import FIXED_INPUTS, collect_sources


def digest(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


class JvmReplayBinding(unittest.TestCase):
    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.root = Path(temp.name).resolve()
        self.tools = self.root / '.local-tools'
        self.classes = self.root / 'engine/build/classes/kotlin/main'
        self.pkg = self.classes / 'de/dartvision/neo/domain'
        self.java = self.root / 'tools/BoardRemovalReplay.java'
        self.jar = self.tools / 'gradle-user-home/caches/modules-2/files-2.1/org.jetbrains.kotlin/kotlin-stdlib/2.2.21/hash/kotlin-stdlib-2.2.21.jar'
        self.path = self.root / 'evidence/day/build-1/receipt.json'
        for name in (*FIXED_INPUTS, 'engine/src/main/Core.kt', 'app/src/main/App.kt', 'debug.apk', 'test.apk'):
            self.make(self.root / name, name.encode())
        for name in ('BoardImageChangeTracker', 'BoardImageChangeObservation', 'BoardLumaSample', 'BoardLumaSampler', 'BoardImageChangeTracker$Helper'):
            self.make(self.pkg / (name + '.class'), name.encode())
        self.make(self.classes / 'META-INF/main.kotlin_module', b'module')
        self.make(self.java, b'java')
        self.make(self.jar, b'jar')
        self.build = dict(result='PASS', gradle_exit_code=0, engine_junit=dict(tests=1,failures=0,errors=0,skipped=0),
                          sources_sha256=collect_sources(self.root),
                          engine_main_classes_sha256={p.relative_to(self.classes).as_posix():digest(p) for p in self.classes.rglob('*') if p.is_file()},
                          apk='debug.apk', test_apk='test.apk', apk_sha256=digest(self.root/'debug.apk'), test_apk_sha256=digest(self.root/'test.apk'))
        for key,value in dict(ROOT=self.root, TOOLS=self.tools, JAVA_SOURCE=self.java, KOTLIN_SHA256=digest(self.jar)).items():
            p=patch.object(replay,key,value); p.start(); self.addCleanup(p.stop)
        p=patch.object(replay.shutil,'which',return_value='java');p.start();self.addCleanup(p.stop)
        p=patch.object(replay.subprocess,'check_output',return_value='synthetic');self.launch=p.start();self.addCleanup(p.stop)

    def make(self,path,data):
        path.parent.mkdir(parents=True,exist_ok=True);path.write_bytes(data)

    def run_replay(self):
        self.make(self.path,json.dumps(self.build).encode())
        return replay.jvm_replay(b'fixture',self.path,self.build)

    def reject(self):
        with self.assertRaises((ValueError,RuntimeError,OSError)):
            self.run_replay()
        self.launch.assert_not_called()

    def test_exact_receipt_accepted(self):
        self.assertEqual(self.run_replay()[0], 'synthetic')
        self.launch.assert_called_once()

    def test_historical_receipt_rejected(self):
        self.build.pop('engine_main_classes_sha256');self.reject()

    def test_changed_nested_class_rejected(self):
        self.make(self.pkg/'BoardImageChangeTracker$Helper.class',b'changed');self.reject()

    def test_extra_class_rejected(self):
        self.make(self.pkg/'Unexpected.class',b'extra');self.reject()

    def test_deleted_nested_class_rejected(self):
        (self.pkg/'BoardImageChangeTracker$Helper.class').unlink();self.reject()

    def test_unlisted_class_rejected(self):
        self.build['engine_main_classes_sha256'].pop('META-INF/main.kotlin_module');self.reject()

    def test_new_engine_source_rejected(self):
        self.make(self.root/'engine/src/main/New.kt',b'new');self.reject()

    def test_changed_test_apk_rejected(self):
        self.make(self.root/'test.apk',b'changed');self.reject()

    def test_skipped_jvm_test_rejected(self):
        self.build['engine_junit']['skipped']=1;self.reject()

    def test_failed_gradle_rejected(self):
        self.build['gradle_exit_code']=1;self.reject()

    def test_symlink_class_rejected(self):
        try:
            (self.pkg/'Alias.class').symlink_to(self.pkg/'BoardLumaSample.class')
        except OSError as error:
            if getattr(error, 'winerror', None) == 1314:
                self.skipTest('Windows does not grant permission to create symlinks')
            raise
        self.reject()
