#!/usr/bin/env bash
# Fresh Android emulator only. CI does not probe live YouTube services.
set -euo pipefail
mkdir -p diagnostics
trap 'adb logcat -d -b crash > diagnostics/crash.log; adb logcat -d -s chromium AndroidRuntime > diagnostics/renderer.log' EXIT
adb logcat -c
adb install -r ReoRust.apk
adb shell svc wifi disable
adb shell svc data disable
adb shell am start -W -n com.reomusic.rust/.DiscoverActivity
sleep 7
adb exec-out screencap -p > diagnostics/launch.png
adb shell pidof com.reomusic.rust
adb shell run-as com.reomusic.rust ls files
