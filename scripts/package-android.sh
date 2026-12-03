#!/usr/bin/env bash
set -euo pipefail

if [[ $# != 2 || ! $1 =~ ^[0-9][A-Za-z0-9._+-]*$ || ! $2 =~ ^[1-9][0-9]{0,9}$ ]] || (( $2 > 2100000000 )); then
  echo 'Usage: scripts/package-android.sh VERSION_NAME VERSION_CODE (1..2100000000)' >&2
  exit 2
fi
version=$1
code=$2
: "${RELAY_ANDROID_KEYSTORE:?Set to an existing release keystore}"
: "${RELAY_ANDROID_KEY_ALIAS:?Set to the signing key alias}"
: "${RELAY_ANDROID_STORE_PASSWORD:?Set from your secret manager}"
export RELAY_ANDROID_KEY_PASSWORD=${RELAY_ANDROID_KEY_PASSWORD:-$RELAY_ANDROID_STORE_PASSWORD}
[[ -f $RELAY_ANDROID_KEYSTORE ]] || { echo 'Signing keystore not found' >&2; exit 1; }
case "$RELAY_ANDROID_KEYSTORE" in /*) store=$RELAY_ANDROID_KEYSTORE;; *) store=$PWD/$RELAY_ANDROID_KEYSTORE;; esac
sdk=${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}
: "${sdk:?Set ANDROID_HOME to the Android SDK}"
tools=$sdk/build-tools/36.0.0
for tool in apksigner aapt2; do
  [[ -x $tools/$tool ]] || { echo "Install Android SDK build-tools;36.0.0 (missing $tools/$tool)" >&2; exit 1; }
done
root=$(cd "$(dirname "$0")/.." && pwd)
cd "$root"
# The build only sees public version metadata. Sign the resulting aligned APK afresh,
# so cached builds never substitute a debugging key or a previous operator's signature.
env -u RELAY_ANDROID_STORE_PASSWORD -u RELAY_ANDROID_KEY_PASSWORD elide build --no-env \
  -fANDROID_VERSION_NAME="$version" -fANDROID_VERSION_CODE="$code" android:release
unsigned=android/.dev/artifacts/release.apk
mkdir -p dist
stage=$(mktemp -d dist/.android-XXXXXXXX)
trap 'rm -rf "$stage"' EXIT
apk=relay-android-$version-$code.apk
"$tools/apksigner" sign --ks "$store" --ks-key-alias "$RELAY_ANDROID_KEY_ALIAS" \
  --ks-pass env:RELAY_ANDROID_STORE_PASSWORD --key-pass env:RELAY_ANDROID_KEY_PASSWORD \
  --v4-signing-enabled false --out "$stage/$apk" "$unsigned"
badging=$("$tools/aapt2" dump badging "$stage/$apk")
if [[ $badging != "package: name='dev.elide.relay.app' versionCode='$code' versionName='$version' "* || $badging == *$'\napplication-debuggable'* ]]; then
  echo 'Refusing to distribute: APK has unexpected package, version or debug metadata' >&2
  exit 1
fi
"$tools/apksigner" verify --verbose --print-certs "$stage/$apk"
mv -f "$stage/$apk" "dist/$apk"
printf 'Packaged %s\n' "dist/$apk"
