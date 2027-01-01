# M3 Home

A Material 3 Expressive home screen for Android TV and Google TV. It is a fork of
[Gathin23/cleanyourtv](https://github.com/Gathin23/cleanyourtv) with a new launcher on top.

**[Download the APK](https://github.com/saranshma/m3-home/releases/latest)** ·
[Setup guide](../docs/m3-home/SETUP.md) · [Set it up with an AI assistant](../docs/m3-home/PROMPT.md) ·
[The original cleanyourtv README](../README.md)

![The Shows tab, with a show's artwork filling the top of the screen and rows of shows below](../docs/m3-home/screenshots/shows.jpg)

## Why I made it

Material 3 Expressive excited me. It's an ambitious design, and I was disappointed that Google never brought it to the
TV home screen. This is how I think Google's own home should look by now.

I also didn't want another Apple TV lookalike. Suggestions on a TV are a good idea. The frustrating part is picking one,
then finding it isn't available or needs a subscription I don't have. So everything here is backed by Nuvio: pick a
movie or show and it opens there, with the sources you've set up yourself.

## What it does

- **Continue watching** from [Nuvio](https://nuvio.tv) (the Google Play version, the GitHub version or a fork) fills the top of the screen, with each title's own artwork
  and logo. Left and Right change the title, OK resumes it, and holding OK opens more choices.
  Or fill it with Trending or the Top 100 from your add-on, and Continue watching becomes a row under your apps.
- **Trailers** can play behind the title at the top, muted or with sound. They are off until you turn them on, come from
  YouTube and use more memory, so leave them off on a slow TV.
- **Movies, shows and typed search** come from your own [Xperience](https://xperience-app.com) add-on, including the
  rows you added yourself. You can connect up to four add-ons, name them and choose their order.
- **Live TV** opens the apps you pick, such as TiviMate or Sparkle TV. Sparkle TV and Nuvio + IPTV
  also give a Recent channels row, and Nuvio + IPTV adds your favourites and the live sports on your channels.
- **Your apps** are the ones you choose, in your order, as wide banners or round icons. The one
  you're on glows softly in its own colour.
- **YouTube subscriptions** appear as a row of videos.
- **Now Playing** shows what Spotify and other apps are playing, with play, pause and next.
- **Quick settings** open from the gear on Home and the remote's Settings button, over any app: volume, what's playing,
  Bluetooth headphones, captions, a sleep timer, the screensaver, standby, and the TV's own network, Bluetooth, picture and sound pages. You
  choose the buttons and their order, or turn the panel off.
- **Remote buttons** can be set up on the TV itself: press a button, then pick the app or action it opens. Holding it can do
  something else. For remotes whose buttons stopped working, or open an app you don't use.
- **App switcher:** press Home twice to see the apps you used last, and go back to one with OK. It can be on the
  Settings button instead, on any button you set up, or off. It needs "M3 Home button" on in Accessibility.
- **Weather** can show next to the clock, for a town you pick. It is off until you turn it on.
- **Colours follow the artwork**, or stay on one you choose. A full-screen backdrop or a card, a pure black
  background, five fonts, title logos and the rows on For you are all in Launcher settings.
- **The top left button** opens the TV's inputs. On a stick or box, which has none, it gives quick actions: Sleep,
  Screensaver, Bluetooth and Wi-Fi. It can open an app you pick instead, or be hidden.
- **Hold OK on an app** to move it, add it to For you or take it off, uninstall it, stop its background processes or open App info.

M3 Home has no movies, shows or channels of its own, and it doesn't play video. It shows what your apps and add-on
provide and opens them.

## Screenshots

| | |
|---|---|
| ![The Movies tab, in colours taken from the artwork](../docs/m3-home/screenshots/movies.jpg)<br>Movies, in colours taken from the artwork | ![The menu that opens when you hold OK, with Details and Trailer](../docs/m3-home/screenshots/hold-ok-menu.jpg)<br>Hold OK for Details and Trailer |
| ![The Genres row above rows of movies](../docs/m3-home/screenshots/genres.jpg)<br>Browse by genre | ![The Sci-Fi page, with its own rows](../docs/m3-home/screenshots/genre-page.jpg)<br>A genre's own page |
| ![Quick settings over Home, with a volume slider and a grid of buttons](../docs/m3-home/screenshots/quick-settings.jpg)<br>Quick settings, from the gear | ![The list of quick settings buttons, with a switch beside each one](../docs/m3-home/screenshots/quick-settings-buttons.jpg)<br>Choose the buttons and their order |
| ![Launcher settings, with switches for the look of Home](../docs/m3-home/screenshots/launcher-settings.jpg)<br>Launcher settings | ![The setup wizard's Home button step, with options A and B](../docs/m3-home/screenshots/setup-home-button.jpg)<br>Choosing how the Home button works (an earlier version; the choices are now rows, as in Launcher settings) |

Movie and show artwork belongs to its owners. It comes from the add-on connected when the screenshots were taken, and
isn't part of M3 Home.

## Install it

You need Android 8 or newer. Samsung, LG, Roku and Fire TV aren't supported. There are two ways:

- [On the TV](#on-the-tv), with the remote. No computer needed.
- [With an AI assistant](#with-an-ai-assistant), such as Claude Code, on a computer. It installs M3 Home, makes it the
  Home screen by itself, and can also debloat the TV, as cleanyourtv does.

### On the TV

1. On the TV, install the Downloader app from the Play Store, open it and enter the code **3199335**. It always gets
   the latest version. Install the APK it downloads. You can also get the APK from the
   [latest release](https://github.com/saranshma/m3-home/releases/latest) yourself.
2. Open **M3 Home** from the TV's app list. The setup wizard starts.
3. Follow its four steps: Nuvio, Live TV apps, Xperience and the Home button.

For the Home button you choose one of two ways:

| | A. Home button helper | B. The real Home |
|---|---|---|
| How | Turn on "M3 Home button" in Accessibility | M3 Home sets itself as Home through the TV's own debugging |
| Developer options | Not needed | Needed once, then switched off again |
| Good to know | The TV's own home may flash at start-up, and some updates switch the helper off | Most reliable; may ask to turn off the TV's own launcher |

The [setup guide](../docs/m3-home/SETUP.md) covers each step, connecting Xperience, fixing problems and
**how to remove M3 Home safely**. If you turned off the TV's own launcher, turn it back on before you uninstall.

### With an AI assistant

Any coding assistant that can run commands on your computer will do, such as Claude Code, Codex or Gemini CLI.

1. **On the TV,** open Settings > System > About and press OK on "Android TV OS build" seven times. On some TVs it is
   under Device Preferences > About > Build. Then open Developer options and turn on USB debugging, and Network or ADB
   debugging if you see it.
2. **On the TV,** install Nuvio and your Live TV app and sign in. Have your
   [Xperience link](../docs/m3-home/SETUP.md#2-get-your-xperience-link) ready, but don't paste it into the chat.
3. **On the computer,** open [Claude Code](https://claude.com/claude-code) or a similar assistant in an empty folder.
   The computer must be on the same network as the TV.
4. Paste this, with your TV's model filled in:

   ```text
   Install M3 Home on my Android TV. My TV is: <MODEL NAME HERE>.
   Clone https://github.com/saranshma/m3-home, read docs/m3-home/PROMPT.md and follow the prompt in it,
   one step at a time on the real TV. Make M3 Home the Home screen. Then show me which preinstalled apps I could
   switch off, and ask me before you switch off any.
   Never ask me for my Xperience link: I'll enter it on the TV myself.
   ```

5. Press **Allow** when the TV asks about debugging. The assistant installs M3 Home and makes it the Home screen, so
   there is no Home button step to do. Answer the wizard's three questions on the TV: Nuvio, Live TV apps and
   Xperience. The assistant turns debugging off at the end.

**Debloating is optional.** The repo includes cleanyourtv's lists for 552 TV models. The assistant uses the one for your
model as a starting point, shows you what it suggests switching off and what each app does, and you choose. Apps are
disabled, never uninstalled, and `tools/restore.sh` turns them back on.

If your assistant can't clone the repo, open [the full prompt](../docs/m3-home/PROMPT.md) and paste that instead.

## Privacy

There are no accounts, analytics or ads in M3 Home. This is what it uses the network for:

- your Xperience add-on, and any others you connect, for their lists and your searches;
- the image hosts named by your add-on and apps, for posters and thumbnails;
- `images.metahub.space`, for logos and artwork. It receives a title's public IMDb number;
- GitHub, once a day while Home is on screen, to see if there is a newer version. It is told nothing about you or the
  TV beyond what any request shows, such as your IP address. Turn it off under Launcher settings > About > Check
  automatically;
- [Open-Meteo](https://open-meteo.com/), only if you turn on the weather. It receives the town you search for, then that
  town's position to about a kilometre, once an hour while Home is on screen;
- YouTube, only if you turn on trailers. They play in YouTube's own embedded player, which connects to Google, may show an
  ad and may store data on the TV. For Continue watching titles, `v3-cinemeta.strem.io` (Stremio's public list of titles) is
  asked for the trailer, and receives the title's public IMDb number.

Your Xperience link is private: anyone who has it can use your add-on. M3 Home keeps it in its own storage on the
TV and doesn't log it. Don't post it in an issue or a screenshot.

The Home button helper is an accessibility service, so Android shows a broad warning when you turn it on. It is
there to notice the Home button and the TV's own home screen, then open M3 Home. The code is in
[HomeKeyService.java](../launcher/app/src/main/java/com/gathin/tvhome/HomeKeyService.java).

## Build it yourself

You need JDK 17 and the Android SDK (platform 34, build-tools 34.0.0).

```bash
git clone https://github.com/saranshma/m3-home
cd m3-home/launcher
./gradlew assembleGeneral
```

The APK is `app/build/outputs/apk/general/app-general.apk`.

| Build | For |
|---|---|
| `assembleGeneral` | Any TV. Starts with the setup wizard. This is the one in Releases. |
| `assembleRelease` | One particular TV, set up over ADB. It has no first-run wizard. Its remote's buttons can be set in `config.xml`, or in Launcher settings as usual. |

The M3 Home code is in `launcher/app/src/main/java/com/gathin/tvhome/m3/`. To install over
ADB, use `launcher/build-and-install.sh` (`build-and-install.ps1` on Windows): it installs M3 Home and makes it the Home
screen, which switches off the TV's own launcher. The [AI prompt](../docs/m3-home/PROMPT.md) has the full command.

Seven of the original project's Python tests fail here by design. They check that the launcher has no network access,
that its original Home screen is the one in use, and one default setting. M3 Home changes all three.

## Tested on

- A TCL Google TV on Android 14.
- A realme 4K Google TV Stick on Google TV 14.

Other TVs may behave differently, mostly around the Home button. The Windows install script hasn't been tried on a real
TV. The [release notes](https://github.com/saranshma/m3-home/releases) say what else wasn't tested in each version.

## Credits and licence

- [cleanyourtv](https://github.com/Gathin23/cleanyourtv) by Gathin and contributors: the base launcher, the TV lists
  and the tools. MIT licence, see [LICENSE](../LICENSE).
- [Roboto Flex](https://github.com/googlefonts/roboto-flex), under the
  [SIL Open Font License](../launcher/app/src/main/assets/fonts/RobotoFlex-OFL.txt).
- Google Sans Flex, Anton, Bebas Neue and Bagel Fat One, under the
  [same licence](../launcher/app/src/main/assets/fonts/OtherFonts-OFL.txt).

M3 Home is a personal project. It isn't affiliated with Google, Nuvio, Xperience, TiviMate, Sparkle TV, YouTube or
Spotify.
