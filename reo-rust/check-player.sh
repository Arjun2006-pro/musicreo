#!/usr/bin/env bash
# Use a fresh offline CI emulator only.
set -euo pipefail
mkdir -p diagnostics
trap 'adb logcat -d > diagnostics/emulator.log; adb logcat -d -b crash > diagnostics/crash.log' EXIT
adb shell svc wifi disable
adb shell svc data disable
pkg=com.reomusic.rust.player
adb install -r ReoRustPlayer.apk
adb install -r -t player-check.apk
adb shell pm grant "$pkg" android.permission.POST_NOTIFICATIONS
adb shell am start -W -n "$pkg/com.metrolist.android.MainActivityOriginal"
sleep 5
adb exec-out screencap -p > diagnostics/player.png
adb shell pidof "$pkg"
python3 - <<'PY'
import wave
with wave.open('probe.wav','wb') as audio:
    audio.setparams((1,2,22050,0,'NONE','none'))
    audio.writeframes(bytes(22050*2*90))
PY
adb shell run-as "$pkg" mkdir -p files
adb shell -T "run-as $pkg sh -c 'cat > files/probe.wav'" < probe.wav
adb shell run-as "$pkg" ls -l files/probe.wav
adb shell am instrument -w -e reoOfflineProbe true \
    -e class com.metrolist.android.playback.BackgroundPlaybackTest \
    "$pkg.test/androidx.test.runner.AndroidJUnitRunner" | tee diagnostics/session.txt
grep -F "OK (1 test)" diagnostics/session.txt
adb logcat -d -s ReoCheck:I | grep 'Playback positions'
