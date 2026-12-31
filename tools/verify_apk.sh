#!/usr/bin/env bash
# بررسی کامل APK: امضا (v2)، badging، مجوزها و اسکن dex (ارجاع آویزان داخلی + API > 27)
# استفاده:
#   JAVA_HOME=/path/to/jdk17 ANDROID_JAR=/path/to/android-27/android.jar tools/verify_apk.sh build/iran-nav-v1.0.0.apk
set -euo pipefail
APK="${1:-build/iran-nav-v1.0.0.apk}"
SDK="${ANDROID_SDK_ROOT:-/workspace/tmp/toolchain/sdk}"
BT="$SDK/build-tools/35.0.0"
ANDROID_JAR="${ANDROID_JAR:-/workspace/tmp/android27/android.jar}"

echo "== apksigner verify =="
"$BT/apksigner" verify --verbose --print-certs "$APK"

echo "== aapt2 dump badging =="
"$BT/aapt2" dump badging "$APK" | head -14

echo "== aapt2 dump permissions =="
"$BT/aapt2" dump permissions "$APK"

echo "== dex scan (dangling internal + API<=27) =="
python3 "$(dirname "$0")/scan_dex.py" --apk "$APK" --dexdump "$BT/dexdump" --android-jar "$ANDROID_JAR"
