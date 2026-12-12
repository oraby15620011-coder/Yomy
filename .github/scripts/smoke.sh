#!/usr/bin/env bash
# Release smoke test on an Android emulator: install, launch offline, check it renders, back button, no crash.
set -u
PKG=com.nazemyomak.app
APK=android/app/build/outputs/apk/release/app-release.apk
OUT=smoke; mkdir -p $OUT
fail=0; ok(){ echo "ok   $1"; }; bad(){ echo "FAIL $1"; fail=1; }

adb install -r "$APK" && ok "release APK installed" || bad "install"
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS 2>/dev/null || true
adb logcat -c
# offline: no wifi, no mobile data
adb shell svc wifi disable; adb shell svc data disable; sleep 2
START=$(adb shell am start -W -n $PKG/.MainActivity | tr -d '\r')
echo "$START" | sed 's/^/     /'
echo "$START" | grep -q "Status: ok" && ok "launched (offline)" || bad "launch"
TT=$(echo "$START" | awk -F': ' '/TotalTime/{print $2}'); echo "     cold start ${TT:-?} ms"
sleep 10
adb shell pidof $PKG >/dev/null && ok "process alive after 10 s" || bad "process died"
adb exec-out screencap -p > $OUT/1-launch.png
adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb pull /sdcard/ui.xml $OUT/ui.xml >/dev/null 2>&1
grep -q "نظم يومك" $OUT/ui.xml && ok "web UI rendered offline (app name visible)" || bad "web UI text not found"
adb shell input keyevent KEYCODE_BACK; sleep 2
adb exec-out screencap -p > $OUT/2-after-back.png
adb shell pidof $PKG >/dev/null && ok "still running after back" || echo "info app closed/minimised after back"
# relaunch (warm) and a second back from the home view should minimise, not crash
adb shell am start -W -n $PKG/.MainActivity >/dev/null; sleep 4
adb shell input keyevent KEYCODE_BACK; adb shell input keyevent KEYCODE_BACK; sleep 2
adb shell svc wifi enable; adb shell svc data enable
adb logcat -d > $OUT/logcat.txt
if grep -E "FATAL EXCEPTION|AndroidRuntime: Process: $PKG|ANR in $PKG" $OUT/logcat.txt; then bad "crash or ANR in logcat"; else ok "no crash or ANR in logcat"; fi
grep -iE "Capacitor|chromium.*(Uncaught|error)" $OUT/logcat.txt | grep -iE "error|uncaught" | head -20 > $OUT/js-errors.txt || true
if [ -s $OUT/js-errors.txt ]; then echo "info JS/Capacitor errors (see js-errors.txt):"; cat $OUT/js-errors.txt; else ok "no JS errors logged"; fi
exit $fail
