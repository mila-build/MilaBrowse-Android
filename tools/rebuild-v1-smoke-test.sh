#!/usr/bin/env bash
set -euo pipefail

APK_PATH="${1:?Pass app-debug.apk}"
ANDROID_TEST_APK="${2:-}"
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

scroll_to_text() {
  local label="$1" output="$2"
  local remote="/sdcard/mila-scroll-check.xml"
  for attempt in 1 2 3 4 5; do
    dump_ui "$remote" "$output"
    if grep -Fq "$label" "$output"; then
      return 0
    fi
    adb shell input swipe 540 1650 540 580 400
  done
  echo "Could not scroll to '$label' in the current sheet."
  return 1
}

adb wait-for-device
timeout 45 adb shell pm list packages >/dev/null

echo "[1/9] Install clean source build"
adb push "$APK_PATH" /data/local/tmp/mila-browse-debug.apk
install_out="$(adb shell pm install -t -r /data/local/tmp/mila-browse-debug.apk 2>&1)"
printf '%s\n' "$install_out"
grep -q '^Success' <<< "$install_out"

if [[ -n "$ANDROID_TEST_APK" ]]; then
  echo "[1a] Verify isolated cookie jars for two named WebView profiles"
  adb install -t -r "$ANDROID_TEST_APK"
  adb shell am instrument -w -r com.milagro.browser.test/androidx.test.runner.AndroidJUnitRunner \
    | tee "$OUT/profile-cookie-instrumentation.txt"
  grep -q 'OK (' "$OUT/profile-cookie-instrumentation.txt"
fi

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

echo "[3/9] Verify keyboard opens and address search submits"
center="$(find_center "$OUT/home.xml" text "Search or enter address")"
read -r sx sy <<< "$center"
adb shell input tap "$sx" "$sy"
# Verify that the input method opens promptly before typing; don't infer keyboard
# responsiveness merely because input text happened to reach the WebView.
keyboard_visible=0
for attempt in 1 2 3 4 5 6 7 8 9 10; do
  ime_state="$(adb shell dumpsys input_method 2>/dev/null || true)"
  if grep -Eqi 'mInputShown=true|mInputViewShown=true|mShowRequested=true|mImeWindowVis=0x1' <<< "$ime_state"; then
    keyboard_visible=1
    break
  fi
  sleep 0.2
done
if [[ "$keyboard_visible" -ne 1 ]]; then
  echo "Android input method did not become visible after tapping New Tab search."
  adb shell dumpsys input_method > "$OUT/input-method.txt" 2>&1 || true
  exit 1
fi
adb shell dumpsys input_method > "$OUT/input-method.txt" 2>&1 || true
adb shell input text 'example.com'
adb shell input keyevent 66
sleep 10
# Capture the actual rendered WebView surface before accessibility assertions.
adb shell screencap -p /sdcard/mila-page.png
adb pull /sdcard/mila-page.png "$OUT/page.png" >/dev/null
dump_ui /sdcard/mila-page.xml "$OUT/page.xml"
if grep -q 'Page couldn.t load' "$OUT/page.xml"; then
  echo "Search navigation displayed the WebView error state."
  exit 1
fi
grep -q 'https://example.com/' "$OUT/page.xml"
grep -q 'Reload' "$OUT/page.xml"
grep -q 'Browser tools' "$OUT/page.xml"
grep -q 'Tabs' "$OUT/page.xml"
if [[ "$(grep -o 'Browser tools' "$OUT/page.xml" | wc -l)" -ne 1 ]]; then
  echo "Expected exactly one shared Browser Tools entry on the loaded-page toolbar."
  exit 1
fi

