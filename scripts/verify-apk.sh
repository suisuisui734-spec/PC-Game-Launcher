#!/usr/bin/env bash
set -euo pipefail
APK="${1:-app/build/outputs/apk/debug/app-debug.apk}"
: "${ANDROID_SDK_ROOT:?ANDROID_SDK_ROOT must be set}"
APKSIGNER="${ANDROID_SDK_ROOT}/build-tools/35.0.0/apksigner"
test -s "$APK"
unzip -t "$APK" >/dev/null
"$APKSIGNER" verify --verbose "$APK"
unzip -l "$APK" | grep -q 'lib/arm64-v8a/'
sha256sum "$APK"
echo "APK archive, debug signature and arm64-v8a entry verified."
echo "This does not verify runtime payload presence or physical-device compatibility."
