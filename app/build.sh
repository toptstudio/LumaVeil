#!/usr/bin/env bash
# Copyright (c) 2027 Topt Studio. All rights reserved.
# See NOTICE.md for copyright and third-party tool notices.
set -Eeuo pipefail

PROJECT_DIR="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)"
cd "$PROJECT_DIR"
BUILD_DIR="$PROJECT_DIR/.build"
GEN_DIR="$BUILD_DIR/gen"
OBJ_DIR="$BUILD_DIR/obj"
DEX_DIR="$GEN_DIR/dex"
BIN_DIR="$PROJECT_DIR/bin"
TOOLCHAIN_DIR="$PROJECT_DIR/toolchain"
D8_VERSION="${D8_VERSION:-9.5.32}"
D8_JAR="${D8_JAR:-$TOOLCHAIN_DIR/d8.jar}"
ANDROID_API_LEVEL="${ANDROID_API_LEVEL:-37}"
ANDROID_MIN_API_LEVEL="${ANDROID_MIN_API_LEVEL:-19}"
ANDROID_PLATFORM_VERSION="${ANDROID_PLATFORM_VERSION:-37.0}"
ANDROID_BUILD_TOOLS_VERSION="${ANDROID_BUILD_TOOLS_VERSION:-37.0.0}"
APP_VERSION_NAME="${APP_VERSION_NAME:-0.1.0}"
APP_VERSION_CODE="${APP_VERSION_CODE:-1}"
APK_NAME="${APK_NAME:-LumaVeil-Android}"
APK_COMPRESSION_ITERATIONS="${APK_COMPRESSION_ITERATIONS:-15}"
KEYSTORE_PATH="${LUMAVEIL_KEYSTORE_PATH:-$PROJECT_DIR/../debug.keystore}"
KEYSTORE_TYPE="${LUMAVEIL_KEYSTORE_TYPE:-JKS}"
KEYSTORE_PASSWORD="${LUMAVEIL_KEYSTORE_PASSWORD:-android}"
KEY_ALIAS="${LUMAVEIL_KEY_ALIAS:-androiddebugkey}"
KEY_PASSWORD="${LUMAVEIL_KEY_PASSWORD:-$KEYSTORE_PASSWORD}"
SDK_ROOT="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-}}"

fail() {
    printf 'ERROR: %s\n' "$*" >&2
    exit 1
}

need() {
    command -v "$1" >/dev/null 2>&1 || fail "Required command '$1' is missing."
}

for tool in java javac keytool curl zip unzip jar python3; do
    need "$tool"
done

mkdir -p "$TOOLCHAIN_DIR"

if [[ -z "$SDK_ROOT" ]]; then
    for candidate in \
        "$HOME/Android/Sdk" \
        "$HOME/Library/Android/sdk" \
        /opt/android-sdk \
        /usr/lib/android-sdk; do
        if [[ -x "$candidate/build-tools/$ANDROID_BUILD_TOOLS_VERSION/aapt2" ]]; then
            SDK_ROOT="$candidate"
            break
        fi
    done
fi

[[ -n "$SDK_ROOT" ]] || fail "Android SDK Build Tools $ANDROID_BUILD_TOOLS_VERSION are required. Set ANDROID_SDK_ROOT or ANDROID_HOME."

BUILD_TOOLS_DIR="$SDK_ROOT/build-tools/$ANDROID_BUILD_TOOLS_VERSION"
AAPT2="${AAPT2:-$BUILD_TOOLS_DIR/aapt2}"
ZIPALIGN="${ZIPALIGN:-$BUILD_TOOLS_DIR/zipalign}"
APKSIGNER="${APKSIGNER:-$BUILD_TOOLS_DIR/apksigner}"

SDK_ANDROID_JAR="$SDK_ROOT/platforms/android-$ANDROID_PLATFORM_VERSION/android.jar"
if [[ -z "${ANDROID_JAR:-}" && -s "$SDK_ANDROID_JAR" ]]; then
    # Keep the SDK's copy intact and force-refresh the project-local toolchain copy.
    install -m 0644 "$SDK_ANDROID_JAR" "$TOOLCHAIN_DIR/android.jar"
fi
ANDROID_JAR="${ANDROID_JAR:-$TOOLCHAIN_DIR/android.jar}"

for file in "$ANDROID_JAR" "$AAPT2" "$ZIPALIGN" "$APKSIGNER" "$PROJECT_DIR/AndroidManifest.xml"; do
    [[ -s "$file" ]] || fail "Required Android build input is missing: $file"
done

[[ -d "$PROJECT_DIR/src" && -d "$PROJECT_DIR/res" ]] || fail "src/ or res/ directory is missing."
[[ "$APK_NAME" =~ ^[A-Za-z0-9._-]+$ ]] || fail "Invalid APK_NAME."
[[ "$APK_COMPRESSION_ITERATIONS" =~ ^[1-9][0-9]*$ ]] || fail "APK_COMPRESSION_ITERATIONS must be a positive integer."
[[ "$APP_VERSION_CODE" =~ ^[1-9][0-9]*$ ]] || fail "APP_VERSION_CODE must be a positive integer."
(( APP_VERSION_CODE <= 2100000000 )) || fail "APP_VERSION_CODE exceeds Android's allowed maximum."

