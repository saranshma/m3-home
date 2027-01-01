# M3 Home setup guide

This guide is for installing the ready-made APK from
[Releases](https://github.com/saranshma/m3-home/releases/latest) yourself.

**Using Claude Code or another AI assistant?** Do steps 1 and 2 here, then follow
[With an AI assistant](../../.github/README.md#with-an-ai-assistant) in the README. It has a short text to paste. The
assistant makes M3 Home the Home screen by itself, so skip step 5: it is only for installing the APK yourself.

- [1. Get your apps ready](#1-get-your-apps-ready)
- [2. Get your Xperience link](#2-get-your-xperience-link)
- [3. Install M3 Home](#3-install-m3-home)
- [4. Go through the wizard](#4-go-through-the-wizard)
- [5. Choose how the Home button works](#5-choose-how-the-home-button-works)
- [Using it](#using-it)
- [Problems](#problems)
- [Remove M3 Home](#remove-m3-home)

## 1. Get your apps ready

All of these are optional. M3 Home hides what it can't fill.

| App | What it adds |
|---|---|
| Nuvio for TV, from Google Play or [GitHub](https://github.com/NuvioMedia/NuvioTV/releases), or a fork of it | Continue watching, title pages and playback. Sign in and play something, so there is something to continue. |
| Xperience | The movie and show rows, the Movies and Shows tabs, and search. See the next step. |
| TiviMate, Sparkle TV or another Live TV app | The Live tab. Sparkle TV and Nuvio + IPTV share your recent channels; Nuvio + IPTV also shares favourites and live sports. TiviMate shares nothing, so it only gets a card that opens it. |
| YouTube for TV, signed in | The Subscriptions row. |

## 2. Get your Xperience link

[Xperience](https://xperience-app.com) is a separate service that builds a personal add-on for Nuvio and Stremio.
Its [own guide](https://xperience-app.com/guide) has a short video. In brief, on a phone or computer:

1. Sign in at xperience-app.com with your email and create a profile.
2. In step 1, add your two free keys and verify them:
   - MDBList, from [mdblist.com/preferences](https://mdblist.com/preferences);
   - TMDB, from [themoviedb.org/settings/api](https://www.themoviedb.org/settings/api). Copy the long
     "API Read Access Token", not the short API key.
3. To get suggestions based on what you watch, connect a tracker such as Trakt or Simkl, and add an AI provider key
   for the "for you" rows. Xperience then sends your watch history to that AI provider. Both are optional.
4. In step 2, choose your rows.
5. In step 4, copy your install link. It starts with `https://` and ends in `/manifest.json`.

Add the same link to Nuvio if you want the same rows there.

> **Keep this link private.** It is personal to you, and anyone who has it can use your add-on.

### Which rows you get

There is no required setup: any working Xperience link will do. The Movies and Shows tabs show:

1. **M3 Home's picks:** Top 100, Trending, In theaters or Airing today, Netflix, Prime Video, JioHotstar, Popular and
   the genre tiles. Xperience provided these in our test even when they weren't in the profile.
2. **Your add-on's other rows,** up to 15 on each tab, with your names and in your order.

To see only your add-on's rows, in its order, choose Launcher settings > Movies and Shows > Rows > **Add-on's order**.
That shows up to 25 on each tab.

- **For you** has Xperience's personal picks, the genre tiles and the Top 10 rows. Lists that mix movies and shows, or
  that use a type of their own, appear below them.
- A row that has nothing in it is hidden. Lists that need a search or a genre first, and lists of live channels,
  aren't shown.
- After you change your rows in Xperience, allow up to an hour, or paste the link again under Launcher settings >
  Xperience.

**More than one add-on.** Launcher settings > Xperience takes up to four links: more Xperience profiles, or other Stremio
add-ons that have lists. OK on one lets you rename it, change its place, turn it
off or remove it. M3 Home uses the name you gave the profile in Xperience until you change it.

- The first add-on that has a list, such as Trending, fills M3 Home's own row for it. The other rows follow add-on by
  add-on, with the add-on's name next to the row's.
- With several, each tab has room for up to 30 of their rows (50 in Add-on's order), shared equally.
- Search asks each of them, using its first list that supports searching. Each one adds a little waiting time.

## 3. Install M3 Home

**On the TV:** install the Downloader app from the Play Store, open it and enter the code **3199335**. The code always
gets the APK of the [latest release](https://github.com/saranshma/m3-home/releases/latest). Install it. The TV asks you
to allow Downloader to install unknown apps; you can take that permission back afterwards.

**From a computer**, with debugging already on:

```bash
adb connect <tv ip>:5555
adb install --user 0 -r m3-home.apk
adb shell cmd package compile -m speed -f com.gathin.tvhome
```

The last line has the TV compile the app now, which makes M3 Home smoother from its next start. Otherwise the TV does
it by itself, some time later.

Then open **M3 Home** from the TV's app list. If the TV asks whether M3 Home may read TV listings, allow it:
Continue watching, YouTube and Recent channels come from there.

## 4. Go through the wizard

![The setup wizard's welcome page, with Start and Skip setup](screenshots/setup-welcome.jpg)

1. **Nuvio.** The wizard finds the Google Play version, the GitHub version and forks. If the TV has more than one, pick
   the one you watch in. You can change it later under Launcher settings > Sources > Nuvio to use.
2. **Live TV apps.** Tick the ones you use.
3. **Connect Xperience.** Paste your link. It is far too long to type with a remote: open the Google TV app on
   your phone, choose its remote, and paste with the phone's keyboard.
4. **The Home button.** See below.

To run it again, hold OK on the gear at the top right of Home, or open the gear > Launcher > Run setup again.

## 5. Choose how the Home button works

Only for installing the APK yourself. If M3 Home already is the TV's Home, the wizard skips this step.

![The Home button step, with option A, the helper, and option B, the real Home](screenshots/setup-home-button.jpg)

This picture is from an earlier version. The two choices are now rows, one above the other.

### A. Home button helper

The easiest way, with no Developer options.

1. Choose **A · Home button helper**. The TV's Accessibility page opens.
2. Turn on **M3 Home button** and accept Android's warning. The warning is the same for every accessibility
   service. This one watches for the Home button and for the TV's own home screen, and opens M3 Home instead.
3. Press Back to return to the wizard. It should say the helper is on.

If the switch is greyed out or says "Restricted setting" (Android 13 and newer), open Settings > Apps > M3 Home,
look for **Allow restricted settings**, then try again. Not every TV has that option; use B if yours doesn't.

The TV's own home stays installed and may flash for a moment. If the Home button goes back to the old screen after an
update, turn the helper on again.

### B. The real Home

The most reliable way. It needs Developer options for a few minutes.

1. Open Settings > System > About and press OK on **Android TV OS build** seven times. On some TVs this is under
   Settings > Device Preferences > About > Build.
2. Go back, open **Developer options** and turn on **USB debugging**, and Network or ADB debugging if you see it.
3. In the wizard choose **B · The real Home**, and press **Allow** when the TV asks about debugging.
4. If the TV's own launcher still answers the Home button, the wizard asks whether to turn it off. It tells you how
   to turn it back on, and it does that itself if Home doesn't move to M3 Home.
5. When it asks to turn debugging off, choose **Turn it off**. Leaving it on lets other devices on your network ask to
   control the TV.

B also turns on Now Playing. If the TV offers only Wireless debugging with a pairing code, the wizard can't use it:
choose A, or use [the prompt](PROMPT.md) from a computer.

### Now Playing with option A

Android shares what is playing only with apps that have notification access. Look for Settings > Apps > Special app
access > Notification access, and turn on **Now Playing**. Some TVs hide that page; there it needs B or ADB. M3 Home
doesn't read your notifications.

## Using it

| Press | What happens |
|---|---|
| Left / Right at the top | The previous or next title |
| OK at the top | Resume or play |
| Hold OK at the top | Details, the trailer, or controls for the music that is playing |
| Hold OK on an app | Move (in all four directions on the Apps tab), Add to or Remove from For you, Uninstall, Force stop, App info |
| OK on the gear | [Quick settings](#quick-settings), with TV settings and Launcher settings at the bottom |
| The remote's Settings button | The same panel, over any app. Press it again to close. Without the Home button helper, only on M3 Home. |
| OK at the top left | The TV's inputs. On a stick or box: Sleep, Screensaver, Bluetooth and Wi-Fi |
| Hold OK at the top left | Choose what that button does: inputs, quick actions, an app, or hidden |
| Hold OK on the gear | Run setup again |

### Quick settings

The gear on Home and the remote's Settings button open a panel on the right:

- **What's playing**, with play, pause and next. Press OK on the cover to open its app.
- **Volume.** Left and Right change it, OK mutes. With a soundbar that doesn't tell the TV its level, you get − and +
  instead of a slider.
- **Captions** turns Android's captions setting on or off, which many apps follow. It needs a permission that only
  a computer can give; without it, the button opens the TV's captions page.
- **Headphones** connects or disconnects Bluetooth headphones or a speaker you have paired with the TV. With several, it
  lists them to pick from. Android asks once to allow it. If the TV says no, which happens after you used **Disconnect** on the TV's own
  Bluetooth page, press **Connect** there once. On a TCL TV, whose sound output never picks Bluetooth on Auto, the button
  also moves the sound to the headphones, and back when they disconnect. That needs a permission that only the install
  script or a computer can give; without it, M3 Home tells you to change the TV's Sound output yourself.
- **Sleep timer** goes through 15, 30, 60, 90 and 120 minutes, then off. It warns you a minute before the TV turns off.
- **Screensaver** and **Turn off.**
- **Network, Bluetooth, Picture and Sound** open the TV's own pages.

Sleep timer and Turn off need Android 9 or newer and the Home button helper. Buttons for pages your TV doesn't have stay
hidden.

To choose the buttons, use Launcher settings > Settings button > **Quick settings buttons**. OK shows or hides one, and
Left and Right move it. To have the small menu with System settings and Launcher settings back, turn **Quick settings**
off there.

### Your apps on For you

The first row of For you shows the apps you choose. To change it, any of these work:

- Hold OK on any app in the row and pick **Choose apps**, then switch apps on or off.
- On the Apps tab, hold OK on an app and choose **Add to For you**. On either tab, **Remove from For you** takes it off.
- Launcher settings > For you rows > **Your apps**.

To change the order, hold OK on an app in the row and choose **Move**. The row and the Apps tab each keep their own order.

For round icons with names in this row instead of banners, choose Launcher settings > App icons on For you >
**Circles**. The Apps tab keeps its banners.

### Weather

Launcher settings > **Weather** puts the temperature next to the clock. Type your town and pick it from the list. It is
off until you do. The weather comes from [Open-Meteo.com](https://open-meteo.com/)
([CC BY 4.0](https://creativecommons.org/licenses/by/4.0/)).

### Updates

M3 Home looks for a newer version on GitHub once a day while Home is on screen. When there is one, the gear gets a small
dot, and Launcher settings starts with the update. To turn this off, use Launcher settings > About > **Check
automatically**.

Launcher settings > About > **Check for updates** looks straight away, and can download the update and open Android's
installer. The first time, Android may ask you to allow M3 Home to install apps. Nothing is downloaded until you ask. If the
Home button stops working after an update, turn the helper on again. A copy you built for your own remote only tells you
that there is a new version; update it from the computer.

### Google Assistant's answers

On Google TV, the page that shows the Assistant's answers (weather, time) is part of Google's own launcher. If that
launcher is off, as after option B or an AI setup, no answer can show, so Home has no microphone button. Turn it on under
Launcher settings > Voice > **Google Assistant**.

- It turns Google's launcher back on, and the Home button helper sends Home to M3 Home. Google's home may flash for a
  moment when you press Home or start the TV.
- Google's launcher uses about 130 MB of memory in the background (measured on a 2 GB stick). Android can clear it when
  an app needs the room. With 2 to 2.5 GB, apps may reload more often; with more memory it hardly matters.
- The switch needs USB debugging on, as option B does, and offers to turn it off afterwards.

The first time you pick Bluetooth, Google TV may ask to let M3 Home find nearby devices. Its pairing page opens only for
apps allowed to. Choose **Don't allow** and the TV's Settings open instead.

![The menu that opens when you hold OK at the top, with Details and Trailer](screenshots/hold-ok-menu.jpg)

Force stop ends an app's background processes. Android doesn't let a launcher do a full force stop; use App info for
that.

## Problems

| What you see | Try this |
|---|---|
| No Continue watching | Play something in Nuvio for a few minutes, then go back to Home. Check that M3 Home may read TV listings: Settings > Apps > M3 Home > Permissions. |
| "Get Nuvio first", though a fork is installed | M3 Home knows a Nuvio by the `nuvio://` links it opens, or by its main screen's name. A fork that changed both can't be found: [open an issue](https://github.com/saranshma/m3-home/issues) with its name. |
| Continue watching comes from the wrong Nuvio | Launcher settings > Sources > Nuvio to use. |
| "XPERIENCE NOT CONNECTED" | Gear > Launcher > Xperience, and paste the link again. |
| "That link didn't answer as an add-on" | Open the link in a browser. It should show text that mentions `catalogs`. Copy it again from Xperience's last step. |
| Some rows are missing | They are empty, or the add-on changed less than an hour ago. See [which rows you get](#which-rows-you-get). |
| No YouTube row | Open YouTube once, signed in to an account with subscriptions. |
| Home opens the old screen | With A, turn the helper on again. With B, run the Home button step again. |
| No microphone button on Home, or the Assistant shows no answer | Launcher settings > Voice > Google Assistant. See [Google Assistant's answers](#google-assistants-answers). |
| Updating keeps asking to allow M3 Home to install apps | The TV has a second Android user and saved your answer for that one. Install the update with Downloader, code 3199335. Or, from a computer with debugging on: `adb shell cmd appops set --user 0 com.gathin.tvhome REQUEST_INSTALL_PACKAGES allow`. You can take that back later with `default` instead of `allow`. |
| Turning pages feels slow | Launcher settings > Backdrop quality > Balanced. |

For anything else, [open an issue](https://github.com/saranshma/m3-home/issues) with your TV model and Android version.
Leave out your Xperience link, IP address and account names.

## Remove M3 Home

**First give the TV its own home screen back**, or the Home button may have nothing to open.

1. If you turned off the TV's launcher in B: Settings > Apps > See all apps > Show system apps, open the launcher
   (often "Google TV Home" or "Android TV Home") and choose **Enable**.
2. If you used A: Settings > Accessibility, and turn **M3 Home button** off.
3. Press Home and check that the TV's own screen opens. If the TV asks which one to use, choose its own.
4. Uninstall M3 Home from Settings > Apps.

From a computer with debugging on, step 1 is:

```bash
adb shell pm enable <the launcher's package name>
```
