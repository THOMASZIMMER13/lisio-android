#!/usr/bin/env bash
# Checks of the optimized (R8) APK on the emulator, run by fork_instrumented.yml.
#  1. The APK people install ("Lisio", preview build): installed and opened; fails the run if it
#     crashes or is not running 10 s later (a class R8 removed or renamed shows up at once).
#  2. With "e2e" (first argument "true"): the whole upstream journey (sign in, library,
#     playback, player tabs, settings, widgets, shortcuts) on the same R8 build, against the
#     public demo server.
set -euo pipefail

package=org.grakovne.lissen.access.preview

./gradlew :app:assemblePreview
adb install -r app/build/outputs/apk/preview/*.apk
adb logcat -c
adb shell am start -W -n "$package/org.grakovne.lissen.ui.activity.AppActivity"
sleep 10
if adb logcat -d | grep -E "FATAL EXCEPTION|AndroidRuntime: Process: $package"; then
  echo "The optimized APK crashed at start"
  adb logcat -d | grep -A 40 "FATAL EXCEPTION" || true
  exit 1
fi
if ! adb shell pidof "$package"; then
  echo "The optimized APK is not running"
  exit 1
fi
echo "Optimized APK started fine"

if [ "${1:-false}" = "true" ]; then
  results=minifiedTest/build/outputs/androidTest-results
  ./gradlew :app:assembleMinified :minifiedTest:assembleMinified
  adb install -r app/build/outputs/apk/minified/app-minified.apk
  adb install -r -t minifiedTest/build/outputs/apk/minified/minifiedTest-minified.apk
  mkdir -p "$results"
  adb shell input keyevent KEYCODE_WAKEUP || true
  adb shell wm dismiss-keyguard || true
  adb logcat -c || true
  timeout --kill-after=60s 2400s adb shell am instrument -w \
    org.grakovne.lissen.minifiedtest/androidx.test.runner.AndroidJUnitRunner | tee "$results/minified.txt"
  adb logcat -d -v threadtime AndroidRuntime:E System.err:V LissenE2E:V "*":S > "$results/minified-logcat.txt" || true
  grep -Eq '^OK \([1-9][0-9]* tests?\)$' "$results/minified.txt"
fi
