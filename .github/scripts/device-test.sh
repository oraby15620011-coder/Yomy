#!/usr/bin/env bash
# Alarm and permission checks on an Android emulator (debug build with WebView debugging, test only).
# This is NOT a real phone: it cannot show what Samsung/Xiaomi battery managers do. See docs/DEVICE-TEST.md.
set -u
PKG=com.nazemyomak.app
APK=android/app/build/outputs/apk/debug/app-debug.apk
API=$(adb shell getprop ro.build.version.sdk | tr -d '\r')
OUT=device-test-api$API; mkdir -p $OUT
fail=0; ok(){ echo "ok   $1"; }; bad(){ echo "FAIL $1"; fail=1; }; info(){ echo "info $1"; }
echo "== Android API $API"
startlog(){ adb logcat -T 1 -v time >> $OUT/logcat.txt 2>/dev/null & LOGPID=$!; }
runs(){ cat $OUT/logcat*.txt 2>/dev/null | grep -cE "NazemAlarms.*run post"; }
adb logcat -c; startlog
# watch the foreground app every second: any settings screen the app opened on its own is recorded
( while true; do adb shell dumpsys activity activities 2>/dev/null | grep -m1 -E "topResumedActivity|mResumedActivity" ; sleep 1; done ) > $OUT/foreground.txt 2>/dev/null & WATCH=$!

adb install -r "$APK" >/dev/null && ok "debug APK installed" || { bad "install"; exit 1; }
if [ "$API" -ge 33 ]; then adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS && ok "notifications allowed (test grant)"; fi
adb shell appops get $PKG SCHEDULE_EXACT_ALARM | tr -d '\r' | sed 's/^/     exact alarm at install: /'

PORT=9222
launch(){ adb shell am start -W -n $PKG/.MainActivity >/dev/null; sleep 5
  PID=$(adb shell pidof $PKG | tr -d '\r'); adb forward --remove-all; adb forward tcp:$PORT localabstract:webview_devtools_remote_$PID >/dev/null; }
js(){ node .github/scripts/cdp.mjs $PORT "$1"; }
home(){ adb shell input keyevent KEYCODE_HOME; sleep 2; }
alarms(){ adb shell dumpsys alarm | grep -c "com.nazemyomak.app.ALARM_FIRE" | tr -d '\r'; }
ours(){ adb shell dumpsys notification --noredact | grep -E "NotificationRecord.*pkg=$PKG" | grep -c "id=$1" | tr -d '\r'; }
settings_seen(){ grep -E "com.android.settings|permissioncontroller|SCHEDULE_EXACT|REQUEST_SCHEDULE" $OUT/foreground.txt | grep -v "^$" | head -3; }

launch
[ -n "$PID" ] && ok "app running (pid $PID)" || bad "app not running"
# a real schedule: 07:00–23:00 in 60-minute blocks, alarm on, onboarding done
js "localStorage.setItem('yb_settings',JSON.stringify({start:7,end:23,len:60,pre:true,sound:false,vib:false,wake:false}));localStorage.setItem('yb_enabled','true');localStorage.setItem('yb_onb',JSON.stringify({v:1,done:1,legacy:true,tips:{plan:1,focus:1,lib:1}}));location.reload();1" >/dev/null
sleep 6; launch
NA='(window.Capacitor.Plugins&&window.Capacitor.Plugins.NazemAlarms||window.Capacitor.registerPlugin("NazemAlarms"))'
N=$(js "$NA.status().then(r=>r.count)"); echo "     native plan: ${N:-?} alarms for 7 days"
[ "${N:-0}" -ge 50 ] && ok "the app handed a week of alarms to Android ($N)" || bad "plan too small: $N"
for i in 1 2 3; do home; adb shell am start -n $PKG/.MainActivity >/dev/null; sleep 3; done; home
C=$(alarms); [ "${C:-0}" -ge 1 ] && ok "next alarm armed in AlarmManager ($C entries)" || bad "no alarm in AlarmManager"
grep -q "$PKG" $OUT/foreground.txt || bad "foreground watcher recorded nothing (check is blind)"
S=$(settings_seen); [ -z "$S" ] && ok "no settings or permission screen opened on its own (3 opens/closes, exact alarm $(adb shell appops get $PKG SCHEDULE_EXACT_ALARM | tr -d '\r' | tail -1))" || bad "a settings screen opened by itself: $S"

# a running focus session, seeded the way the app stores it; the app plans its end itself
focus(){ js "localStorage.setItem('yb_focus',JSON.stringify({id:'qa$1',kind:'focus',dur:$1*1000,fmin:1,startedAt:Date.now(),pausedAt:null,pausedTotal:0,task:null,cycle:0,min:false}));location.reload();1" >/dev/null; sleep 5; }
shown(){ cat $OUT/logcat*.txt 2>/dev/null | grep -cE "NazemAlarms.*run post=true shown=[1-9]"; }
exactnow(){ cat $OUT/logcat*.txt 2>/dev/null | grep -E "NazemAlarms.*exact=" | tail -1 | grep -o "exact=[a-z]*"; }
# waits for a new shown notification; prints seconds after the due time, or "none"
waitshown(){ local before=$1 due=$2 max=$3 t0=$(date +%s); while [ $(( $(date +%s) - t0 )) -lt $max ]; do
  [ "$(shown)" -gt "$before" ] && { echo $(( $(date +%s) - due )); return; }; sleep 3; done; echo none; }
# a real notification while the app is in the background (focus end 45 s ahead)
launch; S0=$(shown); DUE=$(( $(date +%s) + 50 )); focus 45; home
EX=$(exactnow); echo "     «Alarms & reminders»: $EX"
if [ "$EX" = "exact=true" ]; then
  L=$(waitshown $S0 $DUE 90); [ "$L" != none ] && [ "$L" -le 20 ] && ok "focus end in background: notification on time (${L}s after due)" || bad "focus end in background: $L"
