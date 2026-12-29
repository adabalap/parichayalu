# The shrunk release build, as people get it. Sourced by smoke.sh after calls.sh.
quiet 9848000002; adb logcat -c -b all; adb uninstall $PKG.test > /dev/null; adb uninstall $PKG > /dev/null
adb install "$(find apks -name '*trial*.apk' | head -1)" | tee -a $OUT
for p in READ_CONTACTS WRITE_CONTACTS; do adb shell pm grant $PKG android.permission.$p; done
adb shell cmd package compile -m speed-profile -f $PKG > /dev/null
adb shell am start -W -n $PKG/.MainActivity | grep TotalTime | sed 's/^/      first open: /' >> $OUT; sleep 4; sees "Your book is empty" "release build opens"; tap "Copy from this phone"; sleep 4; tap "copy [0-9]*"; sleep 12; sees "Call mom in 15" "release build copies and stores people"
adb shell am force-stop $PKG; adb shell am start -W -n $PKG/.MainActivity | grep TotalTime | sed 's/^/      opening again: /' >> $OUT; sleep 5; sees "Call mom in 15" "release build opens its book again"; tap "#tab-people"; sleep 2; shot 80-release-people 0
adb shell cmd role add-role-holder android.app.role.DIALER $PKG; adb shell input keyevent HOME; adb emu gsm call 9848000002; note "Ravi" "release build names a caller"; for _ in 1 2 3; do sleep 3; press 75; look; grep -q "End call" /tmp/c.xml && break; done; shot 81-release-call 0; sees "End call" "release build answers"; tap "End call"; quiet 9848000002
adb logcat -d | grep -E ' Parichayalu:|FATAL' | cut -c1-200 | tail -20 >> $OUT; adb logcat -d | grep -q 'FATAL EXCEPTION' && echo "FAIL  the release build crashed" | tee -a $OUT

# fast typing: nothing may be lost, however much the form works out on each key
adb shell am force-stop $PKG; adb shell am start -W -n $PKG/.MainActivity > /dev/null; sleep 4; tap "New person"; tap "All in one line"; adb shell input text "Kavitha%sRao%splumber%sKPHB%s98480%s00123"; sleep 1; sees "98480 00123, " "fast typing loses nothing"; shot 82-release-typing 0; adb shell am force-stop $PKG
# an emergency number must go to the dialer that came with the phone (this only reaches the simulated network)
adb logcat -c -b all; adb shell am start -W -a android.intent.action.DIAL -d tel:911 > /dev/null; sleep 3; tap "Call"; for n in 1 2 3 4; do adb shell dumpsys activity activities | grep -m1 -E 'topResumedActivity' >> $OUT; done; shot 59-emergency 0; dialer 14
adb logcat -d | grep -iE 'emergency|InCallController|placeCall' | grep -E 'Telecom|Parichayalu' | cut -c1-240 > smoke/emergency.txt
adb shell dumpsys activity activities | grep topResumed | grep -q com.google.android.dialer && echo "ok    911 went to the dialer that came with the phone" | tee -a $OUT || echo "FAIL  911 did not reach the built-in dialer" | tee -a $OUT; adb emu gsm cancel 911; adb shell input keyevent 6; sleep 4; adb shell am force-stop com.google.android.dialer

