# Reo Rust

## Background playback edition

**Reo Rust Player** (`com.reomusic.rust.player`) combines the repository's Kotlin/Compose Android app and Media3 playback service with [Rust queue and service logic](core/src/playback.rs). The app calls Rust through JNI when it shuffles tracks or decides whether to stop after task removal. The service keeps playing when the activity leaves the screen. Swiping away an active player keeps the service running by default. An idle service has a 60-second grace period after task removal. The **Stop music on task clear** preference overrides both behaviors.

Use the [Android build setup](../docs/development.md), Android SDK 37.2 and the Rust targets listed below. From the repository root run `./gradlew -PreoPlayer=true :androidApp:assembleStandardDebug :androidApp:assembleStandardDebugAndroidTest`. The [player workflow](../.github/workflows/reo-player.yml) checks the APK signature, archive, label, ID and native libraries. Its Android 14 emulator goes offline and plays generated silence through the app's real service. The test compares playback positions before Home, after Home, after screen off and after task removal. It does not cover remote streaming, login or individual manufacturers' battery settings.

Download **ReoRustPlayer** from [GitHub Actions](https://github.com/Arjun2006-pro/musicreo/actions/workflows/reo-player.yml). This is a debug APK with its own storage. A later build can have a different signing key. Back up your library before uninstalling. Open **Settings → About me** for the optional daily base revision check. It reads the public Reo revision on GitHub and offers a manual link to verified builds. It never installs an APK automatically.

## Lightweight edition

A separate Android music client with a Rust core. The navigation and layout follow [Metrolist](https://github.com/MetrolistGroup/Metrolist). The client has its own implementation and package, `com.reomusic.rust`. It can run alongside Reo Music. They have separate libraries.

## Listen

1. Open the latest successful [Reo Rust Android build](https://github.com/Arjun2006-pro/musicreo/actions/workflows/reo-rust.yml) and download the **ReoRust** artifact. If you received a ZIP, extract it before opening **ReoRust.apk**. If extraction reports a CRC error, discard that download and get a new copy.
2. Install on Android 8 or later with a current Android System WebView. The APK includes ARM64, ARMv7, and x86-64. This is a debug build. Separate CI runs may sign builds with different keys. Uninstalling Reo Rust deletes its local library and playlists.
3. Open **Home** for Speed dial, mood filters and song mixes. Swipe the grid for the next page. The compass opens Explore, charts, new releases and genres.
4. Search YouTube Music by song, artist, playlist or album. The search field also accepts YouTube Music song and playlist links. Tap a result to play or browse it. Use the song menu to start radio, schedule a song next, share it, or add it to a playlist.
5. Find likes, saved artists, albums, playlists and the queue under **Library**. Use **On device** to scan your phone or pick audio files. Local playback supports background audio, speed control and user-selected UTF-8 timed lyrics files up to 512 KB.

## Playback and privacy

Home and search request public catalog metadata from YouTube Music. These unofficial endpoints can change or be unavailable by network or region. The app sends search queries and the device language and region to YouTube Music. It uses no hosted proxy or private API key. Cover images and the embedded player connect to YouTube and Google. Likes, search history, listening history, queue and playlists are stored on the device. History can be cleared from the corresponding screen.

The [YouTube IFrame Player](https://developers.google.com/youtube/iframe_api_reference) handles online playback and remains visible when minimized. Switching away pauses it. If YouTube restricts embedding, use **Open in YouTube Music**. Online audio-only background playback, track downloads, cloud sign-in and sync, online lyrics, casting and Listen Together are outside this build.

## Architecture

- [Rust catalog](core/src/catalog.rs) constructs requests, reads response sections, and normalizes artists, playlists, songs, filters and radio queues. The [metadata reader](core/src/metadata.rs) skips unused subtrees during deserialization.
- [Rust streaming state](core/src/online.rs) manages the queue and persists the library. The [offline model](core/src/model.rs) owns local indexing and playback decisions. Both use [JNI and atomic file replacement](core/src/lib.rs).
- [Android](app/src/main/java/com/reomusic/rust/DiscoverActivity.java) provides HTTPS, app storage and the WebView. The [bundled interface](app/src/main/assets/) uses a private message port, a 3 MiB in-memory metadata cache on the Android side, and lazy artwork. The Android media service handles local audio.

## Build

Use Linux or macOS, JDK 25, Android SDK 36, NDK 30.0.16248370 and Rust 1.100.1. Set `ANDROID_HOME` to your SDK. Run these commands from the repository root.

```sh
rustup toolchain install 1.100.1 --profile minimal --component rustfmt,clippy
export RUSTUP_TOOLCHAIN=1.100.1
rustup target add aarch64-linux-android armv7-linux-androideabi x86_64-linux-android
cd reo-rust/core
cargo fmt --check
cargo test --locked
cargo clippy --locked --all-targets -- -D warnings
cargo run --release --locked --example search
cd ../..
./gradlew -p reo-rust :app:assembleDebug
```

Gradle invokes [native.sh](native.sh) and builds optimized Rust libraries even for the debug APK. Output is `reo-rust/app/build/outputs/apk/debug/app-debug.apk`. The [workflow](../.github/workflows/reo-rust.yml) checks the signature, ZIP integrity, package name and three native libraries, then installs and opens the app on an offline Android 14 emulator. This checks startup without making live service requests.

## Catalog benchmark

From `reo-rust/core`, use `cargo run --locked --release --example catalog -- /path/to/response.json` with a locally captured public catalog metadata response. The example reads the file before timing, warms up five times and measures 30 parse-and-serialize operations. Compare both revisions on the same machine with the same file.

In a development run, the median for a 2,425,018-byte mood page fell from 34.39 ms with full JSON decoding to 7.28 ms when skipping unused fields. A 247,496-byte search page went from 1.61 ms to 0.58 ms. This only measures the two Rust parsers. It excludes network requests, rendering, audio and phone startup. Skipped fields would need explicit parsing if a new feature used them.

[GPL-3.0 license](../LICENSE)
