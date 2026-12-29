# With the whole on-screen keyboard open, can people still see what they type? Sourced by smoke.sh after calls.sh.
adb shell settings put secure show_ime_with_hard_keyboard 1
top() { adb shell dumpsys window | grep -E 'InsetsSource id=.*type=ime frame=.*visible=true' | head -1 | sed -E 's/.* frame=\[[0-9]+,([0-9]+)\].*/\1/'; }
clear_of_keys() { local name="$1"; shift; sleep 1; look; local t; t=$(top); [ -z "$t" ] && { echo "FAIL  $name: no keyboard came" | tee -a $OUT; adb shell dumpsys window | grep -iE 'type=ime|mInputShown' | head -5 >> $OUT; return; }
  local r; r=$(python3 ci/keys.py /tmp/c.xml "$t" "$@" 2>&1) && echo "ok    $name ($r)" | tee -a $OUT || { echo "FAIL  $name: $r" | tee -a $OUT; cp /tmp/c.xml "smoke/fail-$(grep -c . $OUT).xml"; adb exec-out screencap -p > "smoke/fail-$(grep -c . $OUT).png"; }; }
adb shell am force-stop $PKG; adb shell am start -W -n $PKG/.MainActivity > /dev/null; sleep 5
tap "Tell or ask"; clear_of_keys "typing on Home"; shot 180-keys-home 0; adb shell input keyevent 111; sleep 1
tap "People"; adb shell input tap $((W / 2)) 216; sleep 2; adb shell input text a; sleep 1; clear_of_keys "searching People"; shot 181-keys-people 0
adb shell input swipe 500 1100 500 500 200; sleep 1; [ -z "$(top)" ] && echo "ok    dragging the list puts the keyboard away" | tee -a $OUT || echo "FAIL  dragging the list puts the keyboard away" | tee -a $OUT
adb shell am force-stop $PKG; adb shell am start -W -n $PKG/.MainActivity > /dev/null; sleep 4
tap "New person"; tap "All in one line"; adb logcat -c; for w in Kavitha %sRao %splumber %sKPHB %s98480 %s00123; do adb shell input text "$w"; sleep 1; done; clear_of_keys "one line, and what was made of it" "98480 00123, "; shot 182-keys-line 0
adb logcat -d | grep -iE "stale|Dropping event|Skipped [0-9]+ frames" | cut -c1-180 | tail -5 | sed 's/^/      /' >> $OUT
# Next walks down the form; every box must come up above the keyboard
tap "Family name"; for n in 1 2 3 4 5 6 7; do clear_of_keys "form box $n"; [ $n = 3 ] && shot 183-keys-form 0; adb shell input tap $((W * 92 / 100)) $((W * 2016 / 1000)); sleep 1; done; shot 184-keys-form-end 0
adb shell am force-stop $PKG; adb shell am start -W -n $PKG/.MainActivity > /dev/null; sleep 4
tap "Meera Nair"; tap "Note or reminder"; adb shell input text "Call%sTuesday"; sleep 1; clear_of_keys "a note" "Save" "Remind me"; shot 185-keys-note 0; tap "Cancel"; tap "Link someone"; tap "Find a name"; adb shell input text a; sleep 1; clear_of_keys "linking someone" "Cancel"; shot 186-keys-link 0; tap "Cancel"
adb shell settings put secure show_ime_with_hard_keyboard 0