if [[ ! -s "$KEYSTORE_PATH" ]]; then
    [[ "$KEYSTORE_PATH" == "$PROJECT_DIR/../debug.keystore" ]] || fail "Configured LumaVeil signing keystore is missing: $KEYSTORE_PATH"
    bash "$PROJECT_DIR/gen-debug-key.sh"
fi

D8_VERSION_OUTPUT=""
if [[ -s "$D8_JAR" ]]; then
    D8_VERSION_OUTPUT="$(java -cp "$D8_JAR" com.android.tools.r8.D8 --version 2>&1 || true)"
fi
if [[ "$D8_VERSION_OUTPUT" != *"$D8_VERSION"* ]]; then
    rm -f "$D8_JAR"
fi
if [[ ! -s "$D8_JAR" ]]; then
    D8_URL="https://dl.google.com/dl/android/maven2/com/android/tools/r8/$D8_VERSION/r8-$D8_VERSION.jar"
    printf 'Downloading D8 %s to %s...\n' "$D8_VERSION" "$D8_JAR"
    curl --fail --location --silent --show-error --retry 3 --retry-delay 2 "$D8_URL" -o "$D8_JAR.tmp"
    [[ -s "$D8_JAR.tmp" ]] || fail "D8 download was empty."
    mv -f "$D8_JAR.tmp" "$D8_JAR"
fi

D8_VERSION_OUTPUT="$(java -cp "$D8_JAR" com.android.tools.r8.D8 --version 2>&1)"
[[ "$D8_VERSION_OUTPUT" == *"$D8_VERSION"* ]] || fail "D8 JAR version does not match the pinned version $D8_VERSION."
jar tf "$ANDROID_JAR" >/dev/null

rm -rf "$BUILD_DIR" "$BIN_DIR"
mkdir -p "$GEN_DIR" "$OBJ_DIR" "$DEX_DIR" "$BIN_DIR" "$BUILD_DIR/reports"
printf '[0/6] Minify Java/XML sources and shrink unused resources\n'
python3 "$PROJECT_DIR/minify.py" --app-root "$PROJECT_DIR"

printf '[1/6] Compile Android resources\n'
"$AAPT2" compile --dir "$PROJECT_DIR/res" -o "$GEN_DIR/compiled-res.zip"
"$AAPT2" link -I "$ANDROID_JAR" \
    --manifest "$PROJECT_DIR/AndroidManifest.xml" \
    --java "$GEN_DIR" \
    --min-sdk-version "$ANDROID_MIN_API_LEVEL" \
    --target-sdk-version "$ANDROID_API_LEVEL" \
    --version-code "$APP_VERSION_CODE" \
    --version-name "$APP_VERSION_NAME" \
    -o "$BIN_DIR/resources.apk" \
    "$GEN_DIR/compiled-res.zip"

printf '[2/6] Optimize compiled Android resources\n'
OPTIMIZED_RES_APK="$BIN_DIR/resources-optimized.apk"
"$AAPT2" optimize \
    --enable-compact-entries \
    --enable-sparse-encoding \
    --collapse-resource-names \
    --shorten-resource-paths \
    --deduplicate-entry-values \
    -o "$OPTIMIZED_RES_APK" \
    "$BIN_DIR/resources.apk"
[[ -s "$OPTIMIZED_RES_APK" ]] || fail "AAPT2 resource optimization produced no output."

printf '[3/6] Compile Java sources\n'
mapfile -d '' JAVA_SOURCES < <(find "$PROJECT_DIR/src" "$GEN_DIR" -type f -name '*.java' -print0)
[[ "${#JAVA_SOURCES[@]}" -gt 0 ]] || fail "No Java source files found."
javac -g:none -encoding UTF-8 -source 8 -target 8 -Xlint:-options \
    -classpath "$ANDROID_JAR" -d "$OBJ_DIR" "${JAVA_SOURCES[@]}"

printf '[4/6] Convert bytecode to DEX with D8\n'
mapfile -d '' CLASS_FILES < <(find "$OBJ_DIR" -type f -name '*.class' -print0)
[[ "${#CLASS_FILES[@]}" -gt 0 ]] || fail "Java compilation produced no class files."
java -Xmx1024m -cp "$D8_JAR" com.android.tools.r8.D8 \
    --release --lib "$ANDROID_JAR" --min-api "$ANDROID_MIN_API_LEVEL" \
    --output "$DEX_DIR" "${CLASS_FILES[@]}"

mapfile -t DEX_FILES < <(find "$DEX_DIR" -maxdepth 1 -type f -name 'classes*.dex' -print | sort)
[[ "${#DEX_FILES[@]}" -gt 0 ]] || fail "D8 did not produce DEX output."
python3 "$PROJECT_DIR/verify_dex.py" "${DEX_FILES[@]}"