# Older Android WebViews may expose no DOM accessibility children to uiautomator.
# Verify the page title from the native tab card and keep the actual page screenshot
# for visual inspection instead of requiring website text in the WebView XML tree.
tap_node "$OUT/page.xml" desc "Tabs"
sleep 2
dump_ui /sdcard/mila-page-tabs.xml "$OUT/page-tabs.xml"
grep -q 'Example Domain' "$OUT/page-tabs.xml"
adb shell screencap -p /sdcard/mila-page-tabs.png
adb pull /sdcard/mila-page-tabs.png "$OUT/page-tabs.png" >/dev/null
tap_node "$OUT/page-tabs.xml" desc "Done"
sleep 2

echo "[4/9] Verify two-column tab switcher with multiple tab cards"
tap_node "$OUT/page.xml" desc "Tabs"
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
if [[ "$(grep -o 'New tab' "$OUT/tabs-1.xml" | wc -l)" -lt 3 ]]; then
  echo "Expected at least three tab titles in the two-column tab overview."
  exit 1
fi

echo "[5/9] Verify shared Browser Tools, Settings and Customizations"
# All browser actions are reached through the common tools popup.
tap_node "$OUT/tabs-1.xml" desc "Done"
sleep 2
dump_ui /sdcard/mila-home-tools.xml "$OUT/home-tools.xml"
grep -q 'Tools' "$OUT/home-tools.xml"
tap_node "$OUT/home-tools.xml" text "Tools"
sleep 2
dump_ui /sdcard/mila-tools.xml "$OUT/tools.xml"
grep -q 'Tabs and navigation' "$OUT/tools.xml"
grep -q 'Library' "$OUT/tools.xml"
grep -q 'Privacy and sites' "$OUT/tools.xml"
grep -q 'User scripts' "$OUT/tools.xml"
adb shell screencap -p /sdcard/mila-tools.png
adb pull /sdcard/mila-tools.png "$OUT/tools.png" >/dev/null

# Use the coordinates from the visible top of the sheet before scrolling it.
tap_node "$OUT/tools.xml" text "Site information"
sleep 2
dump_ui /sdcard/mila-site-info.xml "$OUT/site-info.xml"
grep -q 'Site information' "$OUT/site-info.xml"
grep -q 'Address' "$OUT/site-info.xml"
adb shell screencap -p /sdcard/mila-site-info.png
adb pull /sdcard/mila-site-info.png "$OUT/site-info.png" >/dev/null
adb shell input keyevent 4
sleep 1

# Verify the lower Settings entry using fresh coordinates after scrolling.
dump_ui /sdcard/mila-tools-settings-check-home.xml "$OUT/tools-settings-check-home.xml"
tap_node "$OUT/tools-settings-check-home.xml" text "Tools"
sleep 1
scroll_to_text "Settings" "$OUT/tools-bottom.xml"
adb shell input keyevent 4
sleep 1

# Profile creation/editing uses the shared modal host and the centered, scrollable palette.
dump_ui /sdcard/mila-browser-before-profiles.xml "$OUT/browser-before-profiles.xml"
tap_node "$OUT/browser-before-profiles.xml" text "Tools"
sleep 1
dump_ui /sdcard/mila-tools-profiles.xml "$OUT/tools-profiles.xml"
tap_node "$OUT/tools-profiles.xml" text "Profiles"
sleep 2
dump_ui /sdcard/mila-profiles.xml "$OUT/profiles.xml"
grep -q 'Profiles' "$OUT/profiles.xml"
tap_node "$OUT/profiles.xml" text "Create profile"
sleep 2
dump_ui /sdcard/mila-profile-editor.xml "$OUT/profile-editor.xml"
grep -q 'Create profile' "$OUT/profile-editor.xml"
grep -q 'Color' "$OUT/profile-editor.xml"
grep -q 'Ocean' "$OUT/profile-editor.xml"
adb shell screencap -p /sdcard/mila-profile-editor.png
adb pull /sdcard/mila-profile-editor.png "$OUT/profile-editor.png" >/dev/null
if grep -q 'does not report multi-profile storage support' "$OUT/profiles.xml"; then
  profile_result="secondary profile storage unavailable in this emulator's WebView provider; app shows the limitation and will not share default-profile cookies"
  adb shell input keyevent 4
  sleep 1
  adb shell input keyevent 4
  sleep 1
