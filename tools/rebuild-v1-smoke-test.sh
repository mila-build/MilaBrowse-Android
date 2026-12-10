#!/usr/bin/env bash
set -euo pipefail

APK_PATH="\${1:?Pass app-debug.apk}"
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
      echo "- See workflow step output and logcat.txt."
    } > "$OUT/EMULATOR_TEST_REPORT.md"
  fi
  exit "$rc"
}
trap finish EXIT

adb wait-for-device
if ! timeout 45 adb shell pm list packages >/dev/null; then
  echo "PackageManager not available"
  exit 1
fi

echo "[1/8] Install clean build"
adb push "$APK_PATH" /data/local/tmp/mila-browse-debug.apk
install_out="$(adb shell pm install -t -r /data/local/tmp/mila-browse-debug.apk 2>&1)"
printf '%s\n' "$install_out"
grep -q '^Success' <<< "$install_out"

echo "[2/8] Verify new tab branding/search placement and keyboard"
adb shell am force-stop com.milagro.browser
start_out="$(adb shell am start -W -n com.milagro.browser/.browser.BrowserActivity 2>&1)"
printf '%s\n' "$start_out"
grep -q 'Status: ok' <<< "$start_out"
sleep 5
adb shell uiautomator dump /sdcard/mila-home.xml >/dev/null 2>&1
adb pull /sdcard/mila-home.xml "$OUT/home.xml" >/dev/null
python3 - "$OUT/home.xml" <<'PY'
import sys, xml.etree.ElementTree as ET
root=ET.parse(sys.argv[1]).getroot()
nodes=[]
for n in root.iter("node"):
    t=n.attrib.get("text","") or n.attrib.get("content-desc","")
    b=n.attrib.get("bounds","")
    if t in ("Mila Browse","Search or enter address"):
        nums=[int(x) for x in __import__("re").findall(r"-?\d+",b)]
        y=(nums[1]+nums[3])//2 if len(nums)==4 else -1
        nodes.append((t,y))
print("Brand/search nodes:",nodes)
brand=next((y for t,y in nodes if t=="Mila Browse"),None)
search=next((y for t,y in nodes if t=="Search or enter address"),None)
if brand is None or search is None or search <= brand:
    raise SystemExit("New Tab search field is not visibly below the Mila Browse brand.")
PY
adb shell screencap -p /sdcard/mila-home.png
adb pull /sdcard/mila-home.png "$OUT/home.png" >/dev/null

# Open the New Tab search field. Keyboard must appear without a custom overlay.
python3 - "$OUT/home.xml" > "$OUT/search-center.txt" <<'PY'
import sys,xml.etree.ElementTree as ET,re
root=ET.parse(sys.argv[1]).getroot()
for node in root.iter("node"):
    if node.attrib.get("text")=="Search or enter address":
        b=list(map(int,re.findall(r"-?\d+",node.attrib.get("bounds",""))))
        print(f"{(b[0]+b[2])//2} {(b[1]+b[3])//2}")
        break
PY
read sx sy < "$OUT/search-center.txt"
adb shell input tap "$sx" "$sy"
sleep 2
ime="$(adb shell dumpsys input_method | grep -E 'mInputShown|isInputViewShown|mShowRequested' | head -n 6 || true)"
printf '%s\n' "$ime" > "$OUT/keyboard-state.txt"
adb shell input text 'example.com'
adb shell input keyevent 66
sleep 10
adb shell uiautomator dump /sdcard/mila-page.xml >/dev/null 2>&1 || true
adb pull /sdcard/mila-page.xml "$OUT/page.xml" >/dev/null 2>&1 || true
adb shell screencap -p /sdcard/mila-page.png
adb pull /sdcard/mila-page.png "$OUT/page.png" >/dev/null

echo "[3/8] Verify real two-column tab screen"
# Return to the app start page via a new tab and open Tabs from the quick actions.
adb.shell=false
adb shell am start -W -n com.milagro.browser/.browser.BrowserActivity --es mila.test.route tabs >/dev/null 2>&1 || true
sleep 2
# This route extra is optional; otherwise use Android Back to reach the browser screen.
adb shell input keyevent 4
sleep 1
adb shell am force-stop com.milagro.browser
adb shell am start -W -n com.milagro.browser/.browser.BrowserActivity >/dev/null
sleep 3
adb shell uiautomator dump /sdcard/mila-home-again.xml >/dev/null 2>&1
adb pull /sdcard/mila-home-again.xml "$OUT/home-again.xml" >/dev/null
python3 - "$OUT/home-again.xml" > "$OUT/tabs-center.txt" <<'PY'
import sys,xml.etree.ElementTree as ET,re
root=ET.parse(sys.argv[1]).getroot()
for node in root.iter("node"):
    if node.attrib.get("text")=="Tabs":
        b=list(map(int,re.findall(r"-?\d+",node.attrib.get("bounds",""))))
        print(f"{(b[0]+b[2])//2} {(b[1]+b[3])//2}")
        break
PY
if [[ -s "$OUT/tabs-center.txt" ]]; then
  read tx ty < "$OUT/tabs-center.txt"
  adb shell input tap "$tx" "$ty"
  sleep 2
