#!/usr/bin/env bash
# Runs inside the emulator step: tests on the debug build, then a smoke run of the release build.
set -uo pipefail
P=me.khanamir.phulwari; O=out; mkdir -p $O; FAIL=0
adb wait-for-device; adb shell settings put secure location_mode 3; adb shell cmd location set-location-enabled true
adb shell settings put global hide_error_dialogs 1; sleep 25 # let the system settle
adb shell am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS >/dev/null
adb shell settings put global window_animation_scale 0; adb shell settings put system screen_off_timeout 1800000
(while true; do adb emu geo fix 80.915833 26.860556 123 >/dev/null 2>&1; sleep 2; done) & GEO=$!
trap 'kill $GEO 2>/dev/null' EXIT
adb install -g -t app/build/outputs/apk/debug/app-debug.apk && adb install -g -t app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk || exit 1
adb logcat -c
timeout 900 adb shell am instrument -w $P.test/androidx.test.runner.AndroidJUnitRunner | tee $O/instrument.txt
grep -q "^OK (" $O/instrument.txt || FAIL=1
adb logcat -d -s System.out:I AndroidRuntime:E TestRunner:E > $O/log.txt
adb pull /sdcard/Android/data/$P/files/shots $O/ || FAIL=1
adb uninstall $P.test; adb uninstall $P
adb shell rm -rf /sdcard/Pictures/Phulwari /sdcard/Download/Phulwari
# release build, driven by real taps
adb logcat -c; adb install app/build/outputs/apk/release/app-release.apk || exit 1
tap() { # tap <text or description>
  adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb pull /sdcard/u.xml u.xml >/dev/null 2>&1
  python3 - "$1" <<'PY'
import re,sys,subprocess,xml.etree.ElementTree as E
w=sys.argv[1]
for n in E.parse('u.xml').iter('node'):
    if w in (n.get('text'),n.get('content-desc')):
        a,b,c,d=map(int,re.findall(r'\d+',n.get('bounds'))); subprocess.run(['adb','shell','input','tap',str((a+c)//2),str((b+d)//2)]); print('tapped',w); break
else: print('NOT FOUND',w)
PY
}
shot() { adb exec-out screencap -p > $O/rel_$1.png; }
adb shell cmd location set-location-enabled false; sleep 2
adb shell monkey -p $P -c android.intent.category.LAUNCHER 1 >/dev/null; sleep 5; shot 0_welcome
tap "अनुमति दें और शुरू करें"; sleep 3; shot 0_ask; for i in 1 2 3; do tap "While using the app"; sleep 2; done; tap "Allow"; sleep 3; shot 0_setup
tap "बाद में भरेंगे"; sleep 6; shot 0_turn_on; adb pull /sdcard/u.xml u.xml >/dev/null 2>&1
tap "No thanks" ; sleep 3; shot 0_off; tap "लोकेशन चालू करें"; sleep 3; shot 0_help; tap "चालू करें"; sleep 5; shot 0_turn_on2
for t in "Turn on" "OK" "Continue" "Yes"; do tap "$t"; done; sleep 12; adb shell settings get secure location_mode | tee $O/location_mode.txt; shot 1_start
tap "काम"; sleep 2; shot 2_work; tap "गर्म पका भोजन"; sleep 2; tap "फोटो लें"; sleep 10; shot 3_taken
tap "स्टैम्प"; sleep 3; shot 4_stamp_tray; tap "स्टैम्प"; sleep 1
tap "फ़िल्टर"; sleep 2; tap "चटक"; sleep 2; shot 5_vivid; tap "Original"; tap "असली"; tap "फ़िल्टर"; sleep 1
tap "विवरण"; sleep 2; shot 6_details; tap "जगह को नाम दें"; sleep 2; shot 7_name; tap "रद्द करें"; sleep 1; tap "विवरण"; sleep 1
adb shell input tap 130 2150; sleep 3; shot 8_today; tap "जगह"; sleep 3; shot 8_places
tap "नक्शा"; sleep 8; shot 9_map; adb shell cmd uimode night yes; sleep 3; tap "आज"; sleep 2; shot 10_dark
# location switched off and on from outside the app, with the shutter pressed before a position arrives
adb shell input keyevent BACK; sleep 2; adb shell cmd location set-location-enabled false; sleep 5; shot 14_off_outside
adb shell cmd location set-location-enabled true; sleep 1; tap "फोटो लें"; sleep 1; shot 14_waiting; sleep 14; shot 14_on_again
# long screens
tap "सेटिंग"; sleep 2; for i in 1 2 3; do adb shell input swipe 540 1900 540 500 400; sleep 1; shot 13_settings_$i; done
# held sideways, and offline
adb shell input keyevent BACK; sleep 2; adb emu sensor set acceleration 9.8:0:0; sleep 4; shot 11_sideways; tap "फोटो लें"; sleep 8
adb emu sensor set acceleration 0:9.8:0; adb shell svc wifi disable; adb shell svc data disable; sleep 4
kill $GEO; adb emu geo fix 78.042155 27.175015; for i in 1 2 3 4 5; do sleep 2; adb emu geo fix 78.042155 27.175015 >/dev/null; done; shot 12_offline; tap "फोटो लें"; sleep 16
adb shell svc wifi enable; adb shell svc data enable
adb pull /sdcard/Pictures/Phulwari $O/rel_photos >/dev/null
adb logcat -d AndroidRuntime:E '*:S' > $O/release_log.txt
grep -q "FATAL EXCEPTION" $O/release_log.txt && { echo "Release build crashed"; cat $O/release_log.txt; FAIL=1; }
adb shell "find /sdcard/Pictures/Phulwari -type f" | tee $O/release_files.txt; [ "$(grep -c jpg $O/release_files.txt)" -ge 4 ] || { echo "The release build did not save all four photos"; FAIL=1; }
grep -q 3 $O/location_mode.txt || { echo "The prompt did not turn location on"; FAIL=1; }
adb logcat -d | grep -E "Phulwari" > $O/app_log.txt
grep -q "No location" $O/release_files.txt && { echo "A photo was saved without a location"; FAIL=1; }
exit $FAIL