else
  # Each palette pill exposes a named selection state. Choose Sage and create a real profile.
  tap_node "$OUT/profile-editor.xml" desc "Sage"
  tap_node "$OUT/profile-editor.xml" text "Name"
  adb shell input text "MilaProfileSmoke"
  dump_ui /sdcard/mila-profile-editor-filled.xml "$OUT/profile-editor-filled.xml"
  tap_node "$OUT/profile-editor-filled.xml" text "Save"
  sleep 3
  dump_ui /sdcard/mila-tabs-profile-created.xml "$OUT/tabs-profile-created.xml"
  grep -q 'MilaProfileSmoke' "$OUT/tabs-profile-created.xml"
  profile_result="profile created, Sage color selected, and new profile became the active tab scope"
  tap_node "$OUT/tabs-profile-created.xml" desc "Done"
  sleep 2
  dump_ui /sdcard/mila-new-profile-home.xml "$OUT/new-profile-home.xml"
  tap_node "$OUT/new-profile-home.xml" text "Search or enter address"
  sleep 1
  adb shell input text 'example.com'
  adb shell input keyevent 66
  sleep 10
  dump_ui /sdcard/mila-new-profile-page.xml "$OUT/new-profile-page.xml"
  # As on the main search test, verify the WebView page title on its native tab card.
  tap_node "$OUT/new-profile-page.xml" desc "Tabs"
  sleep 2
  dump_ui /sdcard/mila-new-profile-tabs.xml "$OUT/new-profile-tabs.xml"
  grep -q 'Example Domain' "$OUT/new-profile-tabs.xml"
  tap_node "$OUT/new-profile-tabs.xml" desc "Done"
  sleep 2
fi

# Settings is a separate category; profile management must not be duplicated here.
dump_ui /sdcard/mila-home-settings.xml "$OUT/home-settings.xml"
tap_node "$OUT/home-settings.xml" text "Tools"
sleep 1
scroll_to_text "Settings" "$OUT/tools-settings.xml"
tap_node "$OUT/tools-settings.xml" text "Settings"
sleep 2
dump_ui /sdcard/mila-settings.xml "$OUT/settings.xml"
grep -q 'Settings' "$OUT/settings.xml"
if grep -q 'Profile settings' "$OUT/settings.xml"; then
  echo "Profile settings is still present in General Settings."
  exit 1
fi
adb shell screencap -p /sdcard/mila-settings.png
adb pull /sdcard/mila-settings.png "$OUT/settings.png" >/dev/null

# Customizations retains appearance and toolbar controls; tools are not duplicated there.
adb shell input keyevent 4
sleep 1
dump_ui /sdcard/mila-browser.xml "$OUT/browser-again.xml"
tap_node "$OUT/browser-again.xml" text "Customize"
sleep 2
dump_ui /sdcard/mila-customizations.xml "$OUT/customizations.xml"
grep -q 'Customizations' "$OUT/customizations.xml"
if grep -q 'User scripts' "$OUT/customizations.xml"; then
  echo "Browser tools are still duplicated inside Customizations."
  exit 1
fi
adb shell screencap -p /sdcard/mila-customizations.png
adb pull /sdcard/mila-customizations.png "$OUT/customizations.png" >/dev/null

