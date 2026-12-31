#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
export JAVA_HOME="${JAVA_HOME:-$HOME/workspace/jdk/current}"
export PATH="$JAVA_HOME/bin:$PATH"
SDK="${ANDROID_HOME:-$HOME/workspace/android-sdk}"; BT="$SDK/build-tools/34.0.0"; ANDROID_JAR="$SDK/platforms/android-34/android.jar"
OUT="app/build/manual"; APK_DIR="app/build/outputs/apk/debug"
rm -rf "$OUT/classes" "$OUT/dex"
mkdir -p "$OUT/compiled" "$OUT/gen" "$OUT/classes" "$OUT/dex" "$APK_DIR"
"$BT/aapt2" compile --dir app/src/main/res -o "$OUT/compiled/res.zip"
sed -e 's|<manifest |<manifest package="com.sleekkeyboard.app" |' -e 's|<application|<application android:debuggable="true"|' app/src/main/AndroidManifest.xml > "$OUT/AndroidManifest.xml"
"$BT/aapt2" link -o "$OUT/unsigned.apk" -I "$ANDROID_JAR" --manifest "$OUT/AndroidManifest.xml" --java "$OUT/gen" --min-sdk-version 26 --target-sdk-version 34 --version-code 34 --version-name 0.18.8 -A app/src/main/assets "$OUT/compiled/res.zip"
find app/src/main/java "$OUT/gen" -name '*.java' > "$OUT/sources.txt"
"$JAVA_HOME/bin/javac" -encoding UTF-8 -source 8 -target 8 -cp "$ANDROID_JAR" -d "$OUT/classes" @"$OUT/sources.txt"
"$BT/d8" --lib "$ANDROID_JAR" --min-api 26 --output "$OUT/dex" $(find "$OUT/classes" -name '*.class')
cp "$OUT/unsigned.apk" "$OUT/with-dex.apk"; (cd "$OUT/dex" && zip -q ../with-dex.apk classes.dex)
"$BT/zipalign" -f -p 4 "$OUT/with-dex.apk" "$OUT/aligned.apk"
KEYSTORE="$HOME/.android/debug.keystore"
"$BT/apksigner" sign --ks "$KEYSTORE" --ks-pass pass:android --key-pass pass:android --out "$APK_DIR/app-debug.apk" "$OUT/aligned.apk"
"$BT/apksigner" verify --verbose "$APK_DIR/app-debug.apk"
cp "$APK_DIR/app-debug.apk" "$HOME/workspace/your_files/sleekboard-v0.18.8.apk"
ls -lh "$HOME/workspace/your_files/sleekboard-v0.18.8.apk"; sha256sum "$HOME/workspace/your_files/sleekboard-v0.18.8.apk"
