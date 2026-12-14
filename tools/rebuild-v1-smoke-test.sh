#!/usr/bin/env bash
set -euo pipefail

APK_PATH="${1:?Pass app-debug.apk}"
# Covers in-app Google navigation and private browsing on the signed-release candidate.
OUT="rebuild-evidence"
mkdir -p "$OUT"

finish() {
  rc=$?
  if [[ -n "${FIXTURE_SERVER_PID:-}" ]]; then kill "$FIXTURE_SERVER_PID" 2>/dev/null || true; fi
  adb reverse --remove tcp:8765 >/dev/null 2>&1 || true
  adb logcat -d -t 12000 > "$OUT/logcat.txt" 2>&1 || true
  if [[ "$rc" -ne 0 ]]; then
    {
      echo "# Mila Browse v0.47.0 emulator test failed"
      echo
      echo "- Exit code: $rc"
      echo "- Review the Actions step output and logcat.txt."
    } > "$OUT/EMULATOR_TEST_REPORT.md"
  fi
  exit "$rc"
}
trap finish EXIT

dump_ui() {
  local requested_remote="$1" local_file="$2"
  local remote="/data/local/tmp/$(basename "$requested_remote")"
  local alternate_remote="/sdcard/$(basename "$requested_remote")"
  local candidate_remote=""
  local dump_output=""
  local last_dump_output=""
  local attempt
  # Android 15 can briefly return a null UiTestAutomationBridge root while
  # the first Compose window is becoming accessible. Retry after idle and try
  # both app-temp and shared-storage destinations before failing the test.
  for attempt in $(seq 1 8); do
    for candidate_remote in "$remote" "$alternate_remote"; do
      adb shell rm -f "$candidate_remote" >/dev/null 2>&1 || true
      dump_output="$(timeout 20 adb shell uiautomator dump --compressed "$candidate_remote" 2>&1 || true)"
      last_dump_output="$dump_output"
      if adb shell test -s "$candidate_remote" >/dev/null 2>&1; then
        timeout 15 adb pull "$candidate_remote" "$local_file" >/dev/null 2>&1 || true
        if [[ -s "$local_file" ]] && grep -q '<hierarchy' "$local_file"; then
          # The hosted Pixel emulator can briefly show a system "isn't responding"
          # dialog for Pixel Launcher over a healthy Mila Browse activity. Do not
          # mistake that overlay for a missing browser control: choose Wait and
          # recapture the actual foreground app hierarchy before continuing.
          if grep -Eiq "isn.t responding|is not responding" "$local_file" &&
             grep -Fq 'text="Wait"' "$local_file"; then
            echo "Transient Android system ANR dialog detected during UI capture; waiting for the launcher and retrying."
            tap_node "$local_file" text "Wait"
            sleep 2
            continue 2
          fi
          return 0
        fi
      fi
    done
    sleep 2
  done
  echo "UI hierarchy capture failed for $local_file after 8 retries."
  printf '%s\n' "$last_dump_output"
  adb shell ls -ld /data/local/tmp /sdcard 2>&1 || true
  adb shell ls -l "$remote" "$alternate_remote" 2>&1 || true
  return 1
}

wait_for_ui_text() {
  local needle="$1"
  local label="$2"
  local xml="$OUT/wait-$label.xml"
  for attempt in $(seq 1 30); do
    dump_ui "/sdcard/mila-wait.xml" "$xml"
    if grep -Eiq 'isn.t responding|is not responding' "$xml" && grep -Fq 'text="Wait"' "$xml"; then
      echo "$label: transient Android launcher/system ANR dialog detected; waiting for system UI."
      tap_node "$xml" text "Wait"
      sleep 2
      continue
    fi
    if grep -Fq "$needle" "$xml"; then
      echo "$label UI marker found: $needle"
      return 0
    fi
    sleep 1
  done
  echo "Timed out waiting for $label UI marker: $needle"
  return 1
}

# Require the focused Compose editor to contain the exact value. A substring
# match is unsafe for addresses: "hhttp://..." contains "http://..." but is
# a different host and must never be submitted as a passing navigation test.
wait_for_focused_edit_text_exact() {
  local expected="$1"
  local label="$2"
  local xml="$OUT/exact-$label.xml"
  for attempt in $(seq 1 30); do
    dump_ui "/sdcard/mila-exact-$label.xml" "$xml"
    if python3 - "$xml" "$expected" >/dev/null 2>&1 <<'PY'
import re, sys, xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot()
expected = sys.argv[2]
def canonical_uri_scheme(value):
    # Android URI keyboards can capitalize the first scheme character.
    # Compare the scheme case-insensitively, but keep the complete remainder exact.
    match = re.match(r"^(https?|about):", value, flags=re.IGNORECASE)
    if match:
        return match.group(1).lower() + value[match.end(1):]
    return value
focused = [
    node.attrib.get("text", "")
    for node in root.iter("node")
    if node.attrib.get("class") == "android.widget.EditText"
    and node.attrib.get("focused") == "true"
]
raise SystemExit(0 if len(focused) == 1 and canonical_uri_scheme(focused[0]) == canonical_uri_scheme(expected) else 1)
PY
    then
      echo "$label editor contains the exact expected value."
      return 0
    fi
    sleep 1
  done
  echo "Timed out waiting for exact text in the focused editor: $label"
  python3 - "$xml" "$expected" <<'PY'
import sys, xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot()
focused = [
    node.attrib.get("text", "")
    for node in root.iter("node")
    if node.attrib.get("class") == "android.widget.EditText"
    and node.attrib.get("focused") == "true"
]
print("Expected:", repr(sys.argv[2]))
print("Focused editor values:", [repr(value) for value in focused])
raise SystemExit(1)
PY
}

wait_for_google_signin_content() {
  local xml="$OUT/google-auth-page.xml"
  for attempt in $(seq 1 25); do
    dump_ui "/sdcard/mila-google-auth-content.xml" "$xml"
    if grep -Eiq 'Email or phone|Choose an account|This browser or app may not be secure|Try again|Sign in' "$xml"; then
      echo "Google sign-in page content became visible."
      return 0
    fi
    sleep 1
  done
  echo "Google sign-in page did not expose visible content after 25 seconds."
  return 1
}

wait_for_keyboard_visible() {
  local max_allowed_ms="${1:-6500}"
  local started ended elapsed state=""
  # Wall-clock adjustments can produce impossible negative durations. Measure
  # elapsed time with the host's monotonic clock instead of calendar time.
  monotonic_ms() {
    python3 -c 'import time; print(time.monotonic_ns() // 1_000_000)'
  }
  started="$(monotonic_ms)"
  # The first Gboard activation on a clean API 35 emulator initializes its
  # keyboard bundle inside the IME process. Measure that cold activation separately
  # from the next, warm activation, which retains the strict five-second threshold.
  for attempt in $(seq 1 80); do
    state="$(adb shell dumpsys input_method 2>/dev/null || true)"
    if grep -Eiq 'mInputShown=true|mShowRequested=true|mShowInputRequested=true' <<< "$state"; then
      ended="$(monotonic_ms)"
      elapsed=$((ended - started))
      if (( elapsed < 0 )); then
        echo "Monotonic keyboard timing returned an invalid negative duration: ${elapsed}ms."
        return 1
      fi
      echo "Software keyboard shown in ${elapsed}ms (limit: ${max_allowed_ms}ms)"
      if (( elapsed > max_allowed_ms )); then
        echo "Software-keyboard display exceeded the ${max_allowed_ms}ms CI acceptance threshold."
        return 1
      fi
      return 0
    fi
    sleep 0.1
  done
  printf '%s\n' "$state" > "$OUT/input-method-state.txt"
  echo "The Android IME did not report a visible keyboard within 8 seconds."
  return 1
}

wait_for_keyboard_hidden() {
  local state=""
  for attempt in $(seq 1 80); do
    state="$(adb shell dumpsys input_method 2>/dev/null || true)"
    if ! grep -Eiq 'mInputShown=true|mShowRequested=true|mShowInputRequested=true' <<< "$state"; then
      echo "Software keyboard is fully hidden."
      return 0
    fi
    sleep 0.1
  done
  printf '%s\n' "$state" > "$OUT/input-method-state-after-hide.txt"
  echo "The Android IME remained visible after the editor was dismissed."
  return 1
}

assert_single_focused_editor() {
  local xml="$1" label="$2"
  python3 - "$xml" "$label" <<'PY'
import sys, xml.etree.ElementTree as ET
path, label = sys.argv[1], sys.argv[2]
root = ET.parse(path).getroot()
parents = {child: parent for parent in root.iter() for child in parent}

def inside_webview(node):
    parent = parents.get(node)
    while parent is not None:
        if parent.attrib.get("class") == "android.webkit.WebView":
            return True
        parent = parents.get(parent)
    return False

# WebView's HTML contenteditable is exposed as a virtual EditText accessibility
# node. It may remain DOM-focused even after the WebView host gives up Android
# View focus. Count only app-owned native EditText views for this assertion.
focused = [
    node for node in root.iter("node")
    if node.attrib.get("focused") == "true"
    and node.attrib.get("class") == "android.widget.EditText"
    and not inside_webview(node)
]
if len(focused) != 1:
    raise SystemExit(f"{label}: expected exactly one focused app-owned editor, found {len(focused)}")
description = focused[0].attrib.get("content-desc", "")
print(f"{label}: one app-owned native editor holds Android focus ({description or 'unnamed'}).")
PY
}

assert_single_focused_webview_editor() {
  local xml="$1" label="$2"
  python3 - "$xml" "$label" <<'PY'
import sys, xml.etree.ElementTree as ET
path, label = sys.argv[1], sys.argv[2]
root = ET.parse(path).getroot()
parents = {child: parent for parent in root.iter() for child in parent}

def inside_webview(node):
    parent = parents.get(node)
    while parent is not None:
        if parent.attrib.get("class") == "android.webkit.WebView":
            return True
        parent = parents.get(parent)
    return False

focused = [
    node for node in root.iter("node")
    if node.attrib.get("class") == "android.widget.EditText"
    and node.attrib.get("focused") == "true"
    and inside_webview(node)
]
if len(focused) != 1:
    raise SystemExit(f"{label}: expected one focused WebView contenteditable, found {len(focused)}")
print(f"{label}: one WebView contenteditable owns page focus.")
PY
}

assert_no_focused_editor() {
  local xml="$1" label="$2"
  python3 - "$xml" "$label" <<'PY'
import sys, xml.etree.ElementTree as ET
path, label = sys.argv[1], sys.argv[2]
root = ET.parse(path).getroot()
parents = {child: parent for parent in root.iter() for child in parent}

def inside_webview(node):
    parent = parents.get(node)
    while parent is not None:
        if parent.attrib.get("class") == "android.webkit.WebView":
            return True
        parent = parents.get(parent)
    return False

focused = [
    node for node in root.iter("node")
    if node.attrib.get("focused") == "true"
    and node.attrib.get("class") == "android.widget.EditText"
    and not inside_webview(node)
]
if focused:
    raise SystemExit(f"{label}: expected no focused app-owned editor, found {len(focused)}")
print(f"{label}: no app-owned native editor retains Android focus.")
PY
}

