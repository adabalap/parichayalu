# With the whole on-screen keyboard open, can people still see what they type? Sourced by smoke.sh after calls.sh.
adb shell settings put secure show_ime_with_hard_keyboard 1
top() { adb shell dumpsys window | grep -oE 'type=ime[^=]*frame=\[[0-9-]+,[0-9]+\]\[[0-9]+,[0-9]+\] visible=true' | head -1 | sed -E 's/.*\[[0-9-]+,([0-9]+)\]\[.*/\1/'; }
clear_of_keys() { local name="$1"; shift; sleep 1; look; local t; t=$(top); [ -z "$t" ] && { echo "FAIL  $name: no keyboard came" | tee -a $OUT; adb shell dumpsys window | grep -iE 'type=ime|mInputShown' | head -5 >> $OUT; return; }
  local r; r=$(python3 ci/keys.py /tmp/c.xml "$t" "$@" 2>&1) && echo "ok    $name ($r)" | tee -a $OUT || { echo "FAIL  $name: $r" | tee -a $OUT; cp /tmp/c.xml "smoke/fail-$(grep -c . $OUT).xml"; adb exec-out screencap -p > "smoke/fail-$(grep -c . $OUT).png"; }; }
adb shell am force-stop $PKG; adb shell am start -W -n $PKG/.MainActivity > /dev/null; sleep 5
tap "Tell or ask"; clear_of_keys "typing on Home"; shot 180-keys-home 0; adb shell input keyevent 111; sleep 1
tap "People"; tap "Name, *"; adb shell input text a; sleep 1; clear_of_keys "searching People"; shot 181-keys-people 0
adb shell input swipe 500 1100 500 500 200; sleep 1; [ -z "$(top)" ] && echo "ok    dragging the list puts the keyboard away" | tee -a $OUT || echo "FAIL  dragging the list puts the keyboard away" | tee -a $OUT
adb shell am force-stop $PKG; adb shell am start -W -n $PKG/.MainActivity > /dev/null; sleep 4
tap "New person"; tap "All in one line"; adb shell input text "Kavitha%sRao%scardiologist%sKPHB%s9848000123"; sleep 2; clear_of_keys "one line, and what was made of it" "cardiologist, "; shot 182-keys-line 0
# Next walks down the form; every box must come up above the keyboard
tap "Family name"; for n in 1 2 3 4 5 6 7; do clear_of_keys "form box $n"; [ $n = 3 ] && shot 183-keys-form 0; adb shell input keyevent 66; sleep 1; done; shot 184-keys-form-end 0
adb shell am force-stop $PKG; adb shell am start -W -n $PKG/.MainActivity > /dev/null; sleep 4
tap "People"; tap "Meera Nair"; tap "Note or reminder"; adb shell input text "Call%sTuesday"; sleep 1; clear_of_keys "a note" "Save" "Remind me"; shot 185-keys-note 0; tap "Cancel"; tap "Link someone"; tap "Find a name"; adb shell input text a; sleep 1; clear_of_keys "linking someone" "Cancel"; shot 186-keys-link 0; tap "Cancel"
adb shell settings put secure show_ime_with_hard_keyboard 0
