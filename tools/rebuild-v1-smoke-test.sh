#!/usr/bin/env bash
set -euo pipefail

APK_PATH="${1:?Pass app-debug.apk}"
# Covers in-app Google navigation and private browsing on the signed-release candidate.
OUT="rebuild-evidence"
mkdir -p "$OUT"

capture_gallery() {
  local name="$1"
  local remote="/sdcard/mila-gallery-$name.png"
  adb shell screencap -p "$remote"
  adb pull "$remote" "$OUT/gallery-$name.png" >/dev/null
}

tap_native_copy_action() {
  local screenshot="$1" editor_xml="$2" label="$3"
  local target expected_x expected_y expected_text
  target="$(python3 - "$screenshot" "$editor_xml" <<'PY'
import re
import sys
import xml.etree.ElementTree as ET
from PIL import Image

screenshot, xml_path = sys.argv[1:3]
root = ET.parse(xml_path).getroot()
editor = next((node for node in root.iter("node")
               if node.attrib.get("class") == "android.widget.EditText"), None)
if editor is None:
    raise SystemExit("The active omnibox EditText was not found.")
bounds = [int(value) for value in re.findall(r"-?\d+", editor.attrib.get("bounds", ""))]
if len(bounds) != 4:
    raise SystemExit("The active omnibox EditText has invalid bounds.")
expected_text = editor.attrib.get("text", "").strip()
if not expected_text:
    raise SystemExit("The active omnibox editor has no text to copy.")

image = Image.open(screenshot).convert("L")
width, height = image.size
editor_center_y = (bounds[1] + bounds[3]) // 2
copy_center_y = editor_center_y + round(height * 0.071)

# Android versions expose different contextual-action sets. API 32 displays
# an app icon followed by Open / Cut / Copy / Share; newer Android versions
# can omit Open and show only Cut / Copy / Share. Find the action text clusters
# in the screenshot instead of assuming Copy has a fixed screen X coordinate.
pixels = image.load()
top = max(0, copy_center_y - 34)
bottom = min(height, copy_center_y + 35)
left = round(width * 0.24)   # exclude the optional leading app icon
right = round(width * 0.78)
active_columns = []
for x in range(left, right):
    if any(pixels[x, y] < 125 for y in range(top, bottom)):
        active_columns.append(x)

groups = []
if active_columns:
    start = previous = active_columns[0]
    for x in active_columns[1:]:
        if x - previous > 8:
            if previous - start + 1 >= 14:
                groups.append((start, previous))
            start = x
        previous = x
    if previous - start + 1 >= 14:
        groups.append((start, previous))

# Word labels are separated by large gaps; three labels means Cut / Copy /
# Share, while four means Open / Cut / Copy / Share.
if len(groups) == 3:
    copy_index = 1
elif len(groups) == 4:
    copy_index = 2
else:
    raise SystemExit(
        "Could not identify the native Copy action among the selection "
        f"toolbar labels (detected {len(groups)} text groups: {groups})."
    )

copy_left, copy_right = groups[copy_index]
copy_x = (copy_left + copy_right) // 2
print(copy_x, copy_center_y, expected_text)
PY
)" || {
    echo "Could not locate Android's system-owned Copy action in $screenshot."
    return 1
  }
  read -r expected_x expected_y expected_text <<< "$target"
  echo "Detected Android system Copy action at $expected_x,$expected_y."
  adb shell input tap "$expected_x" "$expected_y"
  sleep 0.4

  # dumpsys clipboard intentionally redacts clip text on current Android
  # releases. Prove the system Copy action actually worked by clearing the
  # focused omnibox, pasting through Android's native KEYCODE_PASTE, and
  # asserting that the complete original address returns to the EditText.
  local cleared_xml="$OUT/$label-after-copy-clear.xml"
  dump_ui "/data/local/tmp/mila-$label-after-copy-clear.xml" "$cleared_xml"
  tap_node "$cleared_xml" desc "Clear address"
  wait_for_focused_edit_text_exact "" "$label-copy-cleared"
  adb shell input keyevent 279
  wait_for_focused_edit_text_exact "$expected_text" "$label-copy-paste-roundtrip"
  echo "Android native Copy/Paste round-trip restored the exact address."
}

finish() {
  rc=$?
  trap - EXIT
  if [[ -n "${FIXTURE_SERVER_PID:-}" ]]; then kill "$FIXTURE_SERVER_PID" 2>/dev/null || true; fi
  # Device transport can disappear during a hosted emulator run. Cleanup must
  # remain bounded so the original smoke-test failure is reported, not timed out.
  timeout -k 2 5 adb devices -l > "$OUT/adb-devices.txt" 2>&1 || true
  timeout -k 2 5 adb reverse --remove tcp:8765 >/dev/null 2>&1 || true
  if ! timeout -k 2 10 adb logcat -d -t 12000 > "$OUT/logcat.txt" 2>&1; then
    printf '\nADB logcat collection timed out; emulator transport may be disconnected.\n' >> "$OUT/logcat.txt"
  fi
  if [[ "$rc" -ne 0 && ! -s "$OUT/EMULATOR_TEST_REPORT.md" ]]; then
    {
      echo "# Mila Browse v0.52.0 emulator test failed"
      echo
      echo "- Exit code: $rc"
      echo "- Review the Actions step output, adb-devices.txt and logcat.txt."
    } > "$OUT/EMULATOR_TEST_REPORT.md"
  fi
  exit "$rc"
}
trap finish EXIT

press_system_back() {
  local display_size width height
  display_size="$(adb shell wm size | sed -n 's/.*size: //p' | tail -n 1 | tr -d '\r')"
  width="${display_size%x*}"
  height="${display_size#*x}"
  if [[ ! "$width" =~ ^[0-9]+$ || ! "$height" =~ ^[0-9]+$ ]]; then
    echo "Could not read emulator display dimensions for the system Back gesture: $display_size"
    return 1
  fi
  # Android 16+ no longer dispatches KEYCODE_BACK to apps targeting API 36+.
  # Send the same left-edge gesture a user performs with Android gesture navigation.
  adb shell input swipe 1 "$((height / 2))" "$((width / 4))" "$((height / 2))" 300
  sleep 1
}


cancel_android_file_picker() {
  local top=""
  # File pickers run as separate Android Activities. Send Back to that Activity
  # first; a left-edge swipe can be consumed by DocumentsUI's own edge UI.
  adb shell input keyevent 4
  for attempt in $(seq 1 8); do
    top="$(adb shell dumpsys activity activities 2>/dev/null | grep -E 'mResumedActivity|topResumedActivity' | tail -n 1 || true)"
    if ! grep -Eiq 'documentsui|photo.?picker|photopicker|filepicker' <<< "$top"; then
      echo "Android file picker returned via system Back."
      return 0
    fi
    sleep 1
  done
  echo "File picker remained foreground after Back key; retrying Android edge-back gesture."
  press_system_back
}

ensure_gesture_navigation() {
  local overlay_state nav_mode
  overlay_state="$(adb shell cmd overlay list 2>&1)"
  if ! grep -Fq 'com.android.internal.systemui.navbar.gestural' <<< "$overlay_state"; then
    echo "The emulator does not expose Android's gestural navigation overlay."
    printf '%s\n' "$overlay_state"
    return 1
  fi
  adb shell cmd overlay enable-exclusive com.android.internal.systemui.navbar.gestural
  adb shell settings put secure navigation_mode 2
  nav_mode="$(adb shell settings get secure navigation_mode | tr -d '\r')"
  if [[ "$nav_mode" != "2" ]]; then
    echo "Could not enable fully gestural navigation; navigation_mode=$nav_mode"
    adb shell cmd overlay list
    return 1
  fi
  echo "Android system navigation configured for real edge-back gestures."
}

assert_omnibox_edit_mode_isolated() {
  local hierarchy="$1"
  python3 - "$hierarchy" <<'PY'
import sys, xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot()
descs = [n.attrib.get("content-desc", "") for n in root.iter("node")]
forbidden = [
    d for d in descs
    if d in (
        "More tools", "Home", "Back", "Reload", "Current website icon",
        "Floating browser actions toolbar", "Tab actions"
    ) or d.startswith("Tabs, ")
]
if forbidden:
    raise SystemExit(
        "Omnibox edit mode must hide browser navigation, tab and overflow controls; "
        f"still visible: {forbidden}"
    )
address = next((n for n in root.iter("node") if n.attrib.get("content-desc") == "Address bar"), None)
if address is None:
    raise SystemExit("Address field disappeared in editing mode.")
print("Editing omnibox occupies the toolbar without Home/Back/Tabs/More controls.")
PY
}

# Search-provider and native text-selection menus are separate Android
# accessibility windows. Their hierarchy contains only the popup itself, so
# assert that the popup does not surface browser actions without requiring the
# underlying Address bar node to be duplicated into the dialog's tree.
assert_omnibox_modal_overlay_isolated() {
  local hierarchy="$1"
  python3 - "$hierarchy" <<'PY'
import sys, xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot()
descs = [n.attrib.get("content-desc", "") for n in root.iter("node")]
forbidden = [
    d for d in descs
    if d in (
        "More tools", "Home", "Back", "Reload", "Current website icon",
        "Floating browser actions toolbar", "Tab actions"
    ) or d.startswith("Tabs, ")
]
if forbidden:
    raise SystemExit(
        "An omnibox popup must not expose browser navigation, tabs or overflow; "
        f"still visible: {forbidden}"
    )
print("Omnibox popup exposes no browser navigation, tabs or overflow controls.")
PY
}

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
  local max_attempts="${3:-30}"
  local xml="$OUT/wait-$label.xml"
  local attempt
  for attempt in $(seq 1 "$max_attempts"); do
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

extract_live_timer_tick() {
  python3 - "$1" <<'PY'
import re, sys
text = open(sys.argv[1], encoding="utf-8", errors="replace").read()
ticks = [int(value) for value in re.findall(r"LIVE_TIMER_TICK_(\d+)", text)]
if not ticks:
    raise SystemExit(2)
print(max(ticks))
PY
}

# Wait for an actual JavaScript timer increment rather than merely finding the
# existing LIVE_TIMER_TICK_0 node. This keeps tab/background and Activity-resume
# checks meaningful while allowing the page to remain accessibility-idle.
wait_for_live_timer_advance() {
  local baseline="$1"
  local label="$2"
  local remote="$3"
  local output="$4"
  local attempt current=""
  if [[ ! "$baseline" =~ ^[0-9]+$ ]]; then
    echo "$label received an invalid timer baseline: $baseline"
    return 1
  fi
  for attempt in $(seq 1 24); do
    if dump_ui "$remote" "$output"; then
      current="$(extract_live_timer_tick "$output" 2>/dev/null || true)"
      if [[ "$current" =~ ^[0-9]+$ ]] && (( current > baseline )); then
        echo "$label JavaScript timer advanced: $baseline -> $current."
        return 0
      fi
    fi
    sleep 1
  done
  echo "$label JavaScript timer did not advance beyond $baseline."
  return 1
}

wait_for_android_file_picker() {
  local label="$1" top=""
  local attempt
  for attempt in $(seq 1 25); do
    top="$(adb shell dumpsys activity activities 2>/dev/null | grep -E 'mResumedActivity|topResumedActivity' | tail -n 1 || true)"
    if grep -Eiq 'documentsui|photo.?picker|photopicker|filepicker' <<< "$top"; then
      echo "$label Android file picker opened: $top"
      return 0
    fi
    sleep 1
  done
  echo "$label did not open an Android DocumentsUI/Photo Picker activity."
  printf '%s\\n' "$top"
  return 1
}

# Require the focused Compose editor to contain the exact value. A substring
# match is unsafe for addresses: "hhttp://..." contains "http://..." but is
# a different host and must never be submitted as a passing navigation test.
wait_for_focused_edit_text_exact() {
  # Keep nested retry loops from overwriting a caller's attempt counter.
  local attempt
  local expected="$1"
  local label="$2"
  local xml="$OUT/exact-$label.xml"
  for attempt in $(seq 1 30); do
    dump_ui "/sdcard/mila-exact-$label.xml" "$xml"
    if python3 - "$xml" "$expected" >/dev/null 2>&1 <<'PY'
import sys, xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot()
expected = sys.argv[2]
focused = [
    node.attrib.get("text", "")
    for node in root.iter("node")
    if node.attrib.get("class") == "android.widget.EditText"
    and node.attrib.get("focused") == "true"
]
# UiAutomation exposes the focused empty omnibox's Android hint as its text.
# Accept that one explicit placeholder only when the expected editor value is
# empty; all non-empty values (especially pasted URLs) remain exact matches.
matches = len(focused) == 1 and (
    focused[0] == expected
    or (expected == "" and focused[0] == "Search or enter address")
)
raise SystemExit(0 if matches else 1)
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
if sys.argv[2] == "":
    print("Accepted empty-field accessibility hint: 'Search or enter address'")
print("Focused editor values:", [repr(value) for value in focused])
raise SystemExit(1)
PY
}
wait_for_address_editor_focus() {
  local label="$1"
  local xml="$OUT/address-editor-focus-$label.xml"
  local attempt
  for attempt in $(seq 1 20); do
    dump_ui "/sdcard/mila-address-editor-focus-$label.xml" "$xml"
    if python3 - "$xml" <<'PY'
import sys, xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot()
focused = [
    node for node in root.iter("node")
    if node.attrib.get("class") == "android.widget.EditText"
    and node.attrib.get("focused") == "true"
]
raise SystemExit(0 if len(focused) == 1 else 1)
PY
    then
      echo "Address editor gained native focus: $label."
      return 0
    fi
    sleep 0.5
  done
  echo "Address editor did not gain native focus: $label"
  cat "$xml"
  return 1
}


