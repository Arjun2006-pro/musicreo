#!/usr/bin/env bash
# Fresh CI emulator only. Exercise install, launch and a local media session.
set -euo pipefail
mkdir -p diagnostics
trap 'adb logcat -d -b crash > diagnostics/crash.log; adb shell dumpsys media_session > diagnostics/session.log' EXIT
adb logcat -c
adb install -r ReoRust.apk
adb shell pm grant com.reomusic.rust android.permission.READ_MEDIA_AUDIO
adb shell am start -W -n com.reomusic.rust/.MainActivity
sleep 3
adb exec-out screencap -p > diagnostics/library.png
adb shell pidof com.reomusic.rust

# Supply silence to Android's media scanner. Never access a streaming service.
python3 - <<'PY'
import wave
with wave.open("Daybreak.wav","wb") as w:
    w.setparams((1,2,22050,0,"NONE","none"))
    w.writeframes(bytes(22050*2*45))
PY
adb push Daybreak.wav /sdcard/Music/Daybreak.wav
adb shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file:///sdcard/Music/Daybreak.wav
sleep 3
# Capture the foreground and background session for manual review.
tap_label() {
    adb shell uiautomator dump /sdcard/window.xml >/dev/null
    adb exec-out cat /sdcard/window.xml > diagnostics/"$1".xml
    python3 - "$1" <<'PY'
import re,subprocess,sys,xml.etree.ElementTree as ET
for node in ET.parse('diagnostics/'+sys.argv[1]+'.xml').iter('node'):
    if node.get('text','').startswith(sys.argv[1]):
        x,y,r,b=map(int,re.findall(r'\d+',node.get('bounds')))
        subprocess.run(['adb','shell','input','tap',str((x+r)//2),str((y+b)//2)],check=True)
        break
PY
    sleep 2
}
tap_label "Scan device"
tap_label "Daybreak"
adb exec-out screencap -p > diagnostics/songs.png
read -r w h < <(adb shell wm size | head -1 | sed -E 's/[^0-9]+([0-9]+)x([0-9]+).*/\1 \2/')
adb shell input tap "$((w/3))" "$((h*90/100))"
sleep 1
adb exec-out screencap -p > diagnostics/player.png
adb shell input keyevent KEYCODE_HOME
sleep 1
adb shell dumpsys media_session | grep -F 'com.reomusic.rust' || true
adb shell pidof com.reomusic.rust
