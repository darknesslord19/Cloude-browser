#!/usr/bin/env bash
# Emülatörde: Studio'nun içindeki Linux'u kurup Gradle + Kotlin projesi derletir.
set -x
mkdir -p shots
python3 -m http.server 8000 --directory serve > http.log 2>&1 &
server=$!
adb install -r app/build/outputs/apk/debug/app-debug.apk || exit 1
adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk || exit 1
adb logcat -c
adb shell am instrument -w -e class app.darknes.studio.LinuxTest app.darknes.studio.test/androidx.test.runner.AndroidJUnitRunner | tee test.txt
kill $server
adb logcat -d -s LinuxTest:I AndroidRuntime:E | tail -60
grep -q "^OK (1 test)" test.txt || exit 1
adb pull /sdcard/Android/data/app.darknes.studio/files/ornek.apk ornek.apk || exit 1
adb install -r ornek.apk || exit 1
adb shell am start -W -n app.darknes.ornek/.MainActivity || exit 1
# Açılışta başka uygulamanın "yanıt vermiyor" penceresi kalmasın
adb shell am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS
sleep 12
adb exec-out screencap -p > shots/ornek.png
base64 -w 4000 shots/ornek.png | sed "s/^/B64 ornek /"
adb shell pidof app.darknes.ornek || exit 1