wait_for_google_signin_content() {
  # Keep nested retry loops from overwriting a caller's attempt counter.
  local attempt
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
  local image="$1" density
  density="$(adb shell wm density | awk -F': ' '/Physical density/ {print $2; exit}' | tr -d '\r')"
  if [[ ! "$density" =~ ^[0-9]+$ ]]; then
    density="$(adb shell wm density | awk -F': ' '/Override density/ {print $2; exit}' | tr -d '\r')"
  fi
  [[ "$density" =~ ^[0-9]+$ ]] || density=420
  python3 - "$image" "$density" <<'PY'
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
    # Derive the address-bar crop from the Android display density instead
    # of assuming the old Pixel 2's fixed physical-pixel coordinates. The crop
    # covers the toolbar below the status bar across phone-sized Pixel profiles.
    density = int(sys.argv[2])
    toolbar_top = round(24 * density / 160)
    toolbar_bottom = round(82 * density / 160)
    if toolbar_top <= y < toolbar_bottom:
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

assert_refresh_indicator_change() {
  local before="$1" after="$2" label="$3"
  python3 - "$before" "$after" "$label" <<'PY'
from PIL import Image, ImageChops
import sys

before_path, after_path, label = sys.argv[1:]
before = Image.open(before_path).convert("RGB")
after = Image.open(after_path).convert("RGB")
if before.size != after.size:
    raise SystemExit(f"{label}: screenshot dimensions changed: {before.size} -> {after.size}")
width, height = before.size
# The refresh indicator is centered just below the browser toolbar. Compare
# that compact region so page content elsewhere cannot satisfy this assertion.
box = (int(width * 0.25), int(height * 0.12),
       int(width * 0.75), int(height * 0.25))
left = before.crop(box)
right = after.crop(box)
difference = ImageChops.difference(left, right)
changed = sum(1 for pixel in difference.getdata() if max(pixel) >= 24)
region_pixels = max(1, left.width * left.height)
ratio = changed / region_pixels
print(f"{label}: {changed} changed pixels in refresh-indicator region ({ratio:.1%}).")
if changed < 1800 or ratio < 0.025:
    raise SystemExit(f"{label}: expected a visible pull-to-refresh state change.")
PY
}

assert_toolbar_safe_area() {
  local xml="$1" density
  density="$(adb shell wm density | awk -F': ' '/Physical density/ {print $2; exit}' | tr -d '\r')"
  if [[ ! "$density" =~ ^[0-9]+$ ]]; then
    density="$(adb shell wm density | awk -F': ' '/Override density/ {print $2; exit}' | tr -d '\r')"
  fi
  [[ "$density" =~ ^[0-9]+$ ]] || density=420
  python3 - "$xml" "$density" <<'PY'
import re, sys, xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot()
node = next((n for n in root.iter("node")
             if n.attrib.get("content-desc") == "Browser toolbar"), None)
if node is None:
    raise SystemExit("The browser toolbar is missing its accessibility bounds marker.")
bounds = list(map(int, re.findall(r"-?\d+", node.attrib.get("bounds", ""))))
if len(bounds) != 4:
    raise SystemExit("The browser toolbar has no valid screen bounds.")
density = int(sys.argv[2])
minimum_top = round(24 * density / 160)
print(f"Toolbar top={bounds[1]}px; Android status-bar safe-area minimum={minimum_top}px.")
if bounds[1] < minimum_top:
    raise SystemExit("Browser toolbar overlaps the Android status bar.")
PY
}

assert_tab_preview_bitmap() {
  local marker="$1" label="$2" prefs thumbnail relative
  prefs="$(read_browser_prefs)"
  thumbnail="$(python3 - "$prefs" "$marker" <<'PY'
import json, sys, xml.etree.ElementTree as ET
root = ET.fromstring(sys.argv[1])
entry = root.find("./string[@name='tabs']")
if entry is None:
    raise SystemExit("The profile tab list is missing from preferences.")
tabs = json.loads(entry.text or "[]")
tab = next((item for item in tabs
            if sys.argv[2] in item.get("title", "")
            or "tab-live-target.html" in item.get("url", "")), None)
if tab is None or not tab.get("thumbnail"):
    raise SystemExit("The active WebView has not persisted a tab preview thumbnail.")
path = tab["thumbnail"]
if "/files/" not in path:
    raise SystemExit("Unexpected preview path: " + path)
print("files/" + path.split("/files/", 1)[1])
PY
)"
  relative="$thumbnail"
  adb exec-out run-as com.milagro.browser cat "$relative" > "$OUT/$label-preview.jpg"
  python3 - "$OUT/$label-preview.jpg" <<'PY'
from PIL import Image
import sys
image = Image.open(sys.argv[1]).convert("RGB")
if image.width != 360:
    raise SystemExit(f"Unexpected preview width: {image.width}px")
if image.height <= 300:
    raise SystemExit(f"Preview only captured {image.height}px of the viewport; expected an aspect-aware full viewport.")
colors = {(r // 32, g // 32, b // 32) for r, g, b in image.getdata()}
print(f"Saved tab screenshot: {image.width}x{image.height}; {len(colors)} color buckets.")
if len(colors) < 5:
    raise SystemExit("Tab screenshot is too uniform to be a useful page preview.")
PY
}

find_center() {
  local xml="$1" mode="$2" value="$3"
  python3 - "$xml" "$mode" "$value" <<'PY'
import sys, re, xml.etree.ElementTree as ET
root=ET.parse(sys.argv[1]).getroot()
mode,value=sys.argv[2],sys.argv[3]
matches=[]
for n in root.iter("node"):
    if mode=="desc":
        candidate=n.attrib.get("content-desc","")
    elif mode=="desc-prefix":
        candidate=n.attrib.get("content-desc","")
    elif mode=="id":
        candidate=n.attrib.get("resource-id","")
    elif mode=="class":
        candidate=n.attrib.get("class","")
    else:
        candidate=n.attrib.get("text","")
    matched = candidate.startswith(value) if mode=="desc-prefix" else candidate==value
    if matched:
        b=list(map(int,re.findall(r"-?\d+",n.attrib.get("bounds",""))))
        if len(b)==4 and b[2] > b[0] and b[3] > b[1]:
            matches.append(((b[0]+b[2])//2, (b[1]+b[3])//2))
if not matches:
    raise SystemExit("UI node not found: "+mode+"="+value)
if mode=="desc-prefix" and len(matches)!=1:
    raise SystemExit("UI prefix selector matched "+str(len(matches))+" nodes: "+value)
print(*matches[0])
PY
}

tap_node() {
  local xml="$1" mode="$2" value="$3"
  local center
  center="$(find_center "$xml" "$mode" "$value")" || {
    echo "Tap target missing: file=$xml selector=$mode:$value"
    return 1
  }
  read -r x y <<< "$center"
  echo "Tap target: $mode=$value at $x,$y from $(basename "$xml")"
  adb shell input tap "$x" "$y"
}

# ScreenHeader descriptions stay behind their compact question-mark icon.
# Open that help surface instead of expecting explanatory copy in the collapsed UI.
assert_screen_header_help() {
  local screen_xml="$1" label="$2" title="$3" expected="$4"
  local help_xml="$OUT/$label-header-help.xml"
  tap_node "$screen_xml" desc "$title help"
  sleep 0.4
  dump_ui "/data/local/tmp/mila-$label-header-help.xml" "$help_xml"
  grep -Fq "$expected" "$help_xml" || {
    echo "$title help did not contain the expected description: $expected"
    cat "$help_xml"
    return 1
  }
  tap_node "$help_xml" text "Done"
  sleep 0.75
  dump_ui "/data/local/tmp/mila-$label-header-restored.xml" "$screen_xml"
}

# Scope text is intentionally behind the screen's single compact question-mark guide.
# Open it before asserting profile/session ownership; do not expect hidden text
# to be present in the collapsed screen hierarchy.
assert_download_scope_help() {
  local screen_xml="$1" label="$2" expected="$3"
  local help_xml="$OUT/$label-scope-help.xml"
  tap_node "$screen_xml" desc "Downloads help"
  sleep 0.4
  dump_ui "/data/local/tmp/mila-$label-scope-help.xml" "$help_xml"
  grep -Fq "$expected" "$help_xml" || {
    echo "Downloads help did not identify the expected scope: $expected"
    cat "$help_xml"
    return 1
  }
  tap_node "$help_xml" text "Done"
  sleep 0.75
  dump_ui "/data/local/tmp/mila-$label-scope-restored.xml" "$screen_xml"
}

# Wait for Compose's focused editor and the Android IME transition before
# sending the first character. API 36 can otherwise drop that initial key.
wait_for_focused_edit_text_ready() {
  local label="$1" xml="$OUT/focused-$label.xml" attempt
  for attempt in $(seq 1 12); do
    dump_ui "/data/local/tmp/mila-focused-$label.xml" "$xml"
    if python3 - "$xml" <<'PY'
import sys, xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot()
focused = [
    node for node in root.iter("node")
    if node.attrib.get("class") == "android.widget.EditText"
    and node.attrib.get("focused") == "true"
]
raise SystemExit(0 if len(focused) == 1 else 1)
PY
    then
      echo "$label editor focus confirmed; allowing the Android keyboard to settle."
      sleep 1
      return 0
    fi
    sleep 0.35
  done
  echo "Timed out waiting for the focused $label editor before typing."
  cat "$xml"
  return 1
}

# Compose and WebView accessibility can put the label on a non-clickable
# child while the bounds/click action live on an ancestor container. Find the
# nearest enabled clickable ancestor so tests activate the real action.
tap_clickable_ancestor() {
  local xml="$1" mode="$2" value="$3"
  local center
  center="$(python3 - "$xml" "$mode" "$value" <<'PY'
import re, sys, xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot()
mode, value = sys.argv[2], sys.argv[3]
attribute = {"desc": "content-desc", "text": "text", "id": "resource-id"}.get(mode, "text")
def valid_bounds(node):
    values = list(map(int, re.findall(r"-?\d+", node.attrib.get("bounds", ""))))
    if len(values) != 4 or values[2] <= values[0] or values[3] <= values[1]:
        return None
    return ((values[0] + values[2]) // 2, (values[1] + values[3]) // 2)
def visit(node, ancestors):
    if node.attrib.get(attribute, "") == value:
        for candidate in [node] + list(reversed(ancestors)):
            if candidate.attrib.get("clickable") == "true" and candidate.attrib.get("enabled") == "true":
                point = valid_bounds(candidate)
                if point:
                    print(*point)
                    return True
        point = valid_bounds(node)
        if point:
            print(*point)
            return True
    for child in list(node):
        if visit(child, ancestors + [node]):
            return True
    return False
if not visit(root, []):
    raise SystemExit(f"Clickable action not found: {mode}={value}")
PY
)" || {
    echo "Clickable action missing: file=$xml selector=$mode:$value"
    return 1
  }
  read -r x y <<< "$center"
  echo "Tap clickable ancestor: $mode=$value at $x,$y from $(basename "$xml")"
  adb shell input tap "$x" "$y"
}

long_press_node() {
  local xml="$1" mode="$2" value="$3"
  local center
  center="$(find_center "$xml" "$mode" "$value")"
  read -r x y <<< "$center"
  adb shell input swipe "$x" "$y" "$x" "$y" 1100
}

# Ensure a tool card is fully above Android's bottom navigation/gesture area
# before tapping. The More sheet can initially expose its final grid row only
# partially on tall devices, where its accessibility bounds extend under nav.
ensure_setting_text_reachable() {
  # Settings use a scrollable page, so a valid control may be below the fold or
  # only partially visible in the initial UiAutomator hierarchy.
  local xml="$1" label="$2" remote="$3"
  local attempt center y
  for attempt in $(seq 1 8); do
    center="$(find_center "$xml" text "$label" 2>/dev/null || true)"
    if [[ -n "$center" ]]; then
      read -r _ y <<< "$center"
      if [[ "$y" =~ ^[0-9]+$ ]] && (( y >= 260 && y < display_height - 200 )); then
        return 0
      fi
    fi
    adb shell input swipe "$((display_width / 2))" "$((display_height * 4 / 5))" "$((display_width / 2))" "$((display_height / 3))" 450
    sleep 0.5
    dump_ui "$remote" "$xml"
  done
  echo "Could not scroll Settings until $label was fully reachable."
  return 1
}

ensure_menu_item_reachable() {
  # Keep nested retry loops from overwriting a caller's attempt counter.
  local attempt
  local xml="$1" label="$2" remote="$3"
  local center y
  for attempt in $(seq 1 8); do
    if grep -Fq "content-desc=\"$label\"" "$xml"; then
      center="$(find_center "$xml" desc "$label" 2>/dev/null || true)"
      if [[ -n "$center" ]]; then
        read -r _ y <<< "$center"
        if [[ "$y" =~ ^[0-9]+$ ]] && (( y < display_height - 180 )); then
          return 0
        fi
      fi
    fi
    adb shell input swipe "$((display_width / 2))" "$((display_height * 4 / 5))" "$((display_width / 2))" "$((display_height / 3))" 450
    sleep 0.5
    dump_ui "$remote" "$xml"
  done
  echo "Could not scroll the More tools sheet until $label was fully reachable."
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

# ADB text injection can lose trailing characters on Android 15 during long batches.
# Send short ASCII chunks with small gaps.
# API 36's Uri editor can turn a typed hyphen into whitespace in this path;
# inject Android's explicit KEYCODE_MINUS (69) instead of sending '-' through
# the text batch. The acceptance helper below verifies the exact EditText value.
type_text_in_chunks() {
  local value="$1" chunk_size=6 offset=0 chunk char
  while (( offset < ${#value} )); do
    char="${value:offset:1}"
    if [[ "$char" == "-" ]]; then
      adb shell input keyevent 69
      offset=$((offset + 1))
      sleep 0.15
      continue
    fi
    chunk=""
    while (( offset < ${#value} && ${#chunk} < chunk_size )); do
      char="${value:offset:1}"
      [[ "$char" == "-" ]] && break
      chunk+="$char"
      offset=$((offset + 1))
    done
    if [[ -n "$chunk" ]]; then
      adb shell input text "$chunk"
      sleep 0.35
    fi
  done
}

# Open the toolbar's three-dot overflow directly. This must not route through
# the Tabs/Profiles sheet and must expose a close action rather than a sheet-return action.
open_more_menu() {
  # Keep nested retry loops from overwriting a caller's attempt counter.
  local attempt
  local label="$1"
  local state_xml="$OUT/$label-toolbar.xml"
  local more_xml="$OUT/$label-more.xml"
  for attempt in $(seq 1 20); do
    dump_ui "/data/local/tmp/mila-$label-toolbar.xml" "$state_xml"
    if grep -Fq 'content-desc="Close more tools"' "$state_xml"; then
      cp "$state_xml" "$more_xml"
      if grep -Eq 'content-desc="Back to (tabs|profiles)"' "$more_xml"; then
        echo "The toolbar's independent More tools menu unexpectedly exposes a sheet-return action."
        return 1
      fi
      return 0
    fi
    if grep -Fq 'content-desc="More tools"' "$state_xml"; then
      tap_node "$state_xml" desc "More tools"
    fi
    sleep 0.5
  done
  echo "The independent toolbar overflow did not open for $label."
  cat "$state_xml"
  return 1
}

open_tabs_from_toolbar() {
  local label="$1"
  local profile_xml="$OUT/$label-profile-menu.xml"
  local tabs_xml="$OUT/$label-tabs.xml"
  open_profile_menu "$label"
  if [[ ! -s "$profile_xml" ]]; then
    echo "Profiles tab-grid capture is missing for $label."
    return 1
  fi
  cp "$profile_xml" "$tabs_xml"
  if [[ ! -s "$tabs_xml" ]]; then
    echo "Profiles tab-grid copy was not created for $label."
    return 1
  fi
}

tap_new_tab_from_profile_sheet() {
  # Keep nested retry loops from overwriting a caller's attempt counter.
  local attempt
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
  # Keep nested retry loops from overwriting a caller's attempt counter.
  local attempt
  local label="$1"
  local toolbar_xml="$OUT/$label-profile-toolbar.xml"
  # After a WebView popup closes, Android 16 can persist the restored opener
  # before Compose has republished the browser toolbar's accessibility nodes.
  # Wait for the actual Tabs control instead of tapping a one-off stale tree.
  for attempt in $(seq 1 20); do
    dump_ui "/data/local/tmp/mila-$label-profile-toolbar.xml" "$toolbar_xml"
    if grep -Eq 'content-desc="Tabs, [0-9]+ open"' "$toolbar_xml"; then
      tap_node "$toolbar_xml" desc-prefix "Tabs, "
      sleep 1
      dump_ui "/data/local/tmp/mila-$label-profile-menu.xml" "$OUT/$label-profile-menu.xml"
      return 0
    fi
    sleep 1
  done
  echo "The browser Tabs toolbar control did not become accessible after 20 UI snapshots ($label)."
  cat "$toolbar_xml"
  return 1
}

switch_profile_from_toolbar() {
  local label="$1" profile="$2"
  open_profile_menu "$label"
  tap_node "$OUT/$label-profile-menu.xml" text "$profile"
  sleep 2
  press_system_back
  sleep 1
}

open_private_mode_from_personal() {
  open_more_menu "personal-tools-private"
  ensure_menu_item_reachable "$OUT/personal-tools-private-more.xml" "Private browsing" "/sdcard/mila-personal-tools-private-scroll.xml"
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
  if grep -Fq 'content-desc="Profiles"' "$OUT/$label-current.xml"; then
    cp "$OUT/$label-current.xml" "$OUT/$label-home.xml"
  else
    open_tabs_from_toolbar "$label"
    grep -Fq 'text="Private"' "$OUT/$label-tabs.xml"
    tap_new_tab_from_profile_sheet "$OUT/$label-tabs.xml" "$label"
    sleep 2
    dump_ui "/data/local/tmp/mila-$label-home.xml" "$OUT/$label-home.xml"
  fi
  center="$(find_center "$OUT/$label-home.xml" class "android.widget.EditText")"
  read -r x y <<< "$center"
  adb shell input tap "$x" "$y"
  echo "$label: entering exact address; hyphens use Android KEYCODE_MINUS."
  type_text_in_chunks "$url"
  wait_for_focused_edit_text_exact "$url" "$label-address-entered"
  adb shell input keyevent 66
  wait_for_ui_text "$marker" "$label"
}

read_browser_prefs() {
  adb shell run-as com.milagro.browser cat shared_prefs/mila_browser_v1.xml 2>/dev/null | tr -d '\r'
}

wait_for_recently_closed_back_navigation() {
  local xml="$OUT/recently-closed-back-restored.xml"
  local prefs active_tab_id target_url history_event page_finished
  target_url="http://127.0.0.1:8765/recently-closed-history.html"

  for attempt in $(seq 1 30); do
    dump_ui "/data/local/tmp/mila-recently-closed-back-restored.xml" "$xml"
    prefs="$(read_browser_prefs)"
    if ! active_tab_id="$(python3 - "$prefs" "$target_url" <<'PY'
import json, sys, xml.etree.ElementTree as ET
root = ET.fromstring(sys.argv[1])
tabs_node = root.find("./string[@name='tabs']")
active_node = root.find("./string[@name='activeTabId']")
if tabs_node is None or active_node is None:
    raise SystemExit(1)
tabs = json.loads(tabs_node.text or "[]")
active_id = active_node.text or ""
active = next((tab for tab in tabs if tab.get("id") == active_id), None)
if active is None:
    raise SystemExit(1)
if active.get("url") != sys.argv[2]:
    raise SystemExit(1)
if active.get("title") != "Recently Closed History Fixture":
    raise SystemExit(1)
print(active_id)
PY
    )"; then
      sleep 1
      continue
    fi

    # API 36 / WebView 133 may expose the restored page's native WebView title
    # without its DOM accessibility children after a back-forward-list restore.
    # Verify the current page via the active tab's persisted URL/title and the
    # WebViewClient history/page-finished callbacks instead of requiring DOM text.
    if ! grep -Fq 'text="Recently Closed History Fixture"' "$xml"; then
      sleep 1
      continue
    fi

    history_event="$(adb logcat -d -s MilaBrowseWebView:D -t 4000 2>/dev/null |
      grep -F "HISTORY_UPDATE tab=$active_tab_id url=$target_url" | tail -n 1 || true)"
    page_finished="$(adb logcat -d -s MilaBrowseWebView:D -t 4000 2>/dev/null |
      grep -F "PAGE_FINISHED tab=$active_tab_id" | grep -F "url=$target_url" | tail -n 1 || true)"
    if [[ "$history_event" == *"back=false forward=true"* && -n "$page_finished" ]]; then
      echo "Recently Closed restored WebView Back reached the base URL; history now has no Back and a Forward entry."
      echo "Verified active tab ID: $active_tab_id"
      return 0
    fi
    sleep 1
  done

  echo "Back did not finish restoring the Recently Closed base page with a forward history entry."
  echo "Expected active URL: $target_url"
  echo "Final accessibility snapshot:"
  cat "$xml"
  echo "Final browser preferences:"
  printf '%s\n' "$prefs"
  echo "WebView navigation events:"
  adb logcat -d -s MilaBrowseWebView:D -t 200 2>/dev/null || true
  return 1
}

profile_fields_equal() {
  local state="$1" expected_json="$2"
  python3 - "$state" "$expected_json" <<'PY'
import json
import sys
import xml.etree.ElementTree as ET

try:
    root = ET.fromstring(sys.argv[1])
    profiles_entry = root.find("./string[@name='profiles']")
    active_entry = root.find("./string[@name='activeProfileId']")
    if profiles_entry is None or active_entry is None:
        raise SystemExit(1)
    profiles = json.loads(profiles_entry.text or "[]")
    active_id = active_entry.text or ""
    active = next((item for item in profiles if item.get("id") == active_id), None)
    expected = json.loads(sys.argv[2])
    raise SystemExit(0 if active and all(active.get(key) == value for key, value in expected.items()) else 1)
except (ET.ParseError, json.JSONDecodeError, TypeError, ValueError):
    raise SystemExit(1)
PY
}

wait_for_saved_url() {
  # Keep nested retry loops from overwriting a caller's attempt counter.
  local attempt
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

# Verify the exact active tab's persisted URL instead of searching the entire
# UI hierarchy for a second WebView DOM child. WebView 91 on Android 12 can
# temporarily collapse virtual child nodes after an overlay closes while the
# original page title/token and the same live document remain intact.
wait_for_active_tab_url_contains() {
  local needle="$1" label="$2" state=""
  local attempt
  for attempt in $(seq 1 30); do
    state="$(read_browser_prefs || true)"
    if python3 - "$state" "$needle" >/dev/null 2>&1 <<'PY'
import sys
import json
import xml.etree.ElementTree as ET

try:
    root = ET.fromstring(sys.argv[1])
    def value(name):
        node = root.find(f"./string[@name='{name}']")
        return node.text if node is not None and node.text else ""
    tabs = json.loads(value("tabs") or "[]")
    active_id = value("activeTabId")
    active_tab = next((tab for tab in tabs if tab.get("id") == active_id), None)
    if active_tab is None:
        raise SystemExit(1)
    raise SystemExit(0 if sys.argv[2] in (active_tab.get("url") or "") else 1)
except (ET.ParseError, json.JSONDecodeError, TypeError, ValueError):
    raise SystemExit(1)
PY
    then
      printf '%s\n' "$state" > "$OUT/$label-preferences.xml"
      echo "$label persisted on the active tab URL."
      return 0
    fi
    sleep 1
  done
  printf '%s\n' "$state" > "$OUT/$label-preferences.xml"
  echo "Timed out waiting for $label on the active tab URL."
  return 1
}

wait_for_bookmark() {
  # Keep nested retry loops from overwriting a caller's attempt counter.
  local attempt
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
  # Keep nested retry loops from overwriting a caller's attempt counter.
  local attempt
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


list_shared_preview_files() {
  # Keep the entire run-as command in one remote shell string. A nested local
  # sh -c plus a pipe is re-parsed by adb shell and can count unrelated app files.
  adb shell 'run-as com.milagro.browser find files/tab-previews -type f 2>/dev/null || true' |
    tr -d '\r' |
    sed '/^$/d' |
    LC_ALL=C sort
}


adb wait-for-device
ensure_gesture_navigation
timeout 45 adb shell pm list packages >/dev/null
rm -f /tmp/mila-download-range-requests.log
python3 tools/browser-fixtures/server.py --port 8765 --range-log /tmp/mila-download-range-requests.log > /tmp/mila-browser-fixtures.log 2>&1 &
FIXTURE_SERVER_PID=$!
fixture_ready=false
for attempt in $(seq 1 20); do
  if curl --fail --silent http://127.0.0.1:8765/search-target.html | grep -Fq "WEBSITE_CONTENT_RENDERED" &&
     curl --fail --silent http://127.0.0.1:8765/spa-route-from-replacestate | grep -Fq "WEBSITE_CONTENT_RENDERED"; then
    fixture_ready=true
    break
  fi
  sleep 0.25
done
if [[ "$fixture_ready" != true ]]; then
  echo "Mila fixture HTTP server did not serve its base page and SPA history fallback."
  cat /tmp/mila-browser-fixtures.log
  exit 1
fi
adb reverse tcp:8765 tcp:8765

echo "[1/9] Install clean source build"
adb push "$APK_PATH" /data/local/tmp/mila-browse-debug.apk
install_out="$(adb shell pm install -t -r /data/local/tmp/mila-browse-debug.apk 2>&1)"
printf '%s\n' "$install_out"
grep -q '^Success' <<< "$install_out"

# Emulator quick-boot snapshots are cached between CI runs. Reset the app's
# private data so every API run starts from a clean Mila Browse profile, tab,
# history, bookmark, download, and WebView storage state.
clear_out="$(adb shell pm clear com.milagro.browser 2>&1)"
printf '%s\n' "$clear_out"
grep -q '^Success' <<< "$clear_out"

echo "[2/10] Verify the branded New Tab search field and browser omnibox"
adb shell am force-stop com.milagro.browser
start_out="$(start_activity com.milagro.browser/.browser.BrowserActivity 2>&1)"
printf '%s\n' "$start_out"
grep -q 'Starting: Intent' <<< "$start_out"
assert_browser_activity "Initial cold launch"
wait_for_ui_text "Mila Browse" "initial-home"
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
import sys, xml.etree.ElementTree as ET
root=ET.parse(sys.argv[1]).getroot()
labels=[node.attrib.get("text","") for node in root.iter("node")]
descriptions=[node.attrib.get("content-desc","") for node in root.iter("node")]
classes=[node.attrib.get("class","") for node in root.iter("node")]
if "Mila Browse" not in labels:
    raise SystemExit("The branded Mila Browse New Tab title is missing.")
if "android.widget.EditText" not in classes:
    raise SystemExit("The New Tab search field is missing.")
if "Profiles" not in descriptions:
    raise SystemExit("The profile shortcut is missing from the New Tab page.")
if not any(value.startswith("Tabs, ") for value in descriptions):
    raise SystemExit("The New Tab page is missing its tab counter.")
if "More browser tools" not in descriptions:
    raise SystemExit("The New Tab page is missing its browser tools menu.")
if "Search" not in descriptions:
    raise SystemExit("The New Tab search action is missing.")
if "Google search engine" not in descriptions:
    raise SystemExit("The New Tab search field is missing its selected provider mark.")
if "Address bar" in descriptions or "Search or type URL" in labels:
    raise SystemExit("A duplicate browser address toolbar is visible on the New Tab page.")
raise SystemExit(0)
PY
  then
    home_layout_ready=true
    break
  fi
  sleep 1
done
if [[ "$home_layout_ready" != true ]]; then
  cat "$OUT/home.xml"
  echo "The current branded New Tab layout is incomplete."
  exit 1
fi
adb shell screencap -p /sdcard/mila-home.png
adb pull /sdcard/mila-home.png "$OUT/home.png" >/dev/null
capture_gallery "01-home"
assert_not_black_screen "$OUT/home.png" "New Tab"
python3 - "$OUT/home.xml" <<'PY'
import sys, xml.etree.ElementTree as ET
root=ET.parse(sys.argv[1]).getroot()
count=sum(1 for node in root.iter("node") if node.attrib.get("content-desc")=="Google search engine")
if count != 1:
    raise SystemExit(f"The New Tab search field must show one selected engine mark; found {count}.")
print("New Tab shows one selected search-provider mark beside its single search field.")
PY

# New Tab uses its own single SearchField. Submit a local browser fixture first,
# then exercise the page omnibox (which is only present once a page is open).
search_url='http://127.0.0.1:8765/search-target.html'
home_search_center="$(find_center "$OUT/home.xml" class "android.widget.EditText")"
read -r home_search_x home_search_y <<< "$home_search_center"
adb shell input tap "$home_search_x" "$home_search_y"
wait_for_address_editor_focus "new-tab-search"
type_text_in_chunks "$search_url"
wait_for_focused_edit_text_exact "$search_url" "new-tab-search-entered"
adb shell input keyevent 66
wait_for_saved_url "search-target.html" "new-tab-search-navigation"
wait_for_ui_text "WEBSITE_CONTENT_RENDERED" "new-tab-page-rendered"
wait_for_ui_text "Address bar" "page-toolbar-after-new-tab-search"
dump_ui "/data/local/tmp/mila-page-toolbar-after-new-tab-search.xml" "$OUT/page-toolbar-after-new-tab-search.xml"
assert_toolbar_safe_area "$OUT/page-toolbar-after-new-tab-search.xml"

# A swipe across the collapsed page omnibox must not focus the EditText or open
# the keyboard. A completed tap enters a focused address-edit mode.
address_center="$(find_center "$OUT/page-toolbar-after-new-tab-search.xml" desc "Address bar")"
read -r address_x address_y <<< "$address_center"
adb shell input swipe "$address_x" "$address_y" "$((address_x + 190))" "$address_y" 420
sleep 0.5
dump_ui "/data/local/tmp/mila-address-after-collapsed-swipe.xml" "$OUT/address-after-collapsed-swipe.xml"
if grep -Fq 'content-desc="Voice input"' "$OUT/address-after-collapsed-swipe.xml"; then
  echo "A swipe across the collapsed omnibox unexpectedly entered address-edit mode."
  exit 1
fi
if ! grep -Fq 'content-desc="Address bar"' "$OUT/address-after-collapsed-swipe.xml"; then
  echo "The omnibox disappeared after a swipe."
  exit 1
fi
tap_clickable_ancestor "$OUT/address-after-collapsed-swipe.xml" desc "Address bar"
wait_for_ui_text "Clear address" "address-edit-mode"
dump_ui "/data/local/tmp/mila-address-edit-mode.xml" "$OUT/address-edit-mode.xml"
assert_omnibox_edit_mode_isolated "$OUT/address-edit-mode.xml"
adb shell screencap -p /sdcard/mila-omnibox-edit.png
adb pull /sdcard/mila-omnibox-edit.png "$OUT/omnibox-edit.png" >/dev/null
capture_gallery "02-omnibox-edit"
for forbidden in 'content-desc="Home"' 'content-desc="Back"' 'content-desc="Reload"' 'content-desc="More tools"'; do
  if grep -Fq "$forbidden" "$OUT/address-edit-mode.xml"; then
    echo "The normal page toolbar must hide navigation actions while editing: $forbidden"
    exit 1
  fi
done
if grep -Eq 'content-desc="Tabs, [0-9]+ open"' "$OUT/address-edit-mode.xml"; then
  echo "The Tabs action is still visible while editing the omnibox."
  exit 1
fi
address_edit_center="$(find_center "$OUT/address-edit-mode.xml" desc "Address bar")"
read -r address_edit_x address_edit_y <<< "$address_edit_center"
adb shell input swipe "$address_edit_x" "$address_edit_y" "$((address_edit_x + 165))" "$address_edit_y" 360
sleep 0.35
dump_ui "/data/local/tmp/mila-address-after-edit-swipe.xml" "$OUT/address-after-edit-swipe.xml"
grep -Fq 'content-desc="Clear address"' "$OUT/address-after-edit-swipe.xml" || {
  echo "A swipe inside the active omnibox collapsed address editing."
  exit 1
}
grep -Fq 'content-desc="Google search engine"' "$OUT/address-after-edit-swipe.xml" || {
  echo "Address editing is missing the search-provider picker."
  exit 1
}
tap_clickable_ancestor "$OUT/address-edit-mode.xml" desc "Google search engine"
wait_for_ui_text "Bing" "address-search-engine-picker"
dump_ui "/data/local/tmp/mila-address-search-engine-picker.xml" "$OUT/address-search-engine-picker.xml"
assert_omnibox_modal_overlay_isolated "$OUT/address-search-engine-picker.xml"
for engine in Google Bing DuckDuckGo Brave; do
  grep -Fq "content-desc=\"$engine search engine\"" "$OUT/address-search-engine-picker.xml" || {
    echo "The search-engine picker is missing the $engine provider mark."
    exit 1
  }
done
adb shell screencap -p /sdcard/mila-search-engine-picker.png
adb pull /sdcard/mila-search-engine-picker.png "$OUT/search-engine-picker.png" >/dev/null
capture_gallery "03-search-engine-picker"
tap_node "$OUT/address-search-engine-picker.xml" text "Bing"
wait_for_ui_text "Clear address" "address-after-search-engine-selection"
dump_ui "/data/local/tmp/mila-address-after-search-engine-selection.xml" "$OUT/address-after-search-engine-selection.xml"
assert_omnibox_edit_mode_isolated "$OUT/address-after-search-engine-selection.xml"
grep -Fq 'content-desc="Bing search engine"' "$OUT/address-after-search-engine-selection.xml" || {
  echo "Selecting Bing closed address editing or failed to update the selected engine mark."
  exit 1
}
grep -Fq 'content-desc="Clear address"' "$OUT/address-after-search-engine-selection.xml" || {
  echo "Selecting a search engine unexpectedly exited address-edit mode."
  exit 1
}
python3 - "$OUT/address-after-search-engine-selection.xml" <<'PY'
import sys, xml.etree.ElementTree as ET
root=ET.parse(sys.argv[1]).getroot()
parents={child: parent for parent in root.iter("node") for child in parent}
editor=next((node for node in root.iter("node")
             if node.attrib.get("class")=="android.widget.EditText"
             and node.attrib.get("focused")=="true"),None)
if editor is None:
    raise SystemExit("The address editor is not focused after selecting Bing.")
holder=parents.get(editor)
address_row=parents.get(holder) if holder is not None else None
if address_row is None:
    raise SystemExit("The focused address editor has no address-row container.")
count=sum(1 for node in address_row.iter("node")
          if node.attrib.get("content-desc")=="Bing search engine")
if count != 1:
    raise SystemExit(f"The address row must show one selected Bing provider mark; found {count}.")
PY
adb shell screencap -p /sdcard/mila-search-engine-bing-selected.png
adb pull /sdcard/mila-search-engine-bing-selected.png "$OUT/search-engine-bing-selected.png" >/dev/null
capture_gallery "04-search-engine-bing"

# Copy is a native long-press EditText action. The editor and isolated toolbar
# must stay in edit mode while text-selection actions are shown and dismissed.
copy_center="$(find_center "$OUT/address-after-search-engine-selection.xml" class "android.widget.EditText")"
read -r copy_x copy_y <<< "$copy_center"
# Give the native IME connection a moment to settle after the provider change.
sleep 1
# Start from the collapsed caret and long-press once. Double-tapping first can
# select a URL word, so a follow-up long-press starts drag-and-drop instead of
# opening Android's native Copy selection menu.
adb shell input tap "$copy_x" "$copy_y"
sleep 0.25
adb shell input swipe "$copy_x" "$copy_y" "$copy_x" "$copy_y" 1500
sleep 0.8
dump_ui "/data/local/tmp/mila-omnibox-copy-menu.xml" "$OUT/omnibox-copy-menu.xml"
# Android draws this contextual toolbar in a system-owned overlay, which is not
# included in the app-only uiautomator tree. Verify its visible Copy label from
# the screenshot, tap that action, then verify the clipboard contains the URL.
adb shell screencap -p /sdcard/mila-omnibox-copy-menu.png
adb pull /sdcard/mila-omnibox-copy-menu.png "$OUT/omnibox-copy-menu.png" >/dev/null
assert_omnibox_modal_overlay_isolated "$OUT/omnibox-copy-menu.xml"
capture_gallery "05-omnibox-copy-menu"
tap_native_copy_action "$OUT/omnibox-copy-menu.png" "$OUT/address-after-search-engine-selection.xml" "omnibox"
sleep 0.3
dump_ui "/data/local/tmp/mila-omnibox-after-copy.xml" "$OUT/omnibox-after-copy.xml"
assert_omnibox_edit_mode_isolated "$OUT/omnibox-after-copy.xml"
grep -Fq 'content-desc="Address bar"' "$OUT/omnibox-after-copy.xml" || {
  echo "Copying the URL closed the omnibox editor."
  exit 1
}
capture_gallery "06-omnibox-after-copy"

# Restore the original provider while the omnibox is still editing, then
# explicitly leave native edit mode with Android Back. The IME may consume
# the first Back to close its keyboard, so verify the normal Tabs toolbar
# before proceeding rather than treating the always-visible Address bar label
# as proof that editing has ended.
tap_clickable_ancestor "$OUT/address-after-search-engine-selection.xml" desc "Bing search engine"
wait_for_ui_text "Google" "address-restore-search-engine"
dump_ui "/data/local/tmp/mila-address-restore-search-engine.xml" "$OUT/address-restore-search-engine.xml"
tap_node "$OUT/address-restore-search-engine.xml" text "Google"
wait_for_ui_text "Address bar" "address-restored-default-engine"
dump_ui "/data/local/tmp/mila-address-restored-default-engine.xml" "$OUT/address-restored-default-engine.xml"
grep -Fq 'content-desc="Google search engine"' "$OUT/address-restored-default-engine.xml" || {
  echo "The address toolbar could not restore its original default Google search provider."
  exit 1
}
address_edit_closed=false
for attempt in $(seq 1 3); do
  dump_ui "/data/local/tmp/mila-address-editor-closed.xml" "$OUT/address-editor-closed.xml"
  if grep -Eq 'content-desc="Tabs, [0-9]+ open"' "$OUT/address-editor-closed.xml" &&
     python3 - "$OUT/address-editor-closed.xml" <<'PY'
import sys, xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot()
focused = [
    node.attrib.get("text", "")
    for node in root.iter("node")
    if node.attrib.get("class") == "android.widget.EditText"
    and node.attrib.get("focused") == "true"
]
raise SystemExit(1 if focused else 0)
PY
  then
    address_edit_closed=true
    break
  fi
  adb shell input keyevent 4
  sleep 0.5
done
if [[ "$address_edit_closed" != true ]]; then
  echo "Android Back did not close the omnibox editor and restore the normal Tabs toolbar."
  cat "$OUT/address-editor-closed.xml"
  exit 1
fi
grep -Fq 'content-desc="Profiles"' "$OUT/home.xml" || {
  echo "The New Tab page is missing its profile shortcut."
  exit 1
}
echo "[3/10] Verify Profiles manager, visible profile actions, search and 20 glyphs"
open_profile_menu "browser-tools-sheet"
grep -Fq 'text="Profiles"' "$OUT/browser-tools-sheet-profile-menu.xml"
for action in "Edit profile" "Add profile" "Delete profile" "More tools"; do
  grep -Fq "content-desc=\"$action\"" "$OUT/browser-tools-sheet-profile-menu.xml" || {
    echo "The Profiles manager is missing its visible $action icon."
    exit 1
  }
done
grep -Fq 'content-desc="Search tabs"' "$OUT/browser-tools-sheet-profile-menu.xml"
if grep -Fq 'text="Search tabs"' "$OUT/browser-tools-sheet-profile-menu.xml"; then
  echo "Tabs search field is visible before the magnifier is tapped."
  exit 1
fi
grep -q 'Personal' "$OUT/browser-tools-sheet-profile-menu.xml"
grep -Eq 'text="(Current|CURRENT)"' "$OUT/browser-tools-sheet-profile-menu.xml" || {
  echo "The active tab is missing its compact Current indicator in the Profiles tab grid."
  exit 1
}
grep -Fq 'content-desc="New tab"' "$OUT/browser-tools-sheet-profile-menu.xml" || {
  echo "The Tabs grid is missing its icon-only New tab action."
  exit 1
}
if grep -Fq 'Search with Mila Browse' "$OUT/browser-tools-sheet-profile-menu.xml"; then
  echo "A tab preview is drawing a fake miniature New Tab search field."
  exit 1
fi
tap_node "$OUT/browser-tools-sheet-profile-menu.xml" desc "Search tabs"
wait_for_ui_text "Search tabs" "tabs-search-expanded"
dump_ui "/data/local/tmp/mila-tabs-search-expanded.xml" "$OUT/tabs-search-expanded.xml"
grep -Fq 'text="Search tabs"' "$OUT/tabs-search-expanded.xml" || {
  echo "Tapping the Tabs magnifier did not reveal its search field."
  exit 1
}
tap_node "$OUT/tabs-search-expanded.xml" desc "Close tab search"
sleep 0.4
dump_ui "/data/local/tmp/mila-tabs-search-collapsed.xml" "$OUT/tabs-search-collapsed.xml"
if grep -Fq 'text="Search tabs"' "$OUT/tabs-search-collapsed.xml"; then
  echo "Closing Tabs search left the search field permanently visible."
  exit 1
fi

# Profile management lives under the Tabs sheet's Tab actions menu.
# Open that menu before selecting Edit profile; the option is not a standalone
# control in the collapsed Profiles grid.
tap_node "$OUT/tabs-search-collapsed.xml" desc "Tab actions"
wait_for_ui_text "Edit profile" "tabs-profile-actions-menu"
dump_ui "/data/local/tmp/mila-tabs-profile-actions-menu.xml" "$OUT/tabs-profile-actions-menu.xml"
for action in "Edit profile" "Add profile" "Delete profile" "More tools"; do
  grep -Fq "text=\"$action\"" "$OUT/tabs-profile-actions-menu.xml" || {
    echo "The Tabs actions menu is missing $action."
    exit 1
  }
done
tap_node "$OUT/tabs-profile-actions-menu.xml" text "Edit profile"
wait_for_ui_text "Expand profile icons" "profile-icons-collapsed"
dump_ui "/data/local/tmp/mila-profile-icons-collapsed.xml" "$OUT/profile-icons-collapsed.xml"
tap_node "$OUT/profile-icons-collapsed.xml" desc "Expand profile icons"
wait_for_ui_text "person profile icon" "profile-icon-grid"
dump_ui "/data/local/tmp/mila-profile-icons-expanded.xml" "$OUT/profile-icons-expanded.xml"
for glyph in person work school shopping travel media code secure games reading fitness food pets photos business science world favorite car home; do
  grep -Fq "content-desc=\"$glyph profile icon\"" "$OUT/profile-icons-expanded.xml" || {
    echo "The expandable profile picker is missing the $glyph glyph."
    exit 1
  }
done
tap_node "$OUT/profile-icons-expanded.xml" desc "Cancel profile editing"
wait_for_ui_text "Profiles" "tabs-after-profile-editor-cancel"
dump_ui "/data/local/tmp/mila-tabs-after-profile-editor.xml" "$OUT/tabs-after-profile-editor.xml"
python3 - "$OUT/tabs-after-profile-editor.xml" <<'PY'
import sys, re, xml.etree.ElementTree as ET
hierarchy=ET.parse(sys.argv[1]).getroot()
root_node=next(iter(hierarchy.findall("node")),None)
root_bounds=list(map(int,re.findall(r"-?\d+",root_node.attrib.get("bounds","") if root_node is not None else "")))
tab_actions=next((n for n in hierarchy.iter("node") if n.attrib.get("content-desc")=="Tab actions"),None)
scrim=next((n for n in hierarchy.iter("node") if n.attrib.get("content-desc")=="Close sheet"),None)
if len(root_bounds)!=4 or tab_actions is None or scrim is None:
    raise SystemExit("The popup Tabs manager or its Tab actions control was not found.")
bounds=list(map(int,re.findall(r"-?\d+",tab_actions.attrib.get("bounds",""))))
scrim_bounds=list(map(int,re.findall(r"-?\d+",scrim.attrib.get("bounds",""))))
if len(bounds)!=4 or len(scrim_bounds)!=4:
    raise SystemExit("Could not measure the bottom popup bounds.")
root_height=root_bounds[3]-root_bounds[1]
popup_height=root_bounds[3]-scrim_bounds[3]
if root_height <= 0 or popup_height <= 0 or popup_height > root_height * 0.68:
    raise SystemExit(f"Tabs manager must remain a compact bottom popup: root={root_bounds}, popup={scrim_bounds}.")
if bounds[1] < scrim_bounds[3]:
    raise SystemExit(f"Tabs manager Tab actions control escaped the popup bounds: actions={bounds}, popup={scrim_bounds}.")
print(f"Compact Tabs/profile bottom popup verified: root={root_bounds}, popup height={popup_height}px.")
PY
adb shell screencap -p /sdcard/mila-browser-tools-sheet.png
adb pull /sdcard/mila-browser-tools-sheet.png "$OUT/browser-tools-sheet.png" >/dev/null
assert_not_black_screen "$OUT/browser-tools-sheet.png" "Profiles and tabs sheet"
# More tools is an item in the Tab actions dropdown, not a standalone control.
tap_node "$OUT/tabs-after-profile-editor.xml" desc "Tab actions"
wait_for_ui_text "More tools" "tabs-more-tools-menu"
dump_ui "/data/local/tmp/mila-tabs-more-tools-menu.xml" "$OUT/tabs-more-tools-menu.xml"
tap_node "$OUT/tabs-more-tools-menu.xml" text "More tools"
# A hosted Pixel emulator can raise a transient Pixel Launcher ANR dialog
# between the hierarchy capture and the tap. dump_ui dismisses that system
# overlay and returns a fresh app hierarchy. If the Tools transition did not
# happen, re-tap the still-visible More tools control instead of waiting for
# a transition whose original touch may have been consumed by the overlay.
tools_opened=false
for attempt in $(seq 1 12); do
  sleep 1
  dump_ui "/data/local/tmp/mila-browser-tools-actions.xml" "$OUT/browser-tools-actions.xml"
  if grep -Fq 'content-desc="Back to tabs"' "$OUT/browser-tools-actions.xml"; then
    tools_opened=true
    break
  fi
  if grep -Fq 'content-desc="More tools"' "$OUT/browser-tools-actions.xml"; then
    tap_node "$OUT/browser-tools-actions.xml" desc "More tools"
  fi
done
if [[ "$tools_opened" != true ]]; then
  timeout -k 2 10 adb logcat -d -t 12000 > "$OUT/logcat-more-tools-open-failed.txt" 2>&1 || true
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
tools_sheet_returned=false
for attempt in $(seq 1 3); do
  adb shell input swipe "$((display_width / 2))" "$tools_handle_y" "$((display_width / 2))" "$((display_height * 88 / 100))" 650
  sleep 0.5
  dump_ui "/data/local/tmp/mila-tools-swipe-dismissed.xml" "$OUT/tools-swipe-attempt-$attempt.xml"
  if grep -Fq 'text="Profiles"' "$OUT/tools-swipe-attempt-$attempt.xml"; then
    cp "$OUT/tools-swipe-attempt-$attempt.xml" "$OUT/tools-swipe-dismissed.xml"
    tools_sheet_returned=true
    break
  fi
done
if [[ "$tools_sheet_returned" != true ]]; then
  echo "Tools sheet drag did not dismiss on this API; trying its accessible scrim-close action."
  last_tools_hierarchy="$OUT/tools-swipe-attempt-3.xml"
  if grep -Fq 'content-desc="Close sheet"' "$last_tools_hierarchy"; then
    tap_node "$last_tools_hierarchy" desc "Close sheet"
    sleep 1
    dump_ui "/data/local/tmp/mila-tools-scrim-dismissed.xml" "$OUT/tools-swipe-dismissed.xml"
    if grep -Fq 'text="Profiles"' "$OUT/tools-swipe-dismissed.xml"; then
      tools_sheet_returned=true
      echo "Tools sheet returned to Profiles through the accessible scrim-close action."
    fi
  fi
fi
if [[ "$tools_sheet_returned" != true ]]; then
  echo "Tools sheet could not be dismissed back to the Tabs manager by drag or accessible close action."
  cat "$OUT/tools-swipe-attempt-3.xml"
  exit 1
fi
grep -Fq 'Personal' "$OUT/tools-swipe-dismissed.xml"
grep -Fq 'content-desc="Tab actions"' "$OUT/tools-swipe-dismissed.xml"
tap_node "$OUT/tools-swipe-dismissed.xml" desc "Tab actions"
wait_for_ui_text "More tools" "tabs-more-tools-menu-reopened"
dump_ui "/data/local/tmp/mila-tabs-more-tools-menu-reopened.xml" "$OUT/tabs-more-tools-menu-reopened.xml"
tap_node "$OUT/tabs-more-tools-menu-reopened.xml" text "More tools"
tools_reopened=false
for attempt in $(seq 1 12); do
  sleep 1
  dump_ui "/data/local/tmp/mila-browser-tools-actions-reopened.xml" "$OUT/browser-tools-actions.xml"
  if grep -Fq 'content-desc="Back to tabs"' "$OUT/browser-tools-actions.xml"; then
    tools_reopened=true
    break
  fi
done
if [[ "$tools_reopened" != true ]]; then
  echo "Tools grid did not reopen after swipe-dismiss returned to Profiles."
  exit 1
fi

# This is This Profile -> More Tools, not the browser-wide overflow.
# It must contain exactly the five profile-scoped pills and one shared guide button.
for profile_pill in "Sites" "Scripts" "Privacy" "Saved" "History"; do
  grep -Fq "content-desc=\"Expand $profile_pill\"" "$OUT/browser-tools-actions.xml" || {
    echo "Profile More Tools is missing the accessible $profile_pill category tile."
    exit 1
  }
  grep -Fq "text=\"$profile_pill\"" "$OUT/browser-tools-actions.xml" || {
    echo "Profile More Tools is missing the visible $profile_pill label."
    exit 1
  }
done
adb shell screencap -p /sdcard/mila-profile-tools-categories.png
adb pull /sdcard/mila-profile-tools-categories.png "$OUT/profile-tools-categories.png" >/dev/null
capture_gallery "03-more-tools"
guide_count="$(grep -o 'content-desc="Guide for ' "$OUT/browser-tools-actions.xml" | wc -l | tr -d ' ')"
[[ "$guide_count" == "1" ]] || {
  echo "Profile More Tools should expose exactly one contextual guide button; found $guide_count."
  exit 1
}
grep -Fq 'content-desc="Guide for profile tools"' "$OUT/browser-tools-actions.xml" || {
  echo "The collapsed More Tools state does not expose its single guide affordance."
  exit 1
}
grep -Fq 'content-desc="Expand Sites"' "$OUT/browser-tools-actions.xml" || {
  echo "Sites pill is missing its downward expand chevron."
  exit 1
}
tap_node "$OUT/browser-tools-actions.xml" desc "Expand Sites"
sleep 0.35
dump_ui "/data/local/tmp/mila-profile-tools-sites-expanded.xml" "$OUT/profile-tools-sites-expanded.xml"
grep -Fq 'content-desc="Collapse Sites"' "$OUT/profile-tools-sites-expanded.xml" || {
  echo "Sites pill did not switch to its upward collapse chevron."
  exit 1
}
grep -Fq 'content-desc="Site info"' "$OUT/profile-tools-sites-expanded.xml" || {
  echo "Sites content did not expand inline below its category tile."
  exit 1
}
adb shell screencap -p /sdcard/mila-profile-tools-sites.png
adb pull /sdcard/mila-profile-tools-sites.png "$OUT/profile-tools-sites.png" >/dev/null
capture_gallery "04-tools-sites"
grep -Fq 'content-desc="Guide for Sites"' "$OUT/profile-tools-sites-expanded.xml" || {
  echo "The one help action did not follow the expanded Sites pill."
  exit 1
}
tap_node "$OUT/profile-tools-sites-expanded.xml" desc "Guide for Sites"
sleep 0.4
dump_ui "/data/local/tmp/mila-profile-tools-guide.xml" "$OUT/profile-tools-guide.xml"
grep -Fq "Open details for the current website" "$OUT/profile-tools-guide.xml" || {
  echo "The single profile-tools guide did not explain the selected Sites category."
  cat "$OUT/profile-tools-guide.xml"
  exit 1
}
tap_node "$OUT/profile-tools-guide.xml" desc "Close guide"
# The category guide expands inside the More Tools sheet; dismiss it in place
# and capture fresh bounds before selecting the next category.
sleep 0.4
dump_ui "/data/local/tmp/mila-profile-tools-after-guide.xml" "$OUT/profile-tools-after-guide.xml"
grep -Fq 'content-desc="Guide for Sites"' "$OUT/profile-tools-after-guide.xml" || {
  echo "The profile-tools sheet did not return to the Sites category after dismissing its guide."
  cat "$OUT/profile-tools-after-guide.xml"
  exit 1
}
tap_node "$OUT/profile-tools-after-guide.xml" desc "Collapse Sites"
sleep 0.35
dump_ui "/data/local/tmp/mila-profile-tools-sites-collapsed.xml" "$OUT/profile-tools-sites-collapsed.xml"
grep -Fq 'content-desc="Expand Sites"' "$OUT/profile-tools-sites-collapsed.xml" || {
  echo "Sites did not collapse in the same More Tools surface."
  exit 1
}
tap_node "$OUT/profile-tools-sites-collapsed.xml" desc "Expand Scripts"
# Verify the state transition using fresh accessibility snapshots, not a fixed
# delay or stale bounds. This also accounts for API-level Compose frame timing.
scripts_category_selected=false
for attempt in $(seq 1 8); do
  sleep 0.35
  dump_ui "/data/local/tmp/mila-profile-tools-scripts-selected.xml" "$OUT/profile-tools-scripts-selected.xml"
  if grep -Fq 'content-desc="Guide for Scripts"' "$OUT/profile-tools-scripts-selected.xml"; then
    scripts_category_selected=true
    break
  fi
done
if [[ "$scripts_category_selected" != true ]]; then
  echo "The single More Tools guide did not follow the selected Scripts category after tapping its fresh, visible chip bounds."
  cat "$OUT/profile-tools-scripts-selected.xml"
  exit 1
fi
grep -Fq 'content-desc="Collapse Scripts"' "$OUT/profile-tools-scripts-selected.xml" || {
  echo "Scripts pill did not show its upward collapse chevron."
  exit 1
}
grep -Fq 'content-desc="User scripts"' "$OUT/profile-tools-scripts-selected.xml" || {
  echo "Scripts category did not expose its user-script action."
  exit 1
}
adb shell screencap -p /sdcard/mila-profile-tools-scripts.png
adb pull /sdcard/mila-profile-tools-scripts.png "$OUT/profile-tools-scripts.png" >/dev/null
capture_gallery "05-tools-scripts"
guide_count="$(grep -o 'content-desc="Guide for ' "$OUT/profile-tools-scripts-selected.xml" | wc -l | tr -d ' ')"
[[ "$guide_count" == "1" ]] || {
  echo "More Tools must keep one guide button after changing categories."
  exit 1
}

# Exercise the remaining inline categories, checking their upward arrows and
# action names on the same More Tools surface. No category-pill tap may navigate.
profile_tools_xml="$OUT/profile-tools-scripts-selected.xml"
for category in Privacy Saved History; do
  case "$category" in
    Privacy) expected_actions=("Site permissions") ;;
    Saved) expected_actions=("Bookmarks" "Reading list" "Save page") ;;
    History) expected_actions=("History" "Downloads") ;;
  esac
  category_slug="$(printf '%s' "$category" | tr '[:upper:]' '[:lower:]')"
  category_xml="$OUT/profile-tools-$category_slug-expanded.xml"
  tap_node "$profile_tools_xml" desc "Expand $category"
  category_expanded=false
  for attempt in $(seq 1 8); do
    sleep 0.35
    dump_ui "/data/local/tmp/mila-profile-tools-$category_slug-expanded.xml" "$category_xml"
    if grep -Fq "content-desc=\"Collapse $category\"" "$category_xml" &&
       grep -Fq "content-desc=\"Guide for $category\"" "$category_xml"; then
      category_expanded=true
      break
    fi
  done
  if [[ "$category_expanded" != true ]]; then
    echo "$category pill did not expand inline with its selected state and category guide."
    cat "$category_xml"
    exit 1
  fi
  adb shell screencap -p "/sdcard/mila-profile-tools-$category_slug.png"
  adb pull "/sdcard/mila-profile-tools-$category_slug.png" "$OUT/profile-tools-$category_slug.png" >/dev/null
  case "$category" in
    Privacy) capture_gallery "06-tools-privacy" ;;
    Saved) capture_gallery "07-tools-saved" ;;
    History) capture_gallery "08-tools-history" ;;
  esac
  for action in "${expected_actions[@]}"; do
    grep -Fq "content-desc=\"$action\"" "$category_xml" || {
      echo "$category did not expose its inline $action action."
      cat "$category_xml"
      exit 1
    }
  done
  profile_tools_xml="$category_xml"
done
tap_node "$profile_tools_xml" desc "Collapse History"
sleep 0.35
dump_ui "/data/local/tmp/mila-profile-tools-all-collapsed.xml" "$OUT/browser-tools-actions.xml"
for category in Sites Scripts Privacy Saved History; do
  grep -Fq "content-desc=\"Expand $category\"" "$OUT/browser-tools-actions.xml" || {
    echo "$category did not return to its collapsed downward-chevron state."
    exit 1
  }
done
for forbidden in "Back" "Forward" "Home" "New tab" "Settings" "Customizations"; do
  if grep -Fq "text=\"$forbidden\"" "$OUT/browser-tools-actions.xml"; then
    echo "Profile More Tools incorrectly contains browser/global action: $forbidden"
    exit 1
  fi
done
# The profile-specific More Tools panel is nested inside the compact Profiles/Tabs
# popup. Dismissing it returns to the popup; Android Back then closes the popup.
dump_ui "/data/local/tmp/mila-after-profile-tools.xml" "$OUT/after-profile-tools.xml"
tap_node "$OUT/after-profile-tools.xml" desc "Close sheet"
wait_for_ui_text "Profiles" "browser-after-profile-tools-tabs"
dump_ui "/data/local/tmp/mila-after-profile-tools-tabs.xml" "$OUT/after-profile-tools-tabs.xml"
press_system_back
wait_for_ui_text "Address bar" "browser-after-profile-tools"
 
# Settings is in the lower Application group of the scrollable Tools sheet.
# Open More Tools at its default top position, scroll to Application, and tap
# the freshly captured Settings node rather than a stale off-screen hierarchy.
open_more_menu "settings-split"
settings_menu_xml="$OUT/settings-split-more.xml"
settings_entry_visible=false
for attempt in $(seq 1 8); do
  if grep -Fq 'content-desc="Settings"' "$settings_menu_xml"; then
    settings_entry_visible=true
    break
  fi
  adb shell input swipe "$((display_width / 2))" "$((display_height * 4 / 5))" "$((display_width / 2))" "$((display_height / 4))" 450
  sleep 1
  dump_ui "/data/local/tmp/mila-settings-split-visible.xml" "$OUT/settings-split-visible.xml"
  settings_menu_xml="$OUT/settings-split-visible.xml"
done
if [[ "$settings_entry_visible" != true ]]; then
  echo "Settings action is not reachable in the Application section of Tools."
  exit 1
fi
tap_node "$settings_menu_xml" desc "Settings"
wait_for_ui_text "Search &amp; home" "settings-screen"
dump_ui "/data/local/tmp/mila-settings-screen.xml" "$OUT/settings-screen.xml"
adb shell screencap -p /sdcard/mila-settings-screen.png
adb pull /sdcard/mila-settings-screen.png "$OUT/settings-screen.png" >/dev/null
grep -Fq 'text="Settings"' "$OUT/settings-screen.xml"
for category in "Appearance" "Search &amp; home" "Privacy &amp; security" "Website behavior" "Performance" "About"; do
  grep -Fq "$category" "$OUT/settings-screen.xml" || {
    echo "Settings landing page is missing category: $category"
    exit 1
  }
done
if grep -Eq 'Search engine|Safe Browsing|Pop-up windows' "$OUT/settings-screen.xml"; then
  echo "Settings landing page should show categories, not every control at once."
  exit 1
fi
tap_node "$OUT/settings-screen.xml" text "Search & home"
wait_for_ui_text "Search engine" "settings-search-expanded-inline"
dump_ui "/data/local/tmp/mila-settings-search.xml" "$OUT/settings-search.xml"
adb shell screencap -p /sdcard/mila-settings-search.png
adb pull /sdcard/mila-settings-search.png "$OUT/settings-search.png" >/dev/null
capture_gallery "17-settings-search-home"
grep -Fq 'text="Settings"' "$OUT/settings-search.xml"
grep -Fq 'content-desc="Collapse Search & home"' "$OUT/settings-search.xml" || {
  echo "Search & home did not show its expanded disclosure state."
  exit 1
}
grep -Fq 'text="Privacy &amp; security"' "$OUT/settings-search.xml" || {
  echo "Expanding Search & home navigated away instead of keeping sibling categories visible."
  exit 1
}
tap_node "$OUT/settings-search.xml" text "Search & home"
wait_for_ui_text "Privacy &amp; security" "settings-root-after-search"
dump_ui "/data/local/tmp/mila-settings-after-search.xml" "$OUT/settings-root-after-search.xml"
tap_node "$OUT/settings-root-after-search.xml" text "Privacy & security"
wait_for_ui_text "Safe Browsing" "settings-privacy-expanded-inline"
dump_ui "/data/local/tmp/mila-settings-privacy.xml" "$OUT/settings-privacy.xml"
adb shell screencap -p /sdcard/mila-settings-privacy.png
adb pull /sdcard/mila-settings-privacy.png "$OUT/settings-privacy.png" >/dev/null
capture_gallery "18-settings-privacy"
grep -Fq 'text="Settings"' "$OUT/settings-privacy.xml"
grep -Fq 'content-desc="Collapse Privacy & security"' "$OUT/settings-privacy.xml" || {
  echo "Privacy & security did not show its expanded disclosure state."
  exit 1
}
grep -Fq 'Third-party cookies' "$OUT/settings-privacy.xml"
grep -Fq 'Site permissions' "$OUT/settings-privacy.xml"
tap_node "$OUT/settings-privacy.xml" text "Site permissions"
wait_for_ui_text "Saved for Personal" "settings-site-permissions-inline"
dump_ui "/data/local/tmp/mila-settings-site-permissions.xml" "$OUT/settings-site-permissions.xml"
grep -Fq 'Saved for Personal' "$OUT/settings-site-permissions.xml" || {
  echo "Inline site permission management does not identify the active profile."
  exit 1
}
tap_node "$OUT/settings-site-permissions.xml" text "Site permissions"
sleep 0.3
dump_ui "/data/local/tmp/mila-settings-privacy-collapsed-permissions.xml" "$OUT/settings-privacy.xml"
tap_node "$OUT/settings-privacy.xml" text "Privacy & security"
sleep 0.3
dump_ui "/data/local/tmp/mila-settings-root-after-privacy.xml" "$OUT/settings-screen.xml"
grep -Fq 'text="Search &amp; home"' "$OUT/settings-screen.xml"
grep -Fq 'text="Website behavior"' "$OUT/settings-screen.xml"
press_system_back
wait_for_ui_text "Mila Browse" "home-after-settings"

# The three-dot menu is independent: system Back and its close button both
# return directly to the browser, never through the Profiles sheet.
open_more_menu "toolbar-overflow-back-navigation"
grep -Fq 'content-desc="Close more tools"' "$OUT/toolbar-overflow-back-navigation-more.xml"
if grep -Fq 'content-desc="Back to tabs"' "$OUT/toolbar-overflow-back-navigation-more.xml"; then
  echo "Independent toolbar overflow incorrectly points back to Profiles."
  exit 1
fi
press_system_back
wait_for_ui_text "Mila Browse" "home-after-browser-tools-back"
dump_ui "/data/local/tmp/mila-toolbar-overflow-back-return.xml" "$OUT/toolbar-overflow-back-return.xml"
if grep -Eq 'text="Profiles"|content-desc="Edit profile"' "$OUT/toolbar-overflow-back-return.xml"; then
  echo "System Back from the toolbar overflow incorrectly opened Profiles."
  exit 1
fi
open_more_menu "toolbar-overflow-close-button"
tap_node "$OUT/toolbar-overflow-close-button-more.xml" desc "Close more tools"
wait_for_ui_text "Mila Browse" "home-after-browser-tools-close"
dump_ui "/data/local/tmp/mila-toolbar-overflow-close-return.xml" "$OUT/toolbar-overflow-close-return.xml"
if grep -Eq 'text="Profiles"|content-desc="Edit profile"' "$OUT/toolbar-overflow-close-return.xml"; then
  echo "Close more tools returned to Profiles instead of the browser."
  exit 1
fi

echo "[4/10] Verify search submission and persisted page navigation"
search_url='http://127.0.0.1:8765/search-target.html'
# The overflow flow can change the address bar's editor width (provider, voice and
# Go actions appear only in edit mode). Never tap coordinates from the older
# pre-menu Home snapshot; use the currently rendered native EditText bounds.
dump_ui "/data/local/tmp/mila-home-before-search.xml" "$OUT/home-before-search.xml"
center="$(find_center "$OUT/home-before-search.xml" class "android.widget.EditText")"
read -r sx sy <<< "$center"
adb shell input tap "$sx" "$sy"
wait_for_address_editor_focus "search"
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
# The live tab counter includes the open-tab count in its accessible name,
# e.g. "Tabs, 1 open". Match that stable prefix, not the obsolete exact label
# "Tabs" that was used before the count became part of the control name.
if ! grep -Eq 'content-desc="Tabs, [0-9]+ open"' "$OUT/title-toolbar.xml"; then
  echo "Rebuilt reference toolbar is missing its live Tabs counter."
  exit 1
fi
for control in "More tools" "Address bar"; do
  if ! grep -Fq "content-desc=\"$control\"" "$OUT/title-toolbar.xml"; then
    echo "Rebuilt reference toolbar is missing its $control control."
    exit 1
  fi
done
open_more_menu "navigation-overflow"
# Navigation and This profile begin at the top of the overflow list. Application
# is below the fold on the hosted Pixel viewport, so scroll the actual inner list
# before asserting the Application group and its child actions.
# The standalone Back toolbar button is an optional Appearance setting.
# Its menu command remains present (disabled when there is no page history), so
# hiding the toolbar icon never removes browser navigation from More Tools.
for control in "Back" "Forward" "Home" "Tabs and profiles" "NAVIGATION" "THIS PROFILE"; do
  if ! grep -Eq "(content-desc|text)=\"$control\"" "$OUT/navigation-overflow-more.xml"; then
    echo "Toolbar overflow is missing the accessible $control action or section."
    exit 1
  fi
done
navigation_application_xml="$OUT/navigation-overflow-more.xml"
application_visible=false
for attempt in $(seq 1 6); do
  if grep -Fq "APPLICATION" "$navigation_application_xml" &&
     grep -Fq 'content-desc="Downloads"' "$navigation_application_xml" &&
     grep -Fq 'content-desc="Reader mode"' "$navigation_application_xml" &&
     grep -Fq 'content-desc="Settings"' "$navigation_application_xml"; then
    application_visible=true
    break
  fi
  adb shell input swipe "$((display_width / 2))" "$((display_height * 4 / 5))" "$((display_width / 2))" "$((display_height / 3))" 450
  sleep 0.6
  visible_xml="$OUT/navigation-overflow-application-visible-$attempt.xml"
  dump_ui "/data/local/tmp/mila-navigation-overflow-application-visible.xml" "$visible_xml"
  navigation_application_xml="$visible_xml"
done
if [[ "$application_visible" != true ]]; then
  echo "Toolbar overflow did not expose the Application group with Downloads, Reader mode and Settings after scrolling."
  exit 1
fi

# The independent toolbar overflow closes in one step and never exposes Profiles.
press_system_back
wait_for_ui_text "Mila Browser Render Check" "navigation-overflow-returned-to-browser"
dump_ui "/data/local/tmp/mila-navigation-overflow-returned.xml" "$OUT/navigation-overflow-returned.xml"
if grep -Eq 'text="Profiles"|content-desc="Edit profile"' "$OUT/navigation-overflow-returned.xml"; then
  echo "The independent three-dot menu created an unexpected Profiles step."
  exit 1
fi

echo "Verify current-page bookmarking uses the active profile store"
open_more_menu "bookmark-current-page"
tap_node "$OUT/bookmark-current-page-more.xml" desc "Bookmark page"
wait_for_bookmark "http://127.0.0.1:8765/search-target.html" "current-page-bookmark"

echo "Verify bookmark editing, sorting and folder management UI"
open_more_menu "bookmark-manager"
bookmark_menu_xml="$OUT/bookmark-manager-more.xml"
ensure_menu_item_reachable "$bookmark_menu_xml" "Bookmarks" "/sdcard/mila-bookmark-manager-scroll.xml"
tap_node "$bookmark_menu_xml" desc "Bookmarks"
wait_for_ui_text "A–Z" "bookmark-manager-screen"
dump_ui "/data/local/tmp/mila-bookmark-manager.xml" "$OUT/bookmark-manager.xml"
grep -Fq 'text="Recent"' "$OUT/bookmark-manager.xml"
grep -Fq 'text="A–Z"' "$OUT/bookmark-manager.xml"
grep -Fq 'content-desc="Bookmark actions"' "$OUT/bookmark-manager.xml"
tap_node "$OUT/bookmark-manager.xml" text "A–Z"
dump_ui "/data/local/tmp/mila-bookmarks-sorted.xml" "$OUT/bookmarks-sorted.xml"
tap_node "$OUT/bookmarks-sorted.xml" desc "Bookmark actions"
wait_for_ui_text "Edit" "bookmark-edit-menu"
dump_ui "/data/local/tmp/mila-bookmark-edit-menu.xml" "$OUT/bookmark-edit-menu.xml"
tap_node "$OUT/bookmark-edit-menu.xml" text "Edit"
wait_for_ui_text "Edit bookmark" "bookmark-edit-dialog"
dump_ui "/data/local/tmp/mila-bookmark-edit-dialog.xml" "$OUT/bookmark-edit-dialog.xml"
grep -Fq 'text="Web address"' "$OUT/bookmark-edit-dialog.xml"
tap_node "$OUT/bookmark-edit-dialog.xml" text "Cancel"
wait_for_ui_text "A–Z" "bookmark-manager-after-edit"
press_system_back
wait_for_ui_text "Address bar" "bookmark-manager-returned"

echo "Verify SPA pushState and replaceState URLs persist without reloading the page"
dump_ui "/sdcard/mila-spa-history-ready.xml" "$OUT/spa-history-ready.xml"
# More Tools overlays can leave WebView 91 with a collapsed accessibility
# tree. Use the first known-good page hierarchy captured before opening overlays
# (title-toolbar.xml), then keep the original DOM hit targets for both SPA actions.
spa_target_xml="$OUT/spa-history-ready.xml"
replace_spa_center="$(find_center "$spa_target_xml" text "Replace SPA route" 2>/dev/null || true)"
push_spa_center="$(find_center "$spa_target_xml" text "Push SPA route" 2>/dev/null || true)"
if [[ -z "$replace_spa_center" || -z "$push_spa_center" ]]; then
  spa_target_xml="$OUT/title-toolbar.xml"
  replace_spa_center="$(find_center "$spa_target_xml" text "Replace SPA route" 2>/dev/null || true)"
  push_spa_center="$(find_center "$spa_target_xml" text "Push SPA route" 2>/dev/null || true)"
fi
if [[ -z "$replace_spa_center" || -z "$push_spa_center" ]]; then
  # Some WebView providers collapse the DOM accessibility subtree when the
  # Profiles/Tools overlay is closed. The local fixture has fixed CSS layout;
  # use its stable button locations as a fallback and still verify the exact
  # resulting URL persisted in the profile after each tap.
  echo "WebView DOM nodes are unavailable; using the local SPA fixture's verified button positions."
  push_spa_center=""
  replace_spa_center=""
  push_x=$((display_width * 261 / 1000))
  push_y=$((display_height * 358 / 1000))
  replace_spa_x=$((display_width * 552 / 1000))
  replace_spa_y=$((display_height * 358 / 1000))
else
  read -r replace_spa_x replace_spa_y <<< "$replace_spa_center"
  read -r push_x push_y <<< "$push_spa_center"
fi
if grep -Fq 'text="Push SPA route"' "$OUT/spa-history-ready.xml"; then
  tap_node "$OUT/spa-history-ready.xml" text "Push SPA route"
else
  echo "WebView accessibility children are collapsed; using the local SPA fixture button coordinates."
  adb shell input tap "$push_x" "$push_y"
fi
wait_for_saved_url "spa-route-from-pushstate" "spa-pushstate-persisted"
dump_ui "/sdcard/mila-spa-replace-ready.xml" "$OUT/spa-replace-ready.xml"
if grep -Fq 'text="Replace SPA route"' "$OUT/spa-replace-ready.xml"; then
  tap_node "$OUT/spa-replace-ready.xml" text "Replace SPA route"
else
  echo "WebView 91 hid the DOM accessibility subtree after pushState; using the saved Replace SPA target."
  adb shell input tap "$replace_spa_x" "$replace_spa_y"
fi
wait_for_saved_url "spa-route-from-replacestate" "spa-replacestate-persisted"

# DOM accessibility may become visible before Chromium has committed a frame
# to the Android surface. Wait for the app visual-state callback before taking
# passive screenshots. Keep this independent of text-entry interaction so
# WebView/Compose rendering is verified on its own.
visual_state_ready=false
for attempt in $(seq 1 20); do
  timeout -k 2 10 adb logcat -d -s MilaBrowseWebView:D > "$OUT/webview-render.log" 2>&1 || true
  if grep -Fq "VISUAL_STATE_READY" "$OUT/webview-render.log"; then
    visual_state_ready=true
    echo "WebView visual-state callback confirmed after ${attempt}s."
    break
  fi
  sleep 1
done

adb shell dumpsys webviewupdate > "$OUT/webview-provider.txt" 2>&1 || true
adb shell dumpsys gfxinfo com.milagro.browser framestats > "$OUT/search-page-framestats.txt" 2>&1 || true
if [[ "$visual_state_ready" != true ]]; then
  echo "WebView visual-state callback was not received after 20 seconds."
  timeout -k 2 10 adb logcat -d -t 12000 > "$OUT/logcat-before-render-timeout.txt" 2>&1 || true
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
  timeout -k 2 10 adb logcat -d -t 12000 > "$OUT/logcat-before-render-failure.txt" 2>&1 || true
  exit 1
fi

# Verify a real browser history round trip: document navigation, Back to the SPA
# replaceState URL, then Forward to the document. Presence of menu items alone is
# not sufficient to accept the navigation implementation.
dump_ui "/data/local/tmp/mila-history-link-ready.xml" "$OUT/history-link-ready.xml"
if grep -Fq 'text="Open navigation test target"' "$OUT/history-link-ready.xml"; then
  tap_node "$OUT/history-link-ready.xml" text "Open navigation test target"
else
  # On Android 12, WebView 91 can leave a visually rendered DOM link out of
  # the accessibility tree after same-document History API changes. The
  # fixture is responsive and places this link near 31% width / 40% height.
  echo "History link is visible but missing from the API 31 WebView accessibility tree; using its fixture-relative screen target."
  adb shell input tap "$((display_width * 37 / 100))" "$((display_height * 47 / 100))"
fi
wait_for_ui_text "TAB_STATE_" "history-target-loaded"
wait_for_saved_url "tab-live-target.html" "history-target-url"
# The optional toolbar Back button is disabled on a fresh install. Exercise
# Android system Back independently; it must traverse WebView history first.
press_system_back
wait_for_saved_url "spa-route-from-replacestate" "history-back-url"
wait_for_ui_text "Mila Browser Render Check" "history-back-title"
open_more_menu "history-roundtrip-forward"
tap_clickable_ancestor "$OUT/history-roundtrip-forward-more.xml" desc "Forward"
wait_for_ui_text "TAB_STATE_" "history-forward-target"
wait_for_saved_url "tab-live-target.html" "history-forward-url"

# Force a real Activity recreation instead of only recomposing the browser UI.
# The main Activity delegates orientation/screen-size changes to Android and
# restores bounded per-tab WebView history from savedInstanceState.
adb shell settings put system accelerometer_rotation 0
adb shell settings put system user_rotation 1
sleep 3
assert_browser_activity "After portrait-to-landscape Activity recreation"
wait_for_ui_text "TAB_STATE_" "activity-restored-tab"
restore_state_logged=false
for attempt in $(seq 1 12); do
  timeout -k 2 5 adb logcat -d -s MilaBrowseWebView:D > "$OUT/activity-restoration.log" 2>&1 || true
  if grep -Fq "ACTIVITY_STATE_SAVED" "$OUT/activity-restoration.log" &&
     grep -Fq "RESTORE_STATE_OK" "$OUT/activity-restoration.log"; then
    restore_state_logged=true
    break
  fi
  sleep 1
done
if [[ "$restore_state_logged" != true ]]; then
  echo "Activity recreation did not save and restore the active WebView navigation state."
  cat "$OUT/activity-restoration.log"
  exit 1
fi
open_more_menu "activity-restored-history-back"
tap_clickable_ancestor "$OUT/activity-restored-history-back-more.xml" desc "Back"
wait_for_saved_url "spa-route-from-replacestate" "activity-restored-history-back-url"
wait_for_ui_text "Mila Browser Render Check" "activity-restored-history-back-page"
adb shell settings put system user_rotation 0
sleep 3
assert_browser_activity "After landscape-to-portrait Activity recreation"
wait_for_ui_text "Mila Browser Render Check" "activity-restored-after-second-rotation"
wait_for_saved_url "spa-route-from-replacestate" "activity-restored-after-second-rotation-url"
# Keep the emulator pinned in portrait for the remaining tab/profile checks.
# Re-enabling sensor rotation here allows Android 12 emulators to rotate during
# the tab-grid interaction. That legitimately recreates BrowserActivity and
# restores WebView navigation state (which reloads the page), invalidating the
# following assertion that a tab switch preserves the same in-memory document.
# The earlier explicit portrait/landscape rotation test already covered Activity
# recreation and history restoration; the remaining checks must isolate tab
# switching from another configuration change.
if [[ "$(adb shell settings get system accelerometer_rotation | tr -d '\r')" != "0" ]]; then
  adb shell settings put system accelerometer_rotation 0
fi


echo "[5/10] Verify profile and tab switching preserve live pages"
start_activity com.milagro.browser/.browser.BrowserActivity -a android.intent.action.VIEW -d 'http://127.0.0.1:8765/tab-live-target.html' >/dev/null
wait_for_saved_url "tab-live-target.html" "tab-live-target"
wait_for_ui_text "TAB_STATE_" "tab-live-target"
wait_for_ui_text "LIVE_TIMER_TICK_" "tab-live-timer-started"
# Parse the exact hierarchy that satisfied the wait. A second immediate dump
# could return a different WebView accessibility subtree on Android 12.
live_timer_initial="$(extract_live_timer_tick "$OUT/wait-tab-live-timer-started.xml")"
live_tab_state="$(grep -o 'TAB_STATE_[0-9][0-9]*' "$OUT/wait-tab-live-timer-started.xml" | head -n 1)"
if [[ -z "$live_tab_state" ]]; then
  echo "Tab live-state fixture did not expose its state token."
  exit 1
fi
# The refresh affordance must appear for a real downward pull at the top and
# reload only after the finger is released. The new document token proves that
# a real WebView reload occurred instead of merely showing an animation.
refresh_token_before="$live_tab_state"
adb shell input swipe "$((display_width / 2))" "$((display_height * 30 / 100))" "$((display_width / 2))" "$((display_height * 72 / 100))" 550
refresh_token_after=""
for attempt in $(seq 1 18); do
  sleep 0.5
  dump_ui "/data/local/tmp/mila-tab-live-after-refresh.xml" "$OUT/tab-live-after-refresh.xml"
  candidate_token="$(grep -o 'TAB_STATE_[0-9][0-9]*' "$OUT/tab-live-after-refresh.xml" | head -n 1 || true)"
  if [[ -n "$candidate_token" && "$candidate_token" != "$refresh_token_before" ]]; then
    refresh_token_after="$candidate_token"
    break
  fi
done
if [[ -z "$refresh_token_after" ]]; then
  echo "A downward pull at the top of the page did not refresh the actual document."
  cat "$OUT/tab-live-after-refresh.xml"
  exit 1
fi
live_tab_state="$refresh_token_after"
wait_for_saved_url "live=$live_tab_state" "tab-live-pull-refresh-committed"
echo "Pull-to-refresh committed on release: $refresh_token_before -> $live_tab_state."

# Capture the stable page before beginning the cancellation gesture.
adb shell screencap -p /sdcard/mila-tab-live-refresh-baseline.png
adb pull /sdcard/mila-tab-live-refresh-baseline.png "$OUT/tab-live-refresh-baseline.png" >/dev/null

# Inject one continuous Android touch sequence: cross the refresh threshold,
# capture the visual ready state without running UIAutomator while the pointer
# is down, reverse upward while still beyond it, then release. UIAutomator's
# idle wait can cancel or stall an active WebView pointer on API 31/36.
refresh_x="$((display_width / 2))"
refresh_start_y="$((display_height * 30 / 100))"
refresh_max_y="$((display_height * 72 / 100))"
refresh_reverse_y="$((display_height * 66 / 100))"
adb shell input motionevent DOWN "$refresh_x" "$refresh_start_y"
sleep 0.15
adb shell input motionevent MOVE "$refresh_x" "$refresh_max_y"
sleep 0.25
adb shell screencap -p /sdcard/mila-tab-live-refresh-ready.png
adb pull /sdcard/mila-tab-live-refresh-ready.png "$OUT/tab-live-refresh-ready.png" >/dev/null
assert_refresh_indicator_change "$OUT/tab-live-refresh-baseline.png" "$OUT/tab-live-refresh-ready.png" "Refresh-ready indicator"

adb shell input motionevent MOVE "$refresh_x" "$refresh_reverse_y"
sleep 0.15
adb shell input motionevent UP "$refresh_x" "$refresh_reverse_y"
# Capture the cancellation feedback immediately; the accessibility snapshot is
# taken afterward, once Android has a completed pointer stream and can go idle.
adb shell screencap -p /sdcard/mila-tab-live-refresh-cancelled.png
adb pull /sdcard/mila-tab-live-refresh-cancelled.png "$OUT/tab-live-refresh-cancelled.png" >/dev/null
assert_refresh_indicator_change "$OUT/tab-live-refresh-ready.png" "$OUT/tab-live-refresh-cancelled.png" "Refresh-cancelled indicator"
refresh_cancelled=false
for attempt in $(seq 1 8); do
  if dump_ui "/data/local/tmp/mila-tab-live-refresh-cancelled.xml" "$OUT/tab-live-refresh-cancelled.xml"; then
    if grep -Fq 'content-desc="Refresh cancelled"' "$OUT/tab-live-refresh-cancelled.xml"; then
      refresh_cancelled=true
      break
    fi
  fi
  sleep 0.25
done
if [[ "$refresh_cancelled" != true ]]; then
  echo "Upward reversal did not expose the accessible Refresh cancelled state."
  cat "$OUT/tab-live-refresh-cancelled.xml" 2>/dev/null || true
  exit 1
fi
sleep 1.2
dump_ui "/data/local/tmp/mila-tab-live-after-refresh-cancel.xml" "$OUT/tab-live-after-refresh-cancel.xml"
refresh_cancel_token="$(grep -o 'TAB_STATE_[0-9][0-9]*' "$OUT/tab-live-after-refresh-cancel.xml" | head -n 1 || true)"
if [[ "$refresh_cancel_token" != "$live_tab_state" ]]; then
  echo "Releasing after an upward reversal reloaded the WebView: $live_tab_state -> $refresh_cancel_token."
  cat "$OUT/tab-live-after-refresh-cancel.xml"
  exit 1
fi
echo "Upward reversal cancelled refresh without reloading document $live_tab_state."

# Verify the complete in-memory identity while the document is first visible.
# Android 12 / WebView 91 can later truncate this same heading in UIAutomator's
# accessibility snapshot after an overlay or tab switch, even when its WebView
# and document remain alive.
wait_for_ui_text "TAB_DOCUMENT_LIVE_$live_tab_state" "tab-live-document-initial"
grep -Fq "TAB_DOCUMENT_LIVE_$live_tab_state" "$OUT/wait-tab-live-document-initial.xml" || {
  echo "The live-tab fixture did not expose its complete initial document marker."
  exit 1
}
# Record the owning WebView ID and the number of completed document loads before
# switching tabs. Later checks use Chromium's actual lifecycle log, not a
# potentially stale virtual accessibility subtree.
timeout -k 2 10 adb logcat -d -s MilaBrowseWebView:D > "$OUT/tab-live-before-switch.log" 2>&1 || true
live_tab_webview_id="$(python3 - "$OUT/tab-live-before-switch.log" <<'PY'
import re, sys
text = open(sys.argv[1], encoding="utf-8", errors="replace").read().splitlines()
matches = []
pattern = re.compile(
    r"HISTORY_UPDATE tab=([0-9a-fA-F-]+) "
    r"url=http://127\.0\.0\.1:8765/tab-live-target\.html(?:\?[^\s]+)? reload=false"
)
for line in text:
    match = pattern.search(line)
    if match:
        matches.append(match.group(1))
if not matches:
    raise SystemExit("No live WebView identity was logged for the tab-state fixture.")
print(matches[-1])
PY
)" || {
  echo "Could not identify the WebView that owns the live-tab document."
  cat "$OUT/tab-live-before-switch.log"
  exit 1
}
tab_live_page_start_before="$(python3 - "$OUT/tab-live-before-switch.log" "$live_tab_webview_id" <<'PY'
import sys
log_path, webview_id = sys.argv[1:3]
lines = open(log_path, encoding="utf-8", errors="replace")
owned = (line for line in lines if f"tab={webview_id}" in line)
needle = "url=http://127.0.0.1:8765/tab-live-target.html"
print(sum("PAGE_STARTED" in line and needle in line for line in owned))
PY
)"
tab_live_page_finish_before="$(python3 - "$OUT/tab-live-before-switch.log" "$live_tab_webview_id" <<'PY'
import sys
log_path, webview_id = sys.argv[1:3]
lines = open(log_path, encoding="utf-8", errors="replace")
owned = (line for line in lines if f"tab={webview_id}" in line)
needle = "url=http://127.0.0.1:8765/tab-live-target.html"
print(sum("PAGE_FINISHED" in line and needle in line for line in owned))
PY
)"
if (( tab_live_page_start_before < 1 )); then
  echo "The live-tab fixture never began its initial WebView document load."
  cat "$OUT/tab-live-before-switch.log"
  exit 1
