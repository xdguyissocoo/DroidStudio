#!/bin/sh
# Build DroidStudio into a signed, installable APK (no Gradle required).
set -eu

ROOT="$(cd "$(dirname "$0")" && pwd)"
AJAR="$ROOT/libs/android.jar"
BUILD="$ROOT/build"

rm -rf "$BUILD"
mkdir -p "$BUILD/gen" "$BUILD/classes" "$BUILD/dex"

echo "1/6 compile resources"
aapt2 compile --dir "$ROOT/res" -o "$BUILD/res.zip"
echo "2/6 link base.apk"
aapt2 link \
  --manifest "$ROOT/AndroidManifest.xml" \
  -I "$AJAR" \
  --java "$BUILD/gen" \
  --min-sdk-version 24 \
  --target-sdk-version 33 \
  -A "$ROOT/assets" \
  -o "$BUILD/base.apk" \
  "$BUILD/res.zip"

echo "3/6 compile java"
find "$ROOT/src" "$BUILD/gen" -name '*.java' > "$BUILD/sources.txt"
javac -source 8 -target 8 -encoding UTF-8 \
  -bootclasspath "$AJAR" \
  -classpath "$AJAR" \
  -d "$BUILD/classes" @"$BUILD/sources.txt"

echo "4/6 dex"
find "$BUILD/classes" -name '*.class' > "$BUILD/classes.txt"
d8 --lib "$AJAR" --min-api 24 --output "$BUILD/dex" @"$BUILD/classes.txt"

(cd "$BUILD/dex" && zip -q -X "$BUILD/base.apk" classes.dex)
if [ -d "$ROOT/lib/arm64-v8a" ]; then
  (cd "$ROOT/lib" && zip -q -r -X "$BUILD/base.apk" arm64-v8a)
fi

echo "5/6 sign"
mkdir -p "$ROOT/keystore"
if [ ! -f "$ROOT/keystore/droidstudio.jks" ]; then
  keytool -genkeypair \
    -keystore "$ROOT/keystore/droidstudio.jks" -storepass droidstudio -keypass droidstudio \
    -alias droidstudio -keyalg RSA -keysize 2048 -validity 10000 \
    -dname "CN=DroidStudio" -noprompt >/dev/null 2>&1
fi

apksigner sign \
  --ks "$ROOT/keystore/droidstudio.jks" --ks-pass pass:droidstudio --key-pass pass:droidstudio \
  --out "$ROOT/DroidStudio.apk" "$BUILD/base.apk"

echo "6/6 done"
apksigner verify --print-certs "$ROOT/DroidStudio.apk" | head -5
aapt2 dump badging "$ROOT/DroidStudio.apk" | head -5
ls -lh "$ROOT/DroidStudio.apk"
