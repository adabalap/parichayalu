# Real calls on the emulator, with its simulated network on the other end. Sourced by smoke.sh.
OUT=smoke/calls.txt; : > $OUT
look() { rm -f /tmp/c.xml; for _ in 1 2 3; do adb shell uiautomator dump /sdcard/c.xml > /dev/null 2>&1 && adb pull /sdcard/c.xml /tmp/c.xml > /dev/null 2>&1 && return; sleep 1; done; }
sees() { local n=0; while [ $n -lt 8 ]; do look; grep -qiF "$1" /tmp/c.xml && { echo "ok    $2" | tee -a $OUT; return; }; sleep 1; n=$((n+1)); done; echo "FAIL  $2 (no \"$1\")" | tee -a $OUT; cp /tmp/c.xml "smoke/fail-$(grep -c . $OUT).xml"; adb exec-out screencap -p > "smoke/fail-$(grep -c . $OUT).png"; }
hides() { look; grep -qiF "$1" /tmp/c.xml && echo "FAIL  $2" | tee -a $OUT || echo "ok    $2" | tee -a $OUT; }
tap() { look; local at; at=$(python3 ci/tap.py /tmp/c.xml "$1") && adb shell input tap $at || { echo "FAIL  nothing to tap: $1" | tee -a $OUT; cp /tmp/c.xml "smoke/fail-tap-$(grep -c . $OUT).xml" 2>/dev/null; adb exec-out screencap -p > "smoke/fail-tap-$(grep -c . $OUT).png"; }; sleep 2; }
idle() { for _ in 1 2 3 4 5 6 7 8; do adb shell dumpsys telephony.registry | grep -qE "mCallState=[12]" || return 0; sleep 1; done; return 1; }
dialer() { adb shell dumpsys telecom | grep -iE "InCallService|inCallComponent|connected to|Bound|SYSTEM_DIALER|DEFAULT_DIALER" | cut -c1-200 | tail -${1:-8} | sed "s/^/        /" >> $OUT; }
line() { adb shell dumpsys telecom | grep -oE 'state=[A-Z_]+|State: [A-Z_]+' | head -3 | tr '\n' ' '; }

note() { local n=0; while [ $n -lt 15 ]; do adb shell dumpsys notification --noredact | grep -qF "$1" && { echo "ok    $2" | tee -a $OUT; sleep 1; return; }; sleep 1; n=$((n+1)); done; echo "FAIL  $2" | tee -a $OUT; adb exec-out screencap -p > "smoke/fail-$(grep -c . $OUT).png"; }
# banners are invisible to uiautomator, so their two buttons are pressed by position
W=$(adb shell wm size | grep -oE '[0-9]+x' | head -1 | tr -d x)
press() { adb shell input tap $((W * $1 / 100)) $((W * 395 / 1000)); sleep 3; }
quiet() { for n in "$@"; do adb emu gsm cancel $n > /dev/null; done; sleep 4; idle || { echo "FAIL  a call is still open" | tee -a $OUT; adb shell input keyevent 6; sleep 3; }; adb shell input keyevent 224; sleep 1; }

adb shell cmd role add-role-holder android.app.role.DIALER $PKG
adb shell cmd role get-role-holders android.app.role.DIALER | grep -q $PKG && echo "ok    is the phone app" | tee -a $OUT || echo "FAIL  is the phone app" | tee -a $OUT
adb shell dumpsys package $PKG | grep -E 'CALL_PHONE|READ_CALL_LOG|READ_PHONE_STATE|POST_NOTIFICATIONS|FULL_SCREEN' | grep granted >> $OUT

