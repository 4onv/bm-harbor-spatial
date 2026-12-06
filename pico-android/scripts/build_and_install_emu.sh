#!/usr/bin/env bash
# Build BM Harbor Spatial and install it on the running PICO OS 6 emulator (or a headset). macOS Apple Silicon.
set -euo pipefail

HERE="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ANDROID_DIR="$(cd "$HERE/.." && pwd)"
REPO_DIR="$(cd "$ANDROID_DIR/.." && pwd)"
APP_ID="org.berrymappemonde.harborspatial"
ACTIVITY=".platform.LaunchActivity"
APK="$ANDROID_DIR/app/build/outputs/apk/debug/app-debug.apk"

fail() { echo "ERROR: $1" >&2; echo "FIX:   $2" >&2; exit 1; }

echo "==> 1/5 shared contract check"
command -v python3 >/dev/null 2>&1 || fail "python3 not found" "xcode-select --install   (or: brew install python)"
python3 "$REPO_DIR/scripts/sync_shared.py" --check || fail "pico-android copies differ from shared/" "python3 scripts/sync_shared.py"

echo "==> 2/5 toolchain"
command -v java >/dev/null 2>&1 || fail "no JDK on PATH" "brew install --cask zulu@17 && export JAVA_HOME=\$(/usr/libexec/java_home -v 17)"
java -version 2>&1 | grep -Eq 'version "(17|21)' || fail "JDK 17 or 21 required (found: $(java -version 2>&1 | head -1))" "export JAVA_HOME=\$(/usr/libexec/java_home -v 17)"
command -v adb >/dev/null 2>&1 || fail "adb not found" "export PATH=\"\$HOME/Library/Android/sdk/platform-tools:\$PATH\"   (Android Studio > SDK Manager > Platform-Tools)"
[ -f "$ANDROID_DIR/gradle/wrapper/gradle-wrapper.jar" ] || fail "gradle-wrapper.jar missing" "cd pico-android && gradle wrapper --gradle-version 8.10.2   (brew install gradle), or open pico-android in Android Studio once"

echo "==> 3/5 device"
DEVICES="$(adb devices | awk 'NR>1 && $2=="device" {print $1}')"
[ -n "$DEVICES" ] || fail "no PICO emulator or headset connected (adb devices is empty)" "pico-cli emulator start --watch"
echo "    device(s): $(echo "$DEVICES" | tr '\n' ' ')"

echo "==> 4/5 assembleDebug"
(cd "$ANDROID_DIR" && ./gradlew assembleDebug)
[ -f "$APK" ] || fail "APK not produced at $APK" "cd pico-android && ./gradlew assembleDebug --stacktrace"

echo "==> 5/5 install + launch"
adb install -r "$APK"
adb shell am start -n "$APP_ID/$ACTIVITY"
echo "Launched $APP_ID. Logs: adb logcat -s HarborSpatial"
