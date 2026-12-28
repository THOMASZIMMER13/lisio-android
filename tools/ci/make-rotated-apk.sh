#!/usr/bin/env bash
# Makes app/src/androidTest/assets/rotated-key.apk: an empty app whose signing key changed, with
# the history of its keys (scheme v3), as JellyAccess is published. Both keys are thrown away.
# Prints the two SHA-256 to write in ApkReaderTest. Needs ANDROID_HOME and a JDK.
#   Usage: tools/ci/make-rotated-apk.sh <build-tools version> <platform>
set -euo pipefail

# the jar rather than its launcher, whose name differs on Windows
apksigner() { java -jar "$tools/lib/apksigner.jar" "$@"; }

tools="$ANDROID_HOME/build-tools/$1"
platform="$ANDROID_HOME/platforms/$2/android.jar"
out="$(cd "$(dirname "$0")/../.." && pwd)/app/src/androidTest/assets/rotated-key.apk"
work="$(mktemp -d)"
trap 'rm -rf "$work"' EXIT
cd "$work"

cat > AndroidManifest.xml <<'XML'
<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="test.rotatedkey">
    <application android:hasCode="false" />
</manifest>
XML
"$tools/aapt2" link -o plain.apk -I "$platform" --manifest AndroidManifest.xml \
  --min-sdk-version 28 --target-sdk-version 34 --version-code 7 --version-name 7

pass="$(openssl rand -hex 16)"
export pass
for key in old new; do
  keytool -genkeypair -keystore "$key.p12" -storetype PKCS12 -storepass:env pass -alias k \
    -keyalg EC -groupname secp256r1 -validity 36500 -dname "CN=$key test key" 2> /dev/null
done

apksigner rotate --out lineage \
  --old-signer --ks old.p12 --ks-pass env:pass \
  --new-signer --ks new.p12 --ks-pass env:pass
"$tools/zipalign" -f 4 plain.apk aligned.apk
apksigner sign --min-sdk-version 28 --rotation-min-sdk-version 28 --lineage lineage \
  --v4-signing-enabled false --out "$out" \
  --ks old.p12 --ks-pass env:pass \
  --next-signer --ks new.p12 --ks-pass env:pass aligned.apk

apksigner lineage --in "$out" --print-certs | grep 'SHA-256'
apksigner verify -v --print-certs --min-sdk-version 28 "$out" | grep -E 'v3|SHA-256'
