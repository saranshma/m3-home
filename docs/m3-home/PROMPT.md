# The M3 Home prompt

Paste the text under the line into Claude Code, or another coding assistant that can run commands, on a computer on
the same network as the TV. If the assistant opened this file itself, the text under the line is what to follow. It
installs M3 Home and makes it the Home screen for you, and, only if you want, switches off apps you don't use.
If you just want the launcher, the [setup guide](SETUP.md) needs no computer.

Before you start:

1. On the TV, open Settings > System > About and press OK on "Android TV OS build" seven times (on some TVs:
   Device Preferences > About > Build).
2. In Developer options, turn on USB debugging, and Network or ADB debugging if you see it.
3. Install Nuvio and your Live TV app, and sign in to them.
4. Have your Xperience link ready, but **don't paste it into the chat**. You enter it on the TV.

---

I want M3 Home on my Android TV: https://github.com/saranshma/m3-home. My TV is: <MODEL NAME HERE>.
Work on the real TV, one step at a time, and check each step before the next. Ask me before anything that depends on
my preferences.

Read first
- Clone the repo and read `docs/m3-home/SETUP.md`, the safety rules in `AGENTS.md` under "Cleaning a TV", and the
  Connect, Back up and Restore parts of `PROMPT.md`. Follow those rules, with the differences below.
- `launcher/build-and-install.sh` (`.ps1` on Windows) is the original project's install script, set up here for
  M3 Home. It takes over the Home button by itself, so never send me to the "Home button" step of the setup guide:
  that is for people who install the APK without a computer.

Rules
- Never ask me for my Xperience link, and never print, log or save it. It is private. I enter it on the TV.
- Disable packages, never uninstall them. No root, and nothing flashed.
- Installing includes making M3 Home the Home screen and switching off the TV's own launcher. That is what I'm asking
  for, so don't ask again. Let the script do it: it checks that M3 Home starts first, and puts the TV's launcher back
  if Home doesn't move.
- Don't press keys or open apps while someone is watching. Check `dumpsys media_session` and the focused app first.
- Screenshots can show names and what I watch. Keep them on this computer and delete them at the end.

Connect and back up
- Find the TV or ask me for its IP, connect over ADB, and tell me when to accept the prompt on the TV.
- Check that it is Android TV or Google TV with SDK 26 or newer. If not, stop and tell me.
- Save the package list, the disabled packages, `getprop`, the settings and the current Home app to `backup/`.

Install
- Download the APK from the repo's latest release and compare its SHA-256 with the one in the release notes. If I
  prefer to build it, run `./gradlew assembleGeneral` in `launcher/` with JDK 17.
- Set up the tools: `python3 -m venv tools/venv && tools/venv/bin/pip install -r tools/requirements.txt`.
- Check whether it is a TV or a stick or box: `adb shell dumpsys tv_input | grep -c hdmi_port=`. If it prints 0 there are
  no HDMI inputs, so M3 Home's Inputs button at the top left would have nothing to show. Then ask me what that button
  should do, in one question:
  - Quick actions (recommended): a small menu with Sleep, Screensaver, Bluetooth and Wi-Fi. Use `quick`.
  - Open an app: list the TV apps I have installed and let me pick one. Use `app:<package>`.
  - Hide it: the tabs move to the left. Use `none`.
  Add my answer to the command below as `TOP_LEFT_BUTTON=<value>` (`-TopLeftButton <value>` on Windows). On a TV with
  HDMI inputs don't ask and leave it out: the button shows the inputs.
- Run this from the repo folder. It installs M3 Home, makes it Home, and turns on its helpers for the remote's Home,
  Settings and Input buttons:
  `TV_HOST=<tv ip> APK_FILE=<path to m3-home.apk> HOME_KEY_SERVICE=1 INPUT_KEY_SERVICE=1 RESTORE_KEY_SERVICES=1 launcher/build-and-install.sh`
  On Windows: `launcher\build-and-install.ps1 -TvHost <tv ip> -ApkFile <path> -HomeKeyService -InputKeyService -RestoreKeyServices`
- On a TV with any `com.cvte.*` package, add `STOCK_LAUNCHER=none` (`-StockLauncher none`) and follow the CVTE rule in
  `AGENTS.md`: its own launcher stays on.
- If it says the TV turned the button helpers off again, Android's Restricted settings is blocking them. Explain that the
  helpers see button presses in every app, ask me before you allow it with the command in the message, and then run the
  script again.
- If the script stops, read its message and tell me what it says. If it doesn't know the TV's launcher, check which
  package it is before passing it as `STOCK_LAUNCHER`. If an older launcher signed with another key is in the way,
  ask me before you uninstall that one.
- Press Home (`adb shell input keyevent HOME`) and check that `dumpsys activity activities | grep mFocusedApp` shows
  `com.gathin.tvhome`. The setup wizard opens. I'll answer its three questions on the TV: Nuvio, Live TV apps and
  Xperience. It skips the Home button step because Home is already set. Wait until I say I'm done.
- Reboot once, with my OK, and check that Home, the remote and the network still work.

Clean up the TV, only if I say yes
- Look in `examples/` for a list for my exact model. Treat it as a starting point, not something to apply whole.
- Show me what you suggest switching off and what each one does, in one checklist. Keep the TV app, inputs, remote,
  keyboard, Play Store, Play services, casting and system updates.
- Apply it in small batches with `tools/disable.sh`, and check the TV between them. Keep the list, so
  `tools/restore.sh` can undo it.

Finish
- Tell me I can change the top left button any time: hold OK on it, or Launcher settings > Top left button.
- On Google TV, tell me that weather, time and other Assistant answers show on screen only with Launcher settings >
  Voice > Google Assistant on, that Home's microphone button is hidden while it is off, what that costs (about 130 MB
  of memory, and Google's home may flash on Home), and that the switch needs debugging on. If I want it, wait for me
  to switch it on before you turn debugging off. When you update M3 Home later on a TV that has it on, pass
  `STOCK_LAUNCHER=none` (`-StockLauncher none`), or the script turns Google's launcher off again.
- Ask me to try the real remote: Home, OK, holding OK, Back, one Live TV channel, and the Settings button, which should
  open quick settings, a panel on the right with the volume and buttons. If it opens something else, find the
  code the button sends and add it as `docs/REMOTE.md` or the comments in `config.xml` describe.
- Turn debugging off as `AGENTS.md` describes, and confirm it with `tools/adb-closed.py <tv ip>`.
- Delete the screenshots. Tell me what changed, what you couldn't check, where the backup is, and how to undo it all.
  Include this: if the TV's own launcher was turned off, turn it back on before uninstalling M3 Home.
