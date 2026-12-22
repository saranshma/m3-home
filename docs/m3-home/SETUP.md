# M3 Home setup guide

For the ready-made APK from [Releases](https://github.com/saranshma/m3-home/releases/latest). To have an AI
assistant do the work over ADB, use [the prompt](PROMPT.md) instead.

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
| [Nuvio for TV](https://github.com/NuvioMedia/NuvioTV/releases) | Continue watching, title pages and playback. Sign in and play something, so there is something to continue. |
| Xperience | The movie and show rows, the Movies and Shows tabs, and search. See the next step. |
| TiviMate, Sparkle TV or another Live TV app | The Live tab. Only Sparkle TV shares its recent channels. |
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

### The rows M3 Home looks for

M3 Home asks your add-on for these lists by their id. A row that returns nothing is hidden. If one you want is
missing, add the matching row to your Xperience profile.

| In M3 Home | List id |
|---|---|
| For you · Movies / Shows | `recs_movies_for_you`, `recs_series_for_you` |
| More like what you watched | `recs_recent_1_movies`, `recs_recent_1_series` |
| Top 10 and Top 100 today | `snoak_top100_movies`, `snoak_top100_series` |
| Trending | `trending_movies`, `trending_series` |
| In theaters / Airing today | `now_playing_movies`, `airing_today_series` |
| Netflix, Prime Video, JioHotstar | `streaming_netflix_…`, `streaming_prime_…`, `streaming_jiohotstar_…`, each ending in `movies` or `series` |
| Popular | `tmdb_popular_movies`, `tmdb_popular_series` |
| Genres | `genre_<name>_movies` and `genre_<name>_series`, plus their `_toprated_` and `_latest_` versions |

Search uses the first list in your add-on that supports searching. Another Stremio add-on can be connected too, but
it fills only the rows whose ids match.

## 3. Install M3 Home

**On the TV:** install the Downloader app from the Play Store and open the
[latest release](https://github.com/saranshma/m3-home/releases/latest). Download the APK and install it. The TV asks
you to allow Downloader to install unknown apps; you can take that permission back afterwards.

**From a computer**, with debugging already on:

```bash
adb connect <tv ip>:5555
adb install -r m3-home.apk
```

Then open **M3 Home** from the TV's app list. If the TV asks whether M3 Home may read TV listings, allow it:
Continue watching, YouTube and Recent channels come from there.

## 4. Go through the wizard

![The setup wizard's welcome page, with Start and Skip setup](screenshots/setup-welcome.jpg)

1. **Nuvio.** The wizard checks that it is installed.
2. **Live TV apps.** Tick the ones you use.
3. **Connect Xperience.** Paste your link. It is far too long to type with a remote: open the Google TV app on
   your phone, choose its remote, and paste with the phone's keyboard.
4. **The Home button.** See below.

To run it again, hold OK on the gear at the top right of Home, or open the gear > Launcher settings > Run setup again.

## 5. Choose how the Home button works

![The Home button step, with option A, the helper, and option B, the real Home](screenshots/setup-home-button.jpg)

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
| Hold OK on an app | Move, Uninstall, Force stop, App info |
| OK on the gear | TV settings or Launcher settings |
| Hold OK on the gear | Run setup again |

![The menu that opens when you hold OK at the top, with Details and Trailer](screenshots/hold-ok-menu.jpg)

Force stop ends an app's background processes. Android doesn't let a launcher do a full force stop; use App info for
that.

## Problems

| What you see | Try this |
|---|---|
| No Continue watching | Play something in Nuvio for a few minutes, then go back to Home. Check that M3 Home may read TV listings: Settings > Apps > M3 Home > Permissions. |
| "XPERIENCE NOT CONNECTED" | Gear > Launcher settings > Xperience, and paste the link again. |
| "That link didn't answer as an add-on" | Open the link in a browser. It should show text that mentions `catalogs`. Copy it again from Xperience's last step. |
| Some rows are missing | Your add-on returns nothing for them. See [the list above](#the-rows-m3-home-looks-for). |
| No YouTube row | Open YouTube once, signed in to an account with subscriptions. |
| Home opens the old screen | With A, turn the helper on again. With B, run the Home button step again. |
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