fi
if (( tab_live_page_finish_before < 1 )); then
  echo "The live-tab fixture never completed its initial WebView document load."
  cat "$OUT/tab-live-before-switch.log"
  exit 1
fi
echo "Live tab owner: $live_tab_webview_id; initial page-finished count: $tab_live_page_finish_before."
# Capture the refreshed document's current timer value immediately before the
# tab is hidden. This proves its timer continues in the background after refresh.
wait_for_ui_text "LIVE_TIMER_TICK_" "tab-live-timer-before-switch"
live_timer_before_switch="$(extract_live_timer_tick "$OUT/wait-tab-live-timer-before-switch.xml")"
open_tabs_from_toolbar "tabs-first"
if ! grep -Fq 'Mila Browser Render Check' "$OUT/tabs-first-tabs.xml"; then
  echo "The tab preview does not display the loaded document title."
  exit 1
fi
live_preview_ready=false
for attempt in $(seq 1 15); do
  if grep -Fq "content-desc=\"Preview of $live_tab_state" "$OUT/tabs-first-tabs.xml"; then
    live_preview_ready=true
    break
  fi
  sleep 1
  dump_ui "/data/local/tmp/mila-tabs-preview-ready.xml" "$OUT/tabs-first-tabs.xml"
done
if [[ "$live_preview_ready" != true ]]; then
  echo "The tab grid did not load a screenshot for the live page preview."
  exit 1
