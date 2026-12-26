#!/usr/bin/env bash
set -euo pipefail

# Setup, build, launch, and test the Handwriting Notes app on a Samsung Galaxy S24 Ultra-like
# ARM64 Android Virtual Device on macOS (Apple Silicon).
#
# Non-destructive: never deletes existing AVDs or unrelated projects.
# Leaves Android Studio and the emulator running when finished.

PROJECT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
AVD_NAME="${AVD_NAME:-Samsung_S24_Ultra_Test}"
SYSTEM_IMAGE="${SYSTEM_IMAGE:-system-images;android-35;google_apis;arm64-v8a}"
PACKAGE_NAME="com.awanish.notebook"
MAIN_ACTIVITY="${PACKAGE_NAME}/com.notes.handwriting.MainActivity"
ARTIFACTS_DIR="${PROJECT_DIR}/emulator_artifacts"

echo "==> Project directory: ${PROJECT_DIR}"

# 1. Locate Android SDK and tools
SDK_DIR="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/Library/Android/sdk}}"
if [[ ! -d "$SDK_DIR" ]]; then
  echo "ERROR: Android SDK not found at '$SDK_DIR'. Set ANDROID_HOME or install via Android Studio." >&2
  exit 1
fi

SDKMANAGER="${SDK_DIR}/cmdline-tools/latest/bin/sdkmanager"
AVDMANAGER="${SDK_DIR}/cmdline-tools/latest/bin/avdmanager"
EMULATOR_BIN="${SDK_DIR}/emulator/emulator"
ADB_BIN="${SDK_DIR}/platform-tools/adb"

for bin_path in "$SDKMANAGER" "$AVDMANAGER" "$EMULATOR_BIN" "$ADB_BIN"; do
  if [[ ! -x "$bin_path" ]]; then
    echo "ERROR: Required tool not found or not executable: $bin_path" >&2
    exit 1
  fi
done

echo "==> Android SDK: $SDK_DIR"

# 2. Check existing AVDs and create Samsung_S24_Ultra_Test if absent
if "$AVDMANAGER" list avd | grep -q "Name: ${AVD_NAME}$"; then
  echo "==> AVD '${AVD_NAME}' already exists; reusing without modifying or deleting existing AVDs."
else
  echo "==> Ensuring system image is installed: ${SYSTEM_IMAGE}"
  if ! "$SDKMANAGER" --list_installed | grep -q "${SYSTEM_IMAGE}"; then
    yes | "$SDKMANAGER" --licenses >/dev/null || true
    "$SDKMANAGER" "$SYSTEM_IMAGE"
  fi

  DEVICE_PROFILE="pixel_7_pro"
  if ! "$AVDMANAGER" list device | grep -q "id:.*\"${DEVICE_PROFILE}\""; then
    DEVICE_PROFILE=""
  fi

  echo "==> Creating AVD '${AVD_NAME}'..."
  if [[ -n "$DEVICE_PROFILE" ]]; then
    echo "no" | "$AVDMANAGER" create avd -n "$AVD_NAME" -k "$SYSTEM_IMAGE" -d "$DEVICE_PROFILE"
  else
    echo "no" | "$AVDMANAGER" create avd -n "$AVD_NAME" -k "$SYSTEM_IMAGE"
  fi

  AVD_CONFIG="$HOME/.android/avd/${AVD_NAME}.avd/config.ini"
  if [[ ! -f "$AVD_CONFIG" ]]; then
    echo "ERROR: Expected AVD config not found: $AVD_CONFIG" >&2
    exit 1
  fi

  echo "==> Configuring Galaxy S24 Ultra-like hardware specs in ${AVD_CONFIG}"
  python3 - "$AVD_CONFIG" <<'PY'
import sys
from pathlib import Path

cfg_path = Path(sys.argv[1])
overrides = {
    "hw.lcd.width": "1440",
    "hw.lcd.height": "3120",
    "hw.lcd.density": "505",
    "hw.ramSize": "12288",
    "hw.cpu.ncore": "6",
    "hw.cpu.arch": "arm64",
    "abi.type": "arm64-v8a",
    "disk.dataPartition.size": "32G",
    "hw.gpu.enabled": "yes",
    "hw.gpu.mode": "auto",
    "hw.initialOrientation": "Portrait",
    "hw.keyboard": "yes",
    "hw.mainKeys": "no",
}

lines = cfg_path.read_text().splitlines()
seen = set()
out = []
for line in lines:
    if "=" in line:
        k = line.split("=", 1)[0].strip()
        if k in overrides:
            out.append(f"{k}={overrides[k]}")
            seen.add(k)
            continue
    out.append(line)

for k, v in overrides.items():
    if k not in seen:
        out.append(f"{k}={v}")

cfg_path.write_text("\n".join(out) + "\n")
PY
fi

# 3. Open the project in Android Studio if available
if [[ -d "/Applications/Android Studio.app" ]]; then
  echo "==> Opening project in Android Studio..."
  open -a "Android Studio" "$PROJECT_DIR" || true
else
  echo "==> Android Studio.app not found in /Applications; continuing via CLI."
fi

# 4. Clean build, unit tests, and APK generation
cd "$PROJECT_DIR"
echo "==> Running clean build, unit tests, debug APK, and androidTest APK..."
./gradlew clean testDebugUnitTest assembleDebug assembleDebugAndroidTest

