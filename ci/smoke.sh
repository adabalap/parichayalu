#!/usr/bin/env bash
# Boots an emulator, opens the app with invented contacts, and fails if it crashes.
set -uo pipefail
APK=$1; PKG=com.adabala.parichayalu.debug; ACT=com.adabala.parichayalu
mkdir -p smoke
export PATH="$ANDROID_HOME/platform-tools:$ANDROID_HOME/emulator:$ANDROID_HOME/cmdline-tools/latest/bin:$PATH"
export ANDROID_AVD_HOME="$HOME/.android/avd"; mkdir -p "$ANDROID_AVD_HOME"
sudo chmod 666 /dev/kvm || true
IMG="system-images;android-35;google_apis;x86_64"
yes | sdkmanager "$IMG" emulator platform-tools > /dev/null
echo no | avdmanager create avd -n t -k "$IMG" -d pixel_6 --force > /dev/null; emulator -list-avds
emulator -avd t -no-window -no-audio -no-boot-anim -no-snapshot -gpu swiftshader_indirect -memory 3072 > smoke/emulator.log 2>&1 &
timeout 420 adb wait-for-device shell 'while [ "$(getprop sys.boot_completed)" != 1 ]; do sleep 2; done' || { echo "emulator did not boot"; exit 1; }
sleep 15
adb shell input keyevent 82
adb install "$APK" || exit 1
for p in READ_CONTACTS WRITE_CONTACTS GET_ACCOUNTS CALL_PHONE POST_NOTIFICATIONS; do adb shell pm grant $PKG android.permission.$p 2>/dev/null; done

add() { # name, number: into the phone's own contacts
  adb shell "content insert --uri content://com.android.contacts/raw_contacts --bind account_type:n: --bind account_name:n:"
  local id; id=$(adb shell "content query --uri content://com.android.contacts/raw_contacts --projection _id --sort '_id DESC'" | head -1 | grep -oE '[0-9]+$' | tr -d '\r')
  adb shell "content insert --uri content://com.android.contacts/data --bind raw_contact_id:i:$id --bind mimetype:s:vnd.android.cursor.item/name --bind data1:s:'$1'"
  adb shell "content insert --uri content://com.android.contacts/data --bind raw_contact_id:i:$id --bind mimetype:s:vnd.android.cursor.item/phone_v2 --bind data1:s:$2 --bind data2:i:2"
}
add "Test Ravi" 9000000001; add "Test Sita" 9000000002

adb logcat -c
shot() { sleep "${2:-6}"; adb exec-out screencap -p > "smoke/$1.png"; }
LAUNCH=$(adb shell cmd package resolve-activity --brief -c android.intent.category.LAUNCHER $PKG | tail -1 | tr -d '\r')
echo "launcher: $LAUNCH"
adb shell am start -W -n "$LAUNCH"; shot 1-first-launch 10
for i in 1 2; do adb shell am force-stop $PKG; sleep 2
  LAUNCH=$(adb shell cmd package resolve-activity --brief -c android.intent.category.LAUNCHER $PKG | tail -1 | tr -d '\r')
  adb shell am start -W -n "$LAUNCH"; sleep 5; done
shot 2-list
ALIVE=$(adb shell pidof $PKG | tr -d '\r')
adb shell uiautomator dump /sdcard/u.xml > /dev/null; adb pull /sdcard/u.xml smoke/list.xml > /dev/null
adb shell am start -W -a android.intent.action.INSERT -t vnd.android.cursor.dir/contact -p $PKG; shot 3-new-contact
adb logcat -d > smoke/logcat.txt
grep -A25 'FATAL EXCEPTION' smoke/logcat.txt | tee smoke/crashes.txt
echo "running: ${ALIVE:-no}"
[ -n "$ALIVE" ] && ! grep -q 'FATAL EXCEPTION' smoke/logcat.txt && grep -q 'Test Ravi' smoke/list.xml && echo "SMOKE OK" | tee smoke/result.txt
