#!/usr/bin/env bash
# Emülatörde: Studio'yu kur, içinde proje derlet, çıkan APK'ları kurup aç.
set -x
mkdir -p shots
adb install -r app/build/outputs/apk/debug/app-debug.apk || exit 1
adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk || exit 1
adb logcat -c
adb shell am instrument -w app.darknes.studio.test/androidx.test.runner.AndroidJUnitRunner | tee test.txt
adb logcat -d -s AndroidRuntime:E | tail -60
grep -q "^OK (3 tests)" test.txt || exit 1
for pair in plain:app.darknes.test1 libs:app.darknes.test2; do
  name=${pair%:*}; pkg=${pair#*:}
  adb pull /sdcard/Android/data/app.darknes.studio/files/$name.apk $name.apk || exit 1
  adb install -r $name.apk || exit 1
  adb logcat -c
  adb shell am start -W -n $pkg/.MainActivity || exit 1
  sleep 6
  adb exec-out screencap -p > shots/$name.png
  adb shell pidof $pkg || { adb logcat -d -s AndroidRuntime:E; exit 1; }
done
adb shell am start -W -n app.darknes.studio/.MainActivity
sleep 12
adb exec-out screencap -p > shots/studio.png
adb shell pidof app.darknes.studio || { adb logcat -d -s AndroidRuntime:E; exit 1; }

# Yüzen robot ve takip paneli: ekran görüntüleri günlüğe yazılır
shot() { adb exec-out screencap -p > $1.png; convert $1.png -resize 360x -quality 55 $1.jpg; base64 -w 4000 $1.jpg | sed "s/^/B64 $1 /"; }
adb shell am force-stop app.darknes.studio
adb shell appops set app.darknes.studio SYSTEM_ALERT_WINDOW allow
adb shell pm grant app.darknes.studio android.permission.POST_NOTIFICATIONS
adb shell appops set app.darknes.studio MANAGE_EXTERNAL_STORAGE allow
adb shell appops set app.darknes.studio REQUEST_INSTALL_PACKAGES allow
adb shell dumpsys deviceidle whitelist +app.darknes.studio
adb shell am start -W -n app.darknes.studio/.MainActivity
sleep 10; shot ana
adb shell input tap 985 220; sleep 3; shot ayar
adb shell input keyevent 4; sleep 1
adb shell input keyevent 3; sleep 5; shot disarida
adb shell input tap 130 1985; sleep 4; shot panel
adb shell pidof app.darknes.studio || { adb logcat -d -s AndroidRuntime:E; exit 1; }
