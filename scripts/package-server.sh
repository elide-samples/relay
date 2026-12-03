#!/bin/sh
set -eu

root=$(CDPATH='' cd -P "$(dirname "$0")/.." && pwd)
cd "$root"
case "$(uname -s)-$(uname -m)" in
  Darwin-arm64) platform=macos-arm64 ;;
  Linux-x86_64)
    getconf GNU_LIBC_VERSION >/dev/null || { echo 'GNU libc required.' >&2; exit 1; }
    platform=linux-x86_64
    ;;
  *) echo 'Build natively on Apple silicon macOS or x86-64 GNU/Linux.' >&2; exit 1 ;;
esac

: "${JAVA_HOME:?Set JAVA_HOME to GraalVM for JDK 25 with native-image.}"
compiler="$JAVA_HOME/bin/native-image"

version=$(elide --no-env --no-properties project export --format=json | jq -er .version)
case "$version" in ''|*[!A-Za-z0-9._-]*) echo 'Invalid workspace version.' >&2; exit 1 ;; esac
elide --no-env --no-properties build server:relay

mkdir -p dist
work=$(mktemp -d "$root/dist/.package-server.XXXXXX")
trap 'rm -rf "$work"' EXIT
trap 'exit 1' HUP INT TERM
app="$work/relay-server"
mkdir -p "$app/bin" "$app/libexec"
mkdir "$app/licenses"
cp LICENSE-APACHE LICENSE-MIT NOTICE web/src/assets/fonts/OFL-*.txt "$app/licenses/"
install -m 755 server/packaging/relay "$app/bin/relay"
"$compiler" --enable-native-access=ALL-UNNAMED \
  -H:+UnlockExperimentalVMOptions -H:+EnableFallbackCompilation -H:+ForeignAPISupport -H:+SharedArenaSupport -H:-UnlockExperimentalVMOptions \
  --exclude-config '.*netty-codec-http2?-[^/]*\.jar' '.*native-image\.properties' \
  -cp "$root/server/.dev/artifacts/install/relay/lib/*" \
  -o "$app/libexec/relay" dev.elide.relay.server.MainKt

archive="relay-server-$version-$platform.tar.gz"
COPYFILE_DISABLE=1 tar -C "$work" -czf "$work/$archive" relay-server
mv "$work/$archive" "dist/$archive"
printf '%s\n' "dist/$archive"
