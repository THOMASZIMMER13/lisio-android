#!/usr/bin/env bash
# The tests of fork_server.yml, on the emulator (which reaches the runner at 10.0.2.2). Each one
# runs in its own process: a player left over from one test never disturbs the next.
#
# (Upstream's end-to-end tests are not run here: they expect the library as the first screen,
# which Lisio replaced with its tabs.)
set -uo pipefail

results=app/build/outputs/server-tests
mkdir -p "$results"
adb shell settings put global hide_error_dialogs 1
./gradlew :app:installDebug :app:installDebugAndroidTest "-Proom.schemaLocation=$PWD/app/schemas" || exit 1
adb shell pm grant org.grakovne.lissen.access.debug android.permission.POST_NOTIFICATIONS || true

package=org.grakovne.lissen.server
tests=$(for class in RealServerTest NextInSeriesScreenTest FindServerTest; do
  grep -A1 '@Test' "app/src/androidTest/kotlin/org/grakovne/lissen/server/$class.kt" | sed -n "s/^ *fun \([A-Za-z0-9]*\)().*/$class#\1/p"
done)
failed=0
for name in $tests; do
  test="${name#*#}"
  # the server moved to a port that Lisio does not try by itself
  unusual=""
  if [ "$test" = anUnusualPortIsAskedThenFillsTheAddress ]; then
    unusual=24680
    ABS_PORT=$unusual tools/ci/abs-server.sh start "$ABS_VERSION"
  fi
  adb logcat -c
  adb shell am instrument -w -e class "$package.$name" -e absHost http://10.0.2.2:13378 ${unusual:+-e unusualPort $unusual} \
    -e oldToken "${OLD_TOKEN:-none}" -e oldAccessToken "${OLD_ACCESS_TOKEN:-none}" -e oldRefreshToken "${OLD_REFRESH_TOKEN:-none}" \
    org.grakovne.lissen.access.debug.test/org.grakovne.lissen.HiltTestRunner > "$results/$test.txt" 2>&1
  if grep -q '^OK (1 test)' "$results/$test.txt"; then
    echo "PASSED $test ($(sed -n 's/^Time: //p' "$results/$test.txt") s)"
  else
    failed=$((failed + 1))
    echo "FAILED $test"
    grep -m 3 -E 'Error|Exception' "$results/$test.txt"
  fi
  adb logcat -d -v threadtime > "$results/$test-logcat.txt"
done

echo "Real server tests: $(echo "$tests" | wc -w) run, $failed failed"
[ "$failed" -eq 0 ]
