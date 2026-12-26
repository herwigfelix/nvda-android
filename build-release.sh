#!/usr/bin/env bash
# Builds Talking Eye NVDA: unit tests, then a signed release APK in releases/.
#
# Everything large (Gradle's cache, the downloaded dependencies, the intermediate files) can live
# on another disk. Set NVDA_BUILD_ROOT to a folder there:
#
#   NVDA_BUILD_ROOT=/Volumes/platte/nvda-android-build ./build-release.sh
#
# Without it, Gradle's usual folders are used.
#
# Options: --debug builds the debug APK instead, --no-tests skips the unit tests.
set -euo pipefail
cd "$(dirname "$0")"

variant=Release
tests=1
for arg in "$@"; do
  case "$arg" in
    --debug) variant=Debug ;;
    --no-tests) tests=0 ;;
    *) echo "Unknown option: $arg" >&2; exit 2 ;;
  esac
done

if [ -n "${NVDA_BUILD_ROOT:-}" ]; then
  # Never create the folder on a mount point whose disk is missing: that would fill this disk.
  if [ ! -d "$(dirname "$NVDA_BUILD_ROOT")" ] || { [[ "$NVDA_BUILD_ROOT" == /Volumes/* ]] &&
    ! mount | grep -qF " on /$(echo "$NVDA_BUILD_ROOT" | cut -d/ -f2-3) "; }; then
    echo "NVDA_BUILD_ROOT is on a disk that is not connected: $NVDA_BUILD_ROOT" >&2
    exit 1
  fi
  mkdir -p "$NVDA_BUILD_ROOT"
  export NVDA_BUILD_ROOT
  export GRADLE_USER_HOME="$NVDA_BUILD_ROOT/gradle-home"
fi

if [ -z "${ANDROID_HOME:-}" ] && [ -d "$HOME/Library/Android/sdk" ]; then
  export ANDROID_HOME="$HOME/Library/Android/sdk"
fi

if [ "$variant" = Release ] && [ ! -f release.properties ]; then
  echo "release.properties is missing: a release APK without a signature cannot be installed." >&2
  echo "It needs storeFile, storePassword, keyAlias and keyPassword." >&2
  exit 1
fi

tasks=()
[ "$tests" = 1 ] && tasks+=(":app:testDebugUnitTest")
tasks+=(":app:assemble$variant")
./gradlew --console=plain "${tasks[@]}"

lower=$(echo "$variant" | tr '[:upper:]' '[:lower:]')
output="${NVDA_BUILD_ROOT:+$NVDA_BUILD_ROOT/build/}"
output="${output:-}app"
[ -n "${NVDA_BUILD_ROOT:-}" ] || output="app/build"
apk="$output/outputs/apk/$lower/app-$lower.apk"
version=$(sed -n 's/^ *versionName = "\(.*\)".*/\1/p' app/build.gradle.kts)
mkdir -p releases
target="releases/nvda-android-$version$([ "$variant" = Debug ] && echo -debug || true).apk"
cp "$apk" "$target"
shasum -a 256 "$target"
