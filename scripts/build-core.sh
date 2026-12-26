#!/usr/bin/env bash
# Build the Blood core as an Android shared library and drop it into jniLibs.
#
# Blood's Android target is aarch64-unknown-linux-android28, which is why the app's
# minSdk is 28. Needs: blood on PATH, Clang 16+, and the Android NDK
# (ANDROID_NDK_HOME, or ANDROID_HOME/ndk/<version>).
set -euo pipefail
cd "$(dirname "$0")/.."

OUT="android/app/src/main/jniLibs/arm64-v8a"
mkdir -p "$OUT"

export ANDROID_NDK_HOME="${ANDROID_NDK_HOME:-${ANDROID_HOME:-$HOME/Android/Sdk}/ndk/27.2.12479018}"
echo "==> NDK: $ANDROID_NDK_HOME"

echo "==> blood build (android-arm64, cdylib)"
pushd core >/dev/null
blood build rrf_core --emit cdylib --target android-arm64 -o "../$OUT/librrf_core.so"
popd >/dev/null

echo "==> exported JNI symbols:"
nm -D --defined-only "$OUT/librrf_core.so" | grep Java_ || {
  echo "no Java_ symbols in the .so" >&2
  exit 1
}
for symbol in Java_com_ferris_browser_core_RrfCore_dispatch Java_com_ferris_browser_core_RrfCore_versionText; do
  nm -D --defined-only "$OUT/librrf_core.so" | grep -q "$symbol" || {
    echo "missing symbol: $symbol" >&2
    exit 1
  }
done
ls -lh "$OUT/librrf_core.so"