fi
assert_tab_preview_bitmap "$live_tab_state" "live-tab"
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
# The tab label includes the page title's document-identity suffix. Match
# the unique state-token prefix, then retain the real bitmap and same-WebView checks.
tap_node "$OUT/tabs-1.xml" desc-prefix "Preview of $live_tab_state"
sleep 3
dump_ui "/data/local/tmp/mila-tab-live-restored.xml" "$OUT/tab-live-restored.xml"
grep -Fq "$live_tab_state" "$OUT/tab-live-restored.xml" || {
  echo "Switching back to the original tab did not restore its address/document token."
  exit 1
}
wait_for_active_tab_url_contains "live=$live_tab_state" "tab-live-active-restored"
wait_for_live_timer_advance "$live_timer_before_switch" "Background-tab" "/data/local/tmp/mila-tab-live-timer-restored.xml" "$OUT/tab-live-timer-restored.xml"
live_timer_after_switch="$(extract_live_timer_tick "$OUT/tab-live-timer-restored.xml")"
# Also verify the same document's timer resumes after BrowserActivity backgrounds.
adb shell input keyevent 3
sleep 2
start_activity com.milagro.browser/.browser.BrowserActivity
wait_for_active_tab_url_contains "live=$live_tab_state" "tab-live-after-app-resume"
wait_for_live_timer_advance "$live_timer_after_switch" "Activity-resume" "/data/local/tmp/mila-tab-live-timer-resumed.xml" "$OUT/tab-live-timer-resumed.xml"
# WebView 91 on Android 12 can return a truncated accessibility snapshot after
# changing tabs. Confirm that Chromium reactivated the same owning WebView and
# did not reload or finish the document a second time.
timeout -k 2 10 adb logcat -d -s MilaBrowseWebView:D > "$OUT/tab-live-after-switch.log" 2>&1 || true
python3 - "$OUT/tab-live-after-switch.log" "$OUT/tab-live-before-switch.log" "$live_tab_webview_id" "$live_tab_state" "$tab_live_page_start_before" "$tab_live_page_finish_before" <<'PY'
import sys
log_path, baseline_path, webview_id, token = sys.argv[1:5]
before_start_count = int(sys.argv[5])
before_finish_count = int(sys.argv[6])
lines = open(log_path, encoding="utf-8", errors="replace").read().splitlines()
baseline = open(baseline_path, encoding="utf-8", errors="replace").read().splitlines()
if len(lines) < len(baseline) or lines[:len(baseline)] != baseline:
    raise SystemExit("The WebView log changed while checking tab reactivation; cannot compare the post-switch interval safely.")
post_switch = lines[len(baseline):]
owned = [line for line in post_switch if f"tab={webview_id}" in line]
all_owned = [line for line in lines if f"tab={webview_id}" in line]
expected_url = f"tab-live-target.html?live={token}"
reactivated = [
    line for line in owned
    if "TAB_REACTIVATED_VISUAL_STATE_READY" in line and expected_url in line
]
reload_hints = [
    line for line in owned
    if "HISTORY_UPDATE" in line and "reload=true" in line
]
needle = "url=http://127.0.0.1:8765/tab-live-target.html"
started = [line for line in all_owned if "PAGE_STARTED" in line and needle in line]
finished = [line for line in all_owned if "PAGE_FINISHED" in line and needle in line]
print(f"Original WebView ID: {webview_id}")
print(f"Original document PAGE_STARTED count: {before_start_count}; current count for that WebView: {len(started)}")
print(f"Original document PAGE_FINISHED count: {before_finish_count}; current count for that WebView: {len(finished)}")
print(f"Post-switch reactivation callbacks for {token}: {len(reactivated)}")
print(f"Post-switch history reload hints (not document-load callbacks): {len(reload_hints)}")
if not reactivated:
    print("Missing same-WebView reactivation callback after selecting the original tab.")
    raise SystemExit(1)
if len(started) != before_start_count:
    print("The original WebView started a new document after switching tabs:")
    print("\n".join(started[before_start_count:]))
    raise SystemExit(1)
if len(finished) != before_finish_count:
    print("The browser completed another document load after switching tabs:")
    print("\n".join(finished[before_finish_count:]))
    raise SystemExit(1)
print("Original tab reactivated in the same WebView; no new PAGE_STARTED or PAGE_FINISHED event occurred.")
PY
open_tabs_from_toolbar "tabs-final"
cp "$OUT/tabs-final-tabs.xml" "$OUT/tabs-1.xml"
press_system_back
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
  press_system_back
  sleep 1
  dump_ui /sdcard/mila-profile-editor-ready.xml "$OUT/profile-editor-ready.xml"
  tap_node "$OUT/profile-editor-ready.xml" text "Icon & color"
  wait_for_ui_text "Code" "profile-icon-picker"
  dump_ui "/data/local/tmp/mila-profile-icon-picker.xml" "$OUT/profile-icon-picker.xml"
  grep -Fq 'text="Code"' "$OUT/profile-icon-picker.xml"
  grep -Fq 'content-desc="Profile color Teal"' "$OUT/profile-icon-picker.xml"
  tap_node "$OUT/profile-icon-picker.xml" text "Code"
  dump_ui "/data/local/tmp/mila-profile-icon-color-expanded.xml" "$OUT/profile-icon-color-expanded.xml"
  tap_node "$OUT/profile-icon-color-expanded.xml" desc "Profile color Teal"
  dump_ui "/data/local/tmp/mila-profile-editor-ready.xml" "$OUT/profile-editor-ready.xml"
  save_center="$(find_center "$OUT/profile-editor-ready.xml" desc "Save profile")"
  read -r svx svy <<< "$save_center"
  adb shell input tap "$svx" "$svy"
  sleep 2
  dump_ui /sdcard/mila-profile-menu-created.xml "$OUT/profile-menu-created-profile-menu.xml"
  grep -q 'QAProfile' "$OUT/profile-menu-created-profile-menu.xml"
  grep -q 'Personal' "$OUT/profile-menu-created-profile-menu.xml"
  profile_state="$(read_browser_prefs)"
  python3 - "$profile_state" <<'PY'
import sys, json, xml.etree.ElementTree as ET
root = ET.fromstring(sys.argv[1])
raw = root.find("./string[@name='profiles']")
profiles = json.loads(raw.text if raw is not None and raw.text else "[]")
qa = next((profile for profile in profiles if profile.get("name") == "QAProfile"), None)
if qa is None:
    raise SystemExit("QAProfile was not persisted.")
if qa.get("icon") != "code":
    raise SystemExit(f"QAProfile icon did not persist: {qa.get('icon')!r}")
if qa.get("accent") != (0xFF0891B2 - 2**32):
    raise SystemExit(f"QAProfile Teal accent did not persist: {qa.get('accent')!r}")
print("QAProfile icon=code and coordinated Teal accent persisted in the profile store.")
PY
  PROFILE_CREATED=true
else
  PROFILE_CREATED=false
fi
adb shell screencap -p /sdcard/mila-profiles.png
adb pull /sdcard/mila-profiles.png "$OUT/profiles.png" >/dev/null
assert_not_black_screen "$OUT/profiles.png" "Profile menu"
# Profile creation replaces the sheet's hierarchy and row positions. Never tap
# a Personal coordinate captured before the new profile was inserted.
dump_ui "/data/local/tmp/mila-profile-menu-personal-current.xml" "$OUT/profile-menu-personal-current.xml"
grep -Fq 'text="Personal"' "$OUT/profile-menu-personal-current.xml" || {
  echo "The current profile sheet did not expose the Personal profile."
  cat "$OUT/profile-menu-personal-current.xml"
  exit 1
}
tap_node "$OUT/profile-menu-personal-current.xml" text "Personal"
sleep 2
press_system_back
sleep 1

echo "Verify Settings opens in place without restarting or reloading the live page"
browser_pid_before="$(adb shell pidof com.milagro.browser | tr -d '\r')"
open_more_menu "settings-live-navigation"
settings_live_menu="$OUT/settings-live-navigation-more.xml"
settings_live_visible=false
for attempt in $(seq 1 8); do
  if grep -Fq 'content-desc="Settings"' "$settings_live_menu"; then
    settings_live_visible=true
    break
  fi
  adb shell input swipe "$((display_width / 2))" "$((display_height * 4 / 5))" "$((display_width / 2))" "$((display_height / 4))" 450
  sleep 0.5
  dump_ui "/data/local/tmp/mila-settings-live-menu.xml" "$settings_live_menu"
done
if [[ "$settings_live_visible" != true ]]; then
  echo "Settings is not reachable from the browser tools sheet."
  exit 1
