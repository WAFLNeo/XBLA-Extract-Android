#!/usr/bin/env bash
# Builds dist/XBLA-Extract.apk with the Android SDK build tools (no Gradle required).
set -euo pipefail
cd "$(dirname "$0")"

SDK="${ANDROID_HOME:-/opt/android-sdk}"
BUILD_TOOLS="$SDK/build-tools/35.0.0"
PLATFORM="$SDK/platforms/android-35/android.jar"
OUT="$PWD/build/apk"
MIN_SDK=24
TARGET_SDK=34
KEYSTORE="$PWD/build/xbla-release.keystore"
KS_PASS="xblaextract"

if [ ! -x "$BUILD_TOOLS/aapt2" ]; then
    echo "Android build tools not found in $BUILD_TOOLS" >&2
    exit 1
fi

rm -rf "$OUT"
mkdir -p "$OUT/compiled" "$OUT/gen" "$OUT/classes" "$OUT/dex" dist

echo "[1/7] compiling resources"
"$BUILD_TOOLS/aapt2" compile --dir app/res -o "$OUT/compiled/res.zip"

echo "[2/7] linking resources and manifest"
"$BUILD_TOOLS/aapt2" link \
    -o "$OUT/base.apk" \
    -I "$PLATFORM" \
    --manifest app/AndroidManifest.xml \
    --java "$OUT/gen" \
    --min-sdk-version $MIN_SDK \
    --target-sdk-version $TARGET_SDK \
    --version-code 1 \
    --version-name 1.0 \
    "$OUT/compiled/res.zip"

echo "[3/7] compiling java"
javac -encoding UTF-8 --release 17 -Xlint:-options -Xlint:-deprecation -nowarn \
    -classpath "$PLATFORM" \
    -d "$OUT/classes" \
    $(find app/src "$OUT/gen" -name '*.java')

echo "[4/7] dexing"
"$BUILD_TOOLS/d8" --release --min-api $MIN_SDK --lib "$PLATFORM" \
    --output "$OUT/dex" \
    $(find "$OUT/classes" -name '*.class')

echo "[5/7] packaging"
cp "$OUT/base.apk" "$OUT/unsigned.apk"
(cd "$OUT/dex" && zip -q -X "$OUT/unsigned.apk" classes.dex)
"$BUILD_TOOLS/zipalign" -f -p 4 "$OUT/unsigned.apk" "$OUT/aligned.apk"

if [ ! -f "$KEYSTORE" ]; then
    echo "[6/7] creating signing key"
    keytool -genkeypair -keystore "$KEYSTORE" -alias xbla -keyalg RSA -keysize 2048 \
        -validity 10000 -storepass "$KS_PASS" -keypass "$KS_PASS" \
        -dname "CN=XBLA Extract, O=OpenHands, C=US" >/dev/null
else
    echo "[6/7] reusing signing key"
fi

echo "[7/7] signing"
"$BUILD_TOOLS/apksigner" sign \
    --ks "$KEYSTORE" --ks-pass "pass:$KS_PASS" --key-pass "pass:$KS_PASS" \
    --min-sdk-version $MIN_SDK \
    --out "dist/XBLA-Extract.apk" "$OUT/aligned.apk"

"$BUILD_TOOLS/apksigner" verify --min-sdk-version $MIN_SDK "dist/XBLA-Extract.apk"
echo
"$BUILD_TOOLS/aapt2" dump badging "dist/XBLA-Extract.apk" | head -6
ls -lh "dist/XBLA-Extract.apk"
