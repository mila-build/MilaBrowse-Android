#!/usr/bin/env bash
set -euo pipefail

EXPECTED_API="${1:?Expected Android API is required}"
APK_PATH="${2:?APK path is required}"

if [[ ! -s "$APK_PATH" ]]; then
  echo "Mila Browse debug APK not found: $APK_PATH"
  exit 1
fi

# The emulator action invokes its script input one command at a time through sh.
# Keep all shell state and conditionals in this Bash script instead.
timeout 180 adb wait-for-device
timeout 180 bash -c 'until adb shell service check package 2>&1 | grep -q "found"; do sleep 1; done'
timeout 180 bash -c 'until adb shell service check activity 2>&1 | grep -q "found"; do sleep 1; done'

RUNTIME_API="$(adb shell getprop ro.build.version.sdk | tr -d '\r')"
if [[ "$RUNTIME_API" != "$EXPECTED_API" ]]; then
  echo "Expected Android API $EXPECTED_API, emulator booted API $RUNTIME_API."
  exit 1
fi

if [[ "$EXPECTED_API" == "37" ]]; then
  PAGE_SIZE="$(adb shell getconf PAGE_SIZE | tr -d '\r')"
  if [[ "$PAGE_SIZE" != "16384" ]]; then
    echo "Android API 37.1 must boot with 16 KB pages; device reported $PAGE_SIZE."
    exit 1
  fi
  echo "Android API 37.1 16 KB page-size runtime verified."
fi

echo "Android runtime API $RUNTIME_API is ready; launching the complete Mila Browse in-app suite."
bash "$GITHUB_WORKSPACE/tools/rebuild-v1-smoke-test.sh" "$APK_PATH"