# someone known calls while the phone is in use
adb shell input keyevent HOME; sleep 2; adb emu gsm call 9848000006; note "Anu" "the banner names the caller"; shot 50-banner 0
press 75; sees "End call" "answering opens the call screen"; sees "Return her umbrella" "a reminder shows during the call"; shot 51a-reminder 0; tap "Done"; sleep 2; hides "umbrella" "Done takes it away"; hides "cashews" "a note stays closed until you ask"; tap "1 note"; sees "cashews" "one tap opens it"; shot 51-talking 1; tap "Hide notes"; hides "cashews" "and closes it"
tap "Mute"; adb shell dumpsys audio | grep -i 'mic mute' | head -2 >> $OUT; tap "Keypad"; tap "5"; sees 'text="5"' "a tone key is typed"; shot 52-tones 0; tap "Keypad"
# a second call comes in. Some emulators have no call waiting, so this part only reports.
adb emu gsm call 5551234567 | tee -a $OUT; sleep 5; look; grep -q 5551234567 /tmp/c.xml && echo "ok    call waiting shows the second caller" | tee -a $OUT || echo "??    this emulator has no call waiting" | tee -a $OUT; shot 53-second 0; adb emu gsm cancel 5551234567; sleep 2
# a second call goes out: the first must wait on hold, and come back
tap "Add call"; sleep 2; sees "Add to call" "adding to a call offers your people"; shot 77-add-call 0; adb shell input keyevent BACK; sleep 2; sees "End call" "leaving it returns to the call"; tap "Add call"; sleep 2; tap "Name or number"; adb shell input text yadag; sleep 2; tap "Yadagiri"; sleep 5; for n in 9848000077 +919848000077 919848000077; do adb emu gsm accept $n > /dev/null 2>&1; done; sleep 2; sees "Yadagiri" "the second call goes out"; sees "Swap" "the first call waits on hold"; shot 54-two-calls 0
tap "Swap"; sleep 2; sees "Yadagiri, on hold" "swapped"; look; grep -o 'content-desc="Join calls"[^>]*enabled="[a-z]*"' /tmp/c.xml | grep -o 'enabled.*' >> $OUT
tap "End call"; sleep 3; sees "Yadagiri" "ending one leaves the other"; tap "End call"; sleep 3; idle && echo "ok    both calls ended" | tee -a $OUT || echo "FAIL  both calls ended" | tee -a $OUT

# both joined into one group call, with a face for each. Some emulators can't join, so this part may only report.
adb shell input keyevent HOME; sleep 1; adb emu gsm call 9848000006; note "Anu" "a first caller for the group"; sleep 2; press 75; tap "Add call"; sleep 2; tap "Name or number"; adb shell input text yadag; sleep 2; tap "Yadagiri"; sleep 5; for n in 9848000077 +919848000077 919848000077; do adb emu gsm accept $n > /dev/null 2>&1; done; sleep 3; tap "Join calls"; sleep 5; look; shot 76-group 0
grep -qE 'Anu and Yadagiri|Yadagiri and Anu' /tmp/c.xml && echo "ok    a group call names everyone on it" | tee -a $OUT || echo "??    no group call on this emulator" | tee -a $OUT
tap "End call"; sleep 3; quiet 9848000006 9848000077; adb shell input keyevent HOME; sleep 6

# the call screen and the banner never show together: ids 1 and 3 are the loud and the quiet notification
has() { adb shell cmd notification list | grep -q "|$PKG|$1|"; }
adb shell input keyevent HOME; sleep 2; adb emu gsm call 9848000006; note "Anu" "a call while another app is open"; has 1 && echo "ok    a banner shows over another app" | tee -a $OUT || echo "FAIL  a banner shows over another app" | tee -a $OUT
for _ in 1 2 3; do sleep 2; adb shell input tap $((W * 40 / 100)) $((W * 22 / 100)); sleep 3; has 3 && break; done; sees "Incoming call" "tapping it opens the call screen"; shot 74-no-banner 0
! has 1 && has 3 && echo "ok    the banner goes when the call screen opens" | tee -a $OUT || echo "FAIL  the banner goes when the call screen opens" | tee -a $OUT
adb shell input keyevent HOME; for _ in 1 2 3 4 5 6 7 8; do has 1 && break; sleep 1; done; has 1 || { adb shell dumpsys window | grep -iE "keyguard|mCurrentFocus" | head -8; adb shell cmd notification list; line; } >> $OUT; has 1 && echo "ok    it returns when you leave a ringing call" | tee -a $OUT || echo "FAIL  it returns when you leave a ringing call" | tee -a $OUT; quiet 9848000006

