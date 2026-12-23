"""build-and-install.sh with a downloaded M3 Home APK: no build, and Home is taken over by M3Home itself."""
import unittest

import test_launcher_handover as handover


class M3HomeInstallTest(handover.HandoverTest):
    def with_apk(self, **env):
        apk = self.base / "down loads" / "m3-home.apk"
        apk.parent.mkdir()
        apk.write_text("apk")
        (self.launcher / "gradlew").write_text("#!/bin/sh\necho built >&2\nexit 1\n")
        return self.handover(env_extra={"APK_FILE": str(apk), "HOME_KEY_SERVICE": "1", **env})

    def test_downloaded_apk_takes_over_home_without_building(self):
        result, state = self.with_apk()
        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertNotIn("built", result.stderr)
        self.assertTrue(state["stock_disabled"])
        commands = "\n".join(state["commands"])
        self.assertIn("cmd package set-home-activity --user 0 com.gathin.tvhome/.m3.M3Home", commands)
        self.assertIn("com.gathin.tvhome/.HomeKeyService", commands)
        self.assertNotIn("com.gathin.tvhome/.MainActivity", commands)

    def test_missing_apk_sends_nothing(self):
        result, state = self.handover(env_extra={"APK_FILE": str(self.base / "none.apk")})
        self.assertNotEqual(result.returncode, 0)
        self.assertIn("does not exist", result.stderr)
        self.assertEqual(state["commands"], [])

    def test_top_left_button_is_saved_before_the_launcher_starts(self):
        result, state = self.with_apk(TOP_LEFT_BUTTON="app:com.example.vpn")
        self.assertEqual(result.returncode, 0, result.stderr)
        commands = state["commands"]
        saved = next(i for i, c in enumerate(commands)
                     if "settings put global m3_home_top_left app:com.example.vpn;" in c)
        self.assertLess(saved, next(i for i, c in enumerate(commands) if "am start" in c))

    def test_top_left_button_left_out_or_wrong(self):
        result, state = self.with_apk()
        self.assertFalse(any("m3_home_top_left" in c for c in state["commands"]))
        for bad in ("volume", "app:", "app:a.b; reboot", "quick\nnone"):
            result, state = self.handover(env_extra={"TOP_LEFT_BUTTON": bad})
            self.assertNotEqual(result.returncode, 0, bad)
            self.assertEqual(state["commands"], [], bad)


# Only the tests above: the inherited ones already run in test_launcher_handover.
def load_tests(loader, _tests, _pattern):
    return unittest.TestSuite(M3HomeInstallTest(n) for n in (
        "test_downloaded_apk_takes_over_home_without_building", "test_missing_apk_sends_nothing",
        "test_top_left_button_is_saved_before_the_launcher_starts", "test_top_left_button_left_out_or_wrong"))


if __name__ == "__main__":
    unittest.main()
