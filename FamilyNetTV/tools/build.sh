#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
SDK="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-}}"
ANDROID_JAR="${ANDROID_JAR:-$SDK/platforms/android-35/android.jar}"
BUILD_TOOLS="${BUILD_TOOLS:-$SDK/build-tools/35.0.0}"
VERSION_CODE="${VERSION_CODE:-1}"
VERSION_NAME="${VERSION_NAME:-0.4.0}"
OUT="${OUT_DIR:-$PWD/build}"
case "$OUT" in ""|"/"|"$PWD") echo 'Unsafe OUT_DIR';exit 1;;esac
mkdir -p "$OUT" "$OUT/classes" "$OUT/dex" "$OUT/gen" deps
rm -rf "$OUT/classes" "$OUT/dex" "$OUT/gen"; mkdir -p "$OUT/classes" "$OUT/dex" "$OUT/gen"
fetch() { local url="$1" out="$2" expected="$3"; if [[ ! -f "$out" ]];then curl --fail --silent --show-error --location "$url" -o "$out";fi; echo "$expected  $out" | sha256sum -c -; }
fetch https://repo.maven.apache.org/maven2/org/java-websocket/Java-WebSocket/1.5.7/Java-WebSocket-1.5.7.jar deps/Java-WebSocket.jar 28d8392a882660e636603c0a72d3e1ed5da1993210214645754e93655c0d806a
fetch https://repo.maven.apache.org/maven2/org/slf4j/slf4j-api/2.0.13/slf4j-api-2.0.13.jar deps/slf4j-api.jar e7c2a48e8515ba1f49fa637d57b4e2f590b3f5bd97407ac699c3aa5efb1204a9
fetch https://repo.maven.apache.org/maven2/com/google/zxing/core/3.5.3/core-3.5.3.jar deps/zxing.jar 8d8064c1636fdaef7189dd9055c7d59950a8940a12f2293956446ec3c109fd82
"$BUILD_TOOLS/aapt2" compile --dir app/src/main/res -o "$OUT/res.zip"
"$BUILD_TOOLS/aapt2" link -I "$ANDROID_JAR" --manifest app/src/main/AndroidManifest.xml --java "$OUT/gen" \
    --min-sdk-version 26 --target-sdk-version 32 --version-code "$VERSION_CODE" --version-name "$VERSION_NAME" \
    -o "$OUT/resources.apk" "$OUT/res.zip"
find app/src/main/java "$OUT/gen" -name '*.java' -print > "$OUT/sources.txt"
CP="deps/Java-WebSocket.jar:deps/slf4j-api.jar:deps/zxing.jar"
if command -v javac >/dev/null 2>&1;then
  javac -encoding UTF-8 -source 8 -target 8 -bootclasspath "$ANDROID_JAR:$BUILD_TOOLS/core-lambda-stubs.jar" -classpath "$CP" -d "$OUT/classes" @"$OUT/sources.txt"
elif [[ -n "${ECJ_JAR:-}" && -f "$ECJ_JAR" ]];then
  java -jar "$ECJ_JAR" -1.8 -encoding UTF-8 -bootclasspath "$ANDROID_JAR:$BUILD_TOOLS/core-lambda-stubs.jar" -classpath "$CP" -d "$OUT/classes" @"$OUT/sources.txt"
else echo 'Need JDK javac or ECJ_JAR';exit 1;fi
(cd "$OUT/classes"; find . -name '*.class' -print > "$OUT/classes.txt")
# D8 accepts a zip archive of .class files.
(cd "$OUT/classes"; zip -q -r "$OUT/compiled.jar" .)
"$BUILD_TOOLS/d8" --min-api 26 --lib "$ANDROID_JAR" --output "$OUT/dex" "$OUT/compiled.jar" deps/Java-WebSocket.jar deps/slf4j-api.jar deps/zxing.jar
cp "$OUT/resources.apk" "$OUT/unaligned.apk"
(cd "$OUT/dex"; zip -q -0 "$OUT/unaligned.apk" classes*.dex)
"$BUILD_TOOLS/zipalign" -f -p 4 "$OUT/unaligned.apk" "$OUT/unsigned.apk"
if [[ -n "${SIGNING_KEYSTORE:-}" ]];then
  : "${SIGNING_PASSWORD:?Set SIGNING_PASSWORD}"
  "$BUILD_TOOLS/apksigner" sign --ks "$SIGNING_KEYSTORE" --ks-key-alias "${SIGNING_ALIAS:-familynet-tv}" --ks-pass env:SIGNING_PASSWORD --key-pass env:SIGNING_PASSWORD --out "$OUT/FamilyNet-TV.apk" "$OUT/unsigned.apk"
  "$BUILD_TOOLS/apksigner" verify --verbose --print-certs "$OUT/FamilyNet-TV.apk"
  ls -lh "$OUT/FamilyNet-TV.apk"
else ls -lh "$OUT/unsigned.apk";echo 'Unsigned APK (signing key is required for installation and upgrades).';fi
