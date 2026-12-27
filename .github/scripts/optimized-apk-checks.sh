#!/usr/bin/env bash
# Checks of the optimized (R8) APK on the emulator, run by fork_instrumented.yml.
#  1. The APK people install ("Lisio", preview build): installed and opened; fails the run if it
#     crashes or is not running 10 s later (a class R8 removed or renamed shows up at once).
#  2. A chaos test on it: random use, failing on a crash or a freeze.
#  3. With "e2e" (first argument "true"): the whole upstream journey (sign in, library,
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

# Chaos test: 1500 random taps, swipes and key presses on the same APK (fixed seed, so a
# failure can be replayed with the same events; system keys left out so it stays in Lisio).
# Fails the run on a crash or an "application not responding".
adb logcat -c
monkey_log="$(mktemp)"
adb shell monkey -p "$package" -s 4242 --throttle 120 --pct-syskeys 0 --pct-anyevent 0 \
  --ignore-security-exceptions -v 1500 > "$monkey_log" 2>&1 || true
if grep -E "// CRASH|// NOT RESPONDING|Monkey aborted" "$monkey_log" \
  || adb logcat -d | grep -E "AndroidRuntime: Process: $package|ANR in $package"; then
  echo "The optimized APK crashed or froze under random use"
  tail -n 60 "$monkey_log"
  adb logcat -d | grep -A 40 -E "FATAL EXCEPTION|ANR in" || true
  exit 1
fi
echo "Optimized APK survived 1500 random events"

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
