#!/usr/bin/env bash
# Runs the first-day journey on a fresh emulator, then opens the app the way other apps would.
set -uo pipefail
PKG=com.adabala.parichayalu; mkdir -p smoke
export PATH="$ANDROID_HOME/platform-tools:$ANDROID_HOME/emulator:$ANDROID_HOME/cmdline-tools/latest/bin:$PATH" ANDROID_AVD_HOME="$HOME/.android/avd"
mkdir -p "$ANDROID_AVD_HOME"; sudo chmod 666 /dev/kvm || true
IMG="system-images;android-35;google_apis;x86_64"
yes | sdkmanager "$IMG" emulator platform-tools > /dev/null
echo no | avdmanager create avd -n t -k "$IMG" -d pixel_6 --force > /dev/null
emulator -avd t -no-window -no-audio -no-boot-anim -no-snapshot -gpu swiftshader_indirect -memory 3072 > smoke/emulator.log 2>&1 &
timeout 420 adb wait-for-device shell 'while [ "$(getprop sys.boot_completed)" != 1 ]; do sleep 2; done' || { echo "emulator did not boot"; exit 1; }
sleep 15; adb shell input keyevent 82; adb shell pm disable-user --user 0 com.google.android.apps.messaging > /dev/null; adb shell settings put secure show_ime_with_hard_keyboard 0
adb install "$(find apks -name 'app-debug.apk' | head -1)" || exit 1
adb install -t "$(find apks -name '*androidTest.apk' | head -1)" || exit 1
adb logcat -c
adb shell am instrument -w $PKG.test/androidx.test.runner.AndroidJUnitRunner | tee smoke/journey.txt
# taken off at once, so they survive whatever happens next
for _ in 1 2 3; do adb wait-for-device; adb pull /sdcard/Android/data/$PKG/files/shots smoke/ > /dev/null && break; sleep 5; done; mv smoke/shots/* smoke/ 2>/dev/null; rmdir smoke/shots 2>/dev/null
shot() { sleep "${2:-5}"; adb exec-out screencap -p > "smoke/$1.png"; }
adb shell am start -W -n $PKG/.MainActivity; shot 20-relaunch
adb shell am start -W -a android.intent.action.INSERT -t vnd.android.cursor.dir/contact --es phone 9848011111 --es name Caller -p $PKG; shot 21-create-contact
# the lock, with a real PIN on the device: nothing of the book may show before it is entered
adb shell locksettings set-pin 1234; adb shell am force-stop $PKG
adb shell "run-as $PKG sed -i 's#</map>#<boolean name=\"lock\" value=\"true\" /></map>#' shared_prefs/settings.xml"
adb shell am start -W -n $PKG/.MainActivity; sleep 6; adb shell uiautomator dump /sdcard/l.xml > /dev/null; adb pull /sdcard/l.xml smoke/locked.xml > /dev/null
adb shell input text 1234; adb shell input keyevent 66; sleep 6; adb shell uiautomator dump /sdcard/o.xml > /dev/null; adb pull /sdcard/o.xml smoke/opened.xml > /dev/null
grep -qE 'Anu|Call mom in 15' smoke/locked.xml && echo "LOCK LEAKS" | tee -a smoke/lock.txt; grep -q 'Call mom in 15' smoke/opened.xml && echo "LOCK OPENS WITH PIN" | tee -a smoke/lock.txt
adb shell am force-stop $PKG; adb shell "run-as $PKG sed -i 's#<boolean name=\"lock\" value=\"true\" />##' shared_prefs/settings.xml"; adb shell locksettings clear --old 1234
adb shell cmd package query-activities --brief -a android.intent.action.PICK -t vnd.android.cursor.dir/phone_v2 | tee smoke/pickers.txt
adb shell am start -W -n $PKG/.PickActivity -a android.intent.action.PICK -t vnd.android.cursor.dir/phone_v2; shot 23-pick
. ci/calls.sh
. ci/keys.sh
adb shell am force-stop $PKG; adb shell cmd uimode night yes; adb shell am start -W -n $PKG/.MainActivity; shot 22-dark-home
adb exec-out run-as $PKG cat files/trail.txt > smoke/trail.txt
adb logcat -d > /tmp/logcat.txt
. ci/trial.sh
grep -E 'Parichayalu|AndroidRuntime|TestRunner' /tmp/logcat.txt | tail -900 > smoke/log.txt
grep -q '^OK (1 test)' smoke/journey.txt && ! grep -q 'FATAL EXCEPTION' /tmp/logcat.txt && ! grep -q '^FAIL' smoke/calls.txt && echo "SMOKE OK" | tee smoke/result.txt
