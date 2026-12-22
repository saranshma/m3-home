# The M3 Home prompt

Paste the text under the line into Claude Code, or another coding assistant that can run commands, on a computer on
the same network as the TV. If the assistant opened this file itself, the text under the line is what to follow. It installs M3 Home, sets it as Home and, only if you want, switches off apps you don't
use. If you just want the launcher, the [setup guide](SETUP.md) needs no computer.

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
- Don't run `launcher/build-and-install.sh`. It sets up the original cleanyourtv launcher, not M3 Home.

Rules
- Never ask me for my Xperience link, and never print, log or save it. It is private. I enter it on the TV.
- Disable packages, never uninstall them. No root, and nothing flashed.
- Don't switch off the TV's own launcher until M3 Home is confirmed as Home.
- Don't press keys or open apps while someone is watching. Check `dumpsys media_session` and the focused app first.
- Screenshots can show names and what I watch. Keep them on this computer and delete them at the end.

Connect and back up
- Find the TV or ask me for its IP, connect over ADB, and tell me when to accept the prompt on the TV.
- Check that it is Android TV or Google TV with SDK 26 or newer. If not, stop and tell me.
- Save the package list, the disabled packages, `getprop`, the settings and the current Home app to `backup/`.

Install
- Download the APK from the repo's latest release and compare its SHA-256 with the one in the release notes. If I
  prefer to build it, run `./gradlew assembleGeneral` in `launcher/` with JDK 17.
- Install it with `adb install -r`, then:
  `adb shell pm grant com.gathin.tvhome android.permission.READ_TV_LISTINGS`
  `adb shell pm grant com.gathin.tvhome android.permission.WRITE_SECURE_SETTINGS`
  `adb shell cmd notification allow_listener com.gathin.tvhome/com.gathin.tvhome.m3.MediaListener`
- Open it with `adb shell am start -n com.gathin.tvhome/.m3.M3Home`. I'll go through the first three pages of the
  wizard on the TV: Nuvio, Live TV apps and Xperience. On the Home button page I'll choose "Skip for now".
  Wait until I say I'm done.

Make it Home
- Ask me first. Then run
  `adb shell cmd package set-home-activity --user 0 com.gathin.tvhome/.m3.M3Home`, press Home, and check that
  `dumpsys activity activities | grep mFocusedApp` shows `com.gathin.tvhome`.
- If the TV's own launcher still wins, tell me its package name and how to turn it back on, and ask before you
  disable it. Put it in a list file and use `tools/disable.sh`, which refuses if no other Home is ready.
- On a TV with any `com.cvte.*` package, leave its launcher on and follow the CVTE rule in `AGENTS.md`.
- If the TV refuses to change Home, stop and offer the Home button helper: I turn on "M3 Home button" in the
  Accessibility settings, as option A in the setup guide.
- Reboot once, with my OK, and check that Home, the remote and the network still work.

Clean up the TV, only if I say yes
- Look in `examples/` for a list for my exact model. Treat it as a starting point, not something to apply whole.
- Show me what you suggest switching off and what each one does, in one checklist. Keep the TV app, inputs, remote,
  keyboard, Play Store, Play services, casting and system updates.
- Apply it in small batches with `tools/disable.sh`, and check the TV between them. Keep the list, so
  `tools/restore.sh` can undo it.

Finish
- Ask me to try the real remote: Home, OK, holding OK, Back, and one Live TV channel.
- Turn debugging off as `AGENTS.md` describes, and confirm it with `tools/adb-closed.py <tv ip>`.
- Delete the screenshots. Tell me what changed, what you couldn't check, where the backup is, and how to undo it all.
  Include this: if the TV's own launcher was turned off, turn it back on before uninstalling M3 Home.
