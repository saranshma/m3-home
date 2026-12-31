"""Both install scripts install M3 Home for user 0 only.

For every user, a TV's own permission page can save "allow installing apps" for the other user's copy, and an
update from inside M3 Home then asks for it for ever (saranshma/m3-home#2).
"""
import re
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent


class InstallsForOneUser(unittest.TestCase):
    def test_every_install_names_user_0(self):
        for path in ("launcher/build-and-install.sh", "launcher/build-and-install.ps1", "docs/m3-home/SETUP.md"):
            with self.subTest(path):
                text = (ROOT / path).read_text(encoding="utf-8")
                installs = re.findall(r"^(?!\s*#).*?(?:'pm install|adb install) (.*?(?:\.apk))", text, re.M)
                self.assertTrue(installs)
                for args in installs:
                    self.assertTrue(args.startswith("--user 0 -r "), args)


if __name__ == "__main__":
    unittest.main()
