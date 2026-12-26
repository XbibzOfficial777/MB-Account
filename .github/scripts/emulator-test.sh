#!/usr/bin/env bash
set -x
APK=$(find app/build/outputs/apk/debug -name '*.apk' | head -1)
adb install -r "$APK"

dismiss_anr() {
  adb shell input tap 540 1370 || true
  sleep 2
}

run_case() {
  NAME="$1"; shift
  dismiss_anr
  adb shell pm clear app.mb.account.debug
  adb logcat -c
  adb shell am start -W -a android.intent.action.VIEW -d "https://muse.ai" \
    -n app.mb.account.debug/app.mb.account.MainActivity "$@"
  sleep 14
  adb shell pidof app.mb.account.debug || echo "APP NOT RUNNING $NAME"
  dismiss_anr
  adb exec-out screencap -p > "screenshot-muse-$NAME.png"
  adb logcat -d -s MBConsole > "console-muse-$NAME.txt" || true
  echo "== $NAME console =="
  cat "console-muse-$NAME.txt" || true
}

run_case baseline
run_case no-adblock --ez disable_adblock true
run_case no-inject --ez disable_inject true
run_case clean --ez disable_adblock true --ez disable_inject true

dismiss_anr
adb shell pm clear app.mb.account.debug
adb shell am start -W -a android.intent.action.VIEW -d "https://chat.z.ai" \
  -n app.mb.account.debug/app.mb.account.MainActivity --ez disable_adblock true --ez disable_inject true
sleep 14
adb exec-out screencap -p > screenshot-zai-clean.png
adb logcat -d -s MBConsole > console-zai-clean.txt || true
cat console-zai-clean.txt || true
ls -lh screenshot-*.png
