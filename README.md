<div align="center">
  <img src="androidApp/src/main/res/drawable-nodpi/reo_launcher_mark.png" width="116" alt="Reo Music play logo">
  <h1>Reo Music</h1>
  <p>An Android music player built on <a href="https://github.com/MetrolistGroup/Metrolist">Metrolist</a>. Follow synced lyrics, mix your playlists and listen with friends.</p>
  <p>
    <a href="https://github.com/Arjun2006-pro/musicreo/actions/workflows/android.yml"><img alt="Android build status" src="https://github.com/Arjun2006-pro/musicreo/actions/workflows/android.yml/badge.svg?branch=main"></a>
  </p>
  <p>
    <a href="https://github.com/Arjun2006-pro/musicreo/actions/workflows/android.yml"><b>Get the Android build</b></a>
    &nbsp; · &nbsp; <a href="docs/install/android.md">Install on your phone</a>
    &nbsp; · &nbsp; <a href="docs/development.md">Build from source</a>
  </p>
</div>

## Daily updates from Metrolist

[Daily Metrolist sync](https://github.com/Arjun2006-pro/musicreo/actions/workflows/metrolist-sync.yml) checks the official main branch at 06:15 India time (00:45 UTC). GitHub may delay a scheduled run. When there are changes, the workflow builds Reo Music and Reo Rust Player and checks background playback on Android 14 before updating this repository. A conflict or failed check leaves main untouched. The [recorded revision](.github/metrolist.sha) identifies the last imported Metrolist commit. [How sync works](docs/checks.md#daily-reo-sync).

**Settings → About me** shows the maintainer, Reo builds and Metrolist credits. In Reo Rust Player the daily check compares your installed base with the one in this repository. Android may postpone it while offline or idle. Turn it off there or tap **Check for updates**. The app checks a public revision file on GitHub and opens the builds page for manual downloads. Choose a successful sync with a **ReoRustPlayer** artifact. A day with no changes produces no APK.

## Reo Rust Player for Android

For background playback, install **ReoRustPlayer.apk** from the latest successful [Reo Rust Player build](https://github.com/Arjun2006-pro/musicreo/actions/workflows/reo-player.yml). Extract the GitHub artifact first. If extraction reports a CRC error, discard the incomplete download. A direct APK needs no extraction.

On Android 8 or later, open **Reo Rust Player**, finish setup, start a song, and press Home or lock your screen. Use the Android media controls to pause or skip. For playback to continue when you swipe the app out of Recents, leave **Settings → Playback → Stop music on task clear** off. Android's Force stop still ends playback.

This larger edition uses the Metrolist interface and Android media service in this repository. Rust manages shuffle order and decides when the service can stop. The three apps have separate libraries. Keep your existing app installed if you want to retain its data. [Build and test details](reo-rust/README.md#background-playback-edition).

## Reo Rust for Android (lightweight edition)

[Reo Rust](reo-rust/) is a separate app that opens on YouTube Music discovery. Browse mixes and albums, search the catalog, and save a queue or playlist on this phone. Rust handles catalog parsing and library state. The visible YouTube player handles online playback. [Get the test build](https://github.com/Arjun2006-pro/musicreo/actions/workflows/reo-rust.yml).

## Inside Reo Music

<p align="center">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/android-2.png" width="31%" alt="Metrolist library">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/android-5.png" width="31%" alt="Metrolist now playing screen">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/android-4.png" width="31%" alt="Metrolist Listen Together room">
</p>
<p align="center"><sub>Library &nbsp; · &nbsp; Now playing &nbsp; · &nbsp; Listen Together<br>Reference screenshots from Metrolist. Reo Music uses its own name, waveform logo and colors.</sub></p>

- **Make the player yours.** Choose player layouts, switch to a dark theme or let the album cover set the colors.
- **Shape the queue.** Set a crossfade or tune the transition between two tracks in a playlist with Mix.
- **Follow the words.** Read time-synced lyrics with translation and romanization where available.
- **Listen together.** Start a shared room or cast playback to a supported speaker.
- **Bring your library.** Import playlists, manage offline tracks and keep a local backup.

Streaming, lyrics, sign-in and shared rooms depend on external services. Some integrations require separate API credentials.

## Try it on Android

Sign in to GitHub and open [Reo Music Android](https://github.com/Arjun2006-pro/musicreo/actions/workflows/android.yml). Choose a successful run on `main` and download **ReoMusic-debug** under **Artifacts**. Extract the ZIP and open **ReoMusic-debug.apk** on Android 7 or later.

The APK is a debug build. A later build can have a different signing key. [Back up your library](docs/install/android.md#update-and-uninstall) before replacing an installation.

## Build locally

Use JDK 25.0.5.1 or a newer JDK 25 update and Android SDK Platform 37.2. See the [development guide](docs/development.md) for the native toolchain and other platforms.

```sh
git clone --recurse-submodules https://github.com/Arjun2006-pro/musicreo.git
cd musicreo
./gradlew :androidApp:assembleStandardDebug
```

Android Studio can open the repository root. The APK appears under `androidApp/build/outputs/apk/standard/debug/`. The earlier source ZIP in the repository is an archive. The current project is in the folders alongside it.

## Source and credits

Reo Music is an independent fork of [Metrolist 14.2.1 at e009c9a](https://github.com/MetrolistGroup/Metrolist/tree/e009c9a0e678687ff0869134ebffb219325c7b00) by [MetrolistGroup and its contributors](https://github.com/MetrolistGroup/Metrolist/graphs/contributors). It is licensed under the [GNU General Public License v3.0](LICENSE). See the [original project notes](UPSTREAM.md), [translation credits](docs/translation-attribution.md) and [third-party notices](shared/src/commonMain/composeResources/files/licenses).

The December 30, 2026 fork adapts the Android package, launcher, startup screen, shared interface and update links for Reo Music. The [Android workflow](.github/workflows/android.yml) builds a test APK. The desktop and iOS sources are included with their upstream packaging settings. The [original workflows](.github/upstream/workflows) are archived and inactive.

Reo Music is independent of YouTube, Google and the Metrolist maintainers.
