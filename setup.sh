#!/usr/bin/env bash
# Generic setup + build for this repo. Credit: Cali.
# Usage: ./setup.sh [--check]   (--check = verify toolchain only, no build)
set -euo pipefail
cd "$(dirname "$0")"

fail=0
note() { printf '%s\n' "$*"; }
err() { printf 'ERROR: %s\n' "$*" >&2; fail=1; }

# --- JDK 17+ ---
if [ -n "${JAVA_HOME:-}" ] && [ -x "$JAVA_HOME/bin/javac" ]; then
  JAVAC="$JAVA_HOME/bin/javac"
elif command -v javac >/dev/null 2>&1; then
  JAVAC="$(command -v javac)"
  JAVA_HOME="$(dirname "$(dirname "$(readlink -f "$JAVAC")")")"
  export JAVA_HOME
else
  err "JDK not found. Install JDK 17+ and set JAVA_HOME (e.g. export JAVA_HOME=/path/to/jdk-17)."
  JAVAC=""
fi
if [ -n "$JAVAC" ]; then
  ver="$("$JAVAC" -version 2>&1 | head -n1)"
  note "javac: $ver ($JAVAC)"
  major="$(printf '%s' "$ver" | sed -E 's/.*javac[[:space:]]+([0-9]+).*/\1/')"
  case "$major" in ''|*[!0-9]*) note "warning: could not parse JDK version" ;;
    *) [ "$major" -ge 17 ] || err "JDK 17+ required, found major version $major" ;; esac
fi
command -v zip >/dev/null 2>&1 || err "zip not found (needed by the manual aapt2/d8 pipeline)."

# --- Android SDK (platform 34 + build-tools 34.0.0) ---
SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/Android/Sdk}}"
export ANDROID_HOME="$SDK"
note "Android SDK: $SDK"
[ -f "$SDK/platforms/android-34/android.jar" ] || err "Missing $SDK/platforms/android-34/android.jar — install platform android-34 (sdkmanager \"platforms;android-34\") or set ANDROID_HOME."
[ -x "$SDK/build-tools/34.0.0/aapt2" ] || err "Missing $SDK/build-tools/34.0.0/aapt2 — install build-tools 34.0.0 (sdkmanager \"build-tools;34.0.0\") or set ANDROID_HOME."

if [ "$fail" -ne 0 ]; then
  note "Fix the above, then re-run ./setup.sh"
  exit 1
fi
note "Toolchain OK."
[ "${1:-}" = "--check" ] && exit 0

# --- Build via the project's existing build script / Gradle, if present ---
if [ -x ./build.sh ]; then
  note "Building with ./build.sh ..."
  ./build.sh
elif [ -f ./build.sh ]; then
  note "Building with bash build.sh (executable bit not preserved) ..."
  bash ./build.sh
elif [ -f scripts/build-manual.sh ]; then
  note "Building with scripts/build-manual.sh ..."
  bash scripts/build-manual.sh
elif [ -x ./gradlew ]; then
  note "Building with ./gradlew assembleDebug ..."
  ./gradlew assembleDebug
elif command -v gradle >/dev/null 2>&1 && { [ -f build.gradle ] || [ -f build.gradle.kts ]; }; then
  note "Building with gradle assembleDebug ..."
  gradle assembleDebug
else
  note "No build.sh / scripts/build-manual.sh / Gradle build found; toolchain check only."
fi
note "Done. Debug APKs land under build/ (or app/build/outputs/apk/debug/ for Gradle/manual layouts)."