# locked: full screen, a name, and no note
adb shell locksettings set-pin 1234; adb shell input keyevent 223; sleep 3; adb emu gsm call 9848000006; sleep 6; shot 55-locked 0
sees "Anu" "the lock screen names the caller"; sees "Answer" "the call fills the lock screen"; ! has 1 && echo "ok    with no banner over it" | tee -a $OUT || echo "FAIL  with no banner over it" | tee -a $OUT; hides "cashews" "the note stays hidden on the lock screen"
tap "Answer"; sleep 2; sees "End call" "answered without unlocking"; hides "cashews" "the note stays hidden during a locked call"; tap "End call"; sleep 4
adb shell dumpsys window | grep -qE 'isKeyguardShowing=true|mShowingLockscreen=true|KeyguardShowing=true' && echo "ok    the phone is still locked afterwards" | tee -a $OUT || echo "??    lock state unknown" >> $OUT
adb shell input keyevent 224; adb shell wm dismiss-keyguard; sleep 1; adb shell input text 1234; adb shell input keyevent 66; sleep 2; adb shell locksettings clear --old 1234

# decline, and miss
quiet 9848000006 5551234567; adb shell input keyevent HOME; sleep 1; adb emu gsm call 9848000002; note "Ravi Teja" "the next caller shows"; sleep 2; shot 55b-decline 0; adb logcat -d | grep -iE "ravi-song|Ringer|ringtone" | cut -c1-260 | tail -30 > smoke/ring.txt; grep -qi "ravi-song" smoke/ring.txt && echo "ok    his own ringtone was opened to ring" | tee -a $OUT || echo "??    no trace of his ringtone" | tee -a $OUT; press 28; idle && echo "ok    declining ends the call" | tee -a $OUT || echo "FAIL  declining ends the call" | tee -a $OUT
quiet 9848000002; adb emu gsm call 9848000005; sleep 5; quiet 9848000005
sleep 3; has 7 && echo "ok    a missed call leaves its notice, for the number on the icon" | tee -a $OUT || { echo "FAIL  a missed call leaves its notice" | tee -a $OUT; adb shell cmd notification list | tee -a $OUT; }; adb shell cmd statusbar expand-notifications; sleep 2; shot 75-missed-notice 0; adb shell cmd statusbar collapse; sleep 1

# calling out, from another app's "dial this number"
adb shell am start -W -a android.intent.action.DIAL -d tel:9848000077 > /dev/null; sleep 3; sees "Yadagiri" "the keypad knows the number"; shot 56-keypad 0
tap "Call"; sleep 3; sees "Yadagiri" "calling out"; shot 57-calling 0; adb emu gsm accept 9848000077; sleep 3; sees "Hold" "connected"; tap "Hold"; sleep 1; sees "On hold" "put on hold"; tap "Resume"; tap "End call"; sees "Note or reminder" "a note is offered after a call"; shot 66-after-call 0; tap "Note or reminder"; sleep 1; sees "What to remember" "and opens ready to type"; shot 67-note 0; quiet 9848000077
adb shell input keyevent HOME; sleep 2; adb emu gsm call 5551234567; note "5551234567" "a stranger calls"; sleep 3; press 75; sees "End call" "answered"; tap "End call"; sees "Save this number" "saving a stranger is offered after the call"; tap "Save this number"; sleep 1; sees "All in one line" "and asks who they are"; shot 68-save-stranger 0; quiet 5551234567

# asked for the same number again, by another app
adb shell am start -W -a android.intent.action.DIAL -d tel:9848000077 > /dev/null; sleep 3; sees "Yadagiri" "the keypad fills again for the same number"

# the list
adb shell am force-stop $PKG; adb shell am start -W -n $PKG/.MainActivity > /dev/null; sleep 6; adb shell input swipe 500 1500 500 500 400; sleep 2; sees "missed call" "Home points out the missed call"; shot 69-home 0; tap "#tab-calls"; sleep 2; shot 58-calls 0; sees "Missed" "the missed call is listed"; sees "Yadagiri" "the outgoing call is listed"

