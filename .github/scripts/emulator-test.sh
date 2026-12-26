#!/usr/bin/env bash
set -x
APK=$(find app/build/outputs/apk/debug -name '*.apk' | head -1)
echo "APK=$APK"
adb install -r "$APK"
adb shell pm grant app.mb.account.debug android.permission.POST_NOTIFICATIONS || true
# Launch app
adb shell am start -n app.mb.account.debug/app.mb.account.MainActivity
sleep 6
adb exec-out screencap -p > screenshot-accounts.png
# Open muse.ai in the app
adb shell am start -a android.intent.action.VIEW -d "https://muse.ai" -n app.mb.account.debug/app.mb.account.MainActivity
sleep 12
adb exec-out screencap -p > screenshot-muse.png
adb shell uiautomator dump /sdcard/ui.xml && adb pull /sdcard/ui.xml ui-muse.xml || true
# Open Google for comparison
adb shell am start -a android.intent.action.VIEW -d "https://www.google.com" -n app.mb.account.debug/app.mb.account.MainActivity
sleep 10
adb exec-out screencap -p > screenshot-google.png
adb logcat -d > logcat.txt || true
grep -iE "chromium|console|muse|error|exception" logcat.txt | tail -100 || true
ls -lh screenshot-*.png
