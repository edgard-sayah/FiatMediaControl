#!/usr/bin/env bash
set -euo pipefail
mkdir -p smoke-evidence
adb shell getprop ro.build.version.sdk | tee smoke-evidence/api-level.txt
test "$(adb shell getprop ro.build.version.sdk | tr -d '\r')" = "36"
adb logcat -c
bash scripts/migration-smoke.sh
adb install -r apk/app-debug.apk | tee smoke-evidence/install.txt
adb shell am start -W -n com.fiatmediacontrol/.ui.MainActivity | tee smoke-evidence/launch.txt
sleep 4
adb shell pidof com.fiatmediacontrol | tee smoke-evidence/pid.txt
adb shell uiautomator dump /sdcard/window.xml
adb pull /sdcard/window.xml smoke-evidence/window.xml
grep -q 'Fiat Media Control' smoke-evidence/window.xml
adb exec-out screencap -p > smoke-evidence/main-screen.png
adb logcat -d > smoke-evidence/logcat.txt
if grep -q 'FATAL EXCEPTION' smoke-evidence/logcat.txt; then
  echo 'Unexpected runtime exception during smoke test'
  exit 1
fi