fi
tap_node "$settings_live_menu" desc "Settings"
wait_for_ui_text "Search &amp; home" "settings-live-open"
assert_browser_activity "Settings in-app destination"
dump_ui "/data/local/tmp/mila-settings-live-open.xml" "$OUT/settings-live-open.xml"
tap_node "$OUT/settings-live-open.xml" desc "Back"
wait_for_ui_text "$live_tab_state" "page-after-settings"
# Android 12/WebView 91 may omit virtual DOM children after the Settings overlay
# closes. The preserved one-time page token and exact active-tab SPA URL prove
# the same live document returned; do not require that hidden child node.
wait_for_active_tab_url_contains "live=$live_tab_state" "document-after-settings"
assert_browser_activity "Browser after Settings"
browser_pid_after="$(adb shell pidof com.milagro.browser | tr -d '\r')"
if [[ -z "$browser_pid_before" || "$browser_pid_before" != "$browser_pid_after" ]]; then
  echo "Opening Settings restarted the browser process: before=$browser_pid_before after=$browser_pid_after"
  exit 1
fi
echo "Settings returned to the exact live WebView document without process restart."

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

  # Tab-card size is one shared browser preference across every profile.
  open_more_menu "qa-tab-card-customization"
  settings_menu_xml="$OUT/qa-tab-card-customization-more.xml"
  settings_entry_visible=false
  for attempt in $(seq 1 8); do
    if grep -Fq 'content-desc="Settings"' "$settings_menu_xml"; then
      settings_entry_visible=true
      break
    fi
    adb shell input swipe "$((display_width / 2))" "$((display_height * 4 / 5))" "$((display_width / 2))" "$((display_height / 4))" 450
    sleep 1
    dump_ui "/data/local/tmp/mila-qa-tab-settings-visible.xml" "$OUT/qa-tab-settings-visible.xml"
    settings_menu_xml="$OUT/qa-tab-settings-visible.xml"
  done
  if [[ "$settings_entry_visible" != true ]]; then
    echo "Settings entry is missing while testing the shared tab-card preference."
    exit 1
  fi
  tap_node "$settings_menu_xml" desc "Settings"
  wait_for_ui_text "Appearance" "qa-tab-settings-root"
  dump_ui "/data/local/tmp/mila-qa-tab-settings-root.xml" "$OUT/qa-tab-settings-root.xml"
  tap_node "$OUT/qa-tab-settings-root.xml" text "Appearance"
  wait_for_ui_text "Tabs &amp; browsing" "qa-tab-appearance"
  dump_ui "/data/local/tmp/mila-qa-tab-appearance.xml" "$OUT/qa-tab-appearance.xml"
  tap_node "$OUT/qa-tab-appearance.xml" text "Tabs & browsing"
  wait_for_ui_text "Tab card size" "qa-tab-card-size"
  dump_ui "/data/local/tmp/mila-qa-tab-card-size.xml" "$OUT/qa-tab-card-size.xml"
  tap_node "$OUT/qa-tab-card-size.xml" text "Tab card size"
  wait_for_ui_text "Spacious" "qa-tab-card-size-choice"
  dump_ui "/data/local/tmp/mila-qa-tab-card-size-choice.xml" "$OUT/qa-tab-card-size-choice.xml"
  tap_node "$OUT/qa-tab-card-size-choice.xml" text "Spacious"

  shared_tab_size_saved=false
  for attempt in $(seq 1 15); do
    preferences_state="$(read_browser_prefs || true)"
    printf '%s\n' "$preferences_state" > "$OUT/shared-tab-card-preferences.xml"
    if python3 - "$OUT/shared-tab-card-preferences.xml" <<'PY'
import sys, xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot()
node = next((n for n in root.findall("string") if n.attrib.get("name") == "tabPreviewSize"), None)
raise SystemExit(0 if node is not None and (node.text or "") == "Spacious" else 1)
PY
    then
      shared_tab_size_saved=true
      break
    fi
    sleep 1
  done
  if [[ "$shared_tab_size_saved" != true ]]; then
    echo "Shared tab-card size did not persist in browser preferences."
    exit 1
  fi

  # Return to Browser, switch to Personal, and confirm the same global value
  # remains selected instead of using a profile-specific layout.
  press_system_back
  press_system_back
  press_system_back
  switch_profile_from_toolbar "live-profile-personal-return" "Personal"
  wait_for_ui_text "$live_tab_state" "personal-live-tab-restored-again"
  preferences_state="$(read_browser_prefs || true)"
  printf '%s\n' "$preferences_state" > "$OUT/shared-tab-card-profile-check.xml"
  python3 - "$OUT/shared-tab-card-profile-check.xml" <<'PY'
import sys, xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot()
node = next((n for n in root.findall("string") if n.attrib.get("name") == "tabPreviewSize"), None)
if node is None or (node.text or "") != "Spacious":
    raise SystemExit("Global tab-card size did not survive switching to Personal.")
print("Tab-card size is shared across QAProfile and Personal.")
PY
fi

echo "[6/10] Verify Appearance is nested under Settings and browser overflow is independent"
open_more_menu "appearance-in-settings"
for label in "Back" "Forward" "Home"; do
  if ! grep -Eq "(content-desc|text)=\"$label\"" "$OUT/appearance-in-settings-more.xml"; then
    echo "Independent browser overflow is missing the accessible $label action."
    exit 1
  fi
done
settings_menu_xml="$OUT/appearance-in-settings-more.xml"
settings_entry_visible=false
for attempt in $(seq 1 8); do
  if grep -Fq 'content-desc="Settings"' "$settings_menu_xml"; then
    settings_entry_visible=true
    break
  fi
  adb shell input swipe "$((display_width / 2))" "$((display_height * 4 / 5))" "$((display_width / 2))" "$((display_height / 4))" 450
  sleep 1
  dump_ui "/data/local/tmp/mila-appearance-settings-menu.xml" "$OUT/appearance-settings-menu.xml"
  settings_menu_xml="$OUT/appearance-settings-menu.xml"
done
if [[ "$settings_entry_visible" != true ]]; then
  echo "Settings entry is missing from the independent browser overflow."
  exit 1
fi
tap_node "$settings_menu_xml" desc "Settings"
wait_for_ui_text "Search &amp; home" "settings-appearance-root"
dump_ui "/data/local/tmp/mila-settings-appearance-root.xml" "$OUT/settings-appearance-root.xml"
assert_screen_header_help "$OUT/settings-appearance-root.xml" "settings-root-guide" "Settings" "Settings are grouped by purpose"
for category in "Appearance" "Search &amp; home" "Privacy &amp; security" "Website behavior" "Performance" "About"; do
  grep -Fq "$category" "$OUT/settings-appearance-root.xml" || {
    echo "Settings is missing category $category."
    exit 1
  }
done
grep -Fq 'Icons, corners, toolbar, tabs, motion and colors' "$OUT/settings-appearance-root.xml" || {
  echo "Settings categories are missing their visible purpose summaries."
  exit 1
}
if grep -Fq 'text="Customizations"' "$OUT/settings-appearance-root.xml"; then
  echo "Customizations must not be a separate Settings category."
  exit 1
fi

# Appearance is the one home for theme, toolbar, tabs, motion and palette.
tap_node "$OUT/settings-appearance-root.xml" text "Appearance"
wait_for_ui_text "Floating toolbar" "appearance-under-settings"
dump_ui "/data/local/tmp/mila-appearance-under-settings.xml" "$OUT/appearance-under-settings.xml"
capture_gallery "10-settings-appearance"
for item in "App appearance" "Floating toolbar" "Tabs &amp; browsing" "Motion &amp; surfaces" "Reading appearance" "Mila palette &amp; accent"; do
  grep -Fq "$item" "$OUT/appearance-under-settings.xml" || {
    echo "Settings -> Appearance is missing $item."
    exit 1
  }
done
assert_screen_header_help "$OUT/appearance-under-settings.xml" "appearance-root" "Settings" "All visual customization lives here"

# All New Tab visual content controls live in Settings -> Appearance -> App appearance.
tap_node "$OUT/appearance-under-settings.xml" text "App appearance"
wait_for_ui_text "New Tab density" "appearance-app-screen"
dump_ui "/data/local/tmp/mila-appearance-app-screen.xml" "$OUT/appearance-app-screen.xml"
capture_gallery "11-appearance-app"
for control in "Theme mode" "Dynamic palette" "Action labels" "Icon size" "Corner style" "Quick links" "Saved pages" "Recently visited" "New Tab density"; do
  grep -Fq "text=\"$control\"" "$OUT/appearance-app-screen.xml" || {
    echo "Settings -> Appearance -> App appearance is missing $control."
    exit 1
  }
done
# Global visual controls are persistent and change the shared icon/shape system.
# Exercise Light, Dark and System theme choices; System must follow the
# emulator's current uiMode, and the other modes must override it.
tap_node "$OUT/appearance-app-screen.xml" desc "Theme mode options"
wait_for_ui_text "System" "appearance-theme-mode-options"
dump_ui "/data/local/tmp/mila-appearance-theme-mode-options.xml" "$OUT/appearance-theme-mode-options.xml"
for option in "Theme mode option Light" "Theme mode option Dark" "Theme mode option System"; do
  grep -Fq "content-desc=\"$option\"" "$OUT/appearance-theme-mode-options.xml" || {
    echo "Theme mode selector is missing $option."
    exit 1
  }
done
tap_node "$OUT/appearance-theme-mode-options.xml" desc "Theme mode option Dark"
sleep 0.35
theme_preferences="$(read_browser_prefs)"
python3 - "$theme_preferences" <<'PY'
import sys, xml.etree.ElementTree as ET
root=ET.fromstring(sys.argv[1])
mode=root.find("./string[@name='themeMode']")
dark=root.find("./boolean[@name='darkMode']")
if mode is None or mode.text != "Dark" or dark is None or dark.attrib.get("value") != "true":
    raise SystemExit("Dark theme mode did not persist as the resolved dark appearance.")
PY
dump_ui "/data/local/tmp/mila-appearance-theme-dark.xml" "$OUT/appearance-app-screen.xml"
tap_node "$OUT/appearance-app-screen.xml" desc "Theme mode options"
wait_for_ui_text "Light" "appearance-theme-mode-light"
dump_ui "/data/local/tmp/mila-appearance-theme-light.xml" "$OUT/appearance-theme-light.xml"
tap_node "$OUT/appearance-theme-light.xml" desc "Theme mode option Light"
sleep 0.35
theme_preferences="$(read_browser_prefs)"
python3 - "$theme_preferences" <<'PY'
import sys, xml.etree.ElementTree as ET
root=ET.fromstring(sys.argv[1])
mode=root.find("./string[@name='themeMode']")
dark=root.find("./boolean[@name='darkMode']")
if mode is None or mode.text != "Light" or dark is None or dark.attrib.get("value") != "false":
    raise SystemExit("Light theme mode did not persist as the resolved light appearance.")
PY
dump_ui "/data/local/tmp/mila-appearance-theme-light-restored.xml" "$OUT/appearance-app-screen.xml"
tap_node "$OUT/appearance-app-screen.xml" desc "Theme mode options"
wait_for_ui_text "System" "appearance-theme-mode-system"
dump_ui "/data/local/tmp/mila-appearance-theme-system.xml" "$OUT/appearance-theme-system.xml"
tap_node "$OUT/appearance-theme-system.xml" desc "Theme mode option System"
sleep 0.35
theme_preferences="$(read_browser_prefs)"
python3 - "$theme_preferences" <<'PY'
import sys, xml.etree.ElementTree as ET
root=ET.fromstring(sys.argv[1])
mode=root.find("./string[@name='themeMode']")
if mode is None or mode.text != "System":
    raise SystemExit("System theme mode did not persist.")
PY
dump_ui "/data/local/tmp/mila-appearance-theme-system-restored.xml" "$OUT/appearance-app-screen.xml"
tap_node "$OUT/appearance-app-screen.xml" desc "Icon size options"
wait_for_ui_text "Large" "appearance-icon-size-options"
dump_ui "/data/local/tmp/mila-appearance-icon-size-options.xml" "$OUT/appearance-icon-size-options.xml"
tap_node "$OUT/appearance-icon-size-options.xml" desc "Icon size option Large"
sleep 0.35
appearance_preferences="$(read_browser_prefs)"
python3 - "$appearance_preferences" <<'PY'
import sys, xml.etree.ElementTree as ET
root=ET.fromstring(sys.argv[1])
node=root.find("./string[@name='iconSizeMode']")
if node is None or (node.text or "") != "Large":
    raise SystemExit("Large icon size did not persist.")
PY
dump_ui "/data/local/tmp/mila-appearance-icon-size-large.xml" "$OUT/appearance-app-screen.xml"
tap_node "$OUT/appearance-app-screen.xml" desc "Icon size options"
wait_for_ui_text "Small" "appearance-icon-size-restore"
dump_ui "/data/local/tmp/mila-appearance-icon-size-restore.xml" "$OUT/appearance-icon-size-restore.xml"
tap_node "$OUT/appearance-icon-size-restore.xml" desc "Icon size option Small"
sleep 0.35
appearance_preferences="$(read_browser_prefs)"
python3 - "$appearance_preferences" <<'PY'
import sys, xml.etree.ElementTree as ET
root=ET.fromstring(sys.argv[1])
node=root.find("./string[@name='iconSizeMode']")
if node is None or (node.text or "") != "Small":
    raise SystemExit("Small icon size was not restored.")
PY
dump_ui "/data/local/tmp/mila-appearance-app-icon-restored.xml" "$OUT/appearance-app-screen.xml"
tap_node "$OUT/appearance-app-screen.xml" desc "Corner style options"
wait_for_ui_text "Square" "appearance-corner-style-options"
dump_ui "/data/local/tmp/mila-appearance-corner-style-options.xml" "$OUT/appearance-corner-style-options.xml"
tap_node "$OUT/appearance-corner-style-options.xml" desc "Corner style option Square"
sleep 0.35
appearance_preferences="$(read_browser_prefs)"
python3 - "$appearance_preferences" <<'PY'
import sys, xml.etree.ElementTree as ET
root=ET.fromstring(sys.argv[1])
node=root.find("./string[@name='cornerStyle']")
if node is None or (node.text or "") != "Square":
    raise SystemExit("Square corner style did not persist.")
PY
dump_ui "/data/local/tmp/mila-appearance-corner-style-square.xml" "$OUT/appearance-app-screen.xml"
tap_node "$OUT/appearance-app-screen.xml" desc "Corner style options"
wait_for_ui_text "Rounded" "appearance-corner-style-restore"
dump_ui "/data/local/tmp/mila-appearance-corner-style-restore.xml" "$OUT/appearance-corner-style-restore.xml"
tap_node "$OUT/appearance-corner-style-restore.xml" desc "Corner style option Rounded"
sleep 0.35
appearance_preferences="$(read_browser_prefs)"
python3 - "$appearance_preferences" <<'PY'
import sys, xml.etree.ElementTree as ET
root=ET.fromstring(sys.argv[1])
node=root.find("./string[@name='cornerStyle']")
if node is None or (node.text or "") != "Rounded":
    raise SystemExit("Rounded corner style was not restored.")
PY
dump_ui "/data/local/tmp/mila-appearance-app-corner-restored.xml" "$OUT/appearance-app-screen.xml"
tap_node "$OUT/appearance-app-screen.xml" desc "New Tab density options"
wait_for_ui_text "Compact" "appearance-new-tab-density-options"
dump_ui "/data/local/tmp/mila-new-tab-density-options.xml" "$OUT/new-tab-density-options.xml"
for option in "New Tab density option Compact" "New Tab density option Comfortable"; do
  grep -Fq "content-desc=\"$option\"" "$OUT/new-tab-density-options.xml" || {
    echo "New Tab density selector is missing $option."
    exit 1
  }
done
tap_node "$OUT/new-tab-density-options.xml" desc "New Tab density option Compact"
sleep 0.35
home_preferences="$(read_browser_prefs)"
python3 - "$home_preferences" <<'PY'
import sys, xml.etree.ElementTree as ET
root=ET.fromstring(sys.argv[1])
node=root.find("./string[@name='newTabDensity']")
if node is None or (node.text or "") != "Compact":
    raise SystemExit("Compact New Tab density did not persist.")
PY
dump_ui "/data/local/tmp/mila-new-tab-density-compact.xml" "$OUT/appearance-app-screen.xml"
tap_node "$OUT/appearance-app-screen.xml" desc "New Tab density options"
wait_for_ui_text "Comfortable" "appearance-new-tab-density-restore"
dump_ui "/data/local/tmp/mila-new-tab-density-restore.xml" "$OUT/new-tab-density-restore.xml"
tap_node "$OUT/new-tab-density-restore.xml" desc "New Tab density option Comfortable"
sleep 0.35
home_preferences="$(read_browser_prefs)"
python3 - "$home_preferences" <<'PY'
import sys, xml.etree.ElementTree as ET
root=ET.fromstring(sys.argv[1])
node=root.find("./string[@name='newTabDensity']")
if node is None or (node.text or "") != "Comfortable":
    raise SystemExit("Comfortable New Tab density was not restored.")
PY
grep -Fq 'text="Settings"' "$OUT/appearance-app-screen.xml"
grep -Fq 'content-desc="Collapse App appearance"' "$OUT/appearance-app-screen.xml" || {
  echo "App appearance is not visibly expanded inline."
  exit 1
}
tap_node "$OUT/appearance-app-screen.xml" text "Saved pages"
sleep 0.35
home_preferences="$(read_browser_prefs)"
python3 - "$home_preferences" <<'PY'
import sys, xml.etree.ElementTree as ET
root=ET.fromstring(sys.argv[1])
node=root.find("./boolean[@name='showHomeSavedPages']")
if node is None or node.attrib.get("value") != "false":
    raise SystemExit("Turning off Saved pages did not persist showHomeSavedPages=false.")
print("New Tab Saved pages visibility persisted as false.")
PY
dump_ui "/data/local/tmp/mila-appearance-app-saved-hidden.xml" "$OUT/appearance-app-saved-hidden.xml"
tap_node "$OUT/appearance-app-saved-hidden.xml" text "Saved pages"
sleep 0.35
home_preferences="$(read_browser_prefs)"
python3 - "$home_preferences" <<'PY'
import sys, xml.etree.ElementTree as ET
root=ET.fromstring(sys.argv[1])
node=root.find("./boolean[@name='showHomeSavedPages']")
if node is None or node.attrib.get("value") != "true":
    raise SystemExit("Restoring Saved pages did not persist showHomeSavedPages=true.")
print("New Tab Saved pages visibility restored.")
PY
press_system_back
wait_for_ui_text "Floating toolbar" "appearance-root-after-app-screen"
dump_ui "/data/local/tmp/mila-appearance-root-after-app.xml" "$OUT/appearance-under-settings.xml"

# Verify the single Floating toolbar group exposes the complete toolbar configuration.
tap_node "$OUT/appearance-under-settings.xml" text "Floating toolbar"
wait_for_ui_text "Toolbar placement" "appearance-toolbar-screen"
dump_ui "/data/local/tmp/mila-appearance-toolbar.xml" "$OUT/appearance-toolbar.xml"
capture_gallery "12-appearance-floating-toolbar"
grep -Fq 'text="Settings"' "$OUT/appearance-toolbar.xml"
grep -Fq 'content-desc="Collapse Floating toolbar"' "$OUT/appearance-toolbar.xml" || {
  echo "Floating toolbar did not expand inline."
  exit 1
}
toolbar_controls=("Toolbar placement" "Address label" "Toolbar size" "Back button" "Home button" "Tabs button" "Reload button")
for control in "${toolbar_controls[@]}"; do
  grep -Fq "text=\"$control\"" "$OUT/appearance-toolbar.xml" || {
    echo "Settings -> Appearance -> Floating toolbar is missing $control."
    exit 1
  }
done
tap_node "$OUT/appearance-toolbar.xml" desc "Toolbar placement help"
sleep 0.35
dump_ui "/data/local/tmp/mila-toolbar-placement-help.xml" "$OUT/toolbar-placement-help.xml"
grep -Fq "Place the address toolbar at the top, bottom or in a split floating layout." "$OUT/toolbar-placement-help.xml" || {
  echo "Toolbar placement help is not visible from its compact question-mark control."
  exit 1
}
tap_node "$OUT/toolbar-placement-help.xml" text "Done"
sleep 0.35
dump_ui "/data/local/tmp/mila-toolbar-help-dismissed.xml" "$OUT/appearance-toolbar.xml"
tap_node "$OUT/appearance-toolbar.xml" desc "Back button help"
sleep 0.35
dump_ui "/data/local/tmp/mila-back-button-help.xml" "$OUT/back-button-help.xml"
grep -Fq "Android system Back remains available" "$OUT/back-button-help.xml" || {
  echo "The Back button setting does not explain its relationship to Android system Back."
  exit 1
}
tap_node "$OUT/back-button-help.xml" text "Done"
sleep 0.35
dump_ui "/data/local/tmp/mila-toolbar-help-restored.xml" "$OUT/appearance-toolbar.xml"
# Back and Home are optional, off-by-default actions. Enable them here and
# verify their actual toolbar presentation instead of assuming fresh defaults.
tap_node "$OUT/appearance-toolbar.xml" text "Back button"
sleep 0.35
dump_ui "/data/local/tmp/mila-toolbar-back-enabled-setting.xml" "$OUT/appearance-toolbar.xml"
tap_node "$OUT/appearance-toolbar.xml" text "Home button"
sleep 0.5
tap_node "$OUT/appearance-toolbar.xml" desc "Toolbar placement options"
wait_for_ui_text "Split" "settings-toolbar-placement-options"
dump_ui "/data/local/tmp/mila-settings-toolbar-placement-options.xml" "$OUT/settings-toolbar-placement-options.xml"
for option in "Toolbar placement option Top" "Toolbar placement option Bottom" "Toolbar placement option Split"; do
  grep -Fq "content-desc=\"$option\"" "$OUT/settings-toolbar-placement-options.xml" || {
    echo "Toolbar placement selector is missing $option."
    exit 1
  }
done
tap_node "$OUT/settings-toolbar-placement-options.xml" desc "Toolbar placement option Split"
wait_for_ui_text "Toolbar placement" "appearance-toolbar-placement-restored"
toolbar_preferences="$(read_browser_prefs)"
python3 - "$toolbar_preferences" <<'PY'
import sys, xml.etree.ElementTree as ET
root = ET.fromstring(sys.argv[1])
node = root.find("./string[@name='toolbarPosition']")
if node is None or (node.text or "") != "Split floating":
    raise SystemExit("Split toolbar placement did not persist as Split floating.")
PY
for control in "Website icon" "Address suggestions"; do
  ensure_setting_text_reachable "$OUT/appearance-toolbar.xml" "$control" "/sdcard/mila-appearance-toolbar-scroll.xml"
  grep -Fq "text=\"$control\"" "$OUT/appearance-toolbar.xml" || {
    echo "Settings -> Appearance -> Floating toolbar is missing $control after scrolling."
    exit 1
  }
done
press_system_back
wait_for_ui_text "Motion &amp; surfaces" "appearance-motion-row"
dump_ui "/data/local/tmp/mila-appearance-motion-row.xml" "$OUT/appearance-motion-row.xml"
tap_node "$OUT/appearance-motion-row.xml" text "Motion & surfaces"
wait_for_ui_text "Reduce page blur" "appearance-motion-screen"
dump_ui "/data/local/tmp/mila-appearance-motion.xml" "$OUT/appearance-motion.xml"
capture_gallery "14-appearance-motion"
grep -Fq 'content-desc="Collapse Motion & surfaces"' "$OUT/appearance-motion.xml"
for control in "App animations" "Reduce page blur"; do
  grep -Fq "text=\"$control\"" "$OUT/appearance-motion.xml" || {
    echo "Appearance -> Motion & surfaces is missing $control."
    exit 1
  }
done

press_system_back
wait_for_ui_text "Reading appearance" "appearance-reading-row"
dump_ui "/data/local/tmp/mila-appearance-reading-row.xml" "$OUT/appearance-reading-row.xml"
tap_node "$OUT/appearance-reading-row.xml" text "Reading appearance"
wait_for_ui_text "Reader text size" "appearance-reading-screen"
dump_ui "/data/local/tmp/mila-appearance-reading.xml" "$OUT/appearance-reading.xml"
capture_gallery "15-appearance-reading"
grep -Fq 'content-desc="Collapse Reading appearance"' "$OUT/appearance-reading.xml"
for control in "Webpage text size" "Reader text size" "Reader line spacing" "Reader theme"; do
  grep -Fq "text=\"$control\"" "$OUT/appearance-reading.xml" || {
    echo "Appearance -> Reading appearance is missing $control."
    exit 1
  }
done

press_system_back
wait_for_ui_text "Tabs &amp; browsing" "appearance-tabs-row"
dump_ui "/data/local/tmp/mila-appearance-tabs-row.xml" "$OUT/appearance-tabs-row.xml"
tap_node "$OUT/appearance-tabs-row.xml" text "Tabs & browsing"
wait_for_ui_text "Tab card size" "appearance-tabs-screen"
dump_ui "/data/local/tmp/mila-appearance-tabs.xml" "$OUT/appearance-tabs.xml"
capture_gallery "13-appearance-tabs-browsing"
grep -Fq 'content-desc="Collapse Tabs & browsing"' "$OUT/appearance-tabs.xml"
for control in "Tab card size" "Tab previews" "Confirm closing tabs" "Swipe to refresh"; do
  grep -Fq "text=\"$control\"" "$OUT/appearance-tabs.xml" || {
    echo "Settings -> Appearance -> Tabs & browsing is missing $control."
    exit 1
  }
done
press_system_back
tap_node "$OUT/appearance-tabs.xml" text "Mila palette & accent"
wait_for_ui_text "Accent strength" "appearance-palette-expanded"
dump_ui "/data/local/tmp/mila-appearance-palette.xml" "$OUT/appearance-palette.xml"
capture_gallery "16-appearance-palette"
grep -Fq 'content-desc="Collapse Mila palette & accent"' "$OUT/appearance-palette.xml" || {
  echo "Mila palette & accent did not expand inline."
  exit 1
}
press_system_back
press_system_back
press_system_back

wait_for_ui_text "Address bar" "toolbar-home-enabled"
dump_ui "/data/local/tmp/mila-toolbar-home-enabled.xml" "$OUT/toolbar-home-enabled.xml"
grep -Fq 'content-desc="Address bar"' "$OUT/toolbar-home-enabled.xml"

# The Split layout has a separate floating action pill below the address bar.
# It is visible when collapsed, but must disappear as soon as address editing
# begins and remain absent for search-engine selection and Android Copy.
grep -Fq 'content-desc="Floating browser actions toolbar"' "$OUT/toolbar-home-enabled.xml" || {
  echo "Split toolbar is missing its collapsed floating action pill."
  exit 1
}
tap_clickable_ancestor "$OUT/toolbar-home-enabled.xml" desc "Address bar"
wait_for_ui_text "Clear address" "split-omnibox-edit"
dump_ui "/data/local/tmp/mila-split-omnibox-edit.xml" "$OUT/split-omnibox-edit.xml"
adb shell screencap -p /sdcard/mila-split-omnibox-edit.png
adb pull /sdcard/mila-split-omnibox-edit.png "$OUT/split-omnibox-edit.png" >/dev/null
capture_gallery "22-split-omnibox-edit"
assert_split_omnibox_clean() {
  local xml="$1"
  if grep -Fq 'content-desc="Floating browser actions toolbar"' "$xml" ||
     grep -Eq 'content-desc="Tabs, [0-9]+ open"|content-desc="More tools"|content-desc="Reload"|content-desc="Home"|content-desc="Back"' "$xml"; then
    echo "The Split floating navigation actions must be hidden while editing the omnibox: $xml"
    exit 1
  fi
}
assert_split_omnibox_clean "$OUT/split-omnibox-edit.xml"

