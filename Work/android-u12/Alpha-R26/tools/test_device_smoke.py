import unittest
from unittest.mock import Mock

from device_smoke import PACKAGE, launch, prepare_launch, select_transport


SERIAL = "SampleA55"
DIGEST = "a" * 64
APK = "/test/build.apk"
DEVICE_APK = "/data/app/example/base.apk"
INVENTORY = f"{SERIAL} device model:SM-A556B transport_id:7\nemulator-5554 device transport_id:6"
INSTALL = ("install", "-R", "--user", "0", APK)
START = ("shell", "am", "start", "-W", "--user", "0", "-n", f"{PACKAGE}/de.dartvision.neo.NeoActivity")
PACKAGE_HASH = ("shell", "sha256sum", DEVICE_APK)


class FakeAdb:
    def __init__(self):
        self.calls = []
        self.inventory = INVENTORY
        self.usb_serial = SERIAL
        self.installed = True
        self.digest = DIGEST
        self.digest_after_install = DIGEST
        self.responses = {
            ("get-serialno",): SERIAL,
            ("shell", "getprop", "ro.kernel.qemu"): "0",
            ("shell", "getprop", "ro.product.model"): "SM-A556B",
            ("shell", "getprop", "ro.product.manufacturer"): "samsung",
            ("shell", "getprop", "sys.boot_completed"): "1",
            ("shell", "am", "get-current-user"): "0",
            ("shell", "pm", "path", "--user", "0", PACKAGE): f"package:{DEVICE_APK}",
            START: "Starting\nStatus: ok\n",
            ("shell", "pidof", PACKAGE): "159",
        }

    def __call__(self, *args):
        if args == ("devices", "-l"):
            return self.inventory
        if args == ("-d", "get-serialno"):
            return self.usb_serial
        if args[:2] != ("-t", "7"):
            raise AssertionError("Unexpected ADB selector")
        self.calls.append(args)
        command = args[2:]
        if command == ("shell", "pm", "list", "packages", "--user", "0", PACKAGE):
            return f"package:{PACKAGE}" if self.installed else ""
        if command == PACKAGE_HASH:
            return f"{self.digest}  {DEVICE_APK}"
        if command == INSTALL:
            self.installed = True
            self.digest = self.digest_after_install
            return "Performing Streamed Install\nSuccess\n"
        return self.responses[command]

    def mutations(self):
        return [args[2:] for args in self.calls if args[2:] in (INSTALL, START)]


class DeviceSmokeTests(unittest.TestCase):
    def setUp(self):
        self.adb = FakeAdb()
        self.authorize = Mock(return_value="JA")
        self.wait = Mock()

    def prepare(self):
        return prepare_launch(self.adb, SERIAL, DIGEST, self.authorize)

    def run_launch(self):
        target, model, installed = self.prepare()
        self.assertEqual(model, "SM-A556B")
        return launch(target, APK, DIGEST, installed, self.wait)

    def test_select_explicit_device_with_parallel_emulator(self):
        self.assertEqual(select_transport(INVENTORY, SERIAL), "7")

    def test_reject_ambiguous_or_unauthorized_transport(self):
        for inventory, serial in [
            (INVENTORY, "emulator-5554"),
            (INVENTORY, "10.0.0.1:5555"),
            (INVENTORY, "missing"),
            (INVENTORY + "\n" + INVENTORY, SERIAL),
            (INVENTORY.replace("device", "unauthorized"), SERIAL),
            (INVENTORY.replace("transport_id:7", "transport_id:0"), SERIAL),
            (INVENTORY.replace("transport_id:7", "transport_id:7 transport_id:8"), SERIAL),
        ]:
            with self.subTest(inventory=inventory, serial=serial), self.assertRaises(ValueError):
                select_transport(inventory, serial)

    def test_refuses_non_usb_serial(self):
        self.adb.usb_serial = "Different"
        with self.assertRaisesRegex(ValueError, "USB target"):
            self.prepare()
        self.assertEqual(self.adb.calls, [])
        self.authorize.assert_not_called()

    def test_rejects_device_mismatches_before_consent(self):
        for command, answer in [
            (("get-serialno",), "Different"),
            (("shell", "getprop", "ro.kernel.qemu"), "1"),
            (("shell", "getprop", "ro.product.model"), "SM-A546B"),
            (("shell", "getprop", "ro.product.manufacturer"), "Other"),
            (("shell", "getprop", "sys.boot_completed"), "0"),
            (("shell", "am", "get-current-user"), "10"),
        ]:
            with self.subTest(command=command):
                self.adb = FakeAdb()
                self.adb.responses[command] = answer
                with self.assertRaises(ValueError):
                    self.prepare()
                self.assertEqual(self.adb.mutations(), [])
        self.authorize.assert_not_called()

    def test_different_installed_bytes_stop_before_consent(self):
        self.adb.digest = "b" * 64
        with self.assertRaisesRegex(RuntimeError, "Installed APK differs"):
            self.prepare()
        self.authorize.assert_not_called()
        self.assertEqual(self.adb.mutations(), [])

    def test_declined_consent_does_not_mutate_device(self):
        self.authorize.return_value = "NEIN"
        self.assertIsNone(self.prepare())
        self.assertEqual(self.adb.mutations(), [])

    def test_reconnection_after_consent_stops_before_mutation(self):
        def reconnect(_):
            self.adb.inventory = INVENTORY.replace("transport_id:7", "transport_id:8")
            return "JA"

        self.authorize.side_effect = reconnect
        with self.assertRaisesRegex(ValueError, "transport changed"):
            self.prepare()
        self.assertEqual(self.adb.mutations(), [])

    def test_exact_installed_bytes_start_without_install(self):
        self.assertEqual(self.run_launch(), "159")
        self.assertEqual(self.adb.mutations(), [START])
        self.wait.assert_called_once_with(4)

    def test_absent_app_installs_without_replacement_and_checks_installed_bytes(self):
        self.adb.installed = False
        self.assertEqual(self.run_launch(), "159")
        self.assertEqual(self.adb.mutations(), [INSTALL, START])
        self.assertLess(self.adb.calls.index(("-t", "7", *INSTALL)),
                        self.adb.calls.index(("-t", "7", *PACKAGE_HASH)))

    def test_install_hash_mismatch_prevents_start(self):
        self.adb.installed = False
        self.adb.digest_after_install = "b" * 64
        with self.assertRaisesRegex(RuntimeError, "Installed APK differs"):
            self.run_launch()
        self.assertEqual(self.adb.mutations(), [INSTALL])

    def test_no_process_prevents_success(self):
        self.adb.responses[("shell", "pidof", PACKAGE)] = ""
        with self.assertRaisesRegex(RuntimeError, "process could not be confirmed"):
            self.run_launch()


if __name__ == "__main__":
    unittest.main()