APK_PATH="${PROJECT_DIR}/app/build/outputs/apk/debug/app-debug.apk"
if [[ ! -f "$APK_PATH" ]]; then
  echo "ERROR: Debug APK not found at $APK_PATH" >&2
  exit 1
fi

# 5. Start the emulator if no emulator for this AVD is already running
EMU_SERIAL=""
for serial in $("$ADB_BIN" devices | awk '/^emulator-/{print $1}'); do
  running_name="$("$ADB_BIN" -s "$serial" emu avd name 2>/dev/null | head -n 1 | tr -d '\r')"
  if [[ "$running_name" == "$AVD_NAME" ]]; then
    EMU_SERIAL="$serial"
    break
  fi
done

if [[ -z "$EMU_SERIAL" ]]; then
  echo "==> Starting emulator '${AVD_NAME}' (background)..."
  nohup "$EMULATOR_BIN" -avd "$AVD_NAME" -gpu auto -no-snapshot-load >"${PROJECT_DIR}/emulator.log" 2>&1 &
  sleep 3
  "$ADB_BIN" wait-for-device
  for serial in $("$ADB_BIN" devices | awk '/^emulator-/{print $1}'); do
    running_name="$("$ADB_BIN" -s "$serial" emu avd name 2>/dev/null | head -n 1 | tr -d '\r')"
    if [[ "$running_name" == "$AVD_NAME" ]]; then
      EMU_SERIAL="$serial"
      break
    fi
  done
  [[ -n "$EMU_SERIAL" ]] || { echo "Could not identify $AVD_NAME"; exit 1; }
fi

echo "==> Waiting for emulator (${EMU_SERIAL}) boot completion..."
until [[ "$("$ADB_BIN" -s "$EMU_SERIAL" shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" == "1" ]]; do
  sleep 2
done
"$ADB_BIN" -s "$EMU_SERIAL" shell input keyevent 82 || true

# 6. Enable gesture navigation, install, launch, and capture artifacts
mkdir -p "$ARTIFACTS_DIR"
"$ADB_BIN" -s "$EMU_SERIAL" shell cmd overlay enable com.android.internal.systemui.navbar.gestural || true

echo "==> Installing debug APK..."
"$ADB_BIN" -s "$EMU_SERIAL" install -r "$APK_PATH"
launch_time=$("$ADB_BIN" -s "$EMU_SERIAL" shell date "+%m-%d %H:%M:%S.000" | tr -d '\r')
echo "==> Launching ${MAIN_ACTIVITY}..."
"$ADB_BIN" -s "$EMU_SERIAL" shell am start -W -n "$MAIN_ACTIVITY" | tee "${ARTIFACTS_DIR}/launch_timing.txt"
sleep 2

"$ADB_BIN" -s "$EMU_SERIAL" shell wm size > "${ARTIFACTS_DIR}/wm_info.txt"
"$ADB_BIN" -s "$EMU_SERIAL" shell wm density >> "${ARTIFACTS_DIR}/wm_info.txt"
"$ADB_BIN" -s "$EMU_SERIAL" exec-out screencap -p > "${ARTIFACTS_DIR}/01_launch.png"
"$ADB_BIN" -s "$EMU_SERIAL" shell dumpsys gfxinfo "$PACKAGE_NAME" framestats > "${ARTIFACTS_DIR}/gfxinfo_launch.txt"
"$ADB_BIN" -s "$EMU_SERIAL" shell dumpsys meminfo "$PACKAGE_NAME" > "${ARTIFACTS_DIR}/meminfo_launch.txt"

# 7. Run instrumentation tests (including synthetic-stylus EmulatorFunctionalTest)
# Functional tests clear their own notebook and change toolbar preferences.
./gradlew -PisolatedNotebookTests=true assembleDebug assembleDebugAndroidTest
"$ADB_BIN" -s "$EMU_SERIAL" install -r "$APK_PATH"
"$ADB_BIN" -s "$EMU_SERIAL" install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
TEST_EXIT=0
"$ADB_BIN" -s "$EMU_SERIAL" shell am instrument -w \
  "${PACKAGE_NAME}.qa.sandbox.test/androidx.test.runner.AndroidJUnitRunner" \
  > "${ARTIFACTS_DIR}/instrumentation.txt" || TEST_EXIT=1
grep -Eq '^OK \([0-9]+ tests?\)' "${ARTIFACTS_DIR}/instrumentation.txt" || TEST_EXIT=1
"$ADB_BIN" -s "$EMU_SERIAL" logcat -d -T "$launch_time" -s AndroidRuntime:E NotebookRepository:E EmulatorFunctionalTest:I > "${ARTIFACTS_DIR}/logcat_post_tests.txt"
./gradlew assembleDebug

# 8. Re-launch app cleanly and leave emulator open for interactive testing
"$ADB_BIN" -s "$EMU_SERIAL" shell am start -W -n "$MAIN_ACTIVITY" >/dev/null
sleep 2
"$ADB_BIN" -s "$EMU_SERIAL" exec-out screencap -p > "${ARTIFACTS_DIR}/02_post_test_canvas.png"

echo ""
echo "==> Done! Emulator (${EMU_SERIAL} / ${AVD_NAME}) and Android Studio remain running."
echo "    Debug APK:        ${APK_PATH}"
echo "    Artifacts:        ${ARTIFACTS_DIR}"
echo "    Instrumentation results: ${ARTIFACTS_DIR}/instrumentation.txt"
echo "    Test exit code:   ${TEST_EXIT}"
exit "$TEST_EXIT"