tap_clickable_ancestor "$OUT/split-omnibox-edit.xml" desc "Google search engine"
wait_for_ui_text "Bing" "split-omnibox-provider-picker"
dump_ui "/data/local/tmp/mila-split-omnibox-provider-picker.xml" "$OUT/split-omnibox-provider-picker.xml"
adb shell screencap -p /sdcard/mila-split-omnibox-provider-picker.png
adb pull /sdcard/mila-split-omnibox-provider-picker.png "$OUT/split-omnibox-provider-picker.png" >/dev/null
capture_gallery "23-split-omnibox-provider"
assert_split_omnibox_clean "$OUT/split-omnibox-provider-picker.xml"
tap_node "$OUT/split-omnibox-provider-picker.xml" text "Bing"
wait_for_ui_text "Bing search engine" "split-omnibox-bing-selected"
dump_ui "/data/local/tmp/mila-split-omnibox-bing-selected.xml" "$OUT/split-omnibox-bing-selected.xml"
assert_split_omnibox_clean "$OUT/split-omnibox-bing-selected.xml"
tap_clickable_ancestor "$OUT/split-omnibox-bing-selected.xml" desc "Bing search engine"
wait_for_ui_text "Google" "split-omnibox-restore-google-picker"
dump_ui "/data/local/tmp/mila-split-omnibox-restore-google-picker.xml" "$OUT/split-omnibox-restore-google-picker.xml"
tap_node "$OUT/split-omnibox-restore-google-picker.xml" text "Google"
wait_for_ui_text "Clear address" "split-omnibox-google-restored"
dump_ui "/data/local/tmp/mila-split-omnibox-google-restored.xml" "$OUT/split-omnibox-google-restored.xml"
assert_split_omnibox_clean "$OUT/split-omnibox-google-restored.xml"

# Long-press a word in the address editor to expose Android's native text
# selection toolbar. Copy must not bring the browser action pill back.
address_edit_center="$(find_center "$OUT/split-omnibox-google-restored.xml" class "android.widget.EditText")"
read -r copy_x copy_y <<< "$address_edit_center"
# Start from the caret and issue one native long-press. Avoid double-tapping
# first, since a selected word turns the next long-press into drag-and-drop.
adb shell input tap "$copy_x" "$copy_y"
sleep 0.25
adb shell input swipe "$copy_x" "$copy_y" "$copy_x" "$copy_y" 1500
sleep 0.8
dump_ui "/data/local/tmp/mila-split-omnibox-copy-menu.xml" "$OUT/split-omnibox-copy-menu.xml"
adb shell screencap -p /sdcard/mila-split-omnibox-copy.png
adb pull /sdcard/mila-split-omnibox-copy.png "$OUT/split-omnibox-copy.png" >/dev/null
capture_gallery "24-split-omnibox-copy"
assert_split_omnibox_clean "$OUT/split-omnibox-copy-menu.xml"
tap_native_copy_action "$OUT/split-omnibox-copy.png" "$OUT/split-omnibox-google-restored.xml" "split-omnibox"

# A tap on the page exits address editing. The split action pill should return
# only after the selection/keyboard interaction has ended.
display_size="$(adb shell wm size | sed -n 's/.*size: //p' | tail -n 1 | tr -d '\r')"
display_width="${display_size%x*}"
display_height="${display_size#*x}"
adb shell input tap 2 "$((display_height / 2))"
sleep 0.5
dump_ui "/data/local/tmp/mila-split-omnibox-collapsed-again.xml" "$OUT/split-omnibox-collapsed-again.xml"
grep -Fq 'content-desc="Floating browser actions toolbar"' "$OUT/split-omnibox-collapsed-again.xml" || {
  echo "The split floating action pill did not return after leaving omnibox edit mode."
  exit 1
}

grep -Eq 'content-desc="Tabs, [0-9]+ open"' "$OUT/toolbar-home-enabled.xml" || {
  echo "The live Tabs counter is missing after enabling toolbar actions."
  exit 1
}
grep -Fq 'content-desc="Back"' "$OUT/toolbar-home-enabled.xml" || {
  echo "Enabling Back in Appearance did not expose the Back toolbar action."
  exit 1
}
grep -Fq 'content-desc="Home"' "$OUT/toolbar-home-enabled.xml" || {
  echo "Enabling Home in Appearance did not expose the Home toolbar action."
  exit 1
}
grep -Fq 'content-desc="More tools"' "$OUT/toolbar-home-enabled.xml"

# Settings is a searchable hub. Exercise its search, privacy and website-behavior subpages.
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
  echo "Settings entry is missing from the browser tools sheet."
  exit 1
fi
tap_node "$settings_menu_xml" desc "Settings"
wait_for_ui_text "Search &amp; home" "settings-root"
dump_ui "/data/local/tmp/mila-settings-root.xml" "$OUT/settings-root.xml"
for category in "Appearance" "Search &amp; home" "Privacy &amp; security" "Website behavior" "Performance" "About"; do
  grep -Fq "$category" "$OUT/settings-root.xml" || {
    echo "Settings is missing category $category."
    exit 1
  }
done
adb shell screencap -p /sdcard/mila-settings.png
adb pull /sdcard/mila-settings.png "$OUT/settings.png" >/dev/null
capture_gallery "09-settings-root"
assert_not_black_screen "$OUT/settings.png" "Settings landing page"

grep -Fq 'content-desc="Search settings"' "$OUT/settings-root.xml" || {
  echo "Settings root is missing its icon-only search action."
  exit 1
}
if grep -Fq 'text="Search settings"' "$OUT/settings-root.xml"; then
  echo "Settings search field is visible before the search icon is tapped."
  exit 1
fi
tap_node "$OUT/settings-root.xml" desc "Search settings"
wait_for_ui_text "Search settings" "settings-search-expanded"
dump_ui "/data/local/tmp/mila-settings-search-expanded.xml" "$OUT/settings-search-expanded.xml"
grep -Fq 'text="Search settings"' "$OUT/settings-search-expanded.xml" || {
  echo "Tapping the Settings magnifier did not expand the search field."
  exit 1
}
tap_node "$OUT/settings-search-expanded.xml" text "Search settings"
type_text_in_chunks "Data Saver"
wait_for_ui_text "Performance" "settings-search-data-saver"
dump_ui "/data/local/tmp/mila-settings-search-data-saver.xml" "$OUT/settings-search-data-saver.xml"
grep -Fq 'Performance' "$OUT/settings-search-data-saver.xml" || {
  echo "Settings search did not find Performance for Data Saver."
  exit 1
}
tap_node "$OUT/settings-search-data-saver.xml" desc "Close settings search"
sleep 0.4
dump_ui "/data/local/tmp/mila-settings-search-collapsed.xml" "$OUT/settings-root.xml"
if grep -Fq 'text="Search settings"' "$OUT/settings-root.xml"; then
  echo "Closing Settings search left the search field expanded."
  exit 1
fi

tap_node "$OUT/settings-root.xml" text "Search & home"
wait_for_ui_text "Search engine" "settings-search-inline"
dump_ui "/data/local/tmp/mila-settings-search-inline.xml" "$OUT/settings-search.xml"
grep -Fq "Search engine" "$OUT/settings-search.xml"
tap_node "$OUT/settings-search.xml" text "Search & home"
wait_for_ui_text "Privacy &amp; security" "settings-privacy-root"
dump_ui "/data/local/tmp/mila-settings-privacy-root.xml" "$OUT/settings-privacy-root.xml"
tap_node "$OUT/settings-privacy-root.xml" text "Privacy & security"
wait_for_ui_text "Safe Browsing" "settings-privacy"
dump_ui "/data/local/tmp/mila-settings-privacy.xml" "$OUT/settings-privacy.xml"
grep -Fq "Safe Browsing" "$OUT/settings-privacy.xml"
grep -Fq "Third-party cookies" "$OUT/settings-privacy.xml"
grep -Fq 'content-desc="Collapse Privacy & security"' "$OUT/settings-privacy.xml"
tap_node "$OUT/settings-privacy.xml" text "Clear browsing data"
wait_for_ui_text "Downloaded files" "settings-clear-data"
dump_ui "/data/local/tmp/mila-settings-clear-data.xml" "$OUT/settings-clear-data.xml"
for item in "History" "Cookies, cache &amp; site data" "Downloaded files" "Offline reading list"; do
  grep -Fq "$item" "$OUT/settings-clear-data.xml" || {
    echo "Clear browsing data is missing $item."
    exit 1
  }
done
tap_node "$OUT/settings-clear-data.xml" text "Cancel"
wait_for_ui_text "Safe Browsing" "settings-privacy-after-clear-dismiss"
dump_ui "/data/local/tmp/mila-settings-privacy-after-clear.xml" "$OUT/settings-privacy-after-clear.xml"
tap_node "$OUT/settings-privacy-after-clear.xml" text "Privacy & security"
wait_for_ui_text "Website behavior" "settings-website-root"
dump_ui "/data/local/tmp/mila-settings-website-root.xml" "$OUT/settings-website-root.xml"
tap_node "$OUT/settings-website-root.xml" text "Website behavior"
wait_for_ui_text "Pop-up windows" "settings-website"
dump_ui "/data/local/tmp/mila-settings-website.xml" "$OUT/settings-website.xml"
capture_gallery "19-settings-website-behavior"
for setting in "JavaScript" "Pop-up windows" "Load images"; do
  grep -Fq "$setting" "$OUT/settings-website.xml" || {
    echo "Website behavior settings page is missing $setting."
    exit 1
  }
done
tap_node "$OUT/settings-website.xml" text "Website behavior"
wait_for_ui_text "Performance" "settings-after-website-root"
dump_ui "/data/local/tmp/mila-settings-after-website.xml" "$OUT/settings-after-website.xml"
tap_node "$OUT/settings-after-website.xml" text "Performance"
wait_for_ui_text "Block known trackers" "settings-performance"
dump_ui "/data/local/tmp/mila-settings-performance.xml" "$OUT/settings-performance.xml"
capture_gallery "20-settings-performance"
# Performance exposes only working controls; platform limitations live behind one guide.
for setting in "Data Saver" "Page cache" "Block known trackers"; do
  grep -Fq "$setting" "$OUT/settings-performance.xml" || {
    echo "Performance settings page is missing $setting."
    exit 1
  }
done
grep -Fq 'text="Settings"' "$OUT/settings-performance.xml"
grep -Fq 'content-desc="Collapse Performance"' "$OUT/settings-performance.xml"
tap_node "$OUT/settings-performance.xml" text "Data Saver"
sleep 0.35
data_saver_on_prefs="$(read_browser_prefs)"
python3 - "$data_saver_on_prefs" <<'PY'
import sys, xml.etree.ElementTree as ET
root = ET.fromstring(sys.argv[1])
node = root.find("./boolean[@name='dataSaverEnabled']")
if node is None or node.attrib.get("value") != "true":
    raise SystemExit("Turning Data Saver on did not persist dataSaverEnabled=true.")
PY
dump_ui "/data/local/tmp/mila-settings-performance-data-saver-on.xml" "$OUT/settings-performance-data-saver-on.xml"
tap_node "$OUT/settings-performance-data-saver-on.xml" text "Data Saver"
sleep 0.35
data_saver_off_prefs="$(read_browser_prefs)"
python3 - "$data_saver_off_prefs" <<'PY'
import sys, xml.etree.ElementTree as ET
root = ET.fromstring(sys.argv[1])
node = root.find("./boolean[@name='dataSaverEnabled']")
if node is None or node.attrib.get("value") != "false":
    raise SystemExit("Turning Data Saver off did not persist dataSaverEnabled=false.")
PY
if grep -Fq 'Reduce page blur' "$OUT/settings-performance.xml" || grep -Fq 'App animations' "$OUT/settings-performance.xml"; then
  echo "Visual motion/page-surface controls should live only under Appearance."
  exit 1
fi
grep -Fq 'App animations' "$OUT/appearance-motion.xml" || {
  echo "App animations was not verified under Settings -> Appearance -> Motion & surfaces."
  exit 1
}
tap_node "$OUT/settings-performance.xml" text "Performance"
wait_for_ui_text "About" "settings-after-performance-root"
dump_ui "/data/local/tmp/mila-settings-after-performance.xml" "$OUT/settings-after-performance-root.xml"
tap_node "$OUT/settings-after-performance-root.xml" text "About"
wait_for_ui_text "Version 0.52.0" "settings-about-version"
dump_ui "/data/local/tmp/mila-settings-about.xml" "$OUT/settings-about.xml"
grep -Fq 'Version 0.52.0' "$OUT/settings-about.xml" || {
  echo "About does not display the actual app version in its action subtitle."
  exit 1
}
grep -Fq 'content-desc="Collapse About"' "$OUT/settings-about.xml"
tap_node "$OUT/settings-about.xml" text "About"
wait_for_ui_text "Search &amp; home" "settings-after-about-root"
press_system_back
sleep 1

echo "[7/10] Verify User Script write/editor screen"
open_more_menu "scripts-editor"
scripts_menu_xml="$OUT/scripts-editor-more.xml"
scripts_entry_visible=false
for attempt in $(seq 1 8); do
  if grep -Fq 'content-desc="User scripts"' "$scripts_menu_xml"; then
    scripts_entry_visible=true
    break
  fi
  adb shell input swipe "$((display_width / 2))" "$((display_height * 4 / 5))" "$((display_width / 2))" "$((display_height / 4))" 450
  sleep 0.5
  dump_ui "/data/local/tmp/mila-scripts-menu-visible.xml" "$OUT/scripts-menu-visible.xml"
  scripts_menu_xml="$OUT/scripts-menu-visible.xml"
done
if [[ "$scripts_entry_visible" != true ]]; then
  echo "User scripts action is not reachable from the browser tools sheet."
  exit 1
fi
tap_node "$scripts_menu_xml" desc "User scripts"
sleep 2
dump_ui /sdcard/mila-scripts.xml "$OUT/scripts.xml"
tap_node "$OUT/scripts.xml" text "Write"
sleep 2
dump_ui /sdcard/mila-script-editor.xml "$OUT/script-editor.xml"
grep -q 'JavaScript' "$OUT/script-editor.xml"
adb shell screencap -p /sdcard/mila-script-editor.png
adb pull /sdcard/mila-script-editor.png "$OUT/script-editor.png" >/dev/null
center="$(find_center "$OUT/script-editor.xml" text "Match pattern")"
read -r mx my <<< "$center"
adb shell input tap "$mx" "$my"
# Wait for the Compose text field to actually own focus before sending the first
# URL character. On API 36 a fast first keystroke can be dropped during IME focus.
wait_for_focused_edit_text_ready "userscript-match"
type_text_in_chunks 'http://127.0.0.1/userscript-target.html'
wait_for_focused_edit_text_exact 'http://127.0.0.1/userscript-target.html' "userscript-match-entered"
press_system_back
sleep 1
dump_ui "/data/local/tmp/mila-script-editor-pattern.xml" "$OUT/script-editor-pattern.xml"
center="$(find_center "$OUT/script-editor-pattern.xml" text "JavaScript")"
read -r jx jy <<< "$center"
adb shell input tap "$jx" "$jy"
wait_for_focused_edit_text_ready "userscript-code"
type_text_in_chunks 'document.body.innerHTML=12345'
wait_for_focused_edit_text_exact 'document.body.innerHTML=12345' "userscript-code-entered"
press_system_back
sleep 1
display_size="$(adb shell wm size | sed -n 's/.*size: //p' | tail -n 1 | tr -d '\r')"
display_width="${display_size%x*}"
display_height="${display_size#*x}"
adb shell input swipe "$((display_width / 2))" "$((display_height * 4 / 5))" "$((display_width / 2))" "$((display_height / 4))" 450
sleep 1
dump_ui /data/local/tmp/mila-script-editor-ready.xml "$OUT/script-editor-ready.xml"
# The Enabled row is disabled until the match pattern validates. Fail at this
# point with the hierarchy if the editor did not accept the exact pattern.
python3 - "$OUT/script-editor-ready.xml" <<'PY'
import sys, xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot()
labels = [n for n in root.iter("node") if n.attrib.get("text") == "Enabled"]
if len(labels) != 1:
    raise SystemExit("Expected one Enabled row in the userscript editor.")
parent = next((p for p in root.iter("node") if labels[0] in list(p)), None)
if parent is None or parent.attrib.get("enabled") != "true":
    raise SystemExit("Enabled row stayed disabled; the userscript match pattern did not validate.")
PY
tap_node "$OUT/script-editor-ready.xml" text "Enabled"
sleep 0.5
dump_ui "/data/local/tmp/mila-script-editor-enabled-state.xml" "$OUT/script-editor-enabled-state.xml"
python3 - "$OUT/script-editor-enabled-state.xml" <<'PY'
import sys, xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot()
switches = [n for n in root.iter("node") if n.attrib.get("checkable") == "true"]
if not switches or switches[0].attrib.get("checked") != "true":
    raise SystemExit("Tapping Enabled did not turn the userscript on.")
PY
save_button_visible=false
for attempt in $(seq 1 8); do
  dump_ui "/data/local/tmp/mila-script-editor-enabled.xml" "$OUT/script-editor-enabled.xml"
  if grep -Fq 'text="Save script"' "$OUT/script-editor-enabled.xml"; then
    save_button_visible=true
    break
  fi
  # Start inside the editor's scroll container, not on the Enabled switch row.
  adb shell input swipe "$((display_width / 2))" "$((display_height * 3 / 4))" "$((display_width / 2))" "$((display_height / 4))" 450
  sleep 0.5
done
if [[ "$save_button_visible" != true ]]; then
  echo "Save script did not become visible after scrolling the editor."
  cat "$OUT/script-editor-enabled.xml"
  exit 1
fi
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
adb shell screencap -p /sdcard/mila-popup-launch-before.png
adb pull /sdcard/mila-popup-launch-before.png "$OUT/popup-launch-before.png" >/dev/null
tap_node "$OUT/popup-launch.xml" text "Open authentication popup"
wait_for_saved_url "popup-target.html" "popup-target"
wait_for_ui_text "OAUTH_POPUP_READY" "popup-target"
adb shell screencap -p /sdcard/mila-popup-target.png
adb pull /sdcard/mila-popup-target.png "$OUT/popup-target.png" >/dev/null
assert_not_black_screen "$OUT/popup-target.png" "Authentication popup"
dump_ui /sdcard/mila-popup-target.xml "$OUT/popup-target.xml"
# Close the user-gesture popup through the browser's native tab grid. WebView's
# accessibility tree does not reliably expose page buttons on every provider.
open_tabs_from_toolbar "popup-close"
popup_tabs="$OUT/popup-close-tabs.xml"
popup_tab_count="$(grep -o 'content-desc="Close tab"' "$popup_tabs" | wc -l)"
if (( popup_tab_count < 2 )); then
  echo "The authentication popup was not present as a separate tab in its opener's profile."
  exit 1
fi
tap_node "$popup_tabs" desc "Close tab"
sleep 1
dump_ui /sdcard/mila-popup-close-confirm.xml "$OUT/popup-close-confirm.xml"
tap_node "$OUT/popup-close-confirm.xml" text "Close tab"
sleep 2
# Closing the active popup selects its opener and selectTab() also dismisses
# the Profiles sheet. An additional Android Back press would navigate away
# from the opener and invalidate this return-to-opener assertion.
dump_ui /sdcard/mila-popup-return.xml "$OUT/popup-return.xml"
adb shell screencap -p /sdcard/mila-popup-return.png
adb pull /sdcard/mila-popup-return.png "$OUT/popup-return.png" >/dev/null
grep -Fq 'text="Popup test"' "$OUT/popup-return.xml" || {
  echo "Closing the authentication popup did not reselect its original opener tab."
  cat "$OUT/popup-return.xml"
  exit 1
}
python3 - "$OUT/popup-launch-before.png" "$OUT/popup-return.png" <<'PY'
import sys
import numpy as np
from PIL import Image
before = np.asarray(Image.open(sys.argv[1]).convert("RGB"))
after = np.asarray(Image.open(sys.argv[2]).convert("RGB"))
if before.shape != after.shape:
    raise SystemExit(f"Popup opener screenshot dimensions changed: {before.shape} -> {after.shape}")
top, bottom = int(before.shape[0] * 0.12), int(before.shape[0] * 0.94)
before_page, after_page = before[top:bottom], after[top:bottom]
before_ink = int(np.count_nonzero(np.max(before_page, axis=2) < 165))
after_ink = int(np.count_nonzero(np.max(after_page, axis=2) < 165))
print(f"Popup opener rendered pixels: before={before_ink}, after={after_ink}")
if before_ink < 150 or after_ink < max(120, int(before_ink * 0.20)):
    raise SystemExit("The opener tab was selected but its page content did not repaint after popup close.")
PY
wait_for_saved_url "popup-launch.html" "popup-return"

# window.open() called from a timer has no user gesture. It must still open
# as a visible profile-scoped tab while the Pop-up windows setting is enabled.
start_activity com.milagro.browser/.browser.BrowserActivity -a android.intent.action.VIEW -d 'http://127.0.0.1:8765/popup-script-launch.html' >/dev/null || {
  echo "The timer-popup launch intent returned nonzero; verifying that the resumed BrowserActivity received it."
}
wait_for_saved_url "popup-script-launch.html" "popup-script-launch"
# The delayed window.open can switch the active tab to its popup before the
# opener's document title is exposed in UiAutomator. Wait for the popup itself,
# then assert the browser WebView is visible and no Compose sheet covers it.
wait_for_saved_url "popup-target.html" "popup-script-target"
wait_for_ui_text "OAUTH_POPUP_READY" "popup-script-target" 60
dump_ui /sdcard/mila-popup-script-target-visible.xml "$OUT/popup-script-target-visible.xml"
if grep -Fq 'content-desc="Close sheet"' "$OUT/popup-script-target-visible.xml"; then
  echo "The timer-created popup is still covered by a Profiles or Tools sheet."
  exit 1
fi
if ! grep -Fq 'class="android.webkit.WebView"' "$OUT/popup-script-target-visible.xml"; then
  echo "The timer-created popup readiness marker was saved, but no WebView is visible."
  exit 1
fi
adb shell screencap -p /sdcard/mila-popup-script-target.png
adb pull /sdcard/mila-popup-script-target.png "$OUT/popup-script-target.png" >/dev/null
assert_not_black_screen "$OUT/popup-script-target.png" "Timer-created JavaScript popup"
dump_ui /sdcard/mila-popup-script-target.xml "$OUT/popup-script-target.xml"
# Close the popup through the same two-column Profiles tab grid users see.
# A page-level "Close popup" accessibility node is provider/page dependent and
# is not a reliable way to test the browser's native popup-tab lifecycle.
open_tabs_from_toolbar "popup-script-close"
popup_script_tabs="$OUT/popup-script-close-tabs.xml"
popup_script_tab_count="$(grep -o 'content-desc="Close tab"' "$popup_script_tabs" | wc -l)"
if (( popup_script_tab_count < 2 )); then
  echo "The timer-created popup was not present as a separate tab in its opener's profile."
  exit 1
fi
# WebChromeClient inserts the popup at the front of the same profile's tab list.
tap_node "$popup_script_tabs" desc "Close tab"
sleep 1
dump_ui /sdcard/mila-popup-script-close-confirm.xml "$OUT/popup-script-close-confirm.xml"
tap_node "$OUT/popup-script-close-confirm.xml" text "Close tab"
sleep 2
# Closing the active child tab selects its opener and selectTab() dismisses
# the Profiles sheet. A further Android Back press would leave the opener and
# navigate to another tab, so assert the opener immediately after the close.
wait_for_saved_url "popup-script-launch.html" "popup-script-return"
dump_ui /sdcard/mila-popup-script-return.xml "$OUT/popup-script-return.xml"
grep -q 'Delayed popup test' "$OUT/popup-script-return.xml" || {
  echo "Closing the script-created popup from Profiles did not restore its opener."
  exit 1
}

# Seed Personal's profile store and prove a second profile cannot see it.
switch_profile_from_toolbar "profile-before-seed" "Personal"
open_tabs_from_toolbar "tabs-personal-seed"
tap_new_tab_from_profile_sheet "$OUT/tabs-personal-seed-tabs.xml" "personal-seed"
sleep 2
dump_ui "/data/local/tmp/mila-personal-seed-home.xml" "$OUT/personal-seed-home.xml"
center="$(find_center "$OUT/personal-seed-home.xml" class "android.widget.EditText")"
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
  center="$(find_center "$OUT/qa-profile-home.xml" class "android.widget.EditText")"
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
  center="$(find_center "$OUT/personal-check-home.xml" class "android.widget.EditText")"
  read -r owner_x owner_y <<< "$center"
  adb shell input tap "$owner_x" "$owner_y"
  type_text_in_chunks 'http://127.0.0.1:8765/storage-check.html'
  adb shell input keyevent 66
  wait_for_ui_text "PERSONAL_STORAGE_INTACT" "personal-storage-after-profile"
fi

echo "Verify Downloads are isolated by the originating browser profile"
start_activity com.milagro.browser/.browser.BrowserActivity -a android.intent.action.VIEW -d 'http://127.0.0.1:8765/download-target.html' >/dev/null
wait_for_saved_url "download-target.html" "download-fixture-page"
wait_for_ui_text "DOWNLOAD_FIXTURE_READY" "download-fixture-page"
# The readiness marker and button share a prefix. Wait for the actual enabled
# clickable WebView node before tapping; an early accessibility snapshot may
# contain only the static readiness marker while the button subtree is pending.
download_button_ready=false
for attempt in $(seq 1 20); do
  dump_ui /sdcard/mila-download-target.xml "$OUT/download-target.xml"
  if python3 - "$OUT/download-target.xml" <<'PY'
import sys, xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot()
ready = any(
    node.attrib.get("content-desc") == "DOWNLOAD_FIXTURE"
    and node.attrib.get("clickable") == "true"
    and node.attrib.get("enabled") == "true"
    for node in root.iter("node")
)
raise SystemExit(0 if ready else 1)
PY
  then
    download_button_ready=true
    break
  fi
  sleep 0.5
done
if [[ "$download_button_ready" != true ]]; then
  echo "The download fixture's clickable button did not appear in the WebView accessibility tree."
  cat "$OUT/download-target.xml"
  exit 1
fi
tap_clickable_ancestor "$OUT/download-target.xml" desc "DOWNLOAD_FIXTURE"
wait_for_ui_text "mila-download-test.txt" "download-created"
dump_ui /sdcard/mila-downloads-personal.xml "$OUT/downloads-personal.xml"
grep -q 'mila-download-test.txt' "$OUT/downloads-personal.xml" || {
  echo "The downloaded file is missing from the Personal Downloads screen."
  exit 1
}
assert_download_scope_help "$OUT/downloads-personal.xml" "downloads-personal" "This profile: Personal"
if grep -Fq 'text="Search downloads"' "$OUT/downloads-personal.xml"; then
  echo "Downloads search is permanently visible before the magnifier is tapped."
  exit 1
fi
tap_node "$OUT/downloads-personal.xml" desc "Search downloads"
wait_for_ui_text "Search downloads" "downloads-search-expanded"
dump_ui "/data/local/tmp/mila-downloads-search-expanded.xml" "$OUT/downloads-search-expanded.xml"
grep -Fq 'text="Search downloads"' "$OUT/downloads-search-expanded.xml" || {
  echo "The Downloads magnifier did not reveal its search field."
  exit 1
}
tap_node "$OUT/downloads-search-expanded.xml" desc "Close download search"
sleep 0.35
dump_ui "/data/local/tmp/mila-downloads-search-collapsed.xml" "$OUT/downloads-search-collapsed.xml"
if grep -Fq 'text="Search downloads"' "$OUT/downloads-search-collapsed.xml"; then
  echo "Downloads search did not collapse after tapping its close icon."
  exit 1
