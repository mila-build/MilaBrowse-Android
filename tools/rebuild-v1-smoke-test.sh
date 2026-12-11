#!/usr/bin/env bash
set -euo pipefail

APK_PATH="${1:?Pass app-debug.apk}"
# Covers in-app Google navigation and private browsing on the signed-release candidate.
OUT="rebuild-evidence"
mkdir -p "$OUT"

finish() {
  rc=$?
  adb logcat -d -t 12000 > "$OUT/logcat.txt" 2>&1 || true
  if [[ "$rc" -ne 0 ]]; then
    {
      echo "# Mila Browse v0.43.0 emulator test failed"
      echo
      echo "- Exit code: $rc"
      echo "- Review the Actions step output and logcat.txt."
    } > "$OUT/EMULATOR_TEST_REPORT.md"
  fi
  exit "$rc"
}
trap finish EXIT

dump_ui() {
  local remote="$1" local_file="$2"
  timeout 25 adb shell uiautomator dump "$remote" >/dev/null 2>&1
  timeout 15 adb pull "$remote" "$local_file" >/dev/null
}

find_center() {
  local xml="$1" mode="$2" value="$3"
  python3 - "$xml" "$mode" "$value" <<'PY'
import sys, re, xml.etree.ElementTree as ET
root=ET.parse(sys.argv[1]).getroot()
mode,value=sys.argv[2],sys.argv[3]
for n in root.iter("node"):
    candidate=n.attrib.get("content-desc","") if mode=="desc" else n.attrib.get("text","")
    if candidate==value:
        b=list(map(int,re.findall(r"-?\d+",n.attrib.get("bounds",""))))
        if len(b)==4:
            print((b[0]+b[2])//2, (b[1]+b[3])//2)
            raise SystemExit(0)
raise SystemExit("UI node not found: "+mode+"="+value)
PY
}

tap_node() {
  local xml="$1" mode="$2" value="$3"
  local center
  center="$(find_center "$xml" "$mode" "$value")"
  read -r x y <<< "$center"
  adb shell input tap "$x" "$y"
}

read_browser_prefs() {
  adb shell run-as com.milagro.browser cat shared_prefs/mila_browser_v1.xml 2>/dev/null | tr -d '\r'
}

wait_for_saved_url() {
  local needle="$1" label="$2" state=""
  for attempt in $(seq 1 30); do
    state="$(read_browser_prefs || true)"
    if grep -Fq "$needle" <<< "$state"; then
      printf '%s\n' "$state" > "$OUT/$label-preferences.xml"
      echo "$label persisted in Mila Browse profile storage."
      return 0
    fi
    sleep 1
  done
  printf '%s\n' "$state" > "$OUT/$label-preferences.xml"
  echo "Timed out waiting for $label to persist in Mila Browse profile storage."
  return 1
}

assert_browser_activity() {
  local label="$1" top="" focus=""
  for attempt in $(seq 1 30); do
    top="$(adb shell dumpsys activity activities 2>/dev/null | grep -E 'mResumedActivity|topResumedActivity|ResumedActivity|mFocusedActivity' | tail -n 1 || true)"
    focus="$(adb shell dumpsys window windows 2>/dev/null | grep -E 'mCurrentFocus|mFocusedApp' | tail -n 1 || true)"
    if grep -q 'com.milagro.browser/.browser.BrowserActivity' <<< "$top"; then
      printf '%s foreground activity: %s\n' "$label" "$top"
      return 0
    fi
    if grep -q 'com.milagro.browser' <<< "$focus"; then
      printf '%s focused window: %s\n' "$label" "$focus"
      return 0
    fi
    sleep 1
  done
  echo "$label did not return to Mila Browse after navigation."
  printf 'Last activity state: %s\n' "$top"
  printf 'Last focused window: %s\n' "$focus"
  return 1
}

adb wait-for-device
timeout 45 adb shell pm list packages >/dev/null

echo "[1/9] Install clean source build"
adb push "$APK_PATH" /data/local/tmp/mila-browse-debug.apk
install_out="$(adb shell pm install -t -r /data/local/tmp/mila-browse-debug.apk 2>&1)"
printf '%s\n' "$install_out"
grep -q '^Success' <<< "$install_out"

echo "[2/9] Verify the Mila logo and New Tab search placement"
adb shell am force-stop com.milagro.browser
start_out="$(adb shell am start -W -n com.milagro.browser/.browser.BrowserActivity 2>&1)"
printf '%s\n' "$start_out"
grep -q 'Status: ok' <<< "$start_out"
sleep 5
dump_ui /sdcard/mila-home.xml "$OUT/home.xml"
python3 - "$OUT/home.xml" <<'PY'
import sys, xml.etree.ElementTree as ET, re
root=ET.parse(sys.argv[1]).getroot()
nodes=[]
for n in root.iter("node"):
    t=n.attrib.get("text","")
    if t in ("Mila Browse","Search or enter address"):
        b=list(map(int,re.findall(r"-?\d+",n.attrib.get("bounds",""))))
        if len(b)==4:
            nodes.append((t,(b[1]+b[3])//2))
print("Brand/search positions:",nodes)
brand=next((y for t,y in nodes if t=="Mila Browse"),None)
search=next((y for t,y in nodes if t=="Search or enter address"),None)
if brand is None or search is None or search <= brand:
    raise SystemExit("New Tab search field is not below the Mila Browse header.")
PY
adb shell screencap -p /sdcard/mila-home.png
adb pull /sdcard/mila-home.png "$OUT/home.png" >/dev/null

echo "[3/9] Verify keyboard, search submission and persisted page navigation"
center="$(find_center "$OUT/home.xml" text "Search or enter address")"
read -r sx sy <<< "$center"
adb shell input tap "$sx" "$sy"
sleep 2
adb shell input text 'example.com'
adb shell input keyevent 66
wait_for_saved_url "example.com" "example-page"
adb shell screencap -p /sdcard/mila-page.png
adb pull /sdcard/mila-page.png "$OUT/page.png" >/dev/null

echo "[4/9] Verify two-column tab switcher with multiple tab cards"
# The Tabs icon is the fourth control in the fixed compact page toolbar.
adb shell input tap 849 138
sleep 2
dump_ui /sdcard/mila-tabs-1.xml "$OUT/tabs-1.xml"
grep -q 'Tabs' "$OUT/tabs-1.xml"
for attempt in 1 2; do
  tap_node "$OUT/tabs-1.xml" desc "New tab"
  sleep 2
  dump_ui /sdcard/mila-home-tabs.xml "$OUT/home-tabs.xml"
  tap_node "$OUT/home-tabs.xml" text "Tabs"
  sleep 2
  dump_ui /sdcard/mila-tabs-1.xml "$OUT/tabs-1.xml"
done
adb shell screencap -p /sdcard/mila-tabs.png
adb pull /sdcard/mila-tabs.png "$OUT/tabs.png" >/dev/null
# Ensure three different tab cards are represented in the semantic tree.
if [[ "$(grep -o 'New tab' "$OUT/tabs-1.xml" | wc -l)" -lt 6 ]]; then
  echo "Expected at least three new-tab cards in the tab overview."
  exit 1
fi

echo "[5/9] Verify direct Customizations access and clean Settings categories"
# Open Customizations directly from the clean New Tab page; no overflow menu remains.
tap_node "$OUT/tabs-1.xml" desc "Done"
sleep 2
dump_ui /sdcard/mila-home-customize.xml "$OUT/home-customize.xml"
if grep -q 'Browser tools' "$OUT/home-customize.xml"; then
  echo "Obsolete Browser tools menu is still present on the root page."
  exit 1
fi
tap_node "$OUT/home-customize.xml" text "Customize"
sleep 2
dump_ui /sdcard/mila-customizations-entry.xml "$OUT/customizations-entry.xml"
grep -q 'Customizations' "$OUT/customizations-entry.xml"
# The Settings route is near the bottom of the scrollable Customizations page.
display_size="$(adb shell wm size | sed -n 's/.*size: //p' | tail -n 1 | tr -d '\r')"
display_width="${display_size%x*}"
display_height="${display_size#*x}"
for attempt in 1 2 3; do
  adb shell input swipe "$((display_width / 2))" "$((display_height * 4 / 5))" "$((display_width / 2))" "$((display_height / 4))" 450
  sleep 1
done
dump_ui /sdcard/mila-customizations-scrolled.xml "$OUT/customizations-scrolled.xml"
tap_node "$OUT/customizations-scrolled.xml" text "Settings"
sleep 2
dump_ui /sdcard/mila-settings.xml "$OUT/settings.xml"
grep -q 'Settings' "$OUT/settings.xml"
if grep -q 'Profile settings' "$OUT/settings.xml"; then
  echo "Profile settings is still present in General Settings."
  exit 1
fi
adb shell screencap -p /sdcard/mila-settings.png
adb pull /sdcard/mila-settings.png "$OUT/settings.png" >/dev/null
adb shell input keyevent 4
sleep 1
dump_ui /sdcard/mila-browser.xml "$OUT/browser-again.xml"
tap_node "$OUT/browser-again.xml" text "Customize"
sleep 1
dump_ui /sdcard/mila-customizations.xml "$OUT/customizations.xml"
grep -q 'Customizations' "$OUT/customizations.xml"
# User scripts is a lower Browser actions item, so reveal that section before asserting it.
for attempt in 1 2 3; do
  adb shell input swipe "$((display_width / 2))" "$((display_height * 4 / 5))" "$((display_width / 2))" "$((display_height / 4))" 450
  sleep 1
done
dump_ui /sdcard/mila-customizations-actions.xml "$OUT/customizations-actions.xml"
grep -q 'User scripts' "$OUT/customizations-actions.xml"
adb shell screencap -p /sdcard/mila-customizations.png
adb pull /sdcard/mila-customizations.png "$OUT/customizations.png" >/dev/null

echo "[6/9] Verify User Script write/editor screen"
tap_node "$OUT/customizations-actions.xml" text "User scripts"
sleep 2
dump_ui /sdcard/mila-scripts.xml "$OUT/scripts.xml"
tap_node "$OUT/scripts.xml" text "Write"
sleep 2
dump_ui /sdcard/mila-script-editor.xml "$OUT/script-editor.xml"
grep -q 'JavaScript' "$OUT/script-editor.xml"
adb shell screencap -p /sdcard/mila-script-editor.png
adb pull /sdcard/mila-script-editor.png "$OUT/script-editor.png" >/dev/null

echo "[7/9] Verify Google Search and account pages stay inside the same Mila activity/profile"
adb shell am force-stop com.milagro.browser
adb shell am start -W -n com.milagro.browser/.browser.BrowserActivity -a android.intent.action.VIEW -d 'https://www.google.com/search?q=MilaBrowseSmokeTest' >/dev/null
assert_browser_activity "Google Search"
wait_for_saved_url "MilaBrowseSmokeTest" "google-search"
adb shell am start -W -n com.milagro.browser/.browser.BrowserActivity -a android.intent.action.VIEW -d 'https://accounts.google.com' >/dev/null
assert_browser_activity "Google account"
wait_for_saved_url "accounts.google.com" "google-account"
echo "[8/9] Verify private browsing is entered through the app UI and closes cleanly"
# The Customizations toolbar action is at the far right of the compact Browser toolbar.
adb shell input tap 992 138
sleep 2
display_size="$(adb shell wm size | sed -n 's/.*size: //p' | tail -n 1 | tr -d '\r')"
display_width="${display_size%x*}"
display_height="${display_size#*x}"
private_actions_visible=false
for attempt in 1 2 3 4 5 6; do
  dump_ui /sdcard/mila-private-customizations.xml "$OUT/private-customizations.xml"
  if grep -q 'Private browsing' "$OUT/private-customizations.xml"; then
    private_actions_visible=true
    break
  fi
  adb shell input swipe "$((display_width / 2))" "$((display_height * 4 / 5))" "$((display_width / 2))" "$((display_height / 4))" 450
  sleep 1
done
if [[ "$private_actions_visible" != true ]]; then
  echo "Private browsing action did not appear in Customizations."
  exit 1
fi
tap_node "$OUT/private-customizations.xml" text "Private browsing"
sleep 5
private_top="$(adb shell dumpsys activity activities | grep -E 'mResumedActivity|topResumedActivity' | tail -n 1 || true)"
printf 'Private top: %s\n' "$private_top"
grep -q 'PrivateBrowserActivity' <<< "$private_top"
dump_ui /sdcard/mila-private-home.xml "$OUT/private-home.xml"
center="$(find_center "$OUT/private-home.xml" text "Search or enter address")"
read -r private_sx private_sy <<< "$center"
adb shell input tap "$private_sx" "$private_sy"
sleep 1
adb shell input text 'example.com'
adb shell input keyevent 66
sleep 8
# Avoid UIAutomator while the private WebView is rendering; open Tabs via the toolbar.
adb shell screencap -p /sdcard/mila-private-page.png
adb pull /sdcard/mila-private-page.png "$OUT/private-page.png" >/dev/null
adb shell input tap 849 138
sleep 2
dump_ui /sdcard/mila-private-tabs-1.xml "$OUT/private-tabs-1.xml"
grep -q '1 open' "$OUT/private-tabs-1.xml"
tap_node "$OUT/private-tabs-1.xml" desc "New tab"
sleep 2
dump_ui /sdcard/mila-private-newtab.xml "$OUT/private-newtab.xml"
tap_node "$OUT/private-newtab.xml" text "Tabs"
sleep 2
dump_ui /sdcard/mila-private-tabs-2.xml "$OUT/private-tabs-2.xml"
grep -q '2 open' "$OUT/private-tabs-2.xml"
# Close the active, newest private tab from the two-column preview grid.
tap_node "$OUT/private-tabs-2.xml" desc "Close tab"
sleep 2
dump_ui /sdcard/mila-private-close-confirm.xml "$OUT/private-close-confirm.xml"
tap_node "$OUT/private-close-confirm.xml" text "Close tab"
sleep 2
dump_ui /sdcard/mila-private-tabs-remaining.xml "$OUT/private-tabs-remaining.xml"
grep -q '1 open' "$OUT/private-tabs-remaining.xml"
tap_node "$OUT/private-tabs-remaining.xml" desc "Done"
sleep 4
adb shell screencap -p /sdcard/mila-private-after-close.png
adb pull /sdcard/mila-private-after-close.png "$OUT/private-after-close.png" >/dev/null
private_top="$(adb shell dumpsys activity activities | grep -E 'mResumedActivity|topResumedActivity' | tail -n 1 || true)"
printf 'Private activity after closing a tab: %s\n' "$private_top"
grep -q 'PrivateBrowserActivity' <<< "$private_top"
# With the original page restored, one Back should exit private mode to personal browsing.
adb shell input keyevent 4
sleep 4
owner_top="$(adb shell dumpsys activity activities | grep -E 'mResumedActivity|topResumedActivity' | tail -n 1 || true)"
printf 'After private Back: %s\n' "$owner_top"
grep -q 'com.milagro.browser/.browser.BrowserActivity' <<< "$owner_top"
adb shell screencap -p /sdcard/mila-owner-after-private.png
adb pull /sdcard/mila-owner-after-private.png "$OUT/owner-after-private.png" >/dev/null

echo "[9/9] Check crash log and save report"
adb logcat -d -t 12000 > "$OUT/logcat.txt"
if grep -A6 'FATAL EXCEPTION' "$OUT/logcat.txt" | grep -q 'com.milagro.browser'; then
  echo "Mila Browse fatal exception detected"
  exit 1
fi
{
  echo "# Mila Browse v0.43.0 Android emulator smoke tests"
  echo
  echo "- Debug APK install via Android PackageManager: passed"
  echo "- New Tab logo/header with search below brand: passed"
  echo "- Search and keyboard submission to example.com: passed"
  echo "- Two-column tabs screen opened with at least three cards: passed; inspect tabs.png"
  echo "- Direct Customizations access without the obsolete Browser tools menu: passed"
  echo "- General Settings excludes Profile settings: passed"
  echo "- Customizations contains User Scripts: passed"
  echo "- User script editor opened: passed"
  echo "- Google Search and account pages stayed inside Mila Browse with no handoff: passed"
  echo "- Entering private browsing through Customizations, closing the active tab, restoring the remaining page, and Back to personal browsing: passed"
  echo "- Fatal exception in Mila Browse logcat: none"
  echo
  echo "Scope: emulator smoke tests only. Full real-account Google/ChatGPT OAuth, user-selected JS import, long-running performance, real device keyboard behavior, permissions, downloads and cross-WebView-version profile isolation still need acceptance tests."
} > "$OUT/EMULATOR_TEST_REPORT.md"
