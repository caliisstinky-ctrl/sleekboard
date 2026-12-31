#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
export JAVA_HOME="${JAVA_HOME:-$(dirname "$(dirname "$(readlink -f "$(command -v javac)")")")}"
export PATH="$JAVA_HOME/bin:$PATH"
SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/Android/Sdk}}"; BT="$SDK/build-tools/34.0.0"; ANDROID_JAR="$SDK/platforms/android-34/android.jar"
OUT="app/build/manual"; APK_DIR="app/build/outputs/apk/debug"
rm -rf "$OUT/classes" "$OUT/dex"
mkdir -p "$OUT/compiled" "$OUT/gen" "$OUT/classes" "$OUT/dex" "$APK_DIR"
"$BT/aapt2" compile --dir app/src/main/res -o "$OUT/compiled/res.zip"
sed -e 's|<manifest |<manifest package="com.sleekkeyboard.app" |' -e 's|<application|<application android:debuggable="true"|' app/src/main/AndroidManifest.xml > "$OUT/AndroidManifest.xml"
"$BT/aapt2" link -o "$OUT/unsigned.apk" -I "$ANDROID_JAR" --manifest "$OUT/AndroidManifest.xml" --java "$OUT/gen" --min-sdk-version 26 --target-sdk-version 34 --version-code 25 --version-name 0.17.2 "$OUT/compiled/res.zip"
find app/src/main/java "$OUT/gen" -name '*.java' > "$OUT/sources.txt"
"$JAVA_HOME/bin/javac" -encoding UTF-8 -source 8 -target 8 -cp "$ANDROID_JAR" -d "$OUT/classes" @"$OUT/sources.txt"
"$BT/d8" --lib "$ANDROID_JAR" --min-api 26 --output "$OUT/dex" $(find "$OUT/classes" -name '*.class')
cp "$OUT/unsigned.apk" "$OUT/with-dex.apk"; (cd "$OUT/dex" && zip -q ../with-dex.apk classes.dex)
"$BT/zipalign" -f -p 4 "$OUT/with-dex.apk" "$OUT/aligned.apk"
KEYSTORE="$HOME/.android/debug.keystore"
mkdir -p "$HOME/.android"
[ -f "$KEYSTORE" ] || keytool -genkeypair -keystore "$KEYSTORE" -alias androiddebugkey -keyalg RSA -keysize 2048 -validity 10000 -storepass android -keypass android -dname "CN=Android Debug,O=Cali,C=US"
"$BT/apksigner" sign --ks "$KEYSTORE" --ks-pass pass:android --key-pass pass:android --out "$APK_DIR/app-debug.apk" "$OUT/aligned.apk"
"$BT/apksigner" verify --verbose "$APK_DIR/app-debug.apk"
ls -lh "$APK_DIR/app-debug.apk"; sha256sum "$APK_DIR/app-debug.apk"