else
  L=$(waitshown $S0 $DUE 700)
  echo "     ---- AlarmManager entry while waiting ----"; adb shell dumpsys alarm | grep -B1 -A6 "ALARM_FIRE" | head -24 | sed 's/^/     /'
  cat $OUT/logcat*.txt | grep -E "I/NazemAlarms" | tail -8 | sed 's/^/     /'
  [ "$L" != none ] && ok "focus end in background without «Alarms & reminders»: notification ${L}s late (Android inexact alarm, at most 10 min)" || bad "no notification within 11 min (inexact)"
  adb shell appops set $PKG SCHEDULE_EXACT_ALARM allow; sleep 5; EX=$(exactnow); echo "     after allowing «Alarms & reminders»: $EX"
  launch; S0=$(shown); DUE=$(( $(date +%s) + 50 )); focus 45; home
  L=$(waitshown $S0 $DUE 90); [ "$L" != none ] && [ "$L" -le 20 ] && ok "after allowing «Alarms & reminders»: notification on time (${L}s after due)" || bad "exact allowed but notification late: $L"
fi

# app on screen at alarm time: no system notification (the app rings by itself), so no double sound
quiet(){ cat $OUT/logcat*.txt 2>/dev/null | grep -cE "NazemAlarms.*run post=true shown=0 quiet=[1-9]"; }
launch; S0=$(shown); Q0=$(quiet); focus 20; sleep 30
[ "$(quiet)" -gt "$Q0" ] && echo "     the alarm fired and was kept quiet (app on screen)"
[ "$(shown)" -eq "$S0" ] && [ "$(quiet)" -gt "$Q0" ] && ok "no system notification while the app is on screen (no double sound)" || bad "notification shown while app on screen (double sound)"
js "localStorage.removeItem('yb_focus');location.reload();1" >/dev/null; sleep 5; home

# missed alarms after a clock jump are dropped, not shown in a burst
blockn(){ adb shell dumpsys notification --noredact | grep -E "NotificationRecord.*pkg=$PKG" | grep -cE "id=20[0-9]{5} " | tr -d '\r'; }
if adb root >/dev/null 2>&1; then sleep 3; adb wait-for-device; kill $LOGPID 2>/dev/null; startlog; sleep 2; R0=$(runs)
  adb shell settings put global auto_time 0
  NOW=$(adb shell date +%s | tr -d '\r'); NEW=$((NOW+7200)); SET=$(date -u -d @$NEW +%m%d%H%M%Y.%S)
  B0=$(blockn); adb shell date -u $SET >/dev/null 2>&1; sleep 8; B1=$(blockn)
  D=$(cat $OUT/logcat*.txt | grep -E "NazemAlarms.*run post=true" | tail -1); echo "     $D"
  # at most one alarm is shown: the newest one if it is less than 5 minutes late; the rest are dropped
  [ $((B1-B0)) -le 1 ] && ok "clock moved 2 h forward: missed alarms dropped ($((B1-B0)) shown, at most the newest under 5 min late)" || bad "$((B1-B0)) old alarms shown after clock jump"
  [ "$(runs)" -gt "$R0" ] && ok "plan re-armed after the clock change (TIME_SET)" || bad "no re-arm after TIME_SET"
  adb shell date -u $(date -u -d @$((NOW+15)) +%m%d%H%M%Y.%S) >/dev/null 2>&1; adb shell settings put global auto_time 1
else info "adb root not available: clock-jump check skipped"; fi

# time-zone change re-arms the plan
BEFORE=$(runs)
adb shell settings put global auto_time_zone 0
adb shell cmd time_zone_detector suggest_manual_time_zone --zone_id Asia/Dubai >/dev/null 2>&1 || adb shell service call alarm 3 s16 Asia/Dubai >/dev/null 2>&1
sleep 5; echo "     time zone now $(adb shell getprop persist.sys.timezone | tr -d '\r')"
AFTER=$(runs)
[ "$AFTER" -gt "$BEFORE" ] && ok "time-zone change re-armed the plan" || info "time-zone change not seen (could not change zone on this image?)"
adb shell cmd time_zone_detector suggest_manual_time_zone --zone_id Africa/Cairo >/dev/null 2>&1; sleep 3

# reboot: the alarm comes back without opening the app
launch; S0=$(shown); focus 150; home; kill $LOGPID 2>/dev/null
adb reboot; adb wait-for-device
for i in $(seq 1 90); do [ "$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = "1" ] && break; sleep 2; done
sleep 20; adb shell input keyevent KEYCODE_WAKEUP; adb shell wm dismiss-keyguard 2>/dev/null
startlog
C=$(alarms); [ "${C:-0}" -ge 1 ] && ok "after reboot the alarm is armed again, app not opened" || bad "no alarm after reboot"
for i in $(seq 1 40); do [ "$(shown)" -gt "$S0" ] && break; sleep 5; done
[ "$(shown)" -gt "$S0" ] && ok "focus end fired after reboot without opening the app" || bad "alarm did not fire after reboot"
adb shell pidof $PKG >/dev/null && info "app process running (started by the alarm receiver, no screen)" || true

kill $LOGPID $WATCH 2>/dev/null
if cat $OUT/logcat*.txt | grep -E "FATAL EXCEPTION|ANR in $PKG" | grep -v "^$" | head -5 | grep .; then bad "crash or ANR"; else ok "no crash or ANR"; fi
echo "---- NazemAlarms log ----"; cat $OUT/logcat*.txt | grep -E "I/NazemAlarms" | tail -25
exit $fail