printf '[5/6] Package and ultra-compress APK\n'
UNSIGNED_APK="$BIN_DIR/$APK_NAME-unsigned.apk"
cp "$OPTIMIZED_RES_APK" "$UNSIGNED_APK"

RESOURCE_TABLE_BACKUP="$BUILD_DIR/resources.arsc"
unzip -p "$UNSIGNED_APK" resources.arsc > "$RESOURCE_TABLE_BACKUP"
[[ -s "$RESOURCE_TABLE_BACKUP" ]] || fail "The compiled resource table is missing."

if command -v advzip >/dev/null 2>&1; then
    printf 'Recompressing resource APK entries with Zopfli (level 4, %s iterations)\n' "$APK_COMPRESSION_ITERATIONS"
    advzip -z -4 -i "$APK_COMPRESSION_ITERATIONS" "$UNSIGNED_APK"
else
    printf 'advzip is unavailable; keeping AAPT2 resource compression.\n'
fi

for dex_file in "${DEX_FILES[@]}"; do
    # Keep DEX uncompressed so Android can map the aligned entry from the APK.
    (cd "$DEX_DIR" && zip -0 -X -q "$UNSIGNED_APK" "$(basename -- "$dex_file")")
done

(
    cd "$BUILD_DIR"
    zip -0 -X -q "$UNSIGNED_APK" "$(basename -- "$RESOURCE_TABLE_BACKUP")"
)

RESOURCE_TABLE_METHOD="$(unzip -lv "$UNSIGNED_APK" | awk '$NF == "resources.arsc" { print $2; found = 1 } END { if (!found) exit 1 }')"
[[ "$RESOURCE_TABLE_METHOD" == "Stored" ]] || fail "resources.arsc must remain uncompressed."

for dex_file in "${DEX_FILES[@]}"; do
    dex_name="$(basename -- "$dex_file")"
    dex_method="$(unzip -lv "$UNSIGNED_APK" | awk -v entry="$dex_name" '$NF == entry { print $2; found = 1 } END { if (!found) exit 1 }')"
    [[ "$dex_method" == "Stored" ]] || fail "$dex_name must remain uncompressed for direct APK mapping."
done

ALIGNED_APK="$BIN_DIR/$APK_NAME-aligned.apk"
"$ZIPALIGN" -f -v 4 "$UNSIGNED_APK" "$ALIGNED_APK" >/dev/null
"$ZIPALIGN" -c -v 4 "$ALIGNED_APK" >/dev/null

printf '[6/6] Sign and verify APK\n'
SIGNED_APK="$BIN_DIR/$APK_NAME.apk"
"$APKSIGNER" sign \
    --v1-signing-enabled true \
    --v2-signing-enabled true \
    --v3-signing-enabled true \
    --v4-signing-enabled false \
    --ks "$KEYSTORE_PATH" \
    --ks-type "$KEYSTORE_TYPE" \
    --ks-pass "pass:$KEYSTORE_PASSWORD" \
    --key-pass "pass:$KEY_PASSWORD" \
    --ks-key-alias "$KEY_ALIAS" \
    --out "$SIGNED_APK" \
    "$ALIGNED_APK"
SIGNATURE_REPORT="$("$APKSIGNER" verify --verbose --print-certs "$SIGNED_APK")"
grep -Fq "Verified using v1 scheme (JAR signing): true" <<< "$SIGNATURE_REPORT" || fail "APK Signature Scheme v1 verification failed."
grep -Fq "Verified using v2 scheme (APK Signature Scheme v2): true" <<< "$SIGNATURE_REPORT" || fail "APK Signature Scheme v2 verification failed."
grep -Fq "Verified using v3 scheme (APK Signature Scheme v3): true" <<< "$SIGNATURE_REPORT" || fail "APK Signature Scheme v3 verification failed."
BADGING="$("$AAPT2" dump badging "$SIGNED_APK")"
grep -Fq "package: name='com.luma.veil'" <<< "$BADGING" || fail "Unexpected APK application ID."
grep -Fq "versionCode='$APP_VERSION_CODE' versionName='$APP_VERSION_NAME'" <<< "$BADGING" || fail "APK version metadata does not match the build inputs."
grep -Eq "(minSdkVersion|sdkVersion):'$ANDROID_MIN_API_LEVEL'" <<< "$BADGING" || fail "APK minimum SDK is not API $ANDROID_MIN_API_LEVEL."
grep -Fq "targetSdkVersion:'$ANDROID_API_LEVEL'" <<< "$BADGING" || fail "APK target SDK does not match the build input."
unzip -t "$SIGNED_APK" >/dev/null
unzip -Z1 "$SIGNED_APK" | grep -Eq '^classes[0-9]*[.]dex$' || fail "Signed APK contains no DEX file."

printf '\nBUILD SUCCESS\nSigned APK: %s\n' "$SIGNED_APK"
printf 'APK size: %s bytes\n' "$(stat -c '%s' "$SIGNED_APK")"
