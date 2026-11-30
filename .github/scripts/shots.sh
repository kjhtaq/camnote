#!/bin/bash
# 에뮬레이터에서 앱을 실행하고 주요 화면을 캡처한다 (CI 전용)
set -x
PKG=com.camnote.app
mkdir -p shots
for s in window_animation_scale transition_animation_scale animator_duration_scale; do adb shell settings put global $s 0; done
adb install -r -g app/build/outputs/apk/debug/app-debug.apk
adb shell am start -n $PKG/.MainActivity
sleep 10

shot() { sleep 2; adb exec-out screencap -p > "shots/$1.png"; }
tap() {
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
  adb pull /sdcard/ui.xml /tmp/ui.xml >/dev/null 2>&1
  xy=$(python3 - "$1" <<'P'
import re, sys, xml.etree.ElementTree as ET
key = sys.argv[1]
for n in ET.parse('/tmp/ui.xml').iter('node'):
    if key in (n.get('text') or '') or key in (n.get('content-desc') or ''):
        x1, y1, x2, y2 = map(int, re.findall(r'\d+', n.get('bounds')))
        print((x1 + x2) // 2, (y1 + y2) // 2); break
P
)
  echo "tap '$1' -> $xy"
  [ -n "$xy" ] && adb shell input tap $xy
}
typeit() { adb shell input text "$(echo "$1" | sed 's/ /%s/g')"; adb shell input keyevent 111; }

shot 01_camera
tap "촬영"; sleep 5
shot 02_captured
tap "음성 녹음"; sleep 4
shot 03_recording
tap "정지"; sleep 2
tap "메모 입력"; sleep 1
typeit "3F hallway wall crack, about 2mm"
shot 04_memo_and_voice
tap "저장"; sleep 4
tap "촬영"; sleep 5
tap "메모 입력"; sleep 1
typeit "Exit sign light broken"
tap "저장"; sleep 4
shot 05_after_save
tap "갤러리"; sleep 3
shot 06_gallery
tap "hallway"; sleep 3
shot 07_detail
