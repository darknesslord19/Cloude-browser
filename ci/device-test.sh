#!/usr/bin/env bash
# Emülatörde: Studio'yu kur, içinde proje derlet, çıkan APK'ları kurup aç.
set -x
mkdir -p shots
adb install -r app/build/outputs/apk/debug/app-debug.apk || exit 1
adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk || exit 1
adb logcat -c
adb shell settings put global hide_error_dialogs 1
adb shell am instrument -w -e notClass app.darknes.studio.LinuxTest app.darknes.studio.test/androidx.test.runner.AndroidJUnitRunner | tee test.txt
adb logcat -d -s AndroidRuntime:E | tail -60
grep -q "^OK (7 tests)" test.txt || exit 1
for t in kizil kizil-ayar altin altin-ayar koyu koyu-ayar gorunum hakkinda bildirim; do
  adb pull /sdcard/Android/data/app.darknes.studio/files/tema-$t.png shots/tema-$t.png && base64 -w 4000 shots/tema-$t.png | sed "s/^/B64 tema-$t /"
done
for pair in plain:app.darknes.test1 libs:app.darknes.test2 media:app.darknes.test4; do
  name=${pair%:*}; pkg=${pair#*:}
  adb pull /sdcard/Android/data/app.darknes.studio/files/$name.apk $name.apk || exit 1
  adb install -r $name.apk || exit 1
  adb logcat -c
  adb shell am start -W -n $pkg/.MainActivity || exit 1
  sleep 6
  adb exec-out screencap -p > shots/$name.png
  adb shell pidof $pkg || { adb logcat -d -s AndroidRuntime:E; exit 1; }
done
adb pull /sdcard/Android/data/app.darknes.studio/files/sparky.apk sparky.apk || exit 1
adb install -r sparky.apk || exit 1
adb logcat -c
adb shell monkey -p com.darkness.sparkybrowser.studio -c android.intent.category.LAUNCHER 1
sleep 12
adb exec-out screencap -p > shots/sparky.png
base64 -w 4000 shots/sparky.png | sed "s/^/B64 sparky /"
adb shell pidof com.darkness.sparkybrowser.studio || { adb logcat -d -s AndroidRuntime:E; exit 1; }
# Önce deponun kendi derlemesi, üstüne Studio'nun derlediği kurulur: imza uyumu da sınanır
adb pull /sdcard/Android/data/app.darknes.studio/files/termux.apk termux.apk || exit 1
adb install -r termux-github.apk || exit 1
adb install -r termux.apk || exit 1
adb logcat -c
adb shell monkey -p com.termux -c android.intent.category.LAUNCHER 1
sleep 60
adb exec-out screencap -p > shots/termux.png
base64 -w 4000 shots/termux.png | sed "s/^/B64 termux /"
adb shell pidof com.termux || { adb logcat -d -s AndroidRuntime:E; exit 1; }
adb logcat -d -s AndroidRuntime:E | tail -40
adb shell am force-stop com.termux
adb shell am start -W -n app.darknes.studio/.MainActivity
sleep 12
adb exec-out screencap -p > shots/studio.png
adb shell pidof app.darknes.studio || { adb logcat -d -s AndroidRuntime:E; exit 1; }

# Ekran görüntüleri küçük boyda alınıp günlüğe yazılır
shot() { adb exec-out screencap -p > $1.png; base64 -w 4000 $1.png | sed "s/^/B64 $1 /"; }
tap_text() {
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null && adb pull /sdcard/ui.xml ui.xml >/dev/null
  xy=$(python3 -I -c 'import re,sys
for m in re.finditer(r"<node [^>]*>", open("ui.xml",encoding="utf-8").read()):
    n=m.group(0)
    if re.search(r" text=\""+re.escape(sys.argv[1]), n):
        a=[int(v) for v in re.findall(r"\d+", re.search(r"bounds=\"([^\"]+)", n).group(1))]
        print((a[0]+a[2])//2, (a[1]+a[3])//2); break' "$1")
  [ -n "$xy" ] && adb shell input tap $xy; sleep 3
}
adb shell am force-stop app.darknes.studio
adb shell wm size 540x1200
adb shell wm density 210
adb shell appops set app.darknes.studio SYSTEM_ALERT_WINDOW allow
adb shell pm grant app.darknes.studio android.permission.POST_NOTIFICATIONS
adb shell appops set app.darknes.studio MANAGE_EXTERNAL_STORAGE allow
adb shell appops set app.darknes.studio REQUEST_INSTALL_PACKAGES allow
adb shell dumpsys deviceidle whitelist +app.darknes.studio
adb shell am start -W -n app.darknes.studio/.MainActivity
sleep 10; shot ana
tap_text "Deneme"; shot proje
tap_text "İzinler"; shot izinler
adb shell input keyevent 4; sleep 2
tap_text "İkon ve arka plan"; shot tasarim
adb shell input keyevent 3; sleep 5; shot disarida
adb shell input tap 65 935; sleep 4; shot panel
adb shell input tap 370 536; sleep 3; shot cekmece
adb shell pidof app.darknes.studio || { adb logcat -d -s AndroidRuntime:E; exit 1; }