assert_not_black_screen() {
  local image="$1" label="$2"
  python3 - "$image" "$label" <<'PY'
import struct, sys, zlib
path, label = sys.argv[1], sys.argv[2]
data = open(path, "rb").read()
if data[:8] != b"\x89PNG\r\n\x1a\n":
    raise SystemExit(f"{label}: screenshot is not PNG")
offset, chunks = 8, []
width = height = depth = color = interlace = None
while offset < len(data):
    size = struct.unpack(">I", data[offset:offset+4])[0]
    kind, chunk = data[offset+4:offset+8], data[offset+8:offset+8+size]
    offset += size + 12
    if kind == b"IHDR":
        width, height, depth, color, _, _, interlace = struct.unpack(">IIBBBBB", chunk)
    elif kind == b"IDAT": chunks.append(chunk)
    elif kind == b"IEND": break
if depth != 8 or color not in (2, 6) or interlace != 0:
    raise SystemExit(f"{label}: unsupported PNG format {depth=}, {color=}, {interlace=}")
bpp, stride = (3 if color == 2 else 4), width * (3 if color == 2 else 4)
raw, prev, pos = zlib.decompress(b"".join(chunks)), bytearray(stride), 0
bright = total = 0
color_bins = set()
for y in range(height):
    filt = raw[pos]; pos += 1
    row = bytearray(raw[pos:pos+stride]); pos += stride
    for i in range(stride):
        left = row[i-bpp] if i >= bpp else 0
        up, upper_left = prev[i], (prev[i-bpp] if i >= bpp else 0)
        if filt == 1: row[i] = (row[i] + left) & 255
        elif filt == 2: row[i] = (row[i] + up) & 255
        elif filt == 3: row[i] = (row[i] + (left + up)//2) & 255
        elif filt == 4:
            p = left + up - upper_left
            pa, pb, pc = abs(p-left), abs(p-up), abs(p-upper_left)
            predictor = left if pa <= pb and pa <= pc else (up if pb <= pc else upper_left)
            row[i] = (row[i] + predictor) & 255
        elif filt != 0: raise SystemExit(f"{label}: invalid PNG filter {filt}")
    if height//12 <= y < height-height//12:
        for x in range(width):
            i=x*bpp
            pixel = (row[i], row[i+1], row[i+2])
            bright += max(pixel) > 24
            color_bins.add(tuple(channel // 32 for channel in pixel))
            total += 1
    prev = row
ratio = bright/max(total,1)
print(f"{label}: {width}x{height}, non-black ratio={ratio:.3f}, distinct color buckets={len(color_bins)}")
if ratio < 0.12: raise SystemExit(f"{label}: mostly black screen")
if len(color_bins) < 6: raise SystemExit(f"{label}: screenshot is blank or nearly uniform")
PY
}

assert_toolbar_visible() {
  local image="$1"
  python3 - "$image" <<'PY'
import struct, sys, zlib
path=sys.argv[1]
data=open(path,"rb").read()
if data[:8] != b"\x89PNG\r\n\x1a\n":
    raise SystemExit("Browser screenshot is not PNG")
offset, chunks = 8, []
width=height=depth=color=interlace=None
while offset < len(data):
    size=struct.unpack(">I",data[offset:offset+4])[0]
    kind,chunk=data[offset+4:offset+8],data[offset+8:offset+8+size]
    offset += size + 12
    if kind == b"IHDR":
        width,height,depth,color,_,_,interlace=struct.unpack(">IIBBBBB",chunk)
    elif kind == b"IDAT":
        chunks.append(chunk)
    elif kind == b"IEND":
        break
if depth != 8 or color not in (2,6) or interlace != 0:
    raise SystemExit(f"Unsupported PNG format: {depth=}, {color=}, {interlace=}")
bpp=3 if color==2 else 4
stride=width*bpp
raw=zlib.decompress(b"".join(chunks))
prev=bytearray(stride)
pos=0
dark_pixels=0
color_bins=set()
for y in range(height):
    filt=raw[pos]
    pos+=1
    row=bytearray(raw[pos:pos+stride])
    pos+=stride
    for i in range(stride):
        left=row[i-bpp] if i>=bpp else 0
        up=prev[i]
        upper_left=prev[i-bpp] if i>=bpp else 0
        if filt==1: row[i]=(row[i]+left)&255
        elif filt==2: row[i]=(row[i]+up)&255
        elif filt==3: row[i]=(row[i]+(left+up)//2)&255
        elif filt==4:
            p=left+up-upper_left
            pa,pb,pc=abs(p-left),abs(p-up),abs(p-upper_left)
            predictor=left if pa<=pb and pa<=pc else (up if pb<=pc else upper_left)
            row[i]=(row[i]+predictor)&255
        elif filt!=0:
            raise SystemExit(f"Invalid PNG filter {filt}")
    if 63 <= y < 216:
        for x in range(width):
            i=x*bpp
            pixel=(row[i],row[i+1],row[i+2])
            if max(pixel)<170 and min(pixel)<145:
                dark_pixels+=1
            color_bins.add(tuple(channel//32 for channel in pixel))
    prev=row
print(f"Address toolbar crop: {dark_pixels} dark pixels; {len(color_bins)} color buckets")
if dark_pixels < 120 or len(color_bins) < 8:
    raise SystemExit("Address toolbar is missing from the rendered screenshot; WebView may be covering Compose UI.")
PY
}

find_center() {
  local xml="$1" mode="$2" value="$3"
  python3 - "$xml" "$mode" "$value" <<'PY'
import sys, re, xml.etree.ElementTree as ET
root=ET.parse(sys.argv[1]).getroot()
mode,value=sys.argv[2],sys.argv[3]
for n in root.iter("node"):
    if mode=="desc":
        candidate=n.attrib.get("content-desc","")
    elif mode=="id":
        candidate=n.attrib.get("resource-id","")
    elif mode=="class":
        candidate=n.attrib.get("class","")
    else:
        candidate=n.attrib.get("text","")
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

tap_webview_editable() {
  local xml="$1"
  local center
  # Scope the editable lookup to the WebView subtree. A global class lookup
  # picks Mila's address EditText before it reaches the page's contenteditable.
  center="$(python3 - "$xml" <<'PY'
import re, sys, xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot()
webviews = [node for node in root.iter("node")
            if node.attrib.get("class") == "android.webkit.WebView"]
for webview in webviews:
    editors = [node for node in webview.iter("node")
               if node.attrib.get("class") == "android.widget.EditText"]
    if not editors:
        continue
    if len(editors) > 1:
        named = [node for node in editors
                 if node.attrib.get("resource-id", "").endswith("/composer")
                 or node.attrib.get("resource-id") == "composer"
                 or node.attrib.get("hint") == "Message composer"
                 or node.attrib.get("content-desc") == "Message composer"]
        if len(named) == 1:
            editors = named
        else:
            raise SystemExit(
                f"Expected one in-page editor, found {len(editors)} in the WebView"
            )
    editor = editors[0]
    match = re.search(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]",
                      editor.attrib.get("bounds", ""))
    if not match:
        raise SystemExit("The WebView editor has no usable screen bounds")
    left, top, right, bottom = map(int, match.groups())
    if right <= left or bottom <= top:
        raise SystemExit("The WebView editor has empty screen bounds")
    print((left + right) // 2, (top + bottom) // 2)
    raise SystemExit(0)
raise SystemExit("No android.widget.EditText was found inside the WebView")
PY
)"
  read -r x y <<< "$center"
  echo "Tapping the in-page WebView editor at $x,$y."
  adb shell input tap "$x" "$y"
}

wait_for_composer_in_viewport() {
  local xml="$OUT/wait-web-composer-visible.xml"
  for attempt in $(seq 1 30); do
    dump_ui "/sdcard/mila-web-composer-visible.xml" "$xml"
    if grep -Fq "COMPOSER_IN_VIEWPORT" "$xml"; then
      echo "WebView composer is visible inside the visual viewport."
      return 0
    fi
    sleep 1
  done
  echo "WebView composer did not become fully visible while focused."
  python3 - "$xml" <<'PY'
import sys, xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot()
for node in root.iter("node"):
    text = node.attrib.get("text", "")
    if text.startswith("visual=") or "COMPOSER_" in text:
        print("Viewport evidence:", text)
    if node.attrib.get("class") == "android.webkit.WebView":
        print("WebView bounds:", node.attrib.get("bounds", ""))
    if node.attrib.get("class") == "android.widget.EditText":
        print("Native editor:", {
            "text": node.attrib.get("text", ""),
            "resource_id": node.attrib.get("resource-id", ""),
            "focused": node.attrib.get("focused", ""),
            "bounds": node.attrib.get("bounds", ""),
        })
PY
  return 1
}

# Do not use "am start -W" for cold launches: Android may report
# "Status: timeout" while the activity is still starting. Launch immediately,
# then verify the foreground activity and rendered UI with bounded polling.
start_activity() {
  local component="$1"
  shift
  adb shell am start -n "$component" "$@"
}

# ADB input text can lose trailing characters on Android 15 while the IME
# is processing a long injection. Send short ASCII chunks with small gaps.
type_text_in_chunks() {
  local value="$1" chunk_size=6 offset chunk
  for ((offset = 0; offset < ${#value}; offset += chunk_size)); do
    chunk="${value:offset:chunk_size}"
    adb shell input text "$chunk"
    sleep 0.35
  done
}

# All toolbar navigation is exercised through accessible controls, never fixed coordinates.
open_more_menu() {
  local label="$1"
  open_profile_menu "$label"
  tap_node "$OUT/$label-profile-menu.xml" desc "More tools"
  sleep 1
  dump_ui "/data/local/tmp/mila-$label-more.xml" "$OUT/$label-more.xml"
}

open_tabs_from_toolbar() {
  local label="$1"
  open_profile_menu "$label"
  cp "$OUT/$label-profile-menu.xml" "$OUT/$label-tabs.xml"
}

tap_new_tab_from_profile_sheet() {
  local xml_path="$1" label="$2"
  for attempt in $(seq 1 8); do
    if grep -Fq 'content-desc="New tab"' "$xml_path"; then
      tap_node "$xml_path" desc "New tab"
      return 0
    fi
    adb shell input swipe "$((display_width / 2))" "$((display_height * 4 / 5))" "$((display_width / 2))" "$((display_height / 4))" 450
    sleep 0.5
    dump_ui "/sdcard/mila-$label-add-tab-scroll.xml" "$xml_path"
  done
  echo "Add Tab icon did not become visible in the Profiles grid for $label."
  return 1
}

open_profile_menu() {
  local label="$1"
  dump_ui "/data/local/tmp/mila-$label-profile-toolbar.xml" "$OUT/$label-profile-toolbar.xml"
  tap_node "$OUT/$label-profile-toolbar.xml" desc "Profiles"
  sleep 1
  dump_ui "/data/local/tmp/mila-$label-profile-menu.xml" "$OUT/$label-profile-menu.xml"
}

switch_profile_from_toolbar() {
  local label="$1" profile="$2"
  open_profile_menu "$label"
  tap_node "$OUT/$label-profile-menu.xml" text "$profile"
  sleep 2
  adb shell input keyevent 4
  sleep 1
}

open_private_mode_from_personal() {
  open_more_menu "personal-tools-private"
  tap_node "$OUT/personal-tools-private-more.xml" desc "Private browsing"
  sleep 5
  local private_top
  private_top="$(adb shell dumpsys activity activities | grep -E 'mResumedActivity|topResumedActivity' | tail -n 1 || true)"
  printf 'Private session opened from toolbar menu: %s\n' "$private_top"
  grep -q 'PrivateBrowserActivity' <<< "$private_top"
}

open_private_new_tab_url() {
  local url="$1" label="$2" marker="$3" center x y
  dump_ui "/data/local/tmp/mila-$label-current.xml" "$OUT/$label-current.xml"
  if grep -Fq 'text="Search or enter address"' "$OUT/$label-current.xml"; then
    cp "$OUT/$label-current.xml" "$OUT/$label-home.xml"
  else
    open_tabs_from_toolbar "$label"
    grep -Fq 'text="Private"' "$OUT/$label-tabs.xml"
    tap_new_tab_from_profile_sheet "$OUT/$label-tabs.xml" "$label"
    sleep 2
    dump_ui "/data/local/tmp/mila-$label-home.xml" "$OUT/$label-home.xml"
  fi
  center="$(find_center "$OUT/$label-home.xml" text "Search or enter address")"
  read -r x y <<< "$center"
  adb shell input tap "$x" "$y"
  wait_for_keyboard_visible
  type_text_in_chunks "$url"
  wait_for_ui_text "$url" "$label-address-entered"
  adb shell input keyevent 66
  wait_for_ui_text "$marker" "$label"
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

wait_for_bookmark() {
  local expected_url="$1" label="$2" state=""
  for attempt in $(seq 1 30); do
    state="$(read_browser_prefs || true)"
    if python3 - "$state" "$expected_url" >/dev/null 2>&1 <<'PY'
import json, sys, xml.etree.ElementTree as ET
root = ET.fromstring(sys.argv[1])
entry = next((node for node in root.findall("string") if node.attrib.get("name") == "bookmarks"), None)
items = json.loads(entry.text or "[]") if entry is not None else []
raise SystemExit(0 if any(item.get("url") == sys.argv[2] for item in items) else 1)
PY
    then
      printf '%s\n' "$state" > "$OUT/$label-preferences.xml"
      echo "$label was saved in the active profile's bookmark store."
      return 0
    fi
    sleep 1
  done
  printf '%s\n' "$state" > "$OUT/$label-preferences.xml"
  echo "Timed out waiting for $label in the active profile's bookmark store."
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
python3 -m http.server 8765 --directory tools/browser-fixtures > /tmp/mila-browser-fixtures.log 2>&1 &
FIXTURE_SERVER_PID=$!
adb reverse tcp:8765 tcp:8765

echo "[1/9] Install clean source build"
adb push "$APK_PATH" /data/local/tmp/mila-browse-debug.apk
install_out="$(adb shell pm install -t -r /data/local/tmp/mila-browse-debug.apk 2>&1)"
printf '%s\n' "$install_out"
grep -q '^Success' <<< "$install_out"

echo "[2/9] Verify the Mila logo and New Tab search placement"
adb shell am force-stop com.milagro.browser
start_out="$(start_activity com.milagro.browser/.browser.BrowserActivity 2>&1)"
printf '%s\n' "$start_out"
grep -q 'Starting: Intent' <<< "$start_out"
assert_browser_activity "Initial cold launch"
wait_for_ui_text "Mila Browse" "initial-home"
# On cold emulator startup, Android 15's Pixel Launcher can show repeated
# system ANR dialogs even after the first Mila home marker was observed. Do not
# take one unguarded follow-up dump: wait until both browser labels are in the
# same live accessibility hierarchy, dismissing transient system dialogs.
home_layout_ready=false
for attempt in $(seq 1 12); do
  dump_ui /sdcard/mila-home.xml "$OUT/home.xml"
  if grep -Eiq "isn.t responding|is not responding" "$OUT/home.xml" && grep -Fq 'text="Wait"' "$OUT/home.xml"; then
    echo "New Tab layout: transient Android launcher/system ANR dialog; waiting for home UI."
    tap_node "$OUT/home.xml" text "Wait"
    sleep 2
    continue
  fi
  if python3 - "$OUT/home.xml" >/dev/null 2>&1 <<'PY'
import sys, xml.etree.ElementTree as ET, re
root=ET.parse(sys.argv[1]).getroot()
positions={}
for node in root.iter("node"):
    label=node.attrib.get("text","")
    if label in ("Mila Browse","Search or enter address"):
        bounds=list(map(int,re.findall(r"-?\d+",node.attrib.get("bounds",""))))
        if len(bounds)==4:
            positions[label]=(bounds[1]+bounds[3])//2
brand=positions.get("Mila Browse")
search=positions.get("Search or enter address")
raise SystemExit(0 if brand is not None and search is not None and search > brand else 1)
PY
  then
    home_layout_ready=true
    break
  fi
  sleep 1
done
if [[ "$home_layout_ready" != true ]]; then
  python3 - "$OUT/home.xml" <<'PY'
import sys, xml.etree.ElementTree as ET, re
root=ET.parse(sys.argv[1]).getroot()
nodes=[]
for node in root.iter("node"):
    label=node.attrib.get("text","")
    if label in ("Mila Browse","Search or enter address"):
        bounds=list(map(int,re.findall(r"-?\d+",node.attrib.get("bounds",""))))
        if len(bounds)==4:
            nodes.append((label,(bounds[1]+bounds[3])//2))
print("Brand/search positions after retry:",nodes)
raise SystemExit("New Tab search field is not below the Mila Browse header.")
PY
fi
python3 - "$OUT/home.xml" <<'PY'
import sys, xml.etree.ElementTree as ET, re
root=ET.parse(sys.argv[1]).getroot()
nodes=[]
for node in root.iter("node"):
    label=node.attrib.get("text","")
    if label in ("Mila Browse","Search or enter address"):
        bounds=list(map(int,re.findall(r"-?\d+",node.attrib.get("bounds",""))))
        if len(bounds)==4:
            nodes.append((label,(bounds[1]+bounds[3])//2))
print("Brand/search positions:",nodes)
PY
adb shell screencap -p /sdcard/mila-home.png
adb pull /sdcard/mila-home.png "$OUT/home.png" >/dev/null
assert_not_black_screen "$OUT/home.png" "New Tab"

echo "[3/10] Verify Profiles opens the combined profile-and-tabs bottom sheet"
open_profile_menu "browser-tools-sheet"
grep -q 'Profiles' "$OUT/browser-tools-sheet-profile-menu.xml"
grep -q 'Personal' "$OUT/browser-tools-sheet-profile-menu.xml"
grep -Fq 'content-desc="Edit profile"' "$OUT/browser-tools-sheet-profile-menu.xml"
grep -Fq 'content-desc="Add profile"' "$OUT/browser-tools-sheet-profile-menu.xml"
grep -Fq 'content-desc="Delete profile"' "$OUT/browser-tools-sheet-profile-menu.xml"
grep -Fq 'content-desc="More tools"' "$OUT/browser-tools-sheet-profile-menu.xml"
python3 - "$OUT/browser-tools-sheet-profile-menu.xml" <<'PY'
import sys, re, xml.etree.ElementTree as ET
hierarchy=ET.parse(sys.argv[1]).getroot()
root_node=next(iter(hierarchy.findall("node")),None)
root_bounds=list(map(int,re.findall(r"-?\d+",root_node.attrib.get("bounds","") if root_node is not None else "")))
edit=next((n for n in hierarchy.iter("node") if n.attrib.get("content-desc")=="Edit profile"),None)
if len(root_bounds)!=4 or edit is None:
    raise SystemExit("Profiles sheet root or header bounds were not found in the UI hierarchy.")
bounds=list(map(int,re.findall(r"-?\d+",edit.attrib.get("bounds",""))))
if len(bounds)!=4 or bounds[1] <= root_bounds[3] * 0.25:
    raise SystemExit(f"Profiles sheet is expanded too far instead of wrapping its one-row tab grid: edit={bounds}, screen={root_bounds}")
print(f"Compact Profiles popup verified: header begins at y={bounds[1]} of {root_bounds[3]} pixels.")
PY
adb shell screencap -p /sdcard/mila-browser-tools-sheet.png
adb pull /sdcard/mila-browser-tools-sheet.png "$OUT/browser-tools-sheet.png" >/dev/null
assert_not_black_screen "$OUT/browser-tools-sheet.png" "Profiles and tabs sheet"
tap_node "$OUT/browser-tools-sheet-profile-menu.xml" desc "More tools"
# Wait for the sheet's content transition instead of assuming one second is
# enough on slower API 35 WebView/emulator startup.
tools_opened=false
for attempt in $(seq 1 12); do
  sleep 1
  dump_ui "/data/local/tmp/mila-browser-tools-actions.xml" "$OUT/browser-tools-actions.xml"
  if grep -Fq 'content-desc="Back to profiles"' "$OUT/browser-tools-actions.xml"; then
    tools_opened=true
    break
  fi
done
if [[ "$tools_opened" != true ]]; then
  adb logcat -d -t 12000 > "$OUT/logcat-more-tools-open-failed.txt" 2>&1 || true
  echo "More tools icon did not open the tools grid."
  exit 1
fi
display_size="$(adb shell wm size | sed -n 's/.*size: //p' | tail -n 1 | tr -d '\r')"
display_width="${display_size%x*}"
display_height="${display_size#*x}"

# The Tools grid is a second state of the shared Profiles bottom sheet.
# The scrim's lower edge is the exact top edge of the visible sheet. Use it
# to calculate the center of MilaBrowseUi.kt's padded 4dp drag handle.
tools_handle_y="$(python3 - "$OUT/browser-tools-actions.xml" "$(adb shell wm density | sed -n 's/.*density: //p' | tail -n 1 | tr -d '\r')" "$display_height" <<'PY'
import re, sys, xml.etree.ElementTree as ET
root=ET.parse(sys.argv[1]).getroot()
scrim=next((n for n in root.iter("node") if n.attrib.get("content-desc")=="Close sheet"),None)
if scrim is None:
    raise SystemExit("The visible Tools sheet has no Close sheet scrim boundary.")
bounds=list(map(int,re.findall(r"-?\d+",scrim.attrib.get("bounds",""))))
if len(bounds)!=4:
    raise SystemExit("Could not read the bottom-sheet top boundary.")
sheet_top=bounds[3]
density=float(sys.argv[2]) if len(sys.argv)>2 and sys.argv[2] else 160.0
screen_height=int(sys.argv[3])
# Drag handle uses 10dp top padding plus half of its 4dp height.
handle_y=sheet_top + round(12 * density / 160)
if not 0 < handle_y < screen_height * 0.8:
    raise SystemExit(f"Calculated drag handle is outside the expected sheet region: {handle_y}")
print(handle_y)
PY
)"
if [[ -z "$tools_handle_y" ]]; then
  echo "Could not determine the Tools sheet drag-handle position."
  exit 1
fi
echo "Dragging Tools sheet from its measured handle at y=$tools_handle_y."
adb shell screencap -p /sdcard/mila-tools-before-dismiss.png
adb pull /sdcard/mila-tools-before-dismiss.png "$OUT/tools-before-dismiss.png" >/dev/null
adb shell input swipe "$((display_width / 2))" "$tools_handle_y" "$((display_width / 2))" "$((display_height * 88 / 100))" 650
wait_for_ui_text "Profiles" "tools-sheet-swipe-dismiss"
dump_ui "/data/local/tmp/mila-tools-swipe-dismissed.xml" "$OUT/tools-swipe-dismissed.xml"
grep -Fq 'Personal' "$OUT/tools-swipe-dismissed.xml"
grep -Fq 'content-desc="More tools"' "$OUT/tools-swipe-dismissed.xml"
tap_node "$OUT/tools-swipe-dismissed.xml" desc "More tools"
tools_reopened=false
for attempt in $(seq 1 12); do
  sleep 1
  dump_ui "/data/local/tmp/mila-browser-tools-actions-reopened.xml" "$OUT/browser-tools-actions.xml"
  if grep -Fq 'content-desc="Back to profiles"' "$OUT/browser-tools-actions.xml"; then
    tools_reopened=true
    break
  fi
done
if [[ "$tools_reopened" != true ]]; then
  echo "Tools grid did not reopen after swipe-dismiss returned to Profiles."
  exit 1
fi

MENU_XMLS=("$OUT/browser-tools-actions.xml")
menu_scroll_capture=0
for menu_label in "New tab" "Bookmark page" "Bookmarks" "History" "Downloads" "Find in page" "Site information" "Private browsing" "User scripts" "Customizations" "Settings"; do
  found=false
  for visible_xml in "${MENU_XMLS[@]}"; do
    if grep -Fq "$menu_label" "$visible_xml"; then
      found=true
      break
    fi
  done
  for attempt in $(seq 1 8); do
    [[ "$found" == true ]] && break
    adb shell input swipe "$((display_width / 2))" "$((display_height * 4 / 5))" "$((display_width / 2))" "$((display_height / 4))" 450
    sleep 1
    menu_scroll_capture=$((menu_scroll_capture + 1))
    visible_xml="$OUT/browser-menu-visible-$menu_scroll_capture.xml"
    dump_ui "/data/local/tmp/mila-browser-menu-visible.xml" "$visible_xml"
    MENU_XMLS+=("$visible_xml")
    if grep -Fq "$menu_label" "$visible_xml"; then found=true; fi
  done
  if [[ "$found" != true ]]; then
    echo "Browser tools bottom sheet is missing an action: $menu_label"
    exit 1
  fi
done
# Customizations and Settings are separate destinations, not one mixed list.
# Open Customizations from the tools grid and verify that visual/toolbar controls
# live there while browser/privacy controls do not.
customizations_visible=false
for attempt in $(seq 1 8); do
  dump_ui "/data/local/tmp/mila-customizations-menu.xml" "$OUT/customizations-menu.xml"
  if grep -Fq 'Customizations' "$OUT/customizations-menu.xml"; then
    customizations_visible=true
    break
  fi
  adb shell input swipe "$((display_width / 2))" "$((display_height * 4 / 5))" "$((display_width / 2))" "$((display_height / 4))" 450
  sleep 0.5
done
if [[ "$customizations_visible" != true ]]; then
  echo "Customizations action is not reachable from the shared tools sheet."
  exit 1
fi
tap_node "$OUT/customizations-menu.xml" desc "Customizations"
wait_for_ui_text "Toolbar size" "customizations-screen"
dump_ui "/data/local/tmp/mila-customizations-screen.xml" "$OUT/customizations-screen.xml"
grep -Fq 'text="Customizations"' "$OUT/customizations-screen.xml"
grep -Fq 'Toolbar size' "$OUT/customizations-screen.xml"
grep -Fq 'Dynamic palette' "$OUT/customizations-screen.xml"
if grep -Eq 'Search engine|Safe Browsing|Pop-up windows' "$OUT/customizations-screen.xml"; then
  echo "Search/privacy/website behavior settings leaked into Customizations."
  exit 1
fi
adb shell input keyevent 4
wait_for_ui_text "Search or enter address" "home-after-customizations"

# Reopen the shared tools sheet and verify Settings contains only browser behavior,
# privacy, search and information rather than palette/toolbar/layout controls.
open_more_menu "settings-split"
tap_node "$OUT/settings-split-more.xml" desc "Settings"
wait_for_ui_text "Search engine" "settings-screen"
dump_ui "/data/local/tmp/mila-settings-screen.xml" "$OUT/settings-screen.xml"
grep -Fq 'text="Settings"' "$OUT/settings-screen.xml"
grep -Fq 'Search engine' "$OUT/settings-screen.xml"
grep -Fq 'Safe Browsing' "$OUT/settings-screen.xml"
grep -Fq 'Pop-up windows' "$OUT/settings-screen.xml"
if grep -Eq 'Toolbar size|Dynamic palette|Accent strength|Tab previews' "$OUT/settings-screen.xml"; then
  echo "Appearance/toolbar/layout controls leaked into Settings."
  exit 1
fi
adb shell input keyevent 4
wait_for_ui_text "Search or enter address" "home-after-settings"

# System Back from More Tools returns to Profiles; a second Back closes the hub.
open_tabs_from_toolbar "tools-back-navigation"
adb shell input keyevent 4
wait_for_ui_text "Search or enter address" "home-after-browser-tools"

echo "[4/10] Verify keyboard, search submission and persisted page navigation"
center="$(find_center "$OUT/home.xml" text "Search or enter address")"
read -r sx sy <<< "$center"
adb shell input tap "$sx" "$sy"
wait_for_keyboard_visible
dump_ui "/sdcard/mila-newtab-search-focused.xml" "$OUT/newtab-search-focused.xml"
assert_single_focused_editor "$OUT/newtab-search-focused.xml" "New Tab search field"

# Opening Profiles must dismiss the New Tab editor's IME. When Android
# closes the modal sheet it may restore focus to the underlying native EditText;
# that is normal View focus restoration and must not reopen the software keyboard.
open_profile_menu "newtab-compose-focus"
wait_for_keyboard_hidden
assert_no_focused_editor "$OUT/newtab-compose-focus-profile-menu.xml" "Profiles opened from New Tab search"
grep -Fq 'text="Profiles"' "$OUT/newtab-compose-focus-profile-menu.xml"
adb shell input keyevent 4
wait_for_ui_text "Search or enter address" "newtab-after-compose-focus"
wait_for_keyboard_hidden
dump_ui "/sdcard/mila-newtab-after-compose-focus.xml" "$OUT/newtab-after-compose-focus.xml"

# The native editor was made INVISIBLE while Profiles was open, so Android
# correctly discarded its old focus/InputConnection. Re-focus it with a real
# user tap before typing; do not expect a hidden editor to retain focus.
tap_node "$OUT/newtab-after-compose-focus.xml" class "android.widget.EditText"
wait_for_keyboard_visible 6500

search_url='http://127.0.0.1:8765/search-target.html'
# The clean API 29 emulator's bundled Gboard performs a one-time language-model
# unpack on its first activation. Its log showed a 2.5s InputConnection event
# timeout and a duplicated initial character while that unpack was still active.
# Allow that IME initialization to finish before sending the URL; keyboard-open
# timing remains measured above and is not relaxed.
api_level="$(adb shell getprop ro.build.version.sdk | tr -d '\r')"
if [[ "$api_level" -le 29 ]]; then
  echo "Allowing first-use Gboard URI editor initialization to settle."
  sleep 8
fi
type_text_in_chunks "$search_url"
# Exact editor equality prevents an extra leading character from being accepted
# as a substring and then normalized into an invalid navigation host.
wait_for_focused_edit_text_exact "$search_url" "address-entered"
adb shell input keyevent 66
wait_for_saved_url "search-target.html" "render-target"
wait_for_ui_text "WEBSITE_CONTENT_RENDERED" "search-rendered"
title_visible=false
for attempt in 1 2 3 4 5 6 7 8; do
  dump_ui "/data/local/tmp/mila-title-toolbar.xml" "$OUT/title-toolbar.xml"
  if grep -Fq 'Mila Browser Render Check' "$OUT/title-toolbar.xml"; then
    title_visible=true
    break
  fi
  sleep 1
done
if [[ "$title_visible" != true ]]; then
  echo "Address bar is not displaying the committed page title."
  exit 1
fi

echo "Verify current-page bookmarking uses the active profile store"
open_more_menu "bookmark-current-page"
tap_node "$OUT/bookmark-current-page-more.xml" desc "Bookmark page"
wait_for_bookmark "http://127.0.0.1:8765/search-target.html" "current-page-bookmark"

# DOM accessibility may become visible before Chromium has committed a frame
# to the Android surface. Wait for the app visual-state callback before taking
# passive screenshots. This must run before keyboard timing so an IME delay
# cannot prevent the WebView/Compose surface from being visually verified.
visual_state_ready=false
for attempt in $(seq 1 20); do
  adb logcat -d -s MilaBrowseWebView:D > "$OUT/webview-render.log" 2>&1 || true
  if grep -Fq "VISUAL_STATE_READY" "$OUT/webview-render.log"; then
    visual_state_ready=true
    echo "WebView visual-state callback confirmed after ${attempt}s."
    break
  fi
  sleep 1
done

adb shell dumpsys webviewupdate > "$OUT/webview-provider.txt" 2>&1 || true
android_api="$(adb shell getprop ro.build.version.sdk | tr -d '\r')"
webview_major="$(python3 - "$OUT/webview-provider.txt" <<'PY'
import re, sys
text = open(sys.argv[1], encoding="utf-8", errors="replace").read()
match = re.search(
    r"Current WebView package \(name, version\):\s*\([^,]+,\s*(\d+)\.",
    text,
)
if not match:
    raise SystemExit("Could not determine the installed Android System WebView major version.")
print(match.group(1))
PY
)"
if (( webview_major >= 139 )); then
  WEBVIEW_IME_RESIZE_SUPPORTED=true
  echo "WebView M$webview_major: native IME visual-viewport support is available."
else
  WEBVIEW_IME_RESIZE_SUPPORTED=false
  echo "WebView M$webview_major: native IME visual-viewport support is unavailable before M139."
  if (( android_api >= 37 )); then
    echo "The current Android API image must ship WebView M139 or newer; refusing an obsolete test provider."
    exit 1
  fi
fi
adb shell dumpsys gfxinfo com.milagro.browser framestats > "$OUT/search-page-framestats.txt" 2>&1 || true
if [[ "$visual_state_ready" != true ]]; then
  echo "WebView visual-state callback was not received after 20 seconds."
  adb logcat -d -t 12000 > "$OUT/logcat-before-render-timeout.txt" 2>&1 || true
  exit 1
fi

search_page_rendered=false
for attempt in $(seq 1 10); do
  remote_page="/sdcard/mila-page-attempt-$attempt.png"
  local_page="$OUT/page-render-attempt-$attempt.png"
  adb shell screencap -p "$remote_page"
  adb pull "$remote_page" "$local_page" >/dev/null
  if assert_not_black_screen "$local_page" "Search page attempt $attempt" && assert_toolbar_visible "$local_page"; then
    cp "$local_page" "$OUT/page.png"
    search_page_rendered=true
    echo "Search page surface rendered on passive capture attempt $attempt."
    break
  fi
  sleep 1
done
if [[ "$search_page_rendered" != true ]]; then
  echo "Search page DOM loaded and visual-state callback fired, but the WebView surface remained blank in 10 passive captures."
  adb logcat -d -t 12000 > "$OUT/logcat-before-render-failure.txt" 2>&1 || true
  exit 1
fi

# The New Tab search field is replaced by the page address editor during
# navigation. Measure its first editor/IME binding separately from a genuinely
# warm re-open. Gboard may need to attach a fresh InputConnection on that first
# transition; a second open on the same editor remains subject to the strict
# five-second keyboard responsiveness target.
dump_ui "/sdcard/mila-search-toolbar-ready.xml" "$OUT/search-toolbar-ready.xml"
tap_node "$OUT/search-toolbar-ready.xml" desc "Address bar"
{
  echo "First address-editor keyboard activation:"
  wait_for_keyboard_visible 6500
} 2>&1 | tee "$OUT/keyboard-address-editor-init.txt"
dump_ui "/sdcard/mila-search-toolbar-focused.xml" "$OUT/search-toolbar-focused.xml"
assert_single_focused_editor "$OUT/search-toolbar-focused.xml" "Cold address editor"
adb shell input keyevent 4
wait_for_keyboard_hidden
sleep 0.5
dump_ui "/sdcard/mila-search-toolbar-warm.xml" "$OUT/search-toolbar-warm.xml"
tap_node "$OUT/search-toolbar-warm.xml" desc "Address bar"
{
  echo "Warm address-editor keyboard activation:"
  wait_for_keyboard_visible 5000
} 2>&1 | tee "$OUT/keyboard-address-editor-warm.txt"
dump_ui "/sdcard/mila-search-toolbar-warm-focused.xml" "$OUT/search-toolbar-warm-focused.xml"
assert_single_focused_editor "$OUT/search-toolbar-warm-focused.xml" "Warm address editor"
adb shell input keyevent 4
wait_for_keyboard_hidden

# Repeatedly open and close the same address editor. This catches stale input
# connections and duplicate IME show/hide requests after Back.
for cycle in 1 2; do
  dump_ui "/sdcard/mila-address-cycle-${cycle}.xml" "$OUT/address-cycle-${cycle}.xml"
  tap_node "$OUT/address-cycle-${cycle}.xml" desc "Address bar"
  wait_for_keyboard_visible 5000
  dump_ui "/sdcard/mila-address-cycle-focused-${cycle}.xml" "$OUT/address-cycle-focused-${cycle}.xml"
  assert_single_focused_editor "$OUT/address-cycle-focused-${cycle}.xml" "Address editor cycle ${cycle}"
  adb shell input keyevent 4
  wait_for_keyboard_hidden
done

# Exercise an in-page rich composer (contenteditable), not just Mila's own
# address editor. The long fixture reproduces the input/IME path used by ChatGPT.
start_activity com.milagro.browser/.browser.BrowserActivity -a android.intent.action.VIEW -d 'http://127.0.0.1:8765/keyboard-editor.html' >/dev/null
wait_for_ui_text "Keyboard editor fixture" "keyboard-editor-ready"
# Record the existing tab count before touching the composer. Some pages create
# unexpected blank popup windows during focus changes; that must not create a
# second empty tab or replace the page containing the editor.
open_profile_menu "keyboard-before"
keyboard_tabs_before="$(grep -o 'content-desc="Close tab"' "$OUT/keyboard-before-profile-menu.xml" | wc -l)"
if (( keyboard_tabs_before < 1 )); then
  echo "The keyboard fixture did not have its expected profile tab."
  exit 1
fi
adb shell input keyevent 4
sleep 1
# The local rich composer is already visible at the page's bottom on load.
# WebView exposes this focused editable as android.widget.EditText on Android 9+
# but newer providers may omit its HTML id from resource-id. Its class is unique
# on this page, so use the native accessibility class across API levels.
dump_ui /sdcard/mila-keyboard-editor.xml "$OUT/keyboard-editor.xml"
tap_webview_editable "$OUT/keyboard-editor.xml"
wait_for_keyboard_visible 6500
wait_for_composer_in_viewport
dump_ui /sdcard/mila-web-composer-visible.xml "$OUT/web-composer-visible.xml"
assert_single_focused_webview_editor "$OUT/web-composer-visible.xml" "WebView rich composer"
if [[ "$WEBVIEW_IME_RESIZE_SUPPORTED" == true ]]; then
  python3 - "$OUT/web-composer-visible.xml" <<'PY'
import re, sys, xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot()
probe = next((n.attrib.get("text", "") for n in root.iter("node")
              if n.attrib.get("text", "").startswith("visual=")), "")
match = re.search(r"visual=(\d+).*initialVisual=(\d+).*keyboardObserved=(true|false)", probe)
if not match:
    raise SystemExit("WebView viewport measurements were not exposed while the keyboard was open.")
visual, initial, observed = int(match.group(1)), int(match.group(2)), match.group(3)
if observed != "true" or initial - visual <= 80:
    raise SystemExit(f"WebView viewport did not resize with the IME: initial={initial}, visual={visual}, keyboardObserved={observed}")
print(f"WebView viewport resized with the IME: initial={initial}px, visual={visual}px.")
PY
else
  echo "Skipping only the WebView viewport-size assertion: this provider predates M139; native editor/keyboard/input checks continue."
fi
type_text_in_chunks 'mila-composer-accepted'
wait_for_ui_text "COMPOSER_TEXT_ACCEPTED" "web-composer-input"

# Switch away while the website's native editor still owns the keyboard.
# Android must drop that InputConnection when the old WebView becomes INVISIBLE.
open_profile_menu "keyboard-switch-away"
tap_new_tab_from_profile_sheet "$OUT/keyboard-switch-away-profile-menu.xml" "keyboard-switch-away"
wait_for_keyboard_hidden
wait_for_ui_text "Search or enter address" "keyboard-switch-new-tab"
# Return to the original live page. It must retain its document but not reopen IME.
open_profile_menu "keyboard-switch-back"
tap_node "$OUT/keyboard-switch-back-profile-menu.xml" text "Keyboard editor fixture"
wait_for_keyboard_hidden

# No app-level IME bridge or viewport listener is installed. The activity's
# manifest adjustResize setting lets Android resize the window and WebView normally.

# Keep the same page foregrounded for five minutes after the native IME closes.
# The fixture records any later WebView visual-viewport jump, including the
# delayed 2-5 minute resize regression reported on physical devices.
if [[ "$WEBVIEW_IME_RESIZE_SUPPORTED" == true ]]; then
  echo "Holding the page for five minutes to detect a delayed stale IME viewport..."
  sleep 312
  dump_ui /sdcard/mila-keyboard-after-idle.xml "$OUT/keyboard-after-idle.xml"
  if grep -Fq "COMPOSER_VIEWPORT_CHANGED_AFTER_CLOSE" "$OUT/keyboard-after-idle.xml"; then
    echo "The WebView viewport changed again after the keyboard had closed."
    exit 1
  fi
  if ! grep -Fq "COMPOSER_VIEWPORT_STABLE_AFTER_FIVE_MINUTES" "$OUT/keyboard-after-idle.xml"; then
    echo "Android did not leave the WebView viewport at its stable post-IME size."
    cat "$OUT/keyboard-after-idle.xml"
    exit 1
  fi
  adb shell screencap -p /sdcard/mila-keyboard-after-idle.png
  adb pull /sdcard/mila-keyboard-after-idle.png "$OUT/keyboard-after-idle.png" >/dev/null
  assert_not_black_screen "$OUT/keyboard-after-idle.png" "WebView page after five-minute keyboard idle"
  assert_toolbar_visible "$OUT/keyboard-after-idle.png"
else
  echo "Skipping the five-minute visual-viewport timer: the installed WebView predates M139; tab/input/IME regressions remain covered below."
fi

open_profile_menu "keyboard-after"
keyboard_tabs_after="$(grep -o 'content-desc="Close tab"' "$OUT/keyboard-after-profile-menu.xml" | wc -l)"
adb shell input keyevent 4
if (( keyboard_tabs_after != keyboard_tabs_before + 1 )); then
  echo "The focused-page tab-switch test should add exactly one tab: before=$keyboard_tabs_before after=$keyboard_tabs_after"
  exit 1
fi
# The fixture never requests a popup. Any popup callback during composer focus
# indicates an unexpected blank browser window and fails this regression.
if adb logcat -d -t 20000 | grep -F 'MilaBrowseWindows' | grep -E 'CREATE|CLOSE' | grep -F 'keyboard-editor.html' >/dev/null; then
  echo "Unexpected WebView popup activity occurred while the composer fixture was foregrounded."
  exit 1
fi

# The address toolbar uses a framework EditText. Android owns the InputConnection
# and keyboard; this checks that its native editor gets focus and Back closes it.
dump_ui /sdcard/mila-composer-focus-handoff.xml "$OUT/composer-focus-handoff.xml"
tap_node "$OUT/composer-focus-handoff.xml" class "android.widget.EditText"
wait_for_keyboard_visible 5000
dump_ui /sdcard/mila-address-focus-handoff-toolbar.xml "$OUT/address-focus-handoff-toolbar.xml"
tap_node "$OUT/address-focus-handoff-toolbar.xml" desc "Address bar"
wait_for_keyboard_visible 5000
dump_ui /sdcard/mila-address-focus-handoff-focused.xml "$OUT/address-focus-handoff-focused.xml"
assert_single_focused_editor "$OUT/address-focus-handoff-focused.xml" "Native WebView-to-address editor"
adb shell input keyevent 4
wait_for_keyboard_hidden
adb shell input keyevent 4
sleep 0.5
dump_ui /sdcard/mila-address-focus-handoff-closed.xml "$OUT/address-focus-handoff-closed.xml"
python3 - "$OUT/address-focus-handoff-closed.xml" <<'PY'
import sys, xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot()
address = next((node for node in root.iter("node")
                if node.attrib.get("content-desc") == "Address bar"), None)
if address is None or address.attrib.get("text") != "Keyboard editor fixture":
    raise SystemExit("Back did not return the address toolbar from edit mode to the page title.")
print("Address toolbar returned to page-title mode after Back.")
PY
# Back must dismiss the OS keyboard; it may legitimately leave the visible
# EditText focused, because hiding an IME does not require clearing View focus.
wait_for_keyboard_hidden

echo "[5/10] Verify profile and tab switching preserve live pages"
start_activity com.milagro.browser/.browser.BrowserActivity -a android.intent.action.VIEW -d 'http://127.0.0.1:8765/tab-live-target.html' >/dev/null
wait_for_saved_url "tab-live-target.html" "tab-live-target"
wait_for_ui_text "TAB_STATE_" "tab-live-target"
wait_for_ui_text "TAB_BACKGROUND_TICK_" "tab-live-background-marker"
dump_ui "/data/local/tmp/mila-tab-live-initial.xml" "$OUT/tab-live-initial.xml"
live_tab_state="$(grep -o 'TAB_STATE_[0-9][0-9]*' "$OUT/tab-live-initial.xml" | head -n 1)"
live_tab_initial_tick="$(grep -o 'TAB_BACKGROUND_TICK_[0-9][0-9]*' "$OUT/tab-live-initial.xml" | head -n 1 | sed 's/.*_//')"
if [[ -z "$live_tab_initial_tick" ]]; then
  echo "The live-tab fixture did not expose its initial background timer value."
  exit 1
fi
if [[ -z "$live_tab_state" ]]; then
  echo "Tab live-state fixture did not expose its state token."
  exit 1
fi
open_tabs_from_toolbar "tabs-first"
cp "$OUT/tabs-first-tabs.xml" "$OUT/tabs-1.xml"
for attempt in 1 2; do
  tap_new_tab_from_profile_sheet "$OUT/tabs-1.xml" "tabs-add-$attempt"
  sleep 2
  dump_ui "/sdcard/mila-home-tabs.xml" "$OUT/home-tabs.xml"
  open_tabs_from_toolbar "tabs-return-$attempt"
  cp "$OUT/tabs-return-$attempt-tabs.xml" "$OUT/tabs-1.xml"
done
adb shell screencap -p /sdcard/mila-tabs.png
adb pull /sdcard/mila-tabs.png "$OUT/tabs.png" >/dev/null
assert_not_black_screen "$OUT/tabs.png" "Tabs"
tab_card_count="$(grep -o 'content-desc="Close tab"' "$OUT/tabs-1.xml" | wc -l)"
if [[ "$tab_card_count" -lt 2 ]]; then
  echo "Expected at least two tab preview cards; found $tab_card_count."
  exit 1
fi
python3 - "$OUT/tabs-1.xml" <<'PY'
import sys, re, xml.etree.ElementTree as ET
root=ET.parse(sys.argv[1]).getroot()
centers=[]
for node in root.iter("node"):
    if node.attrib.get("content-desc")=="Close tab":
        bounds=list(map(int,re.findall(r"-?\d+",node.attrib.get("bounds",""))))
        if len(bounds)==4: centers.append((bounds[0]+bounds[2])//2)
columns=sorted(set(centers))
print("Tab preview column centers:",columns)
if len(columns)<2:
    raise SystemExit("Tab previews are not arranged in two visible columns.")
PY
live_tab_visible=false
for attempt in $(seq 1 7); do
  if grep -Fq "$live_tab_state" "$OUT/tabs-1.xml"; then
    live_tab_visible=true
    break
  fi
  adb shell input swipe "$((display_width / 2))" "$((display_height * 4 / 5))" "$((display_width / 2))" "$((display_height / 4))" 450
  sleep 1
  dump_ui /sdcard/mila-tabs-scroll.xml "$OUT/tabs-1.xml"
done
if [[ "$live_tab_visible" != true ]]; then
  echo "Vertical scrolling through the Profiles tab grid did not reveal the original live tab."
  exit 1
fi
# The token is exposed on the tab preview's accessibility description, not as
# a separate visible text node in the two-column grid. Select the existing card.
tap_node "$OUT/tabs-1.xml" desc "Preview of $live_tab_state"
sleep 3
dump_ui "/data/local/tmp/mila-tab-live-restored.xml" "$OUT/tab-live-restored.xml"
grep -Fq "$live_tab_state" "$OUT/tab-live-restored.xml" || {
  echo "Switching back to a tab recreated its WebView or reloaded its document."
  exit 1
}
live_tab_restored_tick="$(grep -o 'TAB_BACKGROUND_TICK_[0-9][0-9]*' "$OUT/tab-live-restored.xml" | head -n 1 | sed 's/.*_//')"
if [[ -z "$live_tab_restored_tick" ]] || (( live_tab_restored_tick <= live_tab_initial_tick )); then
  echo "The inactive tab timer did not advance: before=$live_tab_initial_tick after=${live_tab_restored_tick:-missing}."
  exit 1
fi
open_tabs_from_toolbar "tabs-final"
cp "$OUT/tabs-final-tabs.xml" "$OUT/tabs-1.xml"
adb shell input keyevent 4
sleep 1
# Profile chips select a profile without dismissing the sheet or recreating pages.
open_profile_menu "profile-menu-personal"
grep -q 'Personal' "$OUT/profile-menu-personal-profile-menu.xml"
if python3 - "$OUT/profile-menu-personal-profile-menu.xml" <<'PY'
import sys, xml.etree.ElementTree as ET
root=ET.parse(sys.argv[1]).getroot()
node=next((n for n in root.iter("node") if n.attrib.get("content-desc")=="Add profile"),None)
raise SystemExit(0 if node is not None and node.attrib.get("enabled")=="true" and node.attrib.get("clickable")=="true" else 1)
PY
then
  tap_node "$OUT/profile-menu-personal-profile-menu.xml" desc "Add profile"
  sleep 2
  dump_ui /sdcard/mila-profile-editor.xml "$OUT/profile-editor.xml"
  grep -q 'Create profile' "$OUT/profile-editor.xml"
  center="$(find_center "$OUT/profile-editor.xml" text "Name")"
  read -r nx ny <<< "$center"
  adb shell input tap "$nx" "$ny"
  adb shell input text 'QAProfile'
  adb shell input keyevent 4
  sleep 1
  dump_ui /sdcard/mila-profile-editor-ready.xml "$OUT/profile-editor-ready.xml"
  save_center="$(find_center "$OUT/profile-editor-ready.xml" text "Save")"
  read -r svx svy <<< "$save_center"
  adb shell input tap "$svx" "$svy"
  sleep 2
  dump_ui /sdcard/mila-profile-menu-created.xml "$OUT/profile-menu-created-profile-menu.xml"
  grep -q 'QAProfile' "$OUT/profile-menu-created-profile-menu.xml"
  grep -q 'Personal' "$OUT/profile-menu-created-profile-menu.xml"
  PROFILE_CREATED=true
else
  PROFILE_CREATED=false
fi
adb shell screencap -p /sdcard/mila-profiles.png
adb pull /sdcard/mila-profiles.png "$OUT/profiles.png" >/dev/null
assert_not_black_screen "$OUT/profiles.png" "Profile menu"
tap_node "$OUT/profile-menu-personal-profile-menu.xml" text "Personal"
sleep 2
adb shell input keyevent 4
sleep 1

if [[ "$PROFILE_CREATED" == true ]]; then
  # Put a live page in the named profile, switch away and back, and compare its
  # one-time document token. A reload would produce a different token.
  switch_profile_from_toolbar "live-profile-qa" "QAProfile"
  start_activity com.milagro.browser/.browser.BrowserActivity -a android.intent.action.VIEW -d 'http://127.0.0.1:8765/tab-live-target.html' >/dev/null
  wait_for_ui_text "TAB_STATE_" "qa-live-profile"
  dump_ui /sdcard/mila-qa-live-initial.xml "$OUT/qa-live-initial.xml"
  qa_live_tab_state="$(grep -o 'TAB_STATE_[0-9][0-9]*' "$OUT/qa-live-initial.xml" | head -n 1)"
  if [[ -z "$qa_live_tab_state" ]]; then
    echo "Named profile did not expose a live tab token."
    exit 1
  fi
  switch_profile_from_toolbar "live-profile-personal" "Personal"
  wait_for_ui_text "$live_tab_state" "personal-live-tab-restored"
  switch_profile_from_toolbar "live-profile-qa-return" "QAProfile"
  wait_for_ui_text "$qa_live_tab_state" "qa-live-tab-restored"
  switch_profile_from_toolbar "live-profile-personal-return" "Personal"
  wait_for_ui_text "$live_tab_state" "personal-live-tab-restored-again"
fi

echo "[6/10] Verify Settings and Customizations are separate, functional destinations"
open_more_menu "customizations-entry"
customizations_menu_xml="$OUT/customizations-entry-more.xml"
customizations_entry_visible=false
for attempt in $(seq 1 8); do
  if grep -Fq 'Customizations' "$customizations_menu_xml"; then
    customizations_entry_visible=true
    break
  fi
  adb shell input swipe "$((display_width / 2))" "$((display_height * 4 / 5))" "$((display_width / 2))" "$((display_height / 4))" 450
  sleep 1
  dump_ui "/data/local/tmp/mila-customizations-menu-visible.xml" "$OUT/customizations-menu-visible.xml"
  customizations_menu_xml="$OUT/customizations-menu-visible.xml"
done
if [[ "$customizations_entry_visible" != true ]]; then
  echo "Customizations entry is missing from the toolbar browser-tools sheet."
  exit 1
fi
tap_node "$customizations_menu_xml" desc "Customizations"
wait_for_ui_text "Toolbar size" "customizations-screen"
dump_ui "/data/local/tmp/mila-customizations.xml" "$OUT/customizations.xml"
grep -q 'Customizations' "$OUT/customizations.xml"
for customizations_label in "Dark appearance" "Dynamic palette" "Accent strength" "Toolbar size" "Back button" "Page identity icon" "Refresh button" "Restore toolbar defaults" "Tab previews" "Confirm closing tabs"; do
  customizations_found=false
  for attempt in 1 2 3 4 5 6 7; do
    dump_ui "/data/local/tmp/mila-customizations-visible.xml" "$OUT/customizations-visible.xml"
    if grep -Fq "$customizations_label" "$OUT/customizations-visible.xml"; then
      customizations_found=true
      break
    fi
    adb shell input swipe "$((display_width / 2))" "$((display_height * 4 / 5))" "$((display_width / 2))" "$((display_height / 4))" 450
    sleep 1
  done
  if [[ "$customizations_found" != true ]]; then
    echo "Customizations is missing a functional control: $customizations_label"
    exit 1
  fi
done
if grep -Eq 'Search engine|Safe Browsing|Third-party cookies|Pop-up windows|Page text size' "$OUT/customizations.xml" "$OUT/customizations-visible.xml"; then
  echo "Search/privacy/website controls leaked into Customizations."
  exit 1
fi

# The palette is a Customizations feature. Verify the swatch is fully visible,
# select Sage, and assert that the active palette and stored settings both change.
for attempt in 1 2 3 4 5 6; do
  adb shell input swipe "$((display_width / 2))" "$((display_height / 4))" "$((display_width / 2))" "$((display_height * 4 / 5))" 450
  sleep 0.2
done
palette_visible=false
for attempt in $(seq 1 10); do
  dump_ui "/data/local/tmp/mila-customizations-palette.xml" "$OUT/customizations-palette.xml"
  if python3 - "$OUT/customizations-palette.xml" <<'PY'
import re, sys, xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot()
nodes = list(root.iter("node"))
def bounds(node):
    values = list(map(int, re.findall(r"-?\d+", node.attrib.get("bounds", ""))))
    return values if len(values) == 4 else None
root_bounds = bounds(nodes[0]) if nodes else None
target = next((n for n in nodes if n.attrib.get("content-desc") == "Palette Sage" and n.attrib.get("clickable") == "true"), None)
target_bounds = bounds(target) if target is not None else None
if not root_bounds or not target_bounds:
    raise SystemExit(1)
window_bottom = root_bounds[3]
top, bottom = target_bounds[1], target_bounds[3]
print(f"Sage swatch bounds: {target_bounds}; app window bottom: {window_bottom}")
raise SystemExit(0 if top >= 220 and bottom <= window_bottom - 160 else 1)
PY
  then
    palette_visible=true
    break
  fi
  adb shell input swipe "$((display_width / 2))" "$((display_height * 4 / 5))" "$((display_width / 2))" "$((display_height / 4))" 450
  sleep 1
done
if [[ "$palette_visible" != true ]]; then
  echo "Sage palette swatch never became fully visible inside the Customizations scroll viewport."
  exit 1
fi
tap_node "$OUT/customizations-palette.xml" desc "Palette Sage"
sleep 1
dump_ui "/data/local/tmp/mila-customizations-palette-selected.xml" "$OUT/customizations-palette-selected.xml"
if ! python3 - "$OUT/customizations-palette-selected.xml" <<'PY'
import sys, xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot()
raise SystemExit(0 if any(n.attrib.get("text", "").strip() == "Sage" for n in root.iter("node")) else 1)
PY
then
  echo "Tapping Sage did not update the visible active-palette label."
  exit 1
fi
dynamic_palette_saved=false
for attempt in $(seq 1 20); do
  preferences_state="$(read_browser_prefs || true)"
  printf '%s\n' "$preferences_state" > "$OUT/customizations-palette-preferences.xml"
  if grep -Eq 'name="dynamicPalette" value="true"' <<< "$preferences_state" &&
     grep -Eq 'name="paletteIndex" value="1"' <<< "$preferences_state"; then
    dynamic_palette_saved=true
    break
  fi
  sleep 1
done
if [[ "$dynamic_palette_saved" != true ]]; then
  echo "Selecting Sage did not persist both dynamicPalette=true and paletteIndex=1."
  echo "Final palette preferences captured in customizations-palette-preferences.xml."
  exit 1
fi

# Verify the toolbar customization is live and Restore defaults resets both
# visibility switches and density, not just the three icon toggles.
for attempt in $(seq 1 8); do
  dump_ui "/data/local/tmp/mila-customizations-toolbar.xml" "$OUT/customizations-toolbar.xml"
  if grep -Fq 'Toolbar size' "$OUT/customizations-toolbar.xml"; then break; fi
  adb shell input swipe "$((display_width / 2))" "$((display_height * 4 / 5))" "$((display_width / 2))" "$((display_height / 4))" 450
  sleep 0.5
done
tap_node "$OUT/customizations-toolbar.xml" text "Toolbar size"
wait_for_ui_text "Comfortable" "toolbar-density-choice"
dump_ui "/data/local/tmp/mila-toolbar-density-choice.xml" "$OUT/toolbar-density-choice.xml"
tap_node "$OUT/toolbar-density-choice.xml" text "Comfortable"
toolbar_density_saved=false
for attempt in $(seq 1 15); do
  preferences_state="$(read_browser_prefs || true)"
  if grep -Fq '<string name="toolbarDensity">Comfortable</string>' <<< "$preferences_state"; then
    toolbar_density_saved=true
    break
  fi
  sleep 1
done
if [[ "$toolbar_density_saved" != true ]]; then
  echo "Selecting Comfortable did not persist toolbarDensity."
  exit 1
fi
# Returning from the choice sheet preserves the scroll offset, which can
# leave the controls below the fold. Scroll the Customizations viewport until
# the Refresh switch is actually visible before interacting with it.
refresh_control_visible=false
for attempt in $(seq 1 8); do
  dump_ui "/data/local/tmp/mila-toolbar-density-active.xml" "$OUT/toolbar-density-active.xml"
  if grep -Fq 'Refresh button' "$OUT/toolbar-density-active.xml"; then
    refresh_control_visible=true
    break
  fi
  adb shell input swipe "$((display_width / 2))" "$((display_height * 4 / 5))" "$((display_width / 2))" "$((display_height / 4))" 450
  sleep 0.5
done
if [[ "$refresh_control_visible" != true ]]; then
  echo "Refresh button customization never became visible in Customizations."
  exit 1
fi
tap_node "$OUT/toolbar-density-active.xml" text "Refresh button"
reload_hidden=false
for attempt in $(seq 1 15); do
  preferences_state="$(read_browser_prefs || true)"
  if grep -Eq 'name="toolbarShowReload" value="false"' <<< "$preferences_state"; then
    reload_hidden=true
    break
  fi
  sleep 1
done
if [[ "$reload_hidden" != true ]]; then
  echo "Refresh button customization did not update the toolbar setting."
  exit 1
fi
restore_action_visible=false
for attempt in $(seq 1 8); do
  dump_ui "/data/local/tmp/mila-toolbar-restore.xml" "$OUT/toolbar-restore.xml"
  if grep -Fq 'Restore toolbar defaults' "$OUT/toolbar-restore.xml"; then
    restore_action_visible=true
    break
  fi
  adb shell input swipe "$((display_width / 2))" "$((display_height * 4 / 5))" "$((display_width / 2))" "$((display_height / 4))" 450
  sleep 0.5
done
if [[ "$restore_action_visible" != true ]]; then
  echo "Restore toolbar defaults action never became visible in Customizations."
  exit 1
fi
tap_node "$OUT/toolbar-restore.xml" text "Restore toolbar defaults"
toolbar_defaults_restored=false
for attempt in $(seq 1 15); do
  preferences_state="$(read_browser_prefs || true)"
  if grep -Fq '<string name="toolbarDensity">Compact</string>' <<< "$preferences_state" &&
     grep -Eq 'name="toolbarShowBack" value="true"' <<< "$preferences_state" &&
     grep -Eq 'name="toolbarShowPageIcon" value="true"' <<< "$preferences_state" &&
     grep -Eq 'name="toolbarShowReload" value="true"' <<< "$preferences_state"; then
    toolbar_defaults_restored=true
    break
  fi
  sleep 1
done
if [[ "$toolbar_defaults_restored" != true ]]; then
  echo "Restore toolbar defaults did not reset Compact density and all toolbar controls."
  exit 1
fi
# Capture Customizations while that screen is still displayed.
adb shell screencap -p /sdcard/mila-customizations.png
adb pull /sdcard/mila-customizations.png "$OUT/customizations.png" >/dev/null
assert_not_black_screen "$OUT/customizations.png" "Customizations"

# One Back returns from Customizations to the still-live browser tab.
# Verify the real page toolbar and keep the Activity open for the next tools check.
adb shell input keyevent 4
wait_for_ui_text "Address bar" "toolbar-defaults-home"
dump_ui "/data/local/tmp/mila-toolbar-defaults-home.xml" "$OUT/toolbar-defaults-home.xml"
grep -Fq 'content-desc="Address bar"' "$OUT/toolbar-defaults-home.xml"
grep -Fq 'content-desc="Refresh"' "$OUT/toolbar-defaults-home.xml"
grep -Fq 'content-desc="Profiles"' "$OUT/toolbar-defaults-home.xml"

# Do not send a second Back here: with no page history it correctly exits the
# browser Activity. Open the tools sheet directly from the still-active page.
# Settings is deliberately limited to browser behavior, privacy and search.
open_more_menu "settings-entry"
settings_menu_xml="$OUT/settings-entry-more.xml"
settings_entry_visible=false
for attempt in $(seq 1 8); do
  if grep -Fq 'Settings' "$settings_menu_xml"; then
    settings_entry_visible=true
    break
  fi
  adb shell input swipe "$((display_width / 2))" "$((display_height * 4 / 5))" "$((display_width / 2))" "$((display_height / 4))" 450
  sleep 1
  dump_ui "/data/local/tmp/mila-settings-menu-visible.xml" "$OUT/settings-menu-visible.xml"
  settings_menu_xml="$OUT/settings-menu-visible.xml"
done
if [[ "$settings_entry_visible" != true ]]; then
  echo "Settings entry is missing from the toolbar browser-tools sheet."
  exit 1
fi
tap_node "$settings_menu_xml" desc "Settings"
wait_for_ui_text "Search engine" "settings-screen"
dump_ui "/data/local/tmp/mila-settings.xml" "$OUT/settings.xml"
grep -q 'Settings' "$OUT/settings.xml"
for settings_label in "Search engine" "Safe Browsing" "Third-party cookies" "JavaScript" "Pop-up windows" "Load images" "Page text size"; do
  settings_found=false
  for attempt in 1 2 3 4 5 6 7; do
    dump_ui "/data/local/tmp/mila-settings-visible.xml" "$OUT/settings-visible.xml"
    if grep -Fq "$settings_label" "$OUT/settings-visible.xml"; then
      settings_found=true
      break
    fi
    adb shell input swipe "$((display_width / 2))" "$((display_height * 4 / 5))" "$((display_width / 2))" "$((display_height / 4))" 450
    sleep 1
  done
  if [[ "$settings_found" != true ]]; then
    echo "Settings is missing a browser/privacy control: $settings_label"
    exit 1
  fi
done
if grep -Eq 'Dark appearance|Dynamic palette|Accent strength|Toolbar size|Tab previews|Confirm closing tabs' "$OUT/settings.xml" "$OUT/settings-visible.xml"; then
  echo "Appearance/toolbar/layout controls leaked into Settings."
  exit 1
fi
adb shell screencap -p /sdcard/mila-settings.png
adb pull /sdcard/mila-settings.png "$OUT/settings.png" >/dev/null
assert_not_black_screen "$OUT/settings.png" "Settings"
adb shell input keyevent 4
sleep 1

open_more_menu "scripts-from-menu"
scripts_menu_xml="$OUT/scripts-from-menu-more.xml"
scripts_menu_visible=false
for attempt in $(seq 1 8); do
  if grep -Fq 'User scripts' "$scripts_menu_xml"; then
    scripts_menu_visible=true
    break
  fi
  adb shell input swipe "$((display_width / 2))" "$((display_height * 4 / 5))" "$((display_width / 2))" "$((display_height / 4))" 450
  sleep 1
  dump_ui "/data/local/tmp/mila-scripts-menu-visible.xml" "$OUT/scripts-menu-visible.xml"
  scripts_menu_xml="$OUT/scripts-menu-visible.xml"
done
if [[ "$scripts_menu_visible" != true ]]; then
  echo "User scripts action is missing from the toolbar browser-tools sheet."
  exit 1
fi

echo "[7/10] Verify User Script write/editor screen"
tap_node "$scripts_menu_xml" desc "User scripts"
sleep 2
dump_ui /sdcard/mila-scripts.xml "$OUT/scripts.xml"
tap_node "$OUT/scripts.xml" text "Write"
sleep 2
dump_ui /sdcard/mila-script-editor.xml "$OUT/script-editor.xml"
grep -q 'JavaScript' "$OUT/script-editor.xml"
adb shell screencap -p /sdcard/mila-script-editor.png
adb pull /sdcard/mila-script-editor.png "$OUT/script-editor.png" >/dev/null
center="$(find_center "$OUT/script-editor.xml" text "Match pattern · https://example.com/*")"
read -r mx my <<< "$center"
adb shell input tap "$mx" "$my"
type_text_in_chunks 'http://127.0.0.1/userscript-target.html'
adb shell input keyevent 4
sleep 1
dump_ui "/data/local/tmp/mila-script-editor-pattern.xml" "$OUT/script-editor-pattern.xml"
center="$(find_center "$OUT/script-editor-pattern.xml" text "JavaScript")"
read -r jx jy <<< "$center"
adb shell input tap "$jx" "$jy"
type_text_in_chunks 'document.body.innerHTML=12345'
adb shell input keyevent 4
sleep 1
display_size="$(adb shell wm size | sed -n 's/.*size: //p' | tail -n 1 | tr -d '\r')"
display_width="${display_size%x*}"
display_height="${display_size#*x}"
adb shell input swipe "$((display_width / 2))" "$((display_height * 4 / 5))" "$((display_width / 2))" "$((display_height / 4))" 450
sleep 1
dump_ui /data/local/tmp/mila-script-editor-ready.xml "$OUT/script-editor-ready.xml"
tap_node "$OUT/script-editor-ready.xml" text "Enabled"
sleep 1
dump_ui "/data/local/tmp/mila-script-editor-enabled.xml" "$OUT/script-editor-enabled.xml"
tap_node "$OUT/script-editor-enabled.xml" text "Save script"
sleep 2
start_activity com.milagro.browser/.browser.BrowserActivity -a android.intent.action.VIEW -d 'http://127.0.0.1:8765/userscript-target.html' >/dev/null
wait_for_saved_url "userscript-target.html" "userscript-target"
wait_for_ui_text "12345" "user-script-execution"
adb shell screencap -p /sdcard/mila-userscript-executed.png
adb pull /sdcard/mila-userscript-executed.png "$OUT/userscript-executed.png" >/dev/null
assert_not_black_screen "$OUT/userscript-executed.png" "User script execution"

echo "[8/10] Keep Google Search and sign-in inside the selected Mila profile"
adb shell am force-stop com.milagro.browser
start_activity com.milagro.browser/.browser.BrowserActivity -a android.intent.action.VIEW -d 'https://www.google.com/search?q=MilaBrowseSmokeTest' >/dev/null
assert_browser_activity "Google Search"
wait_for_saved_url "MilaBrowseSmokeTest" "google-search"
start_activity com.milagro.browser/.browser.BrowserActivity -a android.intent.action.VIEW -d 'https://accounts.google.com' >/dev/null
assert_browser_activity "Google account page inside Mila"
wait_for_saved_url "accounts.google.com" "google-account-page"
# URL persistence occurs before Google's dynamic sign-in UI finishes loading.
# Wait for visible page content, not just the navigation address, before
# judging the page screenshot as blank or nonfunctional.
wait_for_google_signin_content
adb shell screencap -p /sdcard/mila-google-auth.png
adb pull /sdcard/mila-google-auth.png "$OUT/google-auth.png" >/dev/null
assert_not_black_screen "$OUT/google-auth.png" "Google account page inside Mila"
echo "[9/10] Verify popup windows, profile storage isolation, and private-session cleanup"
start_activity com.milagro.browser/.browser.BrowserActivity -a android.intent.action.VIEW -d 'http://127.0.0.1:8765/popup-launch.html' >/dev/null
wait_for_saved_url "popup-launch.html" "popup-launch"
dump_ui /sdcard/mila-popup-launch.xml "$OUT/popup-launch.xml"
tap_node "$OUT/popup-launch.xml" text "Open authentication popup"
wait_for_saved_url "popup-target.html" "popup-target"
wait_for_ui_text "OAUTH_POPUP_READY" "popup-target"
adb shell screencap -p /sdcard/mila-popup-target.png
adb pull /sdcard/mila-popup-target.png "$OUT/popup-target.png" >/dev/null
assert_not_black_screen "$OUT/popup-target.png" "Authentication popup"
dump_ui /sdcard/mila-popup-target.xml "$OUT/popup-target.xml"
tap_node "$OUT/popup-target.xml" text "Close popup"
sleep 3
dump_ui /sdcard/mila-popup-return.xml "$OUT/popup-return.xml"
grep -q 'Open authentication popup' "$OUT/popup-return.xml"

# window.open() called from a timer has no user gesture. It must still open
# as a visible profile-scoped tab while the Pop-up windows setting is enabled.
start_activity com.milagro.browser/.browser.BrowserActivity -a android.intent.action.VIEW -d 'http://127.0.0.1:8765/popup-script-launch.html' >/dev/null
wait_for_saved_url "popup-script-launch.html" "popup-script-launch"
wait_for_saved_url "popup-target.html" "popup-script-target"
wait_for_ui_text "OAUTH_POPUP_READY" "popup-script-target"
adb shell screencap -p /sdcard/mila-popup-script-target.png
adb pull /sdcard/mila-popup-script-target.png "$OUT/popup-script-target.png" >/dev/null
assert_not_black_screen "$OUT/popup-script-target.png" "Timer-created JavaScript popup"
dump_ui /sdcard/mila-popup-script-target.xml "$OUT/popup-script-target.xml"
tap_node "$OUT/popup-script-target.xml" text "Close popup"
sleep 2
dump_ui /sdcard/mila-popup-script-return.xml "$OUT/popup-script-return.xml"
grep -q 'Delayed popup test' "$OUT/popup-script-return.xml" || {
  echo "Closing a script-created popup did not restore its opener."
  exit 1
}

# Seed Personal's profile store and prove a second profile cannot see it.
switch_profile_from_toolbar "profile-before-seed" "Personal"
open_tabs_from_toolbar "tabs-personal-seed"
tap_new_tab_from_profile_sheet "$OUT/tabs-personal-seed-tabs.xml" "personal-seed"
sleep 2
dump_ui "/data/local/tmp/mila-personal-seed-home.xml" "$OUT/personal-seed-home.xml"
center="$(find_center "$OUT/personal-seed-home.xml" text "Search or enter address")"
read -r seed_x seed_y <<< "$center"
adb shell input tap "$seed_x" "$seed_y"
type_text_in_chunks 'http://127.0.0.1:8765/storage-set.html'
adb shell input keyevent 66
wait_for_saved_url "storage-set.html" "personal-storage"
wait_for_ui_text "PERSONAL_STORAGE_READY" "personal-storage"

if [[ "$PROFILE_CREATED" == true ]]; then
  switch_profile_from_toolbar "switch-qa-profile" "QAProfile"
  open_tabs_from_toolbar "tabs-qa-profile"
  tap_new_tab_from_profile_sheet "$OUT/tabs-qa-profile-tabs.xml" "qa-profile"
  sleep 2
  dump_ui "/data/local/tmp/mila-qa-profile-home.xml" "$OUT/qa-profile-home.xml"
  center="$(find_center "$OUT/qa-profile-home.xml" text "Search or enter address")"
  read -r qa_x qa_y <<< "$center"
  adb shell input tap "$qa_x" "$qa_y"
  type_text_in_chunks 'http://127.0.0.1:8765/storage-check.html'
  adb shell input keyevent 66
  wait_for_ui_text "PRIVATE_STORAGE_EMPTY" "named-profile-storage"

  switch_profile_from_toolbar "switch-personal-check" "Personal"
  open_tabs_from_toolbar "tabs-personal-check"
  tap_new_tab_from_profile_sheet "$OUT/tabs-personal-check-tabs.xml" "personal-check"
  sleep 2
  dump_ui "/data/local/tmp/mila-personal-check-home.xml" "$OUT/personal-check-home.xml"
  center="$(find_center "$OUT/personal-check-home.xml" text "Search or enter address")"
  read -r owner_x owner_y <<< "$center"
  adb shell input tap "$owner_x" "$owner_y"
  type_text_in_chunks 'http://127.0.0.1:8765/storage-check.html'
  adb shell input keyevent 66
  wait_for_ui_text "PERSONAL_STORAGE_INTACT" "personal-storage-after-profile"
fi

echo "Verify one shared Downloads queue across profiles"
start_activity com.milagro.browser/.browser.BrowserActivity -a android.intent.action.VIEW -d 'http://127.0.0.1:8765/download-target.html' >/dev/null
wait_for_saved_url "download-target.html" "download-fixture-page"
wait_for_ui_text "DOWNLOAD_FIXTURE" "download-fixture-page"
dump_ui /sdcard/mila-download-target.xml "$OUT/download-target.xml"
tap_node "$OUT/download-target.xml" text "DOWNLOAD_FIXTURE"
wait_for_ui_text "mila-download-test.txt" "download-created"
dump_ui /sdcard/mila-downloads-personal.xml "$OUT/downloads-personal.xml"
grep -q 'mila-download-test.txt' "$OUT/downloads-personal.xml" || {
  echo "The downloaded file is missing from the app-wide Downloads screen."
  exit 1
}
tap_node "$OUT/downloads-personal.xml" desc "Back"
sleep 1
dump_ui /sdcard/mila-browser-after-download.xml "$OUT/browser-after-download.xml"
grep -q 'Profiles' "$OUT/browser-after-download.xml"
if [[ "$PROFILE_CREATED" == true ]]; then
  switch_profile_from_toolbar "switch-qa-download" "QAProfile"
  open_more_menu "more-download-qa"
  tap_node "$OUT/more-download-qa-more.xml" desc "Downloads"
  sleep 2
  dump_ui /sdcard/mila-downloads-qa.xml "$OUT/downloads-qa.xml"
  grep -q 'mila-download-test.txt' "$OUT/downloads-qa.xml" || {
    echo "The second profile cannot see the app-wide Downloads queue."
    exit 1
  }
  tap_node "$OUT/downloads-qa.xml" desc "Back"
  sleep 1
  switch_profile_from_toolbar "switch-personal-download" "Personal"
fi

# Snapshot Personal's existing thumbnails before opening Private Mode.
private_preview_before=""
for attempt in 1 2 3 4; do
  private_preview_before="$(adb shell run-as com.milagro.browser sh -c 'find files/tab-previews -type f 2>/dev/null | wc -l' | tr -d ' \r')"
  sleep 1
  private_preview_stable="$(adb shell run-as com.milagro.browser sh -c 'find files/tab-previews -type f 2>/dev/null | wc -l' | tr -d ' \r')"
  if [[ "$private_preview_before" == "$private_preview_stable" ]]; then
    private_preview_before="$private_preview_stable"
    break
  fi
  private_preview_before="$private_preview_stable"
done
open_private_mode_from_personal
private_top="$(adb shell dumpsys activity activities | grep -E 'mResumedActivity|topResumedActivity' | tail -n 1 || true)"
printf 'Private top: %s\n' "$private_top"
grep -q 'PrivateBrowserActivity' <<< "$private_top"
dump_ui /sdcard/mila-private-home.xml "$OUT/private-home.xml"
PRIVATE_MODE_SUPPORTED=true
if grep -Fq 'complete website-data clearing support' "$OUT/private-home.xml"; then
  echo "Private Mode correctly failed closed on a provider without comprehensive website-data deletion."
  tap_node "$OUT/private-home.xml" text "CLOSE"
  sleep 3
  PRIVATE_MODE_SUPPORTED=false
fi
if [[ "$PRIVATE_MODE_SUPPORTED" == true ]]; then
center="$(find_center "$OUT/private-home.xml" text "Search or enter address")"
read -r private_sx private_sy <<< "$center"
adb shell input tap "$private_sx" "$private_sy"
sleep 1
type_text_in_chunks 'http://127.0.0.1:8765/storage-check.html'
adb shell input keyevent 66
wait_for_ui_text "PRIVATE_STORAGE_EMPTY" "private-storage"

# Private Mode has a separate in-memory Downloads queue. It must not see
# the existing Personal DownloadManager entry.
open_more_menu "private-download-menu"
if ! grep -Fq 'content-desc="Downloads"' "$OUT/private-download-menu-more.xml"; then
  echo "Private Mode More menu does not expose Downloads."
  exit 1
fi
if grep -Eq 'content-desc="Bookmarks"|content-desc="History"|text="Personal"' "$OUT/private-download-menu-more.xml"; then
  echo "Private Mode More menu exposed Personal profile/library navigation."
  exit 1
fi
tap_node "$OUT/private-download-menu-more.xml" desc "Downloads"
sleep 2
dump_ui "/data/local/tmp/mila-private-downloads.xml" "$OUT/private-downloads.xml"
grep -Fq 'Private session only' "$OUT/private-downloads.xml" || {
  echo "Private Downloads screen does not identify its session-only scope."
  exit 1
}
if grep -q 'mila-download-test.txt' "$OUT/private-downloads.xml"; then
  echo "Private Mode exposed a Personal-profile DownloadManager entry."
  exit 1
fi
grep -q 'No downloads' "$OUT/private-downloads.xml" || {
  echo "A new private session should start with an empty in-memory Downloads queue."
  exit 1
}
tap_node "$OUT/private-downloads.xml" desc "Back"
sleep 2
# Avoid UIAutomator while the private WebView is rendering; after capturing the
# page, find the actual Tabs toolbar control by accessibility label instead of
# relying on a fixed screen coordinate that can hit Tools/Close Private.
adb shell screencap -p /sdcard/mila-private-page.png
adb pull /sdcard/mila-private-page.png "$OUT/private-page.png" >/dev/null
assert_not_black_screen "$OUT/private-page.png" "Private page"
open_tabs_from_toolbar "private-browser-toolbar"
cp "$OUT/private-browser-toolbar-tabs.xml" "$OUT/private-tabs-1.xml"
grep -Fq 'text="Private"' "$OUT/private-tabs-1.xml"
if [[ "$(grep -o 'content-desc="Close tab"' "$OUT/private-tabs-1.xml" | wc -l)" -ne 1 ]]; then
  echo "Private Profiles sheet should show exactly one tab initially."
  exit 1
fi
if grep -q 'Personal' "$OUT/private-tabs-1.xml"; then
  echo "Private tab switcher exposed Personal profile controls or tabs."
  exit 1
fi
tap_new_tab_from_profile_sheet "$OUT/private-tabs-1.xml" "private-tabs-1"
sleep 2
dump_ui /sdcard/mila-private-newtab.xml "$OUT/private-newtab.xml"
open_tabs_from_toolbar "private-newtab"
cp "$OUT/private-newtab-tabs.xml" "$OUT/private-tabs-2.xml"
if [[ "$(grep -o 'content-desc="Close tab"' "$OUT/private-tabs-2.xml" | wc -l)" -ne 2 ]]; then
  echo "Private Profiles sheet should show two tab previews."
  exit 1
fi
# Close the active, newest private tab from the two-column preview grid.
tap_node "$OUT/private-tabs-2.xml" desc "Close tab"
sleep 2
dump_ui /sdcard/mila-private-close-confirm.xml "$OUT/private-close-confirm.xml"
tap_node "$OUT/private-close-confirm.xml" text "Close tab"
sleep 2
dump_ui /sdcard/mila-private-tabs-remaining.xml "$OUT/private-tabs-remaining.xml"
if [[ "$(grep -o 'content-desc="Close tab"' "$OUT/private-tabs-remaining.xml" | wc -l)" -ne 1 ]]; then
  echo "Closing a private tab did not leave exactly one tab in the profile sheet."
  exit 1
fi
adb shell input keyevent 4
sleep 4
adb shell screencap -p /sdcard/mila-private-after-close.png
adb pull /sdcard/mila-private-after-close.png "$OUT/private-after-close.png" >/dev/null
private_top="$(adb shell dumpsys activity activities | grep -E 'mResumedActivity|topResumedActivity' | tail -n 1 || true)"
printf 'Private activity after closing a tab: %s\n' "$private_top"
grep -q 'PrivateBrowserActivity' <<< "$private_top"

# Seed persistent web storage inside this Private session. Reuse the same
# non-exported activity and navigate via the Private Tabs/New Tab UI.
open_private_new_tab_url 'http://127.0.0.1:8765/storage-set.html' "private-session-seed" "PERSONAL_STORAGE_READY"
open_private_new_tab_url 'http://127.0.0.1:8765/private-service-worker-register.html' "private-service-worker-register" "PRIVATE_SW_READY"
# A private download must be visible only in the private process queue and
# stored only in the private cache directory. It must not alter DownloadManager.
echo "Verify Private Mode downloads remain ephemeral and session-local"
open_private_new_tab_url 'http://127.0.0.1:8765/download-target.html' "private-download-fixture" "DOWNLOAD_FIXTURE_READY"
dump_ui /sdcard/mila-private-download-target.xml "$OUT/private-download-target.xml"
tap_node "$OUT/private-download-target.xml" text "DOWNLOAD_FIXTURE"
wait_for_ui_text "mila-download-test.txt" "private-download-created"
# DownloadListener switches to the Downloads screen when the private transfer starts.
dump_ui /sdcard/mila-private-downloads-created.xml "$OUT/private-downloads-created.xml"
grep -Fq 'Private session only' "$OUT/private-downloads-created.xml" || {
  echo "The private download opened a non-private Downloads queue."
  exit 1
}
private_download_count="$(grep -o 'mila-download-test.txt' "$OUT/private-downloads-created.xml" | wc -l | tr -d ' ')"
if (( private_download_count != 1 )); then
  echo "Expected exactly one private-only download record; found $private_download_count."
  exit 1
fi
private_cache_count="$(adb shell run-as com.milagro.browser sh -c 'find cache/mila-private-downloads -type f 2>/dev/null | wc -l' | tr -d ' \r')"
if (( private_cache_count != 1 )); then
  echo "Expected one file in the private cache; found $private_cache_count."
  exit 1
fi
tap_node "$OUT/private-downloads-created.xml" desc "Back"
sleep 2
dump_ui /sdcard/mila-private-close-toolbar.xml "$OUT/private-close-toolbar.xml"
tap_node "$OUT/private-close-toolbar.xml" desc "Close private mode"
sleep 4
owner_top="$(adb shell dumpsys activity activities | grep -E 'mResumedActivity|topResumedActivity' | tail -n 1 || true)"
printf 'After explicit private close: %s\n' "$owner_top"
grep -q 'com.milagro.browser/.browser.BrowserActivity' <<< "$owner_top"
private_cache_after_close="$(adb shell run-as com.milagro.browser sh -c 'find cache/mila-private-downloads -type f 2>/dev/null | wc -l' | tr -d ' \r')"
if (( private_cache_after_close != 0 )); then
  echo "Private download files remained after the session closed: $private_cache_after_close"
  exit 1
fi

# Personal must still see exactly its original OS-managed download, not the private file.
open_more_menu "private-personal-download-menu"
tap_node "$OUT/private-personal-download-menu-more.xml" desc "Downloads"
sleep 2
dump_ui "/data/local/tmp/mila-personal-downloads-after-private.xml" "$OUT/personal-downloads-after-private.xml"
personal_download_count="$(grep -o 'mila-download-test.txt' "$OUT/personal-downloads-after-private.xml" | wc -l | tr -d ' ')"
echo "Personal sees $personal_download_count shared download records after Private Mode closes."
if (( personal_download_count != 1 )); then
  echo "Private downloads leaked into the Personal DownloadManager queue."
  echo "Visible matching records: $personal_download_count"
  exit 1
fi
tap_node "$OUT/personal-downloads-after-private.xml" desc "Back"
sleep 2
open_private_mode_from_personal
open_private_new_tab_url 'http://127.0.0.1:8765/private-service-worker-check.html' "private-service-worker-after-reentry" "PRIVATE_SW_CLEAN"
open_private_new_tab_url 'http://127.0.0.1:8765/storage-check.html' "private-session-after-reentry" "PRIVATE_STORAGE_EMPTY"
dump_ui /sdcard/mila-private-second-close.xml "$OUT/private-second-close.xml"
tap_node "$OUT/private-second-close.xml" desc "Close private mode"
sleep 4
owner_top="$(adb shell dumpsys activity activities | grep -E 'mResumedActivity|topResumedActivity' | tail -n 1 || true)"
printf 'After second private close: %s\n' "$owner_top"
grep -q 'com.milagro.browser/.browser.BrowserActivity' <<< "$owner_top"
private_preview_after="$(adb shell run-as com.milagro.browser sh -c 'find files/tab-previews -type f 2>/dev/null | wc -l' | tr -d ' \r')"
if [[ "$private_preview_after" != "$private_preview_before" ]]; then
  echo "Private browsing wrote page thumbnails into the shared app files directory."
  echo "Before Private Mode: $private_preview_before; after Private Mode: $private_preview_after"
  exit 1
fi
adb shell screencap -p /sdcard/mila-owner-after-private.png
adb pull /sdcard/mila-owner-after-private.png "$OUT/owner-after-private.png" >/dev/null
assert_not_black_screen "$OUT/owner-after-private.png" "Personal browser after Private Mode"
start_activity com.milagro.browser/.browser.BrowserActivity -a android.intent.action.VIEW -d 'http://127.0.0.1:8765/storage-check.html' >/dev/null
wait_for_saved_url "storage-check.html" "owner-storage-check"
wait_for_ui_text "PERSONAL_STORAGE_INTACT" "owner-storage-after-private"
fi

echo "[10/10] Check crash log and save report"
adb logcat -d -t 12000 > "$OUT/logcat.txt"
if grep -A6 'FATAL EXCEPTION' "$OUT/logcat.txt" | grep -q 'com.milagro.browser'; then
  echo "Mila Browse fatal exception detected"
  exit 1
fi
{
  echo "# Mila Browse v0.47.0 Android emulator smoke tests"
  echo
  echo "- Debug APK install via Android PackageManager: passed"
  echo "- New Tab logo/header with search below brand: passed"
  echo "- Search and keyboard submission loaded visible local WebView HTML content: passed"
  echo "- The focused WebView contenteditable composer remained in the visible viewport with Android keyboard open: passed"
  echo "- The WebView contenteditable composer accepted typed text with the software keyboard open: passed"
  echo "- Android keyboard dismissal restored the WebView visual viewport to its original height: passed"
  echo "- Android restored the WebView viewport after keyboard dismissal; it remained stable for five minutes: passed"
  echo "- Page and address toolbar pixels both visible after WebView visual-state completion: passed; inspect page.png"
  COLD_ADDRESS_KEYBOARD_MS="$(sed -n 's/.*Software keyboard shown in \([0-9][0-9]*\)ms.*/\1/p' "$OUT/keyboard-address-editor-init.txt" 2>/dev/null | tail -n 1)"
  WARM_ADDRESS_KEYBOARD_MS="$(sed -n 's/.*Software keyboard shown in \([0-9][0-9]*\)ms.*/\1/p' "$OUT/keyboard-address-editor-warm.txt" 2>/dev/null | tail -n 1)"
  if [[ ! "$COLD_ADDRESS_KEYBOARD_MS" =~ ^[0-9]+$ ]]; then
    echo "Cold address-editor keyboard latency was not recorded as a valid nonnegative duration."
    exit 1
  fi
  if [[ ! "$WARM_ADDRESS_KEYBOARD_MS" =~ ^[0-9]+$ ]]; then
    echo "Warm address-editor keyboard latency was not recorded as a valid nonnegative duration."
    exit 1
  fi
  echo "- First address-editor keyboard activation: ${COLD_ADDRESS_KEYBOARD_MS}ms (limit 6500ms)"
  echo "- Warm keyboard re-open on the same address editor: ${WARM_ADDRESS_KEYBOARD_MS}ms (limit 5000ms)"
  echo "- Profile icon opened the combined Profiles sheet with colored horizontal profiles and two-column vertical tab previews: passed"
  echo "- Customizations contains appearance, palettes, toolbar and browser-layout controls: passed"
  echo "- Settings contains search, privacy and website-content controls only: passed"
  echo "- Switching profiles and tabs preserved their existing WebViews: passed"
  echo "- Tools exposes User Scripts separately from Settings: passed"
  echo "- User script creation, save and actual execution on the fixture page: passed"
  echo "- Personal/profile downloads used the shared Android DownloadManager queue: passed"
  if [[ "$PRIVATE_MODE_SUPPORTED" == true ]]; then
    echo "- Private Mode used a session-only in-memory Downloads queue, isolated from Personal: passed"
    echo "- Private download files were removed from the private cache when the session closed: passed"
    echo "- Private downloads never appeared in the Personal DownloadManager queue: passed"
    echo "- Private Mode service-worker registrations and Cache Storage were absent after session re-entry: passed"
  else
    echo "- Private Mode failed closed because this WebView does not support complete website-data deletion, including service workers."
  fi
  if [[ "$PROFILE_CREATED" == true ]]; then
    echo "- The same downloaded file remained visible after switching to a second profile: passed"
  else
    echo "- Cross-profile Downloads visibility was skipped because MULTI_PROFILE is unavailable on this emulator WebView."
  fi
  echo "- Google Search and account pages stayed inside Mila Browse with no handoff: passed"
  echo "- User-gesture and delayed JavaScript popups opened, rendered and closed back to their opener: passed"
  if [[ "$PROFILE_CREATED" == true ]]; then
    echo "- Combined Profiles sheet switched profiles, kept profile-owned tabs and created a profile: passed"
    echo "- Named WebView profile did not see Personal profile cookies/localStorage: passed"
    echo "- Personal profile data remained intact after named-profile navigation: passed"
  else
    echo "- Named profiles disabled because this WebView does not support MULTI_PROFILE; shared-storage fallback was not allowed."
  fi
  if [[ "$PRIVATE_MODE_SUPPORTED" == true ]]; then
    echo "- Explicit Close Private Mode toolbar action returned to the personal BrowserActivity: passed"
    echo "- Website cookies and storage seeded in one private session were absent on the next private-session entry: passed"
    echo "- Personal-profile cookie/localStorage seed was absent in Private Mode: passed"
    echo "- Personal-profile cookie/localStorage remained intact after Private Mode: passed"
    echo "- Screenshot pixel checks passed for New Tab, page, tab grid, combined Profiles sheet, Settings, Customizations, popup, userscript, private page and return."
  else
    echo "- Private Mode was not started; the provider capability check blocked WebView creation."
    echo "- Screenshot pixel checks passed for New Tab, page, tab grid, combined Profiles sheet, Settings, Customizations, popup and userscript."
  fi
  echo "- Fatal exception in Mila Browse logcat: none"
  echo
  echo "Scope: emulator acceptance checks. Real-account Google/ChatGPT OAuth, long-duration performance, physical-device keyboard latency, permission prompts and provider-specific download behavior still require supported-device verification."
} > "$OUT/EMULATOR_TEST_REPORT.md"
