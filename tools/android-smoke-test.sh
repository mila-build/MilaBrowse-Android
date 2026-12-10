#!/usr/bin/env bash
set -euo pipefail

APK_PATH="${1:?Pass the signed CI test APK path}"
OUT="build-output"
mkdir -p "$OUT"

finish() {
  rc=$?
  timeout 20 adb logcat -d -t 10000 > "$OUT/EMULATOR_LOGCAT.txt" 2>&1 || true
  if [[ "$rc" -ne 0 ]]; then
    {
      echo "# Android smoke test failed"
      echo
      echo "- Exit code: $rc"
      echo "- The script stopped before completing all checks."
      echo "- Review the Actions log and EMULATOR_LOGCAT.txt for the failing command."
    } > "$OUT/EMULATOR_TEST_REPORT.md"
  fi
  exit "$rc"
}
trap finish EXIT

echo "[1/6] Wait for Android and PackageManager"
timeout 60 adb wait-for-device
package_ready=0
for attempt in $(seq 1 45); do
  boot_status="$(timeout 10 adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r' || true)"
  package_status="$(timeout 10 adb shell service check package 2>&1 || true)"
  if [[ "$boot_status" == "1" ]] && echo "$package_status" | grep -q found; then
    package_ready=1
    break
  fi
  sleep 2
done
if [[ "$package_ready" -ne 1 ]]; then
  echo "Android PackageManager did not become ready within 90 seconds."
  timeout 20 adb logcat -d -t 3000 || true
  exit 1
fi
timeout 20 adb shell pm list packages >/dev/null

echo "[2/6] Push and install the rebuilt APK"
timeout 40 adb push "$APK_PATH" /data/local/tmp/mila-ci-test.apk
install_ok=0
for attempt in 1 2 3; do
  install_output="$(timeout 60 adb shell pm install -t -r /data/local/tmp/mila-ci-test.apk 2>&1 || true)"
  printf '%s\n' "$install_output"
  if printf '%s' "$install_output" | grep -q '^Success'; then
    install_ok=1
    break
  fi
  echo "PackageManager install attempt $attempt failed."
  timeout 10 adb shell service check package || true
  sleep 5
done
if [[ "$install_ok" -ne 1 ]]; then
  echo "APK installation failed after three bounded attempts."
  exit 1
fi

echo "[3/6] Launch BrowserActivity and request an HTTPS page"
timeout 20 adb logcat -c
timeout 20 adb shell am force-stop com.milagro.browser
start_output="$(timeout 60 adb shell am start -W -n com.milagro.browser/.browser.BrowserActivity -a android.intent.action.VIEW -d 'https://example.com' 2>&1)"
printf '%s\n' "$start_output"
if ! printf '%s' "$start_output" | grep -q 'Status: ok'; then
  echo "BrowserActivity did not report a successful launch."
  exit 1
fi
sleep 10
timeout 30 adb shell uiautomator dump /sdcard/mila-normal-page.xml >/dev/null 2>&1 || true
timeout 20 adb pull /sdcard/mila-normal-page.xml "$OUT/EMULATOR_NORMAL_PAGE.xml" >/dev/null 2>&1 || true
if [[ -s "$OUT/EMULATOR_NORMAL_PAGE.xml" ]] && grep -q 'Example Domain' "$OUT/EMULATOR_NORMAL_PAGE.xml"; then
  page_result="Example Domain text found in accessibility tree"
else
  page_result="HTTPS navigation launched; page text not confirmed through UIAutomator"
fi
timeout 20 adb shell screencap -p /sdcard/mila-normal-page.png || true
timeout 20 adb pull /sdcard/mila-normal-page.png "$OUT/EMULATOR_NORMAL_PAGE.png" >/dev/null 2>&1 || true

echo "[4/6] Launch a non-blank private page"
timeout 20 adb shell am force-stop com.milagro.browser
private_start="$(timeout 60 adb shell am start -W -n com.milagro.browser/.browser.BrowserActivity -a android.intent.action.VIEW -d 'https://example.com' --ez mila.private true 2>&1)"
printf '%s\n' "$private_start"
if ! printf '%s' "$private_start" | grep -q 'Status: ok'; then
  echo "BrowserActivity did not report a successful private-mode launch."
  exit 1
fi
sleep 10

echo "[5/6] Verify private-mode Back restores the owner-profile browser"
timeout 20 adb shell input keyevent 4
sleep 3
timeout 20 adb shell input keyevent 4
sleep 6
resumed_after_private_exit="$(timeout 30 adb shell dumpsys activity activities | tr -d '\r' | grep -E 'mResumedActivity|topResumedActivity' | tail -n 3 || true)"
printf 'Resumed after private exit: %s\n' "$resumed_after_private_exit"
if ! printf '%s' "$resumed_after_private_exit" | grep -q 'com.milagro.browser/.browser.BrowserActivity'; then
  echo "Private-mode Back did not restore the owner-profile BrowserActivity."
  timeout 20 adb shell dumpsys activity activities | tail -n 100
  exit 1
fi
timeout 30 adb shell uiautomator dump /sdcard/mila-owner-page.xml >/dev/null 2>&1 || true
timeout 20 adb pull /sdcard/mila-owner-page.xml "$OUT/EMULATOR_OWNER_PAGE.xml" >/dev/null 2>&1 || true
timeout 20 adb shell screencap -p /sdcard/mila-owner-page.png || true
timeout 20 adb pull /sdcard/mila-owner-page.png "$OUT/EMULATOR_OWNER_PAGE.png" >/dev/null 2>&1 || true

echo "[6/6] Check for app crashes and write report"
timeout 30 adb logcat -d -t 10000 > "$OUT/EMULATOR_LOGCAT.txt"
if grep -A4 'FATAL EXCEPTION' "$OUT/EMULATOR_LOGCAT.txt" | grep -q 'com.milagro.browser'; then
  echo "Mila Browse crashed during the smoke test."
  exit 1
fi
{
  echo "# Android 10 smoke-test report"
  echo
  echo "- APK installation via Android PackageManager: passed"
  echo "- BrowserActivity launch: passed"
  echo "- HTTPS VIEW navigation to https://example.com: initiated"
  echo "- Page content check: $page_result"
  echo "- Private-mode BrowserActivity launch: passed"
  echo "- Back from private non-blank page then blank page: owner BrowserActivity restored"
  echo "- Owner-profile Activity hierarchy/screenshot captured"
  echo "- Mila Browse fatal exception in captured logcat: none"
  echo
  echo "Scope: focused smoke tests only; not full cross-version, WebView authentication, tab/profile UI, permissions, downloads, performance or accessibility acceptance."
} > "$OUT/EMULATOR_TEST_REPORT.md"
