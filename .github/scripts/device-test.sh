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
N=$(js "natPlan().length"); echo "     web plan: $N alarms for 7 days"
for i in 1 2 3; do home; adb shell am start -n $PKG/.MainActivity >/dev/null; sleep 3; done; home
C=$(alarms); [ "${C:-0}" -ge 1 ] && ok "next alarm armed in AlarmManager ($C entries)" || bad "no alarm in AlarmManager"
S=$(settings_seen); [ -z "$S" ] && ok "no settings or permission screen opened on its own (3 opens/closes, exact alarm $(adb shell appops get $PKG SCHEDULE_EXACT_ALARM | tr -d '\r' | awk '{print $2}'))" || bad "a settings screen opened by itself: $S"

# a real notification while the app is in the background (focus-session style absolute alarm in 40 s)
launch
js "natSchedule=async()=>{};NAT.NazemAlarms.setPlan({items:[{id:2130001,at:Date.now()+40000,title:'خلصت جلسة التركيز',body:'test'}]}).then(r=>r.count)" >/dev/null
home; sleep 55
[ "$(ours 2130001)" -ge 1 ] && ok "alarm fired in background and showed a notification" || bad "no notification from the alarm"

# app on screen at alarm time: no system notification (the app rings by itself), so no double sound
launch; js "natSchedule=async()=>{};NAT.NazemAlarms.setPlan({items:[{id:2130009,at:Date.now()+15000,title:'x',body:'fg'}]}).then(r=>r.count)" >/dev/null
sleep 25; [ "$(ours 2130009)" -eq 0 ] && ok "no system notification while the app is on screen" || bad "notification shown while app on screen (double sound)"

# missed alarms after a clock jump are dropped, not shown in a burst
launch
js "natSchedule=async()=>{};NAT.NazemAlarms.setPlan({items:[1,2,3,4,5].map(k=>({id:2140000+k,at:Date.now()+60000+k*1000,title:'old '+k,body:''})).concat([{id:2140099,at:Date.now()+3*3600e3,title:'later',body:''}])}).then(r=>r.count)" >/dev/null
home
if adb root >/dev/null 2>&1; then sleep 3; adb wait-for-device; kill $LOGPID 2>/dev/null; startlog; sleep 2; R0=$(runs)
  adb shell settings put global auto_time 0
  NOW=$(adb shell date +%s | tr -d '\r'); NEW=$((NOW+7200)); SET=$(date -u -d @$NEW +%m%d%H%M%Y.%S)
  adb shell date -u $SET >/dev/null 2>&1; sleep 8
  OLD=0; for k in 1 2 3 4 5; do OLD=$((OLD+$(ours $((2140000+k))))); done
  [ "$OLD" -eq 0 ] && ok "clock moved 2 h forward: 5 missed alarms dropped, none shown" || bad "$OLD old alarms shown after clock jump"
  [ "$(runs)" -gt "$R0" ] && ok "plan re-armed after the clock change (TIME_SET)" || info "no TIME_SET run line in logcat"
  adb shell date -u $(date -u -d @$((NOW+15)) +%m%d%H%M%Y.%S) >/dev/null 2>&1; adb shell settings put global auto_time 1
else info "adb root not available: clock-jump check skipped"; fi

# time-zone change re-arms the plan
BEFORE=$(runs)
adb shell settings put global auto_time_zone 0
adb shell cmd time_zone_detector suggest_manual_time_zone --zone_id Asia/Dubai >/dev/null 2>&1 || adb shell service call alarm 3 s16 Asia/Dubai >/dev/null 2>&1
sleep 5; echo "     time zone now $(adb shell getprop persist.sys.timezone | tr -d '\r')"
AFTER=$(runs)
[ "$AFTER" -gt "$BEFORE" ] && ok "time-zone change re-armed the plan" || info "time-zone change not seen (could not change zone on this image?)"
adb shell cmd time_zone_detector suggest_manual_time_zone --zone_id Africa/Cairo >/dev/null 2>&1

# reboot: the alarm comes back without opening the app
launch
js "natSchedule=async()=>{};NAT.NazemAlarms.setPlan({items:[{id:2130002,at:Date.now()+150000,title:'خلصت جلسة الابتعاد',body:'after reboot'}]}).then(r=>r.count)" >/dev/null
home; kill $LOGPID 2>/dev/null
adb reboot; adb wait-for-device
for i in $(seq 1 90); do [ "$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = "1" ] && break; sleep 2; done
sleep 20; adb shell input keyevent KEYCODE_WAKEUP; adb shell wm dismiss-keyguard 2>/dev/null
startlog
C=$(alarms); [ "${C:-0}" -ge 1 ] && ok "after reboot the alarm is armed again, app not opened" || bad "no alarm after reboot"
for i in $(seq 1 20); do [ "$(ours 2130002)" -ge 1 ] && break; sleep 10; done
[ "$(ours 2130002)" -ge 1 ] && ok "alarm fired after reboot" || bad "alarm did not fire after reboot"

kill $LOGPID $WATCH 2>/dev/null
if cat $OUT/logcat*.txt | grep -E "FATAL EXCEPTION|ANR in $PKG" | grep -v "^$" | head -5 | grep .; then bad "crash or ANR"; else ok "no crash or ANR"; fi
echo "---- NazemAlarms log ----"; cat $OUT/logcat*.txt | grep "NazemAlarms" | tail -20
exit $fail
