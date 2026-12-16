#!/usr/bin/env bash
bad=0
for c in $(grep -oE 'Lib\("[^"]+", "[^"]+", "[^"]+"' app/src/main/java/app/darknes/studio/Maven.kt | awk -F'"' '{print $6}'); do
  IFS=: read -r g a v <<< "$c"
  p="${g//.//}/$a/$v/$a-$v.pom"
  ok=0
  for r in https://dl.google.com/dl/android/maven2 https://repo1.maven.org/maven2 https://jitpack.io; do
    curl -fsL --max-time 90 -o /dev/null "$r/$p" && { ok=1; break; }
  done
  [ $ok = 1 ] || { echo "YOK: $c"; bad=1; }
done
exit $bad