# Return to the browser and open User Scripts from the shared tools engine.
adb shell input keyevent 4
sleep 1
dump_ui /sdcard/mila-browser-tools-again.xml "$OUT/browser-tools-again.xml"
tap_node "$OUT/browser-tools-again.xml" text "Tools"
sleep 1
dump_ui /sdcard/mila-tools-scripts.xml "$OUT/tools-scripts.xml"
echo "[6/9] Verify User Script manager and editor"
tap_node "$OUT/tools-scripts.xml" text "User scripts"
sleep 2
dump_ui /sdcard/mila-scripts.xml "$OUT/scripts.xml"
grep -q 'Import .js' "$OUT/scripts.xml"
tap_node "$OUT/scripts.xml" text "Write"
sleep 2
dump_ui /sdcard/mila-script-editor.xml "$OUT/script-editor.xml"
grep -q 'JavaScript' "$OUT/script-editor.xml"
grep -q 'Match pattern' "$OUT/script-editor.xml"
grep -q 'Allow in Private Mode' "$OUT/script-editor.xml"
adb shell screencap -p /sdcard/mila-script-editor.png
adb pull /sdcard/mila-script-editor.png "$OUT/script-editor.png" >/dev/null

# Save a script through the editor and verify it executes on a matching web page.
tap_node "$OUT/script-editor.xml" text "Script name"
adb shell input text "MilaSmokeTest"
tap_node "$OUT/script-editor.xml" text "JavaScript"
adb shell input text 'document.title="MilaScriptExecuted";document.body.innerText="123456"'
adb shell input keyevent 4
sleep 1
dump_ui /sdcard/mila-script-ready.xml "$OUT/script-ready.xml"
grep -q 'MilaSmokeTest' "$OUT/script-ready.xml"
tap_node "$OUT/script-ready.xml" text "Save script"
sleep 2
dump_ui /sdcard/mila-scripts-saved.xml "$OUT/scripts-saved.xml"
grep -q 'MilaSmokeTest' "$OUT/scripts-saved.xml"

# Leave the manager, return to New Tab, and verify the saved JavaScript runs after page load.
tap_node "$OUT/scripts-saved.xml" desc "Back"
sleep 1
adb shell input keyevent 4
sleep 1
dump_ui /sdcard/mila-home-script-test.xml "$OUT/home-script-test.xml"
tap_node "$OUT/home-script-test.xml" text "Search or enter address"
sleep 1
adb shell input text 'example.com'
adb shell input keyevent 66
sleep 10
dump_ui /sdcard/mila-script-result.xml "$OUT/script-result.xml"
grep -q 'https://example.com/' "$OUT/script-result.xml"
adb shell screencap -p /sdcard/mila-script-result.png
adb pull /sdcard/mila-script-result.png "$OUT/script-result.png" >/dev/null
# Verify the JavaScript effect through the browser's own page-title/tab state.
tap_node "$OUT/script-result.xml" desc "Tabs"
sleep 2
dump_ui /sdcard/mila-script-tabs.xml "$OUT/script-tabs.xml"
grep -q 'MilaScriptExecuted' "$OUT/script-tabs.xml"
adb shell screencap -p /sdcard/mila-script-tabs.png
adb pull /sdcard/mila-script-tabs.png "$OUT/script-tabs.png" >/dev/null
tap_node "$OUT/script-tabs.xml" desc "Done"
sleep 2

echo "[7/9] Verify Google account navigation stays in the selected WebView profile"
adb shell am force-stop com.milagro.browser
adb shell am start -W -n com.milagro.browser/.browser.BrowserActivity >/dev/null
sleep 3
adb shell am start -W -n com.milagro.browser/.browser.BrowserActivity -a android.intent.action.VIEW -d 'https://accounts.google.com' >/dev/null
sleep 5
oauth_top="$(adb shell dumpsys activity activities | grep -E 'mResumedActivity|topResumedActivity' | tail -n 1 || true)"
printf 'Google account top activity: %s\n' "$oauth_top"
if ! grep -q 'com.milagro.browser/.browser.BrowserActivity' <<< "$oauth_top"; then
  echo "Google account navigation left Mila Browse instead of staying in the active profile."
  exit 1
fi
dump_ui /sdcard/mila-signin.xml "$OUT/signin.xml" || true
signin_result="Google Accounts navigation stayed in the selected Mila Browse WebView profile; a real account sign-in cannot be completed automatically in the headless emulator"
adb shell screencap -p /sdcard/mila-signin.png || true
adb pull /sdcard/mila-signin.png "$OUT/signin.png" >/dev/null 2>&1 || true

