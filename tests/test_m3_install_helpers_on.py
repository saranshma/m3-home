"""The install scripts say when the TV turned the button helpers off again.

Android's Restricted settings takes a sideloaded app's helper back off the list without an error, and the script
used to report it as on (seen on an onn 4K Plus, Google TV 14). The check is run as written, on a fake tv.py.
"""
import os
import re
import shutil
import subprocess
import tempfile
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
SH = (ROOT / "launcher/build-and-install.sh").read_text(encoding="utf-8")
PS1 = (ROOT / "launcher/build-and-install.ps1").read_text(encoding="utf-8")
BOTH = "com.gathin.tvhome/.InputKeyService:com.gathin.tvhome/.HomeKeyService"


@unittest.skipIf(os.name == "nt" or not shutil.which("bash"), "needs bash")
class HelpersReallyOn(unittest.TestCase):
    def check(self, answer, both=True):
        check = SH[SH.index('WANTED=""'):SH.index('echo "Installed. Press Home')]
        with tempfile.TemporaryDirectory() as tmp:
            fake = Path(tmp, "py")
            fake.write_text('#!/bin/sh\nprintf "%s" "$ANSWER"\n')
            fake.chmod(0o755)
            env = dict(os.environ, ANSWER=answer, PY=str(fake), APP_ID="com.gathin.tvhome", TV_HOST="192.168.1.50",
                       INPUT_KEY_SERVICE="1" if both else "0", HOME_KEY_SERVICE="1" if both else "0")
            return subprocess.run(["bash", "-c", "set -euo pipefail\n" + check + "\necho reached"], env=env,
                                  capture_output=True, text=True, timeout=30)

    def test_on(self):
        r = self.check(f"helpers-now={BOTH}\r\nrestricted-now=No operations.\r\n")
        self.assertEqual(r.returncode, 0, r.stderr)
        self.assertIn("Button helpers on", r.stdout)

    def test_blocked_by_restricted_settings(self):
        r = self.check("helpers-now=null\nrestricted-now=ACCESS_RESTRICTED_SETTINGS: deny; rejectTime=+4m ago\n")
        self.assertEqual(r.returncode, 1)
        self.assertIn("InputKeyService HomeKeyService", r.stderr)
        self.assertIn("ACCESS_RESTRICTED_SETTINGS allow", r.stderr)

    def test_one_off_for_another_reason(self):
        r = self.check("helpers-now=com.gathin.tvhome/.InputKeyService\nrestricted-now=\n")
        self.assertEqual(r.returncode, 1)
        self.assertIn("again: HomeKeyService.", r.stderr)
        self.assertNotIn("ACCESS_RESTRICTED_SETTINGS", r.stderr)

    def test_no_answer_is_not_called_on(self):
        r = self.check("")
        self.assertEqual(r.returncode, 0)
        self.assertIn("could not read", r.stderr)
        self.assertNotIn("Button helpers on", r.stdout)

    def test_not_asked_for(self):
        r = self.check("", both=False)
        self.assertEqual((r.returncode, r.stderr), (0, ""))

    def test_windows_asks_the_same(self):
        sh = re.search(r'HELPERS_STEP="(.*)"', SH).group(1).replace("\\$", "$").replace("$APP_ID", "@")
        ps = re.search(r"\$helpersStep = (.*)", PS1).group(1).replace("' + $appId + '", "@").strip("'")
        self.assertEqual(ps, sh)

    def test_neither_allows_it_by_itself(self):
        for text in (SH, PS1):
            for line in text.splitlines():
                if "ACCESS_RESTRICTED_SETTINGS allow" in line:
                    self.assertRegex(line, r"^\s*(echo \"|\"Android's)")


if __name__ == "__main__":
    unittest.main()
