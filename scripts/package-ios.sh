#!/bin/bash
set -euo pipefail

root=$(cd "$(dirname "$0")/.." && pwd)
cd "$root"
dist="$root/dist"
mode=${1:-simulator}
case "$mode" in
  simulator|device-check|device) ;;
  *) echo 'Usage: package-ios.sh [simulator|device-check|device]' >&2; exit 2 ;;
esac
if [[ "$mode" = device ]]; then
  : "${RELAY_IOS_TEAM:?Apple Developer team ID}" "${RELAY_IOS_PROFILE:?Installed profile name or UUID}" \
    "${RELAY_IOS_IDENTITY:?Signing identity}" "${RELAY_IOS_BUNDLE_ID:?Provisioned app ID}" \
    "${RELAY_IOS_BUILD:?Build number}" "${RELAY_IOS_VERSION:?Marketing version}"
  method=${RELAY_IOS_METHOD:-release-testing}
  case "$method" in
    release-testing|app-store-connect) ;;
    *) echo 'Choose release-testing or app-store-connect.' >&2; exit 2 ;;
  esac
fi

elide build ios:app
mkdir -p "$dist"
stage=$(mktemp -d "$dist/.ios.XXXXXXXX")
trap 'rm -rf "$stage"' EXIT
if [[ "$mode" = simulator ]]; then
  app="$stage/Relay.app"
  ditto ios/.dev/artifacts/app.app "$app"
  codesign --verify --deep --strict "$app"
  ditto -c -k --norsrc --keepParent "$app" "$stage/app.zip"
  mv -f "$stage/app.zip" "$dist/relay-ios-simulator-arm64.zip"
  echo "$dist/relay-ios-simulator-arm64.zip"
  exit
fi

# Elide supplies the compiler graph, but cannot target a phone itself. Recompile
# both Kotlin modules (including cinterop klibs) before linking Swift for iphoneos.
mkdir "$stage/framework"
python3 scripts/package-ios-framework.py "$stage/framework"
args=(-project ios/Relay.xcodeproj -scheme Relay -configuration Release
      -destination 'generic/platform=iOS' -derivedDataPath "$stage/derived"
      "RELAY_FRAMEWORK_DIR=$stage/framework")
archive="$stage/Relay.xcarchive"
if [[ "$mode" = device-check ]]; then
  args+=(CODE_SIGNING_ALLOWED=NO)
else
  args+=("DEVELOPMENT_TEAM=$RELAY_IOS_TEAM" "PRODUCT_BUNDLE_IDENTIFIER=$RELAY_IOS_BUNDLE_ID"
         "CODE_SIGN_IDENTITY=$RELAY_IOS_IDENTITY" "PROVISIONING_PROFILE_SPECIFIER=$RELAY_IOS_PROFILE"
         "MARKETING_VERSION=$RELAY_IOS_VERSION" "CURRENT_PROJECT_VERSION=$RELAY_IOS_BUILD")
fi
xcodebuild "${args[@]}" -archivePath "$archive" archive
app="$archive/Products/Applications/Relay.app"
for executable in "$app/Relay" "$app/Frameworks/RelayKit.framework/RelayKit"; do
  xcrun vtool -show-build "$executable" | grep -Eq 'platform IOS$'
done
if [[ "$mode" = device-check ]]; then
  echo 'Built and verified an unsigned iPhoneOS archive; no installable IPA was produced.'
  exit
fi
python3 - "$stage/ExportOptions.plist" "$method" <<'PY'
import os
import plistlib
import sys
e = os.environ
with open(sys.argv[1], 'wb') as f:
    plistlib.dump({
        'method': sys.argv[2], 'destination': 'export', 'signingStyle': 'manual',
        'teamID': e['RELAY_IOS_TEAM'], 'signingCertificate': e['RELAY_IOS_IDENTITY'],
        'provisioningProfiles': {e['RELAY_IOS_BUNDLE_ID']: e['RELAY_IOS_PROFILE']},
        'manageAppVersionAndBuildNumber': False,
    }, f)
PY
xcodebuild -exportArchive -archivePath "$archive" -exportPath "$stage/export" \
  -exportOptionsPlist "$stage/ExportOptions.plist"
ipas=("$stage/export/"*.ipa)
[[ ${#ipas[@]} = 1 && -f "${ipas[0]}" ]]
ditto -x -k "${ipas[0]}" "$stage/verify"
signed=("$stage/verify/Payload/"*.app)
[[ ${#signed[@]} = 1 && -f "${signed[0]}/embedded.mobileprovision" ]]
codesign --verify --deep --strict "${signed[0]}"
mv -f "${ipas[0]}" "$dist/relay-iphone.ipa"
echo "$dist/relay-iphone.ipa"
