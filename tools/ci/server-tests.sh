#!/usr/bin/env bash
# The tests of fork_server.yml, on the emulator (which reaches the runner at 10.0.2.2).
set -uo pipefail

adb shell settings put global hide_error_dialogs 1
host="http://10.0.2.2:13378"
schemas="-Proom.schemaLocation=$PWD/app/schemas"
argument="-Pandroid.testInstrumentationRunnerArguments"

./gradlew :app:connectedDebugAndroidTest "$schemas" \
  "$argument.class=org.grakovne.lissen.server.RealServerTest" \
  "$argument.absHost=$host" \
  "$argument.oldToken=${OLD_TOKEN:-}" \
  "$argument.oldAccessToken=${OLD_ACCESS_TOKEN:-}" \
  "$argument.oldRefreshToken=${OLD_REFRESH_TOKEN:-}"
server=$?
mkdir -p app/build/outputs/androidTest-results/real-server
cp -r app/build/outputs/androidTest-results/connected app/build/outputs/androidTest-results/real-server/ 2> /dev/null || true

classes=$(find app/src/androidTest -name '*E2ETest.kt' -exec basename {} .kt \; | sort | sed 's/^/org.grakovne.lissen.ui./' | paste -sd, -)
./gradlew :app:connectedDebugAndroidTest "$schemas" \
  "$argument.class=$classes" \
  "$argument.e2eHost=$host" \
  "$argument.e2eUsername=lisio" \
  "$argument.e2ePassword=lisio-test-server"
e2e=$?

echo "Real server tests: $server, end-to-end tests: $e2e"
[ "$server" -eq 0 ] && [ "$e2e" -eq 0 ]