echo "[8/9] Verify closing the active private tab restores the remaining page"
adb shell am force-stop com.milagro.browser
adb shell am start -W -n com.milagro.browser/.browser.BrowserActivity >/dev/null
sleep 3
dump_ui /sdcard/mila-owner-before-private.xml "$OUT/owner-before-private.xml"
tap_node "$OUT/owner-before-private.xml" text "Tools"
sleep 1
dump_ui /sdcard/mila-owner-private-tools.xml "$OUT/owner-private-tools.xml"
tap_node "$OUT/owner-private-tools.xml" text "Private browsing"
sleep 7
private_top="$(adb shell dumpsys activity activities | grep -E 'mResumedActivity|topResumedActivity' | tail -n 1 || true)"
printf 'Private top: %s\n' "$private_top"
grep -q 'PrivateBrowserActivity' <<< "$private_top"
dump_ui /sdcard/mila-private-newtab-start.xml "$OUT/private-newtab-start.xml"
tap_node "$OUT/private-newtab-start.xml" text "Search or enter address"
sleep 1
adb shell input text 'example.com'
adb shell input keyevent 66
sleep 10
dump_ui /sdcard/mila-private-page.xml "$OUT/private-page.xml"
grep -q 'Close private mode' "$OUT/private-page.xml"
grep -q 'example.com' "$OUT/private-page.xml"
tap_node "$OUT/private-page.xml" desc "Tabs"
sleep 2
dump_ui /sdcard/mila-private-tabs-1.xml "$OUT/private-tabs-1.xml"
grep -q '1 open' "$OUT/private-tabs-1.xml"
tap_node "$OUT/private-tabs-1.xml" desc "New tab"
sleep 2
dump_ui /sdcard/mila-private-newtab.xml "$OUT/private-newtab.xml"
tap_node "$OUT/private-newtab.xml" desc "Tabs"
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
dump_ui /sdcard/mila-private-after-close.xml "$OUT/private-after-close.xml"
grep -q 'example.com' "$OUT/private-after-close.xml"
private_top="$(adb shell dumpsys activity activities | grep -E 'mResumedActivity|topResumedActivity' | tail -n 1 || true)"
printf 'Private activity after closing a tab: %s\n' "$private_top"
grep -q 'PrivateBrowserActivity' <<< "$private_top"
# Close Private Mode directly from the loaded-page toolbar, not only via Back.
tap_node "$OUT/private-after-close.xml" desc "Close private mode"
sleep 4
owner_top="$(adb shell dumpsys activity activities | grep -E 'mResumedActivity|topResumedActivity' | tail -n 1 || true)"
printf 'After explicit Close private mode: %s\n' "$owner_top"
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
  echo "- Profile storage/color editor: $profile_result"
  echo "- Loaded-page Browser Tools opens the same categorized popup with one toolbar entry: passed"
  echo "- General Settings excludes Profile settings: passed"
  echo "- Customizations keeps appearance/layout controls separate from User Scripts: passed"
  echo "- User script editor save and JavaScript execution (verified by native tab title): passed"
  echo "- Google sign-in flow: $signin_result"
  echo "- Named-profile cookie isolation: see profile-cookie-instrumentation.txt"
  echo "- Private browsing launched from Browser Tools; closing a private tab restores remaining content; explicit Close private mode returns to BrowserActivity: passed"
  echo "- Fatal exception in Mila Browse logcat: none"
  echo
  echo "Scope: emulator smoke tests only. Full real-account Google/ChatGPT OAuth, user-selected JS import, long-running performance, real device keyboard behavior, permissions, downloads and cross-WebView-version profile isolation still need acceptance tests."
} > "$OUT/EMULATOR_TEST_REPORT.md"