# swiping a line in the list calls
adb shell am force-stop $PKG; adb shell am start -W -n $PKG/.MainActivity > /dev/null; sleep 4; tap "#tab-calls"; sleep 1; look; read -r _ Y < <(python3 ci/tap.py /tmp/c.xml "Meera Nair"); adb shell input swipe 200 $Y 900 $Y 300; sleep 6; sees "End call" "swiping right calls"; tap "End call"; quiet 9848000005
adb shell am start -W -a android.intent.action.DIAL > /dev/null; sleep 3; look; read -r X Y < <(python3 ci/tap.py /tmp/c.xml "4"); adb shell input swipe $X $Y $X $Y 1200; sleep 2; sees "Who is on key 4" "holding a free key sets up speed dial"; tap "Find a name"; adb shell input text Meera; sleep 2; shot 62-speed-pick 0; adb shell input keyevent 111; sleep 1; tap "Meera Nair"; sleep 1; shot 61-speed 0; adb shell input keyevent 4; sleep 1; adb shell input swipe $X $Y $X $Y 1200; sleep 4; sees "Meera Nair" "holding it again calls"; tap "End call"; quiet 9848000005

# blocked from their own page, their call never rings, and unblocking brings it back
adb shell am force-stop $PKG; adb shell am start -W -n $PKG/.MainActivity > /dev/null; sleep 4; tap "#tab-people"; sleep 2; tap "#search"; adb shell input text meera; sleep 2; tap "Meera Nair"; sleep 2; tap "More"; sleep 1; shot 190-block-menu 0; tap "Block"; sleep 1; sees "won't reach you" "blocking asks first"; shot 191-block 0; tap "Block"; sleep 2; sees "Blocked. Their calls" "the page says they are blocked"; shot 192-blocked 0
adb shell input keyevent HOME; sleep 1; adb emu gsm call 9848000005 > /dev/null; sleep 6; has 1 && echo "FAIL  a blocked caller stays silent" | tee -a $OUT || echo "ok    a blocked caller stays silent" | tee -a $OUT; quiet 9848000005
adb shell am start -W -n $PKG/.MainActivity > /dev/null; sleep 3; tap "Unblock"; sleep 2; hides "Blocked. Their" "unblocked again"; adb shell input keyevent HOME; sleep 1; adb emu gsm call 9848000005 > /dev/null; note "Meera" "and can call again"; quiet 9848000005

# if this app dies while the phone rings, the call must carry on elsewhere
adb shell am force-stop com.google.android.dialer; adb shell input keyevent HOME; adb logcat -c -b all; adb emu gsm call 9848000002; sleep 6; adb shell am force-stop $PKG; n=0; until adb shell dumpsys notification --noredact | grep -q 'NotificationRecord.*pkg=com.google.android.dialer' || [ $n -ge 30 ]; do sleep 1; n=$((n+1)); done; shot 60-rescued 0
[ $n -lt 30 ] && echo "ok    the built-in dialer takes over, after about ${n}s" | tee -a $OUT || echo "FAIL  the built-in dialer takes over" | tee -a $OUT; adb logcat -d | grep -E 'InCallController' | cut -c1-240 > smoke/rescue.txt; quiet 9848000002

adb shell cmd role get-role-holders android.app.role.DIALER | grep -q $PKG || echo "FAIL  lost the role" | tee -a $OUT; adb shell am force-stop com.google.android.dialer; adb shell am start -W -n $PKG/.MainActivity > /dev/null; sleep 4
# a song shared by another app
adb push app/src/androidTest/assets/tone.mp3 /sdcard/Music/shared.mp3 > /dev/null; adb shell content call --method scan_file --uri content://media --arg /storage/emulated/0/Music/shared.mp3 > /dev/null 2>&1; sleep 2
SONG=$(adb shell content query --uri content://media/external/audio/media --projection _id:_display_name | grep shared.mp3 | grep -oE "_id=[0-9]+" | head -1 | cut -d= -f2); echo "      song id: $SONG" >> $OUT
adb shell am start -W -a android.intent.action.SEND -d content://media/external/audio/media/$SONG -t audio/mpeg --eu android.intent.extra.STREAM content://media/external/audio/media/$SONG --grant-read-uri-permission -n $PKG/.MainActivity > /dev/null; sleep 4; sees "Starts at" "a shared song opens"; tap "Next"; sees "Who is it for" "and asks who it is for"; shot 73-whose 0

# and back again
adb shell cmd role remove-role-holder android.app.role.DIALER $PKG; sleep 1; adb shell am force-stop $PKG; adb shell am start -W -n $PKG/.MainActivity > /dev/null; sleep 5; hides 'text="Calls"' "switching off removes the calls tab"
