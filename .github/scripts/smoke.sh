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
adb logcat -v time > $OUT/logcat-live.txt 2>/dev/null &
LOGPID=$!
# offline: airplane mode (wifi and mobile data off)
adb shell cmd connectivity airplane-mode enable; sleep 3
adb shell dumpsys connectivity | grep -q "NetworkAgentInfo" && echo "info network still listed" || ok "airplane mode on (offline)"
START=$(timeout 90 adb shell am start -W -n $PKG/.MainActivity | tr -d '\r')
echo "$START" | sed 's/^/     /'
echo "$START" | grep -q "Status: ok" && ok "launched (offline)" || bad "launch"
TT=$(echo "$START" | awk -F': ' '/TotalTime/{print $2}'); echo "     cold start ${TT:-?} ms"
for i in 1 2 3 4 5; do sleep 2; adb get-state >/dev/null 2>&1 || echo "info adb lost at ${i}x2 s"; done
adb shell pidof $PKG >/dev/null && ok "process alive after 10 s" || bad "process died"
adb exec-out screencap -p > $OUT/1-launch.png
timeout 60 adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb pull /sdcard/ui.xml $OUT/ui.xml >/dev/null 2>&1
if [ -s $OUT/ui.xml ]; then echo "     ui.xml $(wc -c < $OUT/ui.xml) bytes, $(grep -o '<node' $OUT/ui.xml | wc -l) nodes"; else echo "     ui.xml missing (uiautomator could not dump)"; fi
if grep -q "نظم يومك" $OUT/ui.xml 2>/dev/null; then ok "web UI rendered offline (app name visible to accessibility)"; else
  SZ=$(wc -c < $OUT/1-launch.png); echo "     screenshot $SZ bytes"
  [ "$SZ" -gt 40000 ] && ok "screen has content (screenshot $SZ bytes; text check via uiautomator unavailable)" || bad "screen looks empty"; fi
echo "SCREENSHOT_B64_BEGIN"; base64 -w0 $OUT/1-launch.png; echo; echo "SCREENSHOT_B64_END"
adb shell input keyevent KEYCODE_BACK; sleep 2
adb exec-out screencap -p > $OUT/2-after-back.png
adb shell pidof $PKG >/dev/null && ok "still running after back" || echo "info app closed/minimised after back"
# relaunch (warm) and a second back from the home view should minimise, not crash
timeout 60 adb shell am start -W -n $PKG/.MainActivity >/dev/null; sleep 4
adb shell input keyevent KEYCODE_BACK; adb shell input keyevent KEYCODE_BACK; sleep 2
adb shell cmd connectivity airplane-mode disable
kill $LOGPID 2>/dev/null
timeout 60 adb logcat -d > $OUT/logcat.txt || cp $OUT/logcat-live.txt $OUT/logcat.txt
if grep -E "FATAL EXCEPTION|AndroidRuntime: Process: $PKG|ANR in $PKG" $OUT/logcat.txt; then bad "crash or ANR in logcat"; else ok "no crash or ANR in logcat"; fi
grep -iE "Capacitor|chromium.*(Uncaught|error)" $OUT/logcat.txt | grep -iE "error|uncaught" | head -20 > $OUT/js-errors.txt || true
if [ -s $OUT/js-errors.txt ]; then echo "info JS/Capacitor errors (see js-errors.txt):"; cat $OUT/js-errors.txt; else ok "no JS errors logged"; fi
echo "---- app log lines (last 40) ----"
grep -iE "nazem|Capacitor|chromium|AndroidRuntime|WebView" $OUT/logcat-live.txt | grep -v CronetUrlRequest | tail -40
exit $fail
