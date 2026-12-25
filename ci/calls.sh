# Real calls on the emulator, with its simulated network on the other end. Sourced by smoke.sh.
OUT=smoke/calls.txt; : > $OUT
look() { for _ in 1 2 3; do adb shell uiautomator dump /sdcard/c.xml > /dev/null 2>&1 && adb pull /sdcard/c.xml /tmp/c.xml > /dev/null 2>&1 && return; sleep 1; done; }
sees() { local n=0; while [ $n -lt 8 ]; do look; grep -qiF "$1" /tmp/c.xml && { echo "ok    $2" | tee -a $OUT; return; }; sleep 1; n=$((n+1)); done; echo "FAIL  $2 (no \"$1\")" | tee -a $OUT; cp /tmp/c.xml "smoke/fail-$(grep -c . $OUT).xml"; adb exec-out screencap -p > "smoke/fail-$(grep -c . $OUT).png"; }
hides() { look; grep -qiF "$1" /tmp/c.xml && echo "FAIL  $2" | tee -a $OUT || echo "ok    $2" | tee -a $OUT; }
tap() { look; local at; at=$(python3 ci/tap.py /tmp/c.xml "$1") && adb shell input tap $at || { echo "FAIL  nothing to tap: $1" | tee -a $OUT; adb exec-out screencap -p > "smoke/fail-tap-$(grep -c . $OUT).png"; }; sleep 2; }
line() { adb shell dumpsys telecom | grep -oE 'state=[A-Z_]+|State: [A-Z_]+' | head -3 | tr '\n' ' '; }

adb shell cmd role add-role-holder android.app.role.DIALER $PKG
adb shell cmd role get-role-holders android.app.role.DIALER | grep -q $PKG && echo "ok    is the phone app" | tee -a $OUT || echo "FAIL  is the phone app" | tee -a $OUT
adb shell dumpsys package $PKG | grep -E 'CALL_PHONE|READ_CALL_LOG|READ_PHONE_STATE|POST_NOTIFICATIONS|FULL_SCREEN' | grep granted >> $OUT

# someone known calls while the phone is in use
adb shell input keyevent HOME; sleep 2; adb emu gsm call 9848000006; sleep 4; shot 50-banner 0
sees "Anu" "the banner names the caller"; tap "Answer"; sleep 2; sees "End call" "answering opens the call screen"; sees "cashews" "the note shows on an unlocked phone"; shot 51-talking 1
tap "Mute"; adb shell dumpsys audio | grep -i 'mic mute' | head -2 >> $OUT; tap "Keypad"; tap "5"; sees 'text="5"' "a tone key is typed"; shot 52-tones 0; tap "Keypad"
# a second call comes in
adb emu gsm call 5551234567; sleep 4; shot 53-second 0; sees "5551234567" "the second caller shows"; tap "Answer"; sleep 3; sees "Swap" "the first call waits on hold"; shot 54-two-calls 0; tap "Swap"; sleep 2; sees "Anu" "swapped back"; adb emu gsm list | tee -a $OUT
tap "End call"; sleep 2; sees "5551234567" "ending one leaves the other"; tap "End call"; sleep 4; adb emu gsm list | grep -qE '5551234567|9848000006' && echo "FAIL  both calls ended" | tee -a $OUT || echo "ok    both calls ended" | tee -a $OUT

# locked: full screen, a name, and no note
adb shell locksettings set-pin 1234; adb shell input keyevent 223; sleep 3; adb emu gsm call 9848000006; sleep 6; shot 55-locked 0
sees "Anu" "the lock screen names the caller"; sees "Answer" "the call fills the lock screen"; hides "cashews" "the note stays hidden on the lock screen"
tap "Answer"; sleep 2; sees "End call" "answered without unlocking"; hides "cashews" "the note stays hidden during a locked call"; tap "End call"; sleep 4
adb shell dumpsys window | grep -qE 'isKeyguardShowing=true|mShowingLockscreen=true|KeyguardShowing=true' && echo "ok    the phone is still locked afterwards" | tee -a $OUT || echo "??    lock state unknown" >> $OUT
adb shell input keyevent 224; adb shell wm dismiss-keyguard; sleep 1; adb shell input text 1234; adb shell input keyevent 66; sleep 2; adb shell locksettings clear --old 1234

# decline, and miss
adb emu gsm call 9848000002; sleep 4; tap "Decline"; sleep 2; adb emu gsm list | grep -q 9848000002 && echo "FAIL  declining ends the call" | tee -a $OUT || echo "ok    declining ends the call" | tee -a $OUT
adb emu gsm call 9848000005; sleep 4; adb emu gsm cancel 9848000005; sleep 3

# calling out, from another app's "dial this number"
adb shell am start -W -a android.intent.action.DIAL -d tel:9848000077 > /dev/null; sleep 3; sees "Yadagiri" "the keypad knows the number"; shot 56-keypad 0
tap "Call"; sleep 3; sees "Yadagiri" "calling out"; shot 57-calling 0; adb emu gsm accept 9848000077; sleep 3; sees "Hold" "connected"; tap "Hold"; sleep 1; sees "On hold" "put on hold"; tap "Resume"; tap "End call"; sleep 4

# the list
adb shell am force-stop $PKG; adb shell am start -W -n $PKG/.MainActivity > /dev/null; sleep 5; tap "Calls"; sleep 2; shot 58-calls 0; sees "Missed" "the missed call is listed"; sees "Yadagiri" "the outgoing call is listed"

# an emergency number must go to the dialer that came with the phone
adb shell am start -W -a android.intent.action.DIAL -d tel:112 > /dev/null; sleep 3; tap "Call"; sleep 5; shot 59-emergency 0
adb shell dumpsys activity activities | grep -E 'topResumedActivity|mResumedActivity' | head -2 | tee -a $OUT; adb emu gsm list >> $OUT; adb emu gsm cancel 112; adb shell input keyevent 6; sleep 3

# and back again
adb shell cmd role remove-role-holder android.app.role.DIALER $PKG; sleep 1; adb shell am force-stop $PKG; adb shell am start -W -n $PKG/.MainActivity > /dev/null; sleep 5; hides 'text="Calls"' "switching off removes the calls tab"
