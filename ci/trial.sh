# The shrunk release build, as people get it. Sourced by smoke.sh after calls.sh.
adb shell cmd connectivity airplane-mode enable; sleep 5; adb shell cmd connectivity airplane-mode disable; sleep 10; quiet 9848000002 # the only way to end the test 911 call
adb logcat -c -b all; adb uninstall $PKG.test > /dev/null; adb uninstall $PKG > /dev/null
adb install "$(find apks -name '*trial*.apk' | head -1)" | tee -a $OUT
for p in READ_CONTACTS WRITE_CONTACTS; do adb shell pm grant $PKG android.permission.$p; done
adb shell cmd package compile -m speed-profile -f $PKG > /dev/null
adb shell am start -W -n $PKG/.MainActivity | grep TotalTime | sed 's/^/      first open: /' >> $OUT; sleep 4; sees "Your book is empty" "release build opens"; tap "Copy from this phone"; sleep 4; tap "copy [0-9]*"; sleep 12; sees "Worth a look" "release build copies and stores people"
adb shell am force-stop $PKG; adb shell am start -W -n $PKG/.MainActivity | grep TotalTime | sed 's/^/      opening again: /' >> $OUT; sleep 5; sees "Worth a look" "release build opens its book again"; tap "People"; sleep 2; shot 80-release-people 0
adb shell cmd role add-role-holder android.app.role.DIALER $PKG; adb shell input keyevent HOME; adb emu gsm call 9848000002; note "Ravi Teja" "release build names a caller"; sleep 1; press 75; sees "End call" "release build answers"; tap "End call"; quiet 9848000002
adb logcat -d | grep -E ' Parichayalu:|FATAL' | cut -c1-200 | tail -20 >> $OUT; adb logcat -d | grep -q 'FATAL EXCEPTION' && echo "FAIL  the release build crashed" | tee -a $OUT
