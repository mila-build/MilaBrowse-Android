#!/usr/bin/env bash
set -euo pipefail

APK_PATH="${1:?Pass the signed CI test APK path}"
OUT="build-output"
mkdir -p "$OUT"

finish() {
  rc=$?
  adb logcat -d -t 10000 > "$OUT/EMULATOR_LOGCAT.txt" 2>&1 || true
  if [[ "$rc" -ne 0 ]]; then
    {
      echo "# Android smoke test failed"
      echo
      echo "- Exit code: $rc"
      echo "- The test stopped before completing all checks."
      echo "- Inspect EMULATOR_LOGCAT.txt and the Actions step log for the failing command."
    } > "$OUT/EMULATOR_TEST_REPORT.md"
  fi
  exit "$rc"
}
trap finish EXIT

adb wait-for-device
package_ready=0
for attempt in $(seq 1 120); do
  boot_status="$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r' || true)"
  package_status="$(adb shell service check package 2>&1 || true)"
  if [[ "$boot_status" == "1" ]] && echo "$package_status" | grep -q found; then
    package_ready=1
    break
  fi
  sleep 3
done
if [[ "$package_ready" -ne 1 ]]; then
  echo "Android package manager did not become ready."
  adb logcat -d -t 3000 || true
  exit 1
fi
adb shell pm list packages >/dev/null
adb push "$APK_PATH" /data/local/tmp/mila-ci-test.apk
install_ok=0
for attempt in 1 2 3; do
  install_output="$(adb shell pm install -t -r /data/local/tmp/mila-ci-test.apk 2>&1 || true)"
  printf '%s\n' "$install_output"
  if printf '%s' "$install_output" | grep -q '^Success'; then
    install_ok=1
    break
  fi
  echo "PackageManager install attempt $attempt failed."
  adb shell service check package || true
  sleep 10
done
if [[ "$install_ok" -ne 1 ]]; then
  echo "APK installation failed."
  exit 1
fi

adb logcat -c
adb shell am force-stop com.milagro.browser
start_output="$(adb shell am start -W -n com.milagro.browser/.browser.BrowserActivity -a android.intent.action.VIEW -d 'https://example.com' 2>&1)"
printf '%s\n' "$start_output"
if ! printf '%s' "$start_output" | grep -q 'Status: ok'; then
  echo "BrowserActivity did not report a successful launch."
  exit 1
fi
sleep 12
adb shell uiautomator dump /sdcard/mila-normal-page.xml >/dev/null 2>&1 || true
adb pull /sdcard/mila-normal-page.xml "$OUT/EMULATOR_NORMAL_PAGE.xml" >/dev/null 2>&1 || true
if [[ -s "$OUT/EMULATOR_NORMAL_PAGE.xml" ]] && grep -q 'Example Domain' "$OUT/EMULATOR_NORMAL_PAGE.xml"; then
  page_result="Example Domain text found in accessibility tree"
else
  page_result="HTTPS navigation launched; page text was not confirmed through UIAutomator"
fi
adb shell screencap -p /sdcard/mila-normal-page.png || true
adb pull /sdcard/mila-normal-page.png "$OUT/EMULATOR_NORMAL_PAGE.png" >/dev/null 2>&1 || true

adb shell am force-stop com.milagro.browser
private_start="$(adb shell am start -W -n com.milagro.browser/.browser.BrowserActivity -a android.intent.action.VIEW -d 'https://example.com' --ez mila.private true 2>&1)"
printf '%s\n' "$private_start"
if ! printf '%s' "$private_start" | grep -q 'Status: ok'; then
  echo "BrowserActivity did not launch the private-mode test intent."
  exit 1
fi
sleep 10
adb shell input keyevent 4
sleep 3
adb shell input keyevent 4
sleep 6
resumed_after_private_exit="$(adb shell dumpsys activity activities | tr -d '\r' | grep -E 'mResumedActivity|topResumedActivity' | tail -n 3 || true)"
printf 'Resumed after private exit: %s\n' "$resumed_after_private_exit"
if ! printf '%s' "$resumed_after_private_exit" | grep -q 'com.milagro.browser/.browser.BrowserActivity'; then
  echo "Private-mode Back did not restore the owner-profile BrowserActivity."
  adb shell dumpsys activity activities | tail -n 100
  exit 1
fi
# The owner-profile Activity should remain on screen after private exit.
# Do not send a third Back: whether the normal homepage closes is a separate UX choice.
adb shell uiautomator dump /sdcard/mila-owner-page.xml >/dev/null 2>&1 || true
adb pull /sdcard/mila-owner-page.xml "$OUT/EMULATOR_OWNER_PAGE.xml" >/dev/null 2>&1 || true
adb shell screencap -p /sdcard/mila-owner-page.png || true
adb pull /sdcard/mila-owner-page.png "$OUT/EMULATOR_OWNER_PAGE.png" >/dev/null 2>&1 || true

adb logcat -d -t 10000 > "$OUT/EMULATOR_LOGCAT.txt"
if grep -A4 'FATAL EXCEPTION' "$OUT/EMULATOR_LOGCAT.txt" | grep -q 'com.milagro.browser'; then
  echo "Mila Browse crashed during the smoke test."
  exit 1
fi
adb shell screencap -p /sdcard/mila-final.png || true
adb pull /sdcard/mila-final.png "$OUT/EMULATOR_FINAL.png" >/dev/null 2>&1 || true
{
  echo "# Android 10 smoke-test report"
  echo
  echo "- APK install through Android PackageManager: passed"
  echo "- BrowserActivity launch: passed"
  echo "- HTTPS VIEW navigation to https://example.com: initiated"
  echo "- Page content check: $page_result"
  echo "- Private-mode BrowserActivity launch: passed"
  echo "- Back from private non-blank page then blank page: owner BrowserActivity restored"
  echo "- Owner-profile Activity remained visible after private exit"
  echo "- Mila Browse fatal exception in captured logcat: none"
  echo
  echo "Scope: focused emulator smoke tests only; not the complete cross-version, WebView-authentication, tab/profile UI, permissions, downloads, performance or accessibility acceptance matrix."
} > "$OUT/EMULATOR_TEST_REPORT.md"