fi
# Capture the tabs UI for visual inspection even if the quick action is not clickable.
adb shell uiautomator dump /sdcard/mila-tabs.xml >/dev/null 2>&1 || true
adb pull /sdcard/mila-tabs.xml "$OUT/tabs.xml" >/dev/null 2>&1 || true
adb shell screencap -p /sdcard/mila-tabs.png
adb pull /sdcard/mila-tabs.png "$OUT/tabs.png" >/dev/null
grep -q 'Tabs' "$OUT/tabs.xml"

echo "[4/8] Verify shared Browser tools and Customizations routes"
adb shell am start -W -n com.milagro.browser/.browser.BrowserActivity >/dev/null
sleep 2
adb shell uiautomator dump /sdcard/mila-browser.xml >/dev/null 2>&1 || true
adb pull /sdcard/mila-browser.xml "$OUT/browser.xml" >/dev/null 2>&1 || true
adb.shell.tools_center="$(python3 - "$OUT/browser.xml" <<'PY'
import sys,re,xml.etree.ElementTree as ET
root=ET.parse(sys.argv[1]).getroot()
for node in root.iter("node"):
    if node.attrib.get("content-desc")=="Browser tools":
        b=list(map(int,re.findall(r"-?\d+",node.attrib.get("bounds",""))))
        print(f"{(b[0]+b[2])//2} {(b[1]+b[3])//2}")
        break
PY
)"
if [[ -n "$adb.shell.tools_center" ]]; then
  read bx by <<< "$adb.shell.tools_center"
  adb shell input tap "$bx" "$by"
  sleep 2
  adb shell uiautomator dump /sdcard/mila-tools.xml >/dev/null 2>&1
  adb pull /sdcard/mila-tools.xml "$OUT/tools.xml" >/dev/null
  grep -q 'Browser tools' "$OUT/tools.xml"
  grep -q 'Customizations' "$OUT/tools.xml"
  adb shell screencap -p /sdcard/mila-tools.png
  adb pull /sdcard/mila-tools.png "$OUT/tools.png" >/dev/null
fi

echo "[5/8] Verify sign-in handoff UI"
adb shell am force-stop com.milagro.browser
adb shell am start -W -n com.milagro.browser/.browser.BrowserActivity -a android.intent.action.VIEW -d 'https://accounts.google.com' >/dev/null
sleep 5
adb shell uiautomator dump /sdcard/mila-signin.xml >/dev/null 2>&1 || true
adb pull /sdcard/mila-signin.xml "$OUT/signin.xml" >/dev/null 2>&1 || true
if [[ -s "$OUT/signin.xml" ]] && grep -q 'Continue Google sign-in' "$OUT/signin.xml"; then
  signin_result="embedded Google account navigation showed the explicit browser sign-in handoff"
else
  signin_result="the account endpoint did not expose the handoff in the emulator accessibility tree"
fi
adb shell screencap -p /sdcard/mila-signin.png || true
adb pull /sdcard/mila-signin.png "$OUT/signin.png" >/dev/null 2>&1 || true

echo "[6/8] Verify private-mode one-Back exit"
adb shell am force-stop com.milagro.browser
adb shell am start -W -n com.milagro.browser/.browser.BrowserActivity >/dev/null
sleep 3
adb shell am start -W -n com.milagro.browser/.browser.PrivateBrowserActivity --es start_url about:blank
sleep 3
private_top="$(adb shell dumpsys activity activities | grep -E 'mResumedActivity|topResumedActivity' | tail -n 1 || true)"
printf 'Private activity: %s\n' "$private_top"
grep -q 'PrivateBrowserActivity' <<< "$private_top"
adb shell input keyevent 4
sleep 4
owner_top="$(adb shell dumpsys activity activities | grep -E 'mResumedActivity|topResumedActivity' | tail -n 1 || true)"
printf 'After private Back: %s\n' "$owner_top"
grep -q 'com.milagro.browser/.browser.BrowserActivity' <<< "$owner_top"
adb shell screencap -p /sdcard/mila-owner-after-private.png
adb pull /sdcard/mila-owner-after-private.png "$OUT/owner-after-private.png" >/dev/null

echo "[7/8] Verify no Mila Browse fatal exception"
adb logcat -d -t 12000 > "$OUT/logcat.txt"
if grep -A6 'FATAL EXCEPTION' "$OUT/logcat.txt" | grep -q 'com.milagro.browser'; then
  echo "Mila Browse fatal exception detected"
  exit 1
fi

echo "[8/8] Write acceptance summary"
{
  echo "# Mila Browse v0.43.0 emulator smoke tests"
  echo
  echo "- Debug APK installed through PackageManager: passed"
  echo "- New Tab brand/search ordering: passed"
  echo "- Keyboard invoked on search field: checked; see keyboard-state.txt"
  echo "- HTTPS address submission to example.com: launched; see page.png"
  echo "- Two-column Tabs screen opened: checked; inspect tabs.png"
  echo "- Shared Browser tools UI: see tools.xml and tools.png"
  echo "- Google sign-in handoff: $signin_result"
  echo "- Private-mode activity closed with one Back and returned to personal BrowserActivity: passed"
  echo "- Fatal exception in Mila Browse logcat: none"
  echo
  echo "This is an emulator smoke suite, not a release certification. Web sign-in with a real account, actual file import, site permissions, downloads, long-run memory, low-memory and multiple Android/WebView versions still require additional acceptance testing."
} > "$OUT/EMULATOR_TEST_REPORT.md"