fi
# Enqueue a second file in the same Personal profile to prove the queue is
# multi-entry, not a one-download slot.
tap_node "$OUT/downloads-search-collapsed.xml" desc "Add download"
wait_for_ui_text "New download" "personal-second-download-dialog"
dump_ui "/data/local/tmp/mila-personal-second-download-dialog.xml" "$OUT/personal-second-download-dialog.xml"
tap_node "$OUT/personal-second-download-dialog.xml" text "https://example.com/file.zip"
type_text_in_chunks "http://127.0.0.1:8765/mila-download-test-2.txt"
tap_node "$OUT/personal-second-download-dialog.xml" text "Add to queue"
wait_for_ui_text "mila-download-test-2.txt" "personal-second-download-created"
dump_ui "/data/local/tmp/mila-downloads-personal-multi.xml" "$OUT/downloads-personal-multi.xml"
for file in "mila-download-test.txt" "mila-download-test-2.txt"; do
  grep -Fq "$file" "$OUT/downloads-personal-multi.xml" || {
    echo "Personal profile queue is missing $file after adding two transfers."
    exit 1
  }
done
assert_download_scope_help "$OUT/downloads-personal-multi.xml" "downloads-personal-multi" "This profile: Personal"

# Drive the real Fetch controls against an intentionally slow 8 MiB byte-range
# fixture: downloading -> paused -> resumed -> cancelled -> retried -> complete.
tap_node "$OUT/downloads-personal-multi.xml" desc "Add download"
wait_for_ui_text "New download" "personal-slow-controls-dialog"
dump_ui "/data/local/tmp/mila-personal-slow-controls-dialog.xml" "$OUT/personal-slow-controls-dialog.xml"
tap_node "$OUT/personal-slow-controls-dialog.xml" text "https://example.com/file.zip"
type_text_in_chunks "http://127.0.0.1:8765/mila-slow-controls.bin"
tap_node "$OUT/personal-slow-controls-dialog.xml" text "Add to queue"
wait_for_ui_text "mila-slow-controls.bin" "personal-slow-controls-created"
pause_control_visible=false
for attempt in $(seq 1 30); do
  dump_ui "/data/local/tmp/mila-personal-slow-controls-running.xml" "$OUT/personal-slow-controls-running.xml"
  if grep -Fq 'content-desc="Pause transfer"' "$OUT/personal-slow-controls-running.xml"; then
    pause_control_visible=true
    break
  fi
  sleep 0.25
done
if [[ "$pause_control_visible" != true ]]; then
  echo "The slow Fetch fixture never exposed its Pause action while active."
  cat "$OUT/personal-slow-controls-running.xml"
  exit 1
fi
tap_node "$OUT/personal-slow-controls-running.xml" desc "Pause transfer"
wait_for_ui_text "PAUSED" "personal-slow-controls-paused"
dump_ui "/data/local/tmp/mila-personal-slow-controls-paused.xml" "$OUT/personal-slow-controls-paused.xml"
grep -Fq 'content-desc="Resume transfer"' "$OUT/personal-slow-controls-paused.xml" || {
  echo "Pausing the active Fetch transfer did not expose Resume."
  cat "$OUT/personal-slow-controls-paused.xml"
  exit 1
}
tap_node "$OUT/personal-slow-controls-paused.xml" desc "Resume transfer"
resume_active=false
for attempt in $(seq 1 30); do
  dump_ui "/data/local/tmp/mila-personal-slow-controls-resumed.xml" "$OUT/personal-slow-controls-resumed.xml"
  if grep -Fq 'content-desc="Cancel transfer"' "$OUT/personal-slow-controls-resumed.xml"; then
    resume_active=true
    break
  fi
  sleep 0.25
done
if [[ "$resume_active" != true ]]; then
  echo "Resuming the paused Fetch transfer did not return it to an active/cancellable state."
  cat "$OUT/personal-slow-controls-resumed.xml"
  exit 1
fi
tap_node "$OUT/personal-slow-controls-resumed.xml" desc "Cancel transfer"
wait_for_ui_text "CANCELLED" "personal-slow-controls-cancelled"
dump_ui "/data/local/tmp/mila-personal-slow-controls-cancelled.xml" "$OUT/personal-slow-controls-cancelled.xml"
grep -Fq 'content-desc="Retry transfer"' "$OUT/personal-slow-controls-cancelled.xml" || {
  echo "Cancelling the Fetch transfer did not expose Retry."
  cat "$OUT/personal-slow-controls-cancelled.xml"
  exit 1
}
tap_node "$OUT/personal-slow-controls-cancelled.xml" desc "Retry transfer"
slow_retry_complete=false
for attempt in $(seq 1 120); do
  dump_ui "/data/local/tmp/mila-personal-slow-controls-retried.xml" "$OUT/personal-slow-controls-retried.xml"
  if python3 - "$OUT/personal-slow-controls-retried.xml" <<'PY'
import sys, xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot()
def text_below(node):
    return " ".join(child.attrib.get("text", "") for child in node.iter("node"))
for node in root.iter("node"):
    row = text_below(node)
    if "mila-slow-controls.bin" in row and "COMPLETE" in row:
        raise SystemExit(0)
raise SystemExit(1)
PY
  then
    slow_retry_complete=true
    break
  fi
  sleep 1
done
if [[ "$slow_retry_complete" != true ]]; then
  echo "Retrying the cancelled Fetch transfer did not reach Complete."
  cat "$OUT/personal-slow-controls-retried.xml"
  exit 1
fi
echo "Fetch state transitions verified on device: Downloading -> Paused -> Downloading -> Cancelled -> Retried -> Complete."

# Exercise the built-in parallel range downloader with a deterministic 1 MiB file.
tap_node "$OUT/downloads-personal-multi.xml" desc "Add download"
wait_for_ui_text "New download" "personal-range-download-dialog"
dump_ui "/data/local/tmp/mila-personal-range-download-dialog.xml" "$OUT/personal-range-download-dialog.xml"
tap_node "$OUT/personal-range-download-dialog.xml" text "https://example.com/file.zip"
type_text_in_chunks "http://127.0.0.1:8765/mila-range-16.bin"
tap_node "$OUT/personal-range-download-dialog.xml" text "Add to queue"
wait_for_ui_text "mila-range-16.bin" "personal-range-download-created"
range_complete=false
for attempt in $(seq 1 100); do
  dump_ui "/data/local/tmp/mila-personal-range-download-progress.xml" "$OUT/personal-range-download-progress.xml"
  if python3 - "$OUT/personal-range-download-progress.xml" <<'PY'
import sys, xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot()
def descendants_text(node):
    return " ".join(child.attrib.get("text", "") for child in node.iter("node"))
for node in root.iter("node"):
    value = descendants_text(node)
    if "mila-range-16.bin" in value and "COMPLETE" in value:
        raise SystemExit(0)
raise SystemExit(1)
PY
  then
    range_complete=true
    break
  fi
  sleep 1
done
if [[ "$range_complete" != true ]]; then
  echo "The 16-part range fixture did not reach Complete in the Personal queue."
  cat "$OUT/personal-range-download-progress.xml"
  exit 1
fi
python3 - /tmp/mila-download-range-requests.log "$OUT/mila-range-16-expected.sha256" <<'PY'
import hashlib, pathlib, re, sys
log = pathlib.Path(sys.argv[1])
if not log.exists():
    raise SystemExit("The range fixture did not record any HTTP Range requests.")
parts = []
for line in log.read_text(encoding="ascii").splitlines():
    match = re.fullmatch(r"(\d+)-(\d+)", line.strip())
    if match:
        start, end = map(int, match.groups())
        if end > start: parts.append((start, end))
expected = [(index * 65536, (index + 1) * 65536 - 1) for index in range(16)]
actual = sorted(set(parts))
if len(actual) != 16 or actual != expected:
    raise SystemExit(f"Expected 16 exact contiguous 64 KiB byte ranges; saw {len(actual)} unique slices: {actual}")
payload = bytes((index * 31 + 17) & 0xFF for index in range(1024 * 1024))
pathlib.Path(sys.argv[2]).write_text(hashlib.sha256(payload).hexdigest(), encoding="ascii")
print("Fetch requested all 16 contiguous byte ranges for the same 1 MiB file.")
PY
expected_range_sha="$(cat "$OUT/mila-range-16-expected.sha256")"
download_file_path="$(adb shell "find /sdcard/Android/data/com.milagro.browser/files/Download/profile-personal -maxdepth 1 -type f -name '*__mila-range-16.bin' -print 2>/dev/null | head -n 1" | tr -d '\r')"
if [[ -z "$download_file_path" ]]; then
  download_file_path="$(adb shell run-as com.milagro.browser sh -c "find /sdcard/Android/data/com.milagro.browser/files/Download/profile-personal -maxdepth 1 -type f -name '*__mila-range-16.bin' -print 2>/dev/null | head -n 1" 2>/dev/null | tr -d '\r')"
fi
if [[ -z "$download_file_path" ]]; then
  echo "The completed range file could not be located in Personal's profile-specific download folder."
  exit 1
fi
adb pull "$download_file_path" "$OUT/mila-range-16.bin" >/dev/null
actual_range_sha="$(sha256sum "$OUT/mila-range-16.bin" | awk '{print $1}')"
if [[ "$actual_range_sha" != "$expected_range_sha" ]]; then
  echo "The 16-part parallel download checksum does not match the deterministic fixture."
  echo "Expected: $expected_range_sha"
  echo "Actual:   $actual_range_sha"
  exit 1
fi
echo "16-part range output checksum verified: $actual_range_sha."
tap_node "$OUT/personal-range-download-progress.xml" desc "Back"
sleep 1
dump_ui /sdcard/mila-browser-after-download.xml "$OUT/browser-after-download.xml"
# The current toolbar calls this destination "Tabs" (the old "Profiles" label
# belonged to a previous UI). Verify that Back returned to the active browser
# page with its address and tab controls still visible.
grep -Fq 'content-desc="Address bar"' "$OUT/browser-after-download.xml" || {
  echo "Back from Downloads did not return to the browser address toolbar."
  exit 1
}
grep -Eq 'content-desc="Tabs, [0-9]+ open"' "$OUT/browser-after-download.xml" || {
  echo "The browser live Tabs counter is missing after returning from Downloads."
  exit 1
}
grep -Fq 'text="Mila Downloads Test"' "$OUT/browser-after-download.xml" || {
  echo "Back from Downloads did not restore the active Mila Downloads Test page."
  exit 1
}
if [[ "$PROFILE_CREATED" == true ]]; then
  switch_profile_from_toolbar "switch-qa-download" "QAProfile"
  open_more_menu "more-download-qa"
  ensure_menu_item_reachable "$OUT/more-download-qa-more.xml" "Downloads" "/sdcard/mila-more-download-qa-scroll.xml"
  tap_node "$OUT/more-download-qa-more.xml" desc "Downloads"
  sleep 2
  dump_ui /sdcard/mila-downloads-qa.xml "$OUT/downloads-qa.xml"
  if grep -q 'mila-download-test.txt' "$OUT/downloads-qa.xml" ||
     grep -q 'mila-download-test-2.txt' "$OUT/downloads-qa.xml" ||
     grep -q 'mila-range-16.bin' "$OUT/downloads-qa.xml"; then
    echo "QAProfile can see a download owned by Personal."
    exit 1
  fi
  grep -q 'No downloads' "$OUT/downloads-qa.xml" || {
    echo "QAProfile should have an empty Downloads view before starting its own transfer."
    exit 1
  }
  assert_download_scope_help "$OUT/downloads-qa.xml" "downloads-qa" "This profile: QAProfile"

  # Start a second real transfer through the built-in manager while QAProfile is
  # selected. Its queue must remain isolated from Personal despite the same name.
  tap_node "$OUT/downloads-qa.xml" desc "Add download"
  wait_for_ui_text "New download" "qa-manual-download-dialog"
  dump_ui "/data/local/tmp/mila-qa-manual-download-dialog.xml" "$OUT/qa-manual-download-dialog.xml"
  tap_node "$OUT/qa-manual-download-dialog.xml" text "https://example.com/file.zip"
  type_text_in_chunks "http://127.0.0.1:8765/mila-download-test.txt"
  tap_node "$OUT/qa-manual-download-dialog.xml" text "Add to queue"
  wait_for_ui_text "mila-download-test.txt" "qa-download-created"
  dump_ui "/data/local/tmp/mila-downloads-qa-created.xml" "$OUT/downloads-qa-created.xml"
  qa_download_count="$(grep -o 'mila-download-test.txt' "$OUT/downloads-qa-created.xml" | wc -l | tr -d ' ')"
  if (( qa_download_count != 1 )); then
    echo "QAProfile should show exactly its own Fetch transfer; found $qa_download_count rows."
    exit 1
  fi
  assert_download_scope_help "$OUT/downloads-qa-created.xml" "downloads-qa-created" "This profile: QAProfile"
  tap_node "$OUT/downloads-qa-created.xml" desc "Back"
  sleep 1
  switch_profile_from_toolbar "switch-personal-download" "Personal"
  open_more_menu "more-download-personal-after-qa"
  ensure_menu_item_reachable "$OUT/more-download-personal-after-qa-more.xml" "Downloads" "/sdcard/mila-more-download-personal-after-qa-scroll.xml"
  tap_node "$OUT/more-download-personal-after-qa-more.xml" desc "Downloads"
  wait_for_ui_text "mila-download-test.txt" "personal-download-after-qa"
  dump_ui "/data/local/tmp/mila-downloads-personal-after-qa.xml" "$OUT/downloads-personal-after-qa.xml"
  personal_download_count="$(grep -o 'mila-download-test.txt' "$OUT/downloads-personal-after-qa.xml" | wc -l | tr -d ' ')"
  if (( personal_download_count != 1 )) ||
     ! grep -Fq 'mila-download-test-2.txt' "$OUT/downloads-personal-after-qa.xml" ||
     ! grep -Fq 'mila-range-16.bin' "$OUT/downloads-personal-after-qa.xml"; then
    echo "Personal must retain both of its own transfers after QAProfile downloads a same-named file."
    exit 1
  fi
  assert_download_scope_help "$OUT/downloads-personal-after-qa.xml" "downloads-personal-after-qa" "This profile: Personal"
  tap_node "$OUT/downloads-personal-after-qa.xml" desc "Back"
  sleep 1
fi

# Snapshot Personal's existing thumbnails before opening Private Mode.
private_preview_before=""
for attempt in 1 2 3 4; do
  private_preview_before="$(list_shared_preview_files)"
  sleep 1
  private_preview_stable="$(list_shared_preview_files)"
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
center="$(find_center "$OUT/private-home.xml" class "android.widget.EditText")"
read -r private_sx private_sy <<< "$center"
adb shell input tap "$private_sx" "$private_sy"
sleep 1
type_text_in_chunks 'http://127.0.0.1:8765/storage-check.html'
adb shell input keyevent 66
wait_for_ui_text "PRIVATE_STORAGE_EMPTY" "private-storage"

# Private Mode has a separate in-memory Downloads queue. It must not see
# the existing Personal DownloadManager entry.
open_more_menu "private-download-menu"
# Downloads is near the bottom of the lazy More tools grid. Scroll it into the
# accessibility tree before asserting that Private Mode exposes the action.
ensure_menu_item_reachable "$OUT/private-download-menu-more.xml" "Downloads" "/sdcard/mila-private-download-menu-scroll.xml"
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
assert_download_scope_help "$OUT/private-downloads.xml" "private-downloads" "Private session only"
if grep -q 'mila-download-test.txt' "$OUT/private-downloads.xml"; then
  echo "Private Mode exposed a Personal-profile transfer entry."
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
press_system_back
sleep 4
adb shell screencap -p /sdcard/mila-private-after-close.png
adb pull /sdcard/mila-private-after-close.png "$OUT/private-after-close.png" >/dev/null
private_top="$(adb shell dumpsys activity activities | grep -E 'mResumedActivity|topResumedActivity' | tail -n 1 || true)"
printf 'Private activity after closing a tab: %s\n' "$private_top"
grep -q 'PrivateBrowserActivity' <<< "$private_top"

# Seed persistent web storage inside this Private session. Reuse the same
# non-exported activity and navigate via the Private Tabs/New Tab UI.
open_private_new_tab_url 'http://127.0.0.1:8765/privatestorage.html' "private-session-seed" "PERSONAL_STORAGE_READY"
open_private_new_tab_url 'http://127.0.0.1:8765/privateswregister.html' "private-service-worker-register" "PRIVATE_SW_READY"
# A private download must be visible only in the private process queue and
# stored only in the private cache directory. It must not alter DownloadManager.
echo "Verify Private Mode downloads remain ephemeral and session-local"
open_private_new_tab_url 'http://127.0.0.1:8765/privatedownload.html' "private-download-fixture" "DOWNLOAD_FIXTURE_READY"
dump_ui /sdcard/mila-private-download-target.xml "$OUT/private-download-target.xml"
tap_node "$OUT/private-download-target.xml" text "DOWNLOAD_FIXTURE"
wait_for_ui_text "mila-download-test.txt" "private-download-created"
# DownloadListener switches to the Downloads screen when the private transfer starts.
dump_ui /sdcard/mila-private-downloads-created.xml "$OUT/private-downloads-created.xml"
assert_download_scope_help "$OUT/private-downloads-created.xml" "private-downloads-created" "Private session only"
private_download_count="$(grep -o 'mila-download-test.txt' "$OUT/private-downloads-created.xml" | wc -l | tr -d ' ')"
if (( private_download_count != 1 )); then
  echo "Expected exactly one private-only download record; found $private_download_count."
  exit 1
fi
# Keep run-as/find as a direct remote command. Wrapping a piped command in
# sh -c here loses the nested quoting through adb shell and can count the app
# data-root listing instead of files in the private-download directory.
if ! adb shell run-as com.milagro.browser test -d cache/mila-private-downloads; then
  echo "Private download cache directory was not created."
  exit 1
fi
private_cache_files="$(adb shell 'run-as com.milagro.browser find cache/mila-private-downloads -type f 2>/dev/null' | tr -d '\r')"
private_cache_count="$(printf '%s\n' "$private_cache_files" | awk 'NF { count++ } END { print count+0 }')"
if (( private_cache_count != 1 )); then
  echo "Expected one file in the private cache; found $private_cache_count."
  printf '%s\n' "$private_cache_files"
  exit 1
fi
tap_node "$OUT/private-downloads-created.xml" desc "Back"
sleep 2
private_preview_during_first="$(list_shared_preview_files)"
if [[ "$private_preview_during_first" != "$private_preview_before" ]]; then
  echo "Private Mode wrote or changed files in the shared tab-preview directory during the first session."
  echo "Shared preview file count before: $(printf '%s\n' "$private_preview_before" | awk 'NF { n++ } END { print n+0 }')"
  echo "Shared preview file count during: $(printf '%s\n' "$private_preview_during_first" | awk 'NF { n++ } END { print n+0 }')"
  diff -u <(printf '%s\n' "$private_preview_before") <(printf '%s\n' "$private_preview_during_first") || true
  exit 1
fi
open_more_menu "private-exit-menu"
ensure_menu_item_reachable "$OUT/private-exit-menu-more.xml" "Close private mode" "/sdcard/mila-private-exit-menu-scroll.xml"
tap_node "$OUT/private-exit-menu-more.xml" desc "Close private mode"
sleep 4
owner_top="$(adb shell dumpsys activity activities | grep -E 'mResumedActivity|topResumedActivity' | tail -n 1 || true)"
printf 'After explicit private close: %s\n' "$owner_top"
grep -q 'com.milagro.browser/.browser.BrowserActivity' <<< "$owner_top"
if adb shell run-as com.milagro.browser test -d cache/mila-private-downloads; then
  private_cache_after_close_files="$(adb shell 'run-as com.milagro.browser find cache/mila-private-downloads -type f 2>/dev/null' | tr -d '\r')"
else
  # Deleting the whole directory is the expected clean state.
  private_cache_after_close_files=""
fi
private_cache_after_close="$(printf '%s\n' "$private_cache_after_close_files" | awk 'NF { count++ } END { print count+0 }')"
if (( private_cache_after_close != 0 )); then
  echo "Private download files remained after the session closed: $private_cache_after_close"
  printf '%s\n' "$private_cache_after_close_files"
  exit 1
fi

# Personal must still see exactly its original OS-managed download, not the private file.
open_more_menu "private-personal-download-menu"
ensure_menu_item_reachable "$OUT/private-personal-download-menu-more.xml" "Downloads" "/sdcard/mila-private-personal-download-scroll.xml"
tap_node "$OUT/private-personal-download-menu-more.xml" desc "Downloads"
sleep 2
dump_ui "/data/local/tmp/mila-personal-downloads-after-private.xml" "$OUT/personal-downloads-after-private.xml"
personal_download_count="$(grep -o 'mila-download-test.txt' "$OUT/personal-downloads-after-private.xml" | wc -l | tr -d ' ')"
echo "Personal sees $personal_download_count shared download records after Private Mode closes."
if (( personal_download_count != 1 )); then
  echo "Private downloads leaked into the Personal profile transfer queue."
  echo "Visible matching records: $personal_download_count"
  exit 1
fi
tap_node "$OUT/personal-downloads-after-private.xml" desc "Back"
sleep 2
# Personal resumes after the first Private session and may legitimately capture
# its visible page again. Take a fresh, stable manifest before testing re-entry.
private_preview_before_second=""
for attempt in 1 2 3 4; do
  private_preview_before_second="$(list_shared_preview_files)"
  sleep 1
  private_preview_stable="$(list_shared_preview_files)"
  if [[ "$private_preview_before_second" == "$private_preview_stable" ]]; then
    private_preview_before_second="$private_preview_stable"
    break
  fi
  private_preview_before_second="$private_preview_stable"
done
open_private_mode_from_personal
open_private_new_tab_url 'http://127.0.0.1:8765/privateswclean.html' "private-service-worker-after-reentry" "PRIVATE_SW_CLEAN"
open_private_new_tab_url 'http://127.0.0.1:8765/privatestoragecheck.html' "private-session-after-reentry" "PRIVATE_STORAGE_EMPTY"
private_preview_during_second="$(list_shared_preview_files)"
if [[ "$private_preview_during_second" != "$private_preview_before_second" ]]; then
  echo "Private Mode wrote or changed files in the shared tab-preview directory during the second session."
  echo "Shared preview file count before: $(printf '%s\n' "$private_preview_before_second" | awk 'NF { n++ } END { print n+0 }')"
  echo "Shared preview file count during: $(printf '%s\n' "$private_preview_during_second" | awk 'NF { n++ } END { print n+0 }')"
  diff -u <(printf '%s\n' "$private_preview_before_second") <(printf '%s\n' "$private_preview_during_second") || true
  exit 1
fi
open_more_menu "private-second-exit-menu"
ensure_menu_item_reachable "$OUT/private-second-exit-menu-more.xml" "Close private mode" "/sdcard/mila-private-second-exit-menu-scroll.xml"
tap_node "$OUT/private-second-exit-menu-more.xml" desc "Close private mode"
sleep 4
owner_top="$(adb shell dumpsys activity activities | grep -E 'mResumedActivity|topResumedActivity' | tail -n 1 || true)"
printf 'After second private close: %s\n' "$owner_top"
grep -q 'com.milagro.browser/.browser.BrowserActivity' <<< "$owner_top"
adb shell screencap -p /sdcard/mila-owner-after-private.png
adb pull /sdcard/mila-owner-after-private.png "$OUT/owner-after-private.png" >/dev/null
assert_not_black_screen "$OUT/owner-after-private.png" "Personal browser after Private Mode"
start_activity com.milagro.browser/.browser.BrowserActivity -a android.intent.action.VIEW -d 'http://127.0.0.1:8765/storage-check.html' >/dev/null
wait_for_saved_url "storage-check.html" "owner-storage-check"
wait_for_ui_text "PERSONAL_STORAGE_INTACT" "owner-storage-after-private"
fi

# Add a unique, newest History entry so its deletion can be verified even
# when LazyColumn keeps the same number of visible rows after removing an item.
echo "Verify profile-scoped History deletion and clear confirmation"
start_activity com.milagro.browser/.browser.BrowserActivity -a android.intent.action.VIEW -d 'http://127.0.0.1:8765/history-delete-fixture.html' >/dev/null
wait_for_ui_text "MILA_HISTORY_DELETE_FIXTURE" "history-delete-fixture"
sleep 2
open_more_menu "history-management"
ensure_menu_item_reachable "$OUT/history-management-more.xml" "History" "/sdcard/mila-history-management-menu-scroll.xml"
tap_node "$OUT/history-management-more.xml" desc "History"
wait_for_ui_text "History" "history-management-screen"
dump_ui "/data/local/tmp/mila-history-management.xml" "$OUT/history-management.xml"
assert_screen_header_help "$OUT/history-management.xml" "history-management" "History" "Recent pages from this profile"
if ! grep -Fq 'history-delete-fixture.html' "$OUT/history-management.xml"; then
  echo "History did not record the unique deletion fixture page."
  exit 1
fi
if ! grep -Fq 'content-desc="Remove"' "$OUT/history-management.xml"; then
  echo "History entries did not expose individual Remove actions."
  exit 1
fi
# recordHistory inserts the latest visit at index zero, so the first Remove
# action belongs to the unique fixture page that was just opened.
tap_node "$OUT/history-management.xml" desc "Remove"
wait_for_ui_text "Undo" "history-single-remove-undo"
dump_ui "/data/local/tmp/mila-history-single-remove-undo.xml" "$OUT/history-single-remove-undo.xml"
grep -Fq 'text="Undo"' "$OUT/history-single-remove-undo.xml" || {
  echo "Removing a History row did not expose the Undo action."
  exit 1
}
tap_node "$OUT/history-single-remove-undo.xml" text "Undo"
wait_for_ui_text "history-delete-fixture.html" "history-single-remove-restored"
dump_ui "/data/local/tmp/mila-history-after-undo.xml" "$OUT/history-after-undo.xml"
grep -Fq 'history-delete-fixture.html' "$OUT/history-after-undo.xml" || {
  echo "Undo did not restore the exact removed History entry."
  exit 1
}
tap_node "$OUT/history-after-undo.xml" desc "Clear this profile's history"
wait_for_ui_text "Clear this profile's history?" "history-clear-confirmation"
dump_ui "/data/local/tmp/mila-history-clear-confirmation.xml" "$OUT/history-clear-confirmation.xml"
tap_node "$OUT/history-clear-confirmation.xml" text "Clear history"
wait_for_ui_text "No history" "history-cleared"
dump_ui "/data/local/tmp/mila-history-cleared.xml" "$OUT/history-cleared.xml"
grep -Fq 'No history' "$OUT/history-cleared.xml" || {
  echo "Clearing the active profile did not return History to its empty state."
  exit 1
}

echo "[10/10] Verify Reader Mode, voice input and translation controls"
start_activity com.milagro.browser/.browser.BrowserActivity -a android.intent.action.VIEW -d 'http://127.0.0.1:8765/reader-mode-fixture.html' >/dev/null
wait_for_saved_url "reader-mode-fixture.html" "reader-fixture-page"
wait_for_ui_text "READER_FIXTURE_MARKER" "reader-fixture-content"
dump_ui "/data/local/tmp/mila-reader-fixture-browser.xml" "$OUT/reader-fixture-browser.xml"
tap_clickable_ancestor "$OUT/reader-fixture-browser.xml" desc "Address bar"
wait_for_ui_text "Voice input" "voice-input-action"
dump_ui "/data/local/tmp/mila-voice-input.xml" "$OUT/voice-input.xml"
grep -Fq 'content-desc="Voice input"' "$OUT/voice-input.xml" || {
  echo "Address editing is missing its explicit voice-input action."
  exit 1
}
press_system_back
wait_for_ui_text "Address bar" "reader-fixture-after-address-edit"
open_more_menu "reader-mode"
reader_menu_xml="$OUT/reader-mode-more.xml"
ensure_menu_item_reachable "$reader_menu_xml" "Reader mode" "/sdcard/mila-reader-mode-menu-scroll.xml"
tap_node "$reader_menu_xml" desc "Reader mode"
wait_for_ui_text "READER_FIXTURE_MARKER" "reader-mode-content"
dump_ui "/data/local/tmp/mila-reader-mode.xml" "$OUT/reader-mode.xml"
for noise in "READER_NAV_NOISE" "READER_AD_NOISE" "READER_FORM_NOISE"; do
  if grep -Fq "text=\"$noise\"" "$OUT/reader-mode.xml"; then
    echo "Reader Mode retained clutter or form content: $noise"
    exit 1
  fi
