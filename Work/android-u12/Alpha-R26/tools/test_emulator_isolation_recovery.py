"""Host-only isolation regressions; no device or ADB execution."""
from pathlib import Path
import unittest
from unittest.mock import Mock

ROOT=Path(__file__).resolve().parents[1]
SCRIPTS=('start-emulator.py','run-emulator-tests.py','recorded_board_replay.py',
         'smoke-setup-recovery.py','smoke-process-recovery.py','smoke-permission-denied.py')

class Wiring(unittest.TestCase):
    def test_protected_port_not_addressed(self):
        for name in SCRIPTS:
            with self.subTest(name=name):
                code=(ROOT/'tools'/name).read_text()
                self.assertNotIn('5554',code)
                self.assertIn('from emulator_target import',code)

    def test_smokes_bind_installed_apk_before_mutations(self):
        for name in SCRIPTS[3:]:
            with self.subTest(name=name):
                code=(ROOT/'tools'/name).read_text()
                self.assertIn('verified_build(ROOT)',code)
                self.assertIn('require_installed_package(run,',code)

    def test_installers_check_existing_packages(self):
        for name in SCRIPTS[1:3]:
            with self.subTest(name=name):
                self.assertIn('protect_install(', (ROOT/'tools'/name).read_text())

    def test_start_checks_port_before_config(self):
        code=(ROOT/'tools'/SCRIPTS[0]).read_text()
        self.assertIn('require_free_target(',code)
        self.assertLess(code.index('require_free_target('), code.index('avd.mkdir('))

class GuardTests(unittest.TestCase):
    def setUp(self):
        import emulator_target as g
        self.g=g
        self.digest='a'*64
        self.package='de.dartvision.neo.dev'

    def target(self, name='neo-api36', qemu='1', api='36', boot='1'):
        responses={('emu','avd','name'):name+'\nOK\n',('shell','getprop','ro.kernel.qemu'):qemu,
                   ('shell','getprop','ro.build.version.sdk'):api,('shell','getprop','sys.boot_completed'):boot}
        return Mock(side_effect=lambda *args: responses[args])

    def test_correct_target(self):
        self.g.require_target(self.target())

    def test_wrong_target(self):
        for kwargs in (dict(name='Pixel9a'),dict(qemu='0'),dict(api='37'),dict(boot='0')):
            with self.subTest(kwargs=kwargs),self.assertRaises(RuntimeError):self.g.require_target(self.target(**kwargs))

    def test_invalid_serial_rejected(self):
        for serial in ('emulator-5554','device','emulator-5558'):
            with self.subTest(serial=serial),self.assertRaises(RuntimeError):self.g.require_serial(serial)

    def test_fresh_install_allowed(self):
        run=Mock(return_value='')
        self.assertFalse(self.g.protect_install(run,self.package,self.digest))
        run.assert_called_once()

    def installed(self, digest, path='package:/data/app/x/base.apk'):
        return Mock(side_effect=[f'package:{self.package}\n',path+'\n',digest+'  /data/app/x/base.apk\n'])

    def test_identical_package_allowed(self):
        self.assertTrue(self.g.protect_install(self.installed(self.digest),self.package,self.digest))

    def test_changed_existing_package_blocked(self):
        with self.assertRaises(RuntimeError):self.g.protect_install(self.installed('b'*64),self.package,self.digest)

    def test_smoke_missing_package_blocked(self):
        with self.assertRaises(RuntimeError):self.g.require_installed_package(Mock(return_value=''),self.package,self.digest)

    def test_split_install_blocked(self):
        with self.assertRaises(RuntimeError):self.g.protect_install(self.installed(self.digest,'package:/data/app/x/base.apk\npackage:/data/app/x/split.apk'),self.package,self.digest)

    def test_occupied_serial_blocked(self):
        with self.assertRaises(RuntimeError):self.g.require_free_target('List of devices attached\nemulator-5556 offline\n')