done
for control in "A−" "100%" "A+" "Line 150%" "Light"; do
  grep -Fq "text=\"$control\"" "$OUT/reader-mode.xml" || {
    echo "Reader Mode is missing its $control appearance control."
    exit 1
  }
done
tap_node "$OUT/reader-mode.xml" desc "Reader controls help"
wait_for_ui_text "Reader controls" "reader-mode-help"
dump_ui "/data/local/tmp/mila-reader-mode-help.xml" "$OUT/reader-mode-help.xml"
tap_node "$OUT/reader-mode-help.xml" text "OK"
sleep 0.75
dump_ui "/data/local/tmp/mila-reader-mode-help-dismissed.xml" "$OUT/reader-mode-help-dismissed.xml"
grep -Fq 'text="Reader mode"' "$OUT/reader-mode-help-dismissed.xml" || {
  echo "Reader controls help did not close back to the Reader Mode screen."
  exit 1
}
tap_node "$OUT/reader-mode-help-dismissed.xml" desc "Back"
wait_for_ui_text "Address bar" "reader-mode-returned"
wait_for_active_tab_url_contains "reader-mode-fixture.html" "reader-original-document-unchanged"
wait_for_ui_text "Mila Reader Fixture" "reader-original-page-title-restored"
open_more_menu "save-offline"
offline_menu_xml="$OUT/save-offline-more.xml"
ensure_menu_item_reachable "$offline_menu_xml" "Save offline" "/sdcard/mila-save-offline-menu-scroll.xml"
tap_node "$offline_menu_xml" desc "Save offline"
sleep 2
open_more_menu "reading-list"
reading_menu_xml="$OUT/reading-list-more.xml"
ensure_menu_item_reachable "$reading_menu_xml" "Reading list" "/sdcard/mila-reading-list-menu-scroll.xml"
tap_node "$reading_menu_xml" desc "Reading list"
wait_for_ui_text "Mila Reader Fixture" "reading-list-screen"
dump_ui "/data/local/tmp/mila-reading-list.xml" "$OUT/reading-list.xml"
grep -Fq 'content-desc="Share offline article"' "$OUT/reading-list.xml"
grep -Fq 'content-desc="Rename offline article"' "$OUT/reading-list.xml"
tap_node "$OUT/reading-list.xml" desc "Rename offline article"
wait_for_ui_text "Rename saved article" "reading-list-rename-dialog"
dump_ui "/data/local/tmp/mila-reading-list-rename.xml" "$OUT/reading-list-rename.xml"
tap_node "$OUT/reading-list-rename.xml" text "Save"
wait_for_ui_text "Mila Reader Fixture" "reading-list-after-rename"
dump_ui "/data/local/tmp/mila-reading-list-after-rename.xml" "$OUT/reading-list-after-rename.xml"
grep -Fq 'content-desc="Share offline article"' "$OUT/reading-list-after-rename.xml"
tap_node "$OUT/reading-list-after-rename.xml" desc "Back"
wait_for_ui_text "Address bar" "reading-list-returned"
open_more_menu "translation-picker"
translation_menu_xml="$OUT/translation-picker-more.xml"
ensure_menu_item_reachable "$translation_menu_xml" "Translate" "/sdcard/mila-translation-menu-scroll.xml"
tap_node "$translation_menu_xml" desc "Translate"
wait_for_ui_text "Translate page" "translation-picker-dialog"
dump_ui "/data/local/tmp/mila-translation-picker.xml" "$OUT/translation-picker.xml"
for language in "English" "Spanish" "French" "German" "Portuguese" "Hindi" "Japanese" "Chinese"; do
  grep -Fq "text=\"$language\"" "$OUT/translation-picker.xml" || {
    echo "Translation picker is missing $language."
    exit 1
  }
done
tap_node "$OUT/translation-picker.xml" text "Close"
# The translation dialog closes independently of its More Tools parent sheet.
# Dismiss the parent explicitly when it remains visible instead of sending a
# second system Back gesture, which can race with dialog dismissal on API 31.
dump_ui "/data/local/tmp/mila-translation-picker-after-close.xml" "$OUT/translation-picker-after-close.xml"
if grep -Fq 'content-desc="Close more tools"' "$OUT/translation-picker-after-close.xml"; then
  tap_node "$OUT/translation-picker-after-close.xml" desc "Close more tools"
fi
wait_for_ui_text "Address bar" "translation-picker-returned"

echo "Verify real WebView single and multiple upload choosers cancel and reopen cleanly"
start_activity com.milagro.browser/.browser.BrowserActivity -a android.intent.action.VIEW -d 'http://127.0.0.1:8765/upload-form.html' >/dev/null
# Use the page title as a stable marker too: API 31 WebView accessibility
# snapshots can omit nested HTML text after an external picker returns.
wait_for_ui_text "NO_FILES_SELECTED" "upload-form-ready"
dump_ui "/data/local/tmp/mila-upload-form.xml" "$OUT/upload-form.xml"
tap_node "$OUT/upload-form.xml" text "Choose single upload"
wait_for_android_file_picker "single-file chooser"
cancel_android_file_picker
wait_for_ui_text "NO_FILES_SELECTED" "upload-single-cancelled"
# The page title exposes the actual selected-file state through the native
# toolbar even when API 31 omits WebView's nested HTML text from uiautomator.
cp "$OUT/wait-upload-single-cancelled.xml" "$OUT/upload-form-single-cancelled.xml"
grep -Fq 'NO_FILES_SELECTED' "$OUT/upload-form-single-cancelled.xml" || {
  echo "Cancelling the single-file picker changed the upload form selection."
  exit 1
}
# API 31 WebView can temporarily omit the DOM accessibility subtree after
# a cancelled picker even though the rendered form remains in place. Tap the
# second control using its verified coordinates from the pre-picker document.
tap_node "$OUT/upload-form.xml" text "Choose multiple uploads"
wait_for_android_file_picker "multi-file chooser"
cancel_android_file_picker
wait_for_ui_text "NO_FILES_SELECTED" "upload-multiple-cancelled"
cp "$OUT/wait-upload-multiple-cancelled.xml" "$OUT/upload-form-multiple-cancelled.xml"
grep -Fq 'NO_FILES_SELECTED' "$OUT/upload-form-multiple-cancelled.xml" || {
  echo "Cancelling the multi-file picker changed the upload form selection."
  exit 1
}

echo "Verify Recently Closed restores WebView back/forward history"
start_activity com.milagro.browser/.browser.BrowserActivity -a android.intent.action.VIEW -d 'http://127.0.0.1:8765/recently-closed-history.html' >/dev/null
wait_for_saved_url "recently-closed-history.html" "recent-closed-base-page"
wait_for_ui_text "RECENT_CLOSED_BASE_MARKER" "recent-closed-base-marker"
# Android 12 / WebView 91 may flatten the DOM accessibility subtree on a
# second immediate UiAutomator dump. Reuse the first verified hierarchy from
# the successful marker wait; it contains the actual follow-up link bounds.
cp "$OUT/wait-recent-closed-base-marker.xml" "$OUT/recent-closed-base.xml"
grep -Fq 'text="Open follow-up page"' "$OUT/recent-closed-base.xml" || {
  echo "The Recently Closed fixture marker appeared without its follow-up link in the verified accessibility tree."
  exit 1
}
# Ordinary text must retain native WebView selection; only links/images may open
# Mila's custom contextual menu.
long_press_node "$OUT/recent-closed-base.xml" text "RECENT_CLOSED_BASE_MARKER"
sleep 0.7
dump_ui "/data/local/tmp/mila-native-text-long-press.xml" "$OUT/native-text-long-press.xml"
if grep -Fq 'content-desc="Close context menu"' "$OUT/native-text-long-press.xml" ||
   grep -Fq 'text="Open item"' "$OUT/native-text-long-press.xml"; then
  echo "Long-pressing ordinary page text was intercepted by Mila's custom link menu."
  exit 1
fi
if ! grep -Eiq 'text="Copy"|text="Select all"|text="Select text"|text="Web search"' "$OUT/native-text-long-press.xml"; then
  echo "Long-pressing ordinary webpage text did not expose native text-selection actions."
  cat "$OUT/native-text-long-press.xml"
  exit 1
fi
press_system_back

# Editable fields must keep WebView's native selection/caret/edit toolbar.
for selector in "MILA_SINGLE_LINE_SELECTION_TEXT" "MILA_MULTILINE_SELECTION_TEXT" "MILA_CONTENTEDITABLE_SELECTION_TEXT"; do
  long_press_node "$OUT/recent-closed-base.xml" text "$selector"
  sleep 0.6
  dump_ui "/data/local/tmp/mila-native-editable-long-press.xml" "$OUT/native-editable-long-press.xml"
  if grep -Fq 'content-desc="Close context menu"' "$OUT/native-editable-long-press.xml" ||
     grep -Fq 'text="Open item"' "$OUT/native-editable-long-press.xml"; then
    echo "Long-pressing editable webpage content was intercepted by Mila's link/image menu: $selector"
    exit 1
  fi
  if ! grep -Eiq 'text="Select all"|text="Copy"|text="Paste"|text="Select text"' "$OUT/native-editable-long-press.xml"; then
    echo "Long-pressing editable webpage content did not expose native editing actions: $selector"
    cat "$OUT/native-editable-long-press.xml"
    exit 1
  fi
  press_system_back
done

# A positively identified standalone image may use Mila's anchored image menu.
image_center="$(find_center "$OUT/recent-closed-base.xml" desc "MILA_IMAGE_LONG_PRESS" 2>/dev/null || find_center "$OUT/recent-closed-base.xml" text "MILA_IMAGE_LONG_PRESS" 2>/dev/null || true)"
if [[ -z "$image_center" ]]; then
  echo "The standalone image fixture did not expose an accessible long-press target."
  cat "$OUT/recent-closed-base.xml"
  exit 1
fi
read -r image_x image_y <<< "$image_center"
adb shell input swipe "$image_x" "$image_y" "$image_x" "$image_y" 1100
wait_for_ui_text "Open item" "native-image-context"
dump_ui "/data/local/tmp/mila-native-image-context.xml" "$OUT/native-image-context.xml"
grep -Fq 'text="Image"' "$OUT/native-image-context.xml" || {
  echo "Long-pressing a standalone image did not expose the image-specific context group."
  exit 1
}
press_system_back

long_press_node "$OUT/recent-closed-base.xml" text "Open follow-up page"
wait_for_ui_text "Open item" "context-popup"
dump_ui "/data/local/tmp/mila-context-popup.xml" "$OUT/context-popup.xml"
for action in "Open item" "Link" "New tab" "Background" "Private" "Copy link" "Download"; do
  if ! grep -Fq "text=\"$action\"" "$OUT/context-popup.xml" &&
     ! grep -Fq "content-desc=\"$action\"" "$OUT/context-popup.xml"; then
    echo "Anchored Link context popup is missing its $action label/accessibility action."
    exit 1
  fi
done
grep -Fq 'history-delete-fixture.html' "$OUT/context-popup.xml" || {
  echo "Anchored context popup did not show the target URL preview."
  exit 1
}
press_system_back
context_menu_back_dismissed=false
for attempt in $(seq 1 20); do
  dump_ui "/data/local/tmp/mila-context-popup-after-back.xml" "$OUT/context-popup-after-back.xml"
  if grep -Fq 'text="RECENT_CLOSED_BASE_MARKER"' "$OUT/context-popup-after-back.xml" &&
     ! grep -Fq 'content-desc="Close context menu"' "$OUT/context-popup-after-back.xml" &&
     ! grep -Fq 'text="Open item"' "$OUT/context-popup-after-back.xml"; then
    context_menu_back_dismissed=true
    echo "System Back dismissed the context menu without removing the underlying page."
    break
  fi
  sleep 1
done
if [[ "$context_menu_back_dismissed" != true ]]; then
  echo "System Back did not dismiss only the context menu; inspect context-popup-after-back.xml."
  exit 1
fi
wait_for_saved_url "recently-closed-history.html" "context-popup-back-preserved-url"
tap_node "$OUT/recent-closed-base.xml" text "Open follow-up page"
wait_for_ui_text "MILA_HISTORY_DELETE_FIXTURE" "recent-closed-follow-up"
dump_ui "/data/local/tmp/mila-recent-closed-toolbar.xml" "$OUT/recent-closed-toolbar.xml"
tap_node "$OUT/recent-closed-toolbar.xml" desc-prefix "Tabs, "
wait_for_ui_text "Profiles" "recent-closed-tabs-sheet"
dump_ui "/data/local/tmp/mila-recent-closed-tabs.xml" "$OUT/recent-closed-tabs.xml"
tap_node "$OUT/recent-closed-tabs.xml" desc "Close tab"
# Respect the app's default close-confirmation setting before checking that
# the Recently Closed filter becomes available.
sleep 1
dump_ui "/data/local/tmp/mila-recent-closed-close-confirmation.xml" "$OUT/recent-closed-close-confirmation.xml"
if grep -Fq 'text="Close tab?"' "$OUT/recent-closed-close-confirmation.xml"; then
  tap_node "$OUT/recent-closed-close-confirmation.xml" text "Close tab"
fi
# Closing the active tab selects its return tab and dismisses the Profiles
# sheet. Reopen the tab grid before checking its Recently Closed filter.
dump_ui "/data/local/tmp/mila-recent-closed-after-close.xml" "$OUT/recent-closed-after-close.xml"
if ! grep -Fq 'text="Profiles"' "$OUT/recent-closed-after-close.xml"; then
  wait_for_ui_text "Address bar" "recent-closed-close-return"
  dump_ui "/data/local/tmp/mila-recent-closed-return-toolbar.xml" "$OUT/recent-closed-return-toolbar.xml"
  tap_node "$OUT/recent-closed-return-toolbar.xml" desc-prefix "Tabs, "
  wait_for_ui_text "Profiles" "recent-closed-tabs-sheet-reopened"
fi
wait_for_ui_text "Show recently closed tabs" "recently-closed-filter-icon"
dump_ui "/data/local/tmp/mila-recently-closed-filter.xml" "$OUT/recently-closed-filter.xml"
tap_node "$OUT/recently-closed-filter.xml" desc "Show recently closed tabs"
wait_for_ui_text "Show open tabs" "recently-closed-mode"
wait_for_ui_text "Mila History Delete Fixture" "recently-closed-item"
dump_ui "/data/local/tmp/mila-recently-closed-item.xml" "$OUT/recently-closed-item.xml"
tap_node "$OUT/recently-closed-item.xml" text "Mila History Delete Fixture"
wait_for_ui_text "Address bar" "recently-closed-restored-browser"
wait_for_ui_text "MILA_HISTORY_DELETE_FIXTURE" "recently-closed-restored-page"
open_more_menu "recently-closed-back-menu"
if ! grep -Fq 'content-desc="Back"' "$OUT/recently-closed-back-menu-more.xml"; then
  echo "Reopened tab did not expose its accessible Back action."
  exit 1
fi
tap_clickable_ancestor "$OUT/recently-closed-back-menu-more.xml" desc "Back"
wait_for_recently_closed_back_navigation

echo "Verify ordinary cross-origin links stay in the current tab and Back traverses WebView history"
start_activity com.milagro.browser/.browser.BrowserActivity -a android.intent.action.VIEW -d 'http://127.0.0.1:8765/external-link-origin.html' >/dev/null
wait_for_saved_url "external-link-origin.html" "external-link-source"
wait_for_ui_text "EXTERNAL_SOURCE_DOC_" "external-link-source-document"
before_tabs="$(read_browser_prefs)"
python3 - "$before_tabs" > "$OUT/external-link-source-before.txt" <<'PY'
import json, sys, xml.etree.ElementTree as ET
root = ET.fromstring(sys.argv[1])
tabs_node = root.find("./string[@name='tabs']")
active_node = root.find("./string[@name='activeTabId']")
tabs = json.loads(tabs_node.text or "[]") if tabs_node is not None else []
active_id = active_node.text if active_node is not None else ""
source = next((tab for tab in tabs if tab.get("id") == active_id), None)
if source is None or "external-link-origin.html" not in source.get("url", ""):
    raise SystemExit("The source page is not the active tab before navigation.")
print(json.dumps({"count": len(tabs), "source_id": active_id, "source_url": source.get("url", "")}))
PY
display_size="$(adb shell wm size | sed -n 's/.*size: //p' | tail -n 1 | tr -d '\r')"
display_width="${display_size%x*}"
display_height="${display_size#*x}"
link_ready=false
for attempt in $(seq 1 10); do
  dump_ui "/data/local/tmp/mila-external-link-source-scrolled.xml" "$OUT/external-link-source-scrolled.xml"
  if find_center "$OUT/external-link-source-scrolled.xml" text "Open cross-origin destination" >/dev/null 2>&1; then
    link_ready=true
    break
  fi
  adb shell input swipe "$((display_width / 2))" "$((display_height * 4 / 5))" "$((display_width / 2))" "$((display_height / 4))" 450
  sleep 0.5
done
if [[ "$link_ready" != true ]]; then
  echo "Cross-origin link never acquired a visible, non-zero accessibility bound."
  cat "$OUT/external-link-source-scrolled.xml"
  exit 1
fi
source_state_before="$(python3 - "$OUT/external-link-source-scrolled.xml" <<'PY'
import re, sys, xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot()
identities = set()
for node in root.iter("node"):
    text = node.attrib.get("text", "")
    if text.startswith("EXTERNAL_SOURCE_DOC_"):
        match = re.search(r"(EXTERNAL_SOURCE_DOC_\d+ SOURCE_SCROLL_\d+)", text)
        if match: identities.add(match.group(1))
if len(identities) != 1: raise SystemExit(f"Expected one source document/scroll marker: {sorted(identities)}")
value = next(iter(identities))
if int(re.search(r"SOURCE_SCROLL_(\d+)", value).group(1)) <= 0:
    raise SystemExit("The source page was not scrolled before navigation.")
print(value)
PY
)"
tap_node "$OUT/external-link-source-scrolled.xml" text "Open cross-origin destination"
wait_for_saved_url "external-link-target.html" "external-link-same-tab-target"
wait_for_ui_text "EXTERNAL_LINK_TARGET_MARKER" "external-link-same-tab-target-marker"
target_tabs="$(read_browser_prefs)"
python3 - "$target_tabs" "$OUT/external-link-source-before.txt" <<'PY'
import json, sys, xml.etree.ElementTree as ET
root = ET.fromstring(sys.argv[1])
tabs_node = root.find("./string[@name='tabs']")
active_node = root.find("./string[@name='activeTabId']")
tabs = json.loads(tabs_node.text or "[]") if tabs_node is not None else []
active_id = active_node.text if active_node is not None else ""
before = json.load(open(sys.argv[2]))
active = next((tab for tab in tabs if tab.get("id") == active_id), None)
if len(tabs) != before["count"] or active_id != before["source_id"]:
    raise SystemExit(f"An ordinary cross-origin link must stay in the same tab: before={before['count']}, after={len(tabs)}, active={active_id}")
if active is None or "external-link-target.html" not in active.get("url", ""):
    raise SystemExit("The cross-origin destination did not load in the existing tab.")
PY
# Follow a same-origin route: it must still use the original WebView/tab.
dump_ui "/data/local/tmp/mila-external-link-target.xml" "$OUT/external-link-target.xml"
tap_node "$OUT/external-link-target.xml" text "Open same-origin child history route"
wait_for_saved_url "external-link-target-deep.html" "external-link-same-tab-deep-route"
deep_tabs="$(read_browser_prefs)"
python3 - "$deep_tabs" "$OUT/external-link-source-before.txt" <<'PY'
import json, sys, xml.etree.ElementTree as ET
root = ET.fromstring(sys.argv[1])
tabs_node = root.find("./string[@name='tabs']")
active_node = root.find("./string[@name='activeTabId']")
tabs = json.loads(tabs_node.text or "[]") if tabs_node is not None else []
active_id = active_node.text if active_node is not None else ""
before = json.load(open(sys.argv[2]))
active = next((tab for tab in tabs if tab.get("id") == active_id), None)
if len(tabs) != before["count"] or active_id != before["source_id"]:
    raise SystemExit("A second page navigation unexpectedly created or selected another tab.")
if active is None or "external-link-target-deep.html" not in active.get("url", ""):
    raise SystemExit("The deeper route did not load in the original tab.")
PY
# Back must traverse the same WebView's own history, one document at a time.
press_system_back
wait_for_saved_url "external-link-target.html" "external-link-webview-back-one"
wait_for_ui_text "EXTERNAL_LINK_TARGET_MARKER" "external-link-webview-back-one-marker"
press_system_back
wait_for_saved_url "external-link-origin.html" "external-link-webview-back-two"
wait_for_ui_text "EXTERNAL_LINK_SOURCE_MARKER" "external-link-webview-back-two-marker"
assert_browser_activity "After two page-history Back actions"
dump_ui "/data/local/tmp/mila-external-link-source-restored.xml" "$OUT/external-link-source-restored.xml"
source_state_after="$(python3 - "$OUT/external-link-source-restored.xml" <<'PY'
import re, sys, xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot()
identities = set()
for node in root.iter("node"):
    text = node.attrib.get("text", "")
    if text.startswith("EXTERNAL_SOURCE_DOC_"):
        match = re.search(r"(EXTERNAL_SOURCE_DOC_\d+ SOURCE_SCROLL_\d+)", text)
        if match: identities.add(match.group(1))
if len(identities) != 1: raise SystemExit(f"Expected one restored source document/scroll marker: {sorted(identities)}")
print(next(iter(identities)))
PY
)"
if [[ "$source_state_after" != "$source_state_before" ]]; then
  echo "Back did not restore the exact source document/scroll: before=$source_state_before after=$source_state_after"
  exit 1
fi
restored_tabs="$(read_browser_prefs)"
python3 - "$restored_tabs" "$OUT/external-link-source-before.txt" <<'PY'
import json, sys, xml.etree.ElementTree as ET
root = ET.fromstring(sys.argv[1])
tabs_node = root.find("./string[@name='tabs']")
active_node = root.find("./string[@name='activeTabId']")
tabs = json.loads(tabs_node.text or "[]") if tabs_node is not None else []
active_id = active_node.text if active_node is not None else ""
before = json.load(open(sys.argv[2]))
active = next((tab for tab in tabs if tab.get("id") == active_id), None)
if len(tabs) != before["count"] or active_id != before["source_id"]:
    raise SystemExit("Back changed the tab count or active tab instead of unwinding the current WebView.")
if active is None or "external-link-origin.html" not in active.get("url", ""):
    raise SystemExit("The original page was not restored in its own tab.")
print("Cross-origin and same-origin page navigations stayed in one WebView; two Back gestures restored the previous URL and original page scroll.")
PY

echo "[12/12] Check crash log and save report"
timeout -k 2 10 adb logcat -d -t 12000 > "$OUT/logcat.txt"
if grep -A6 'FATAL EXCEPTION' "$OUT/logcat.txt" | grep -q 'com.milagro.browser'; then
  echo "Mila Browse fatal exception detected"
  exit 1
fi
{
  echo "# Mila Browse v0.52.0 Android emulator smoke tests"
  echo
  echo "- Debug APK install via Android PackageManager: passed"
  echo "- Compact New Tab with one toolbar address field, no duplicate search/brand hero, icon-first shortcuts and compact Saved/Recent sections: passed"
  echo "- Search field accepted typed text and loaded visible local WebView content: passed"
  echo "- Page and address toolbar pixels both visible after WebView visual-state completion: passed; inspect page.png"
  echo "- Tab counter opened the Profiles manager with profile strip, visible profile tools, two-column screenshot cards, and tab-management actions: passed"
  echo "- Overflow grouped per-profile tools separately from application-wide Downloads and Settings: passed"
  echo "- Reader Mode extracts cloned article text, strips page chrome/forms without mutating the original DOM, and exposes text/spacing/theme controls: passed"
  echo "- Settings keeps visual, toolbar, tab, motion and Reader controls centralized under Appearance: passed"
  echo "- Privacy controls clear selected history, site data, downloads and offline pages within the active profile: passed"
  echo "- Native Android Autofill is enabled for WebView form fields; passkeys require compatible first-party Digital Asset Links: passed"
  echo "- Voice input is explicitly exposed while the native address field is being edited: passed"
  echo "- Translation language picker opens from browser tools without forcing a default language: passed"
  echo "- Switching profiles and tabs preserved their existing WebViews and unique in-memory document state: passed"
  echo "- Tools exposes User Scripts separately from Settings: passed"
  echo "- User script creation, save and actual execution on the fixture page: passed"
  echo "- Built-in Fetch ADM retained persistent profile-namespaced transfers and original filenames: passed"
  echo "- In-app Downloads listing exposed only the selected profile's transfers: passed"
  echo "- History entries could be cleared for the active profile with confirmation and the empty state verified: passed"
  echo "- Bookmarks support profile folders, import/export, title/URL editing, search and Recent/A–Z sorting: passed"
  echo "- Reading List articles support profile-scoped rename, share, open and remove: passed"
  echo "- Profile editor icon/color pill exposes vector glyphs and coordinated palette swatches: passed"
  echo "- Long-press context popup shows a compact title/target URL preview: passed"
  echo "- WebView single/multiple upload forms opened Android's picker and cancellation/reopen returned without a stuck callback: passed"
  echo "- The active tab shows a Current pill in the Profiles tab grid: passed"
  echo "- New profile icon and accent choices persisted in profile storage: passed"
  echo "- Ordinary cross-origin and same-origin links stayed in the same WebView; Android Back traversed both page-history entries and restored source document/scroll: passed"
  if [[ "$PRIVATE_MODE_SUPPORTED" == true ]]; then
    echo "- Private Mode used a session-only in-memory Downloads queue, isolated from Personal: passed"
    echo "- Private download files were removed from the private cache when the session closed: passed"
    echo "- Private downloads never appeared in the Personal profile Fetch queue: passed"
    echo "- Private Mode service-worker registrations and Cache Storage were absent after session re-entry: passed"
  else
    echo "- Private Mode failed closed because this WebView does not support complete website-data deletion, including service workers."
  fi
  if [[ "$PROFILE_CREATED" == true ]]; then
    echo "- QAProfile did not see Personal's completed download: passed"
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
    echo "- Screenshot pixel checks passed for New Tab, page, tab grid, combined Profiles sheet, Settings, Reader mode, popup, userscript, private page and return."
  else
    echo "- Private Mode was not started; the provider capability check blocked WebView creation."
    echo "- Screenshot pixel checks passed for New Tab, page, tab grid, combined Profiles sheet, Settings, Reader mode, popup and userscript."
  fi
  echo "- Fatal exception in Mila Browse logcat: none"
  echo
  echo "Scope: emulator acceptance checks. Real-account Google/ChatGPT OAuth, long-duration performance, permission prompts and provider-specific download behavior still require supported-device verification."
} > "$OUT/EMULATOR_TEST_REPORT.md"
