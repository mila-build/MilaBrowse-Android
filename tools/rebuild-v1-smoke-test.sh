#!/usr/bin/env bash
set -euo pipefail

APK_PATH="${1:?Pass app-debug.apk}"
# Covers in-app Google navigation and private browsing on the signed-release candidate.
OUT="rebuild-evidence"
mkdir -p "$OUT"
LAST_ERROR=""

# Preserve the exact failing shell line in the uploaded artifact. This has
# shell error tracing but does not change the acceptance assertions or app.
trap 'rc=$?; LAST_ERROR="line $LINENO: $BASH_COMMAND (exit $rc)"; echo "SMOKE TEST ERROR: $LAST_ERROR" >&2' ERR
set -E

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
  if [[ "$rc" -ne 0 ]]; then
    {
      echo "# Mila Browse v0.48.0 emulator test failed"
      echo
      echo "- Exit code: $rc"
      [[ -z "$LAST_ERROR" ]] || echo "- Last failing command: $LAST_ERROR"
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

adb_swipe_with_retry() {
  local x1="$1" y1="$2" x2="$3" y2="$4"
  for attempt in 1 2 3; do
    if timeout -k 2 10 adb shell input swipe "$x1" "$y1" "$x2" "$y2" 450; then
      return 0
    fi
    echo "ADB swipe failed (attempt $attempt/3); waiting for emulator transport."
    timeout -k 2 10 adb wait-for-device >/dev/null 2>&1 || true
    sleep 0.5
  done
  echo "ADB swipe failed after three attempts."
  adb devices -l || true
  return 1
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

wait_for_web_console_marker() {
  local marker="$1"
  local label="$2"
  local log_file="$OUT/$label-web-console.log"
  for attempt in $(seq 1 20); do
    timeout -k 2 6 adb logcat -d -s MilaBrowseConsole:D > "$log_file" 2>&1 || true
    if grep -Fq "$marker" "$log_file"; then
      echo "$label WebView console marker received: $marker"
      return 0
    fi
    sleep 0.5
  done
  echo "Timed out waiting for WebView console marker: $marker"
  cat "$log_file"
  return 1
}

wait_for_navigation_log_marker() {
  local marker="$1"
  local label="$2"
  local log_file="$OUT/$label-navigation.log"
  for attempt in $(seq 1 20); do
    timeout -k 2 6 adb logcat -d -s MilaBrowseNavigation:D > "$log_file" 2>&1 || true
    if grep -Fq "$marker" "$log_file"; then
      echo "$label WebView navigation callback received: $marker"
      return 0
    fi
    sleep 0.5
  done
  echo "Timed out waiting for WebView navigation callback: $marker"
  cat "$log_file"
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
import sys, xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot()
expected = sys.argv[2]
focused = [
    node.attrib.get("text", "")
    for node in root.iter("node")
    if node.attrib.get("class") == "android.widget.EditText"
    and node.attrib.get("focused") == "true"
]
raise SystemExit(0 if len(focused) == 1 and focused[0] == expected else 1)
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

function host_monotonic_ms() {
  python3 -c 'import time; print(time.monotonic_ns() // 1000000)'
}

wait_for_keyboard_visible() {
  local input_started_ms="${1:-}"
  local state=""
  # Wait for the system IME window itself, not only Android's show-request flag.
  # When a tap timestamp is supplied, record host-observed tap-to-visible time.
  # This includes ADB dispatch/round-trip and polling overhead; it is diagnostic,
  # not a device-only latency measurement or a hard acceptance threshold.
  for attempt in $(seq 1 80); do
    state="$(adb shell dumpsys input_method 2>/dev/null || true)"
    if grep -Eq '(^|[[:space:]])mInputShown=true([[:space:]]|$)' <<< "$state"; then
      if [[ "$input_started_ms" =~ ^[0-9]+$ ]]; then
        local visible_at_ms elapsed_ms
        visible_at_ms="$(host_monotonic_ms)"
        elapsed_ms="$((visible_at_ms - input_started_ms))"
        printf '%s\n' "$elapsed_ms" >> "$OUT/keyboard-latency-ms.txt"
        echo "Native Android IME visible after ${elapsed_ms} ms (host-measured tap-to-visible, including ADB/polling overhead)."
        if (( elapsed_ms > 100 )); then
          echo "Observed host-measured IME visibility exceeded the 100 ms target; inspect timing evidence before attributing delay to the app."
        fi
      else
        echo "Native Android IME is visible and ready for input."
      fi
      return 0
    fi
    sleep 0.05
  done
  printf '%s\n' "$state" > "$OUT/input-method-state.txt"
  echo "The Android system IME did not become visible for the focused input."
  return 1
}

wait_for_keyboard_hidden() {
  local state=""
  local hidden_samples=0
  for attempt in $(seq 1 80); do
    state="$(adb shell dumpsys input_method 2>/dev/null || true)"
    local input_manager_hidden=false
    if grep -Eq '(^|[[:space:]])mInputShown=false([[:space:]]|$)' <<< "$state"; then
      if grep -Eq '(^|[[:space:]])mImeWindowVis=' <<< "$state"; then
        # Newer Android releases expose the IME window visibility bit directly.
        grep -Eq '(^|[[:space:]])mImeWindowVis=0([[:space:]]|$)' <<< "$state" && input_manager_hidden=true
      else
        # Android 12 omits mImeWindowVis from dumpsys; use the manager's show-request
        # state instead of treating the absent field as a keyboard that is still shown.
        grep -Eq '(^|[[:space:]])mShowRequested=false([[:space:]]|$)' <<< "$state" && input_manager_hidden=true
      fi
    fi
    if [[ "$input_manager_hidden" == true ]]; then
      hidden_samples="$((hidden_samples + 1))"
      if (( hidden_samples >= 2 )); then
        echo "Native Android IME is hidden (input-method manager state confirmed twice)."
        return 0
      fi
    else
      hidden_samples=0
    fi
    sleep 0.1
  done
  printf '%s\n' "$state" > "$OUT/input-method-state-after-hide.txt"
  echo "The Android system IME remained visible after the dismissal gesture."
  return 1
}

assert_focused_editor_above_keyboard() {
  local ui_xml="$1"
  adb shell dumpsys window windows > "$OUT/window-ime-visible.txt"
  python3 - "$ui_xml" "$OUT/window-ime-visible.txt" <<'PY'
import re, sys, xml.etree.ElementTree as ET

ui_path, window_path = sys.argv[1:3]
root = ET.parse(ui_path).getroot()

def bounds(node):
    values = [int(v) for v in re.findall(r"-?\d+", node.attrib.get("bounds", ""))]
    return tuple(values) if len(values) == 4 else None

focused = None
context = None
for node in root.iter("node"):
    resource_id = node.attrib.get("resource-id", "")
    if resource_id == "composer" and node.attrib.get("focused") == "true":
        focused = bounds(node)
    if resource_id == "page-context" or node.attrib.get("text") == "This page stays visible while you type.":
        context = bounds(node)

if focused is None:
    raise SystemExit("Focused webpage composer was not present in the accessibility hierarchy.")
if context is None:
    raise SystemExit("The page-context line was not present in the accessibility hierarchy.")

lines = open(window_path, encoding="utf-8", errors="replace").read().splitlines()
ime_top = None
ime_block = []
for index, line in enumerate(lines):
    if re.search(r"Window #\d+ Window\{.*(?:InputMethod|LatinIME|Gboard|inputmethod)", line, re.I):
        ime_block = lines[index:index + 100]
        break

if not ime_block:
    raise SystemExit("Could not identify the visible Android IME window in dumpsys window.")
# Gboard often reports a full-display window frame even when only the
# lower portion is touchable. The touchable region is the keyboard's real top.
ime_top_source = None
for line in ime_block:
    match = re.search(
        r"touchable region=SkRegion\(\((-?\d+),\s*(-?\d+),\s*(-?\d+),\s*(-?\d+)\)\)",
        line,
        re.I,
    )
    if match:
        ime_top = int(match.group(2))
        ime_top_source = "touchable region"
        break

# Older Android window dumps may omit SkRegion. In that case the IME frame
# is full-screen, but mGivenContentInsets/mGivenVisibleInsets identify the
# keyboard surface within it. Prefer the content insets, then visible insets.
if ime_top is None:
    frame_top = None
    content_top = None
    visible_top = None
    for line in ime_block:
        frame_match = re.search(
            r"\bframe=\[(-?\d+),\s*(-?\d+)\]\[(-?\d+),\s*(-?\d+)\]",
            line,
        )
        if frame_match and frame_top is None:
            frame_top = int(frame_match.group(2))
        content_match = re.search(
            r"mGivenContentInsets=\[(-?\d+),\s*(-?\d+)\]\[(-?\d+),\s*(-?\d+)\]",
            line,
        )
        if content_match:
            content_top = int(content_match.group(2))
        visible_match = re.search(
            r"mGivenVisibleInsets=\[(-?\d+),\s*(-?\d+)\]\[(-?\d+),\s*(-?\d+)\]",
            line,
        )
        if visible_match:
            visible_top = int(visible_match.group(2))
    inset_top = content_top if content_top is not None else visible_top
    if frame_top is not None and inset_top is not None:
        ime_top = frame_top + inset_top
        ime_top_source = "window frame + IME insets"

if ime_top is None:
    raise SystemExit("Could not parse the IME window's top edge from dumpsys window.")

editor_top, editor_left, editor_bottom, editor_right = focused[1], focused[0], focused[3], focused[2]
context_top, context_left, context_bottom, context_right = context[1], context[0], context[3], context[2]
print(f"IME top={ime_top}px ({ime_top_source}); focused editor bounds={focused}; page-context bounds={context}")
if editor_bottom > ime_top - 8:
    raise SystemExit("The focused webpage editor is obscured by the keyboard; it must be fully above the floating IME.")
if context_bottom > ime_top - 8:
    raise SystemExit("The page-context line is obscured by the keyboard; the page must remain visible above the floating IME.")
print("Focused webpage editor and page context are both visible above the keyboard.")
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

node_inside_safe_tap_area() {
  local xml="$1" mode="$2" value="$3"
  local density_px margin_px safe_bottom
  density_px="$(adb shell wm density | sed -n 's/.*density: //p' | tail -n 1 | tr -d '\r')"
  margin_px="$(python3 - "$density_px" <<'PY'
import sys
density=float(sys.argv[1]) if len(sys.argv)>1 and sys.argv[1] else 160.0
print(round(24*density/160))
PY
)"
  safe_bottom=$((display_height - margin_px))
  python3 - "$xml" "$mode" "$value" "$safe_bottom" <<'PY'
import re, sys, xml.etree.ElementTree as ET
root=ET.parse(sys.argv[1]).getroot()
mode,value,safe_bottom=sys.argv[2],sys.argv[3],int(sys.argv[4])
key={"desc":"content-desc","text":"text","id":"resource-id"}[mode]
parent={child: node for node in root.iter("node") for child in node}
for target in root.iter("node"):
    if target.attrib.get(key)!=value:
        continue
    # Compose Slider exposes contentDescription on a child, while its parent
    # SeekBar owns focus/touch semantics and the effective bounds.
    node=target
    while node is not None:
        actionable = node.attrib.get("clickable")=="true" or node.attrib.get("focusable")=="true"
        if actionable:
            bounds=list(map(int,re.findall(r"-?\d+",node.attrib.get("bounds",""))))
            if len(bounds)==4 and bounds[1]>=0 and bounds[3]<=safe_bottom:
                print(f"Safe actionable target: {value} bounds={bounds} safeBottom={safe_bottom}")
                raise SystemExit(0)
        node=parent.get(node)
    raise SystemExit(1)
raise SystemExit(1)
PY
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
  if [[ "$label" == "keyboard-before" && -s "$OUT/home.xml" ]]; then
    # The toolbar geometry was captured before opening the native IME. On
    # older WebView providers, UiAutomator may never report idle while the
    # keyboard is animating over active page content. Reuse the unchanged
    # top-toolbar bounds for this single tap, then capture the closed-keyboard
    # profile sheet normally. The test still verifies the real profile action.
    cp "$OUT/home.xml" "$OUT/$label-profile-toolbar.xml"
    grep -Fq 'content-desc="Profiles"' "$OUT/$label-profile-toolbar.xml"
  else
    dump_ui "/data/local/tmp/mila-$label-profile-toolbar.xml" "$OUT/$label-profile-toolbar.xml"
  fi
  tap_node "$OUT/$label-profile-toolbar.xml" desc "Profiles"
  sleep 1
  dump_ui "/data/local/tmp/mila-$label-profile-menu.xml" "$OUT/$label-profile-menu.xml"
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
  local tools_xml="$OUT/personal-tools-private-more.xml"
  local private_action_visible=false
  # The Application section is below the initially visible This tab / This
  # profile actions on compact viewports. Scroll the real Tools grid until the
  # accessibility target is on screen instead of treating an offscreen action
  # as a missing feature.
  for attempt in $(seq 1 10); do
    if grep -Fq 'content-desc="Private browsing"' "$tools_xml"; then
      private_action_visible=true
      break
    fi
    # Keep both ends of the gesture inside the open bottom sheet so that
    # the swipe scrolls the LazyVerticalGrid instead of dismissing the sheet.
    adb_swipe_with_retry "$((display_width / 2))" "$((display_height * 86 / 100))" "$((display_width / 2))" "$((display_height * 56 / 100))"
    sleep 0.5
    dump_ui "/data/local/tmp/mila-personal-tools-private-scroll.xml" "$tools_xml"
  done
  if [[ "$private_action_visible" != true ]]; then
    echo "Private browsing was not exposed in the Application section after scrolling the Tools grid."
    grep -E 'text=|content-desc=' "$tools_xml" | head -n 100 || true
    exit 1
  fi
  tap_node "$tools_xml" desc "Private browsing"
  sleep 5
  local private_top
  private_top="$(adb shell dumpsys activity activities | grep -E 'mResumedActivity|topResumedActivity' | tail -n 1 || true)"
  printf 'Private session opened from toolbar menu: %s\n' "$private_top"
  grep -q 'PrivateBrowserActivity' <<< "$private_top"
}

open_private_new_tab_url() {
  local url="$1" label="$2" marker="$3" center x y
  dump_ui "/data/local/tmp/mila-$label-current.xml" "$OUT/$label-current.xml"
  if grep -Fq 'text="Search or type URL"' "$OUT/$label-current.xml"; then
    cp "$OUT/$label-current.xml" "$OUT/$label-home.xml"
  else
    open_tabs_from_toolbar "$label"
    grep -Fq 'text="Private"' "$OUT/$label-tabs.xml"
    tap_new_tab_from_profile_sheet "$OUT/$label-tabs.xml" "$label"
    sleep 2
    dump_ui "/data/local/tmp/mila-$label-home.xml" "$OUT/$label-home.xml"
  fi
  center="$(find_center "$OUT/$label-home.xml" text "Search or type URL")"
  read -r x y <<< "$center"
  adb shell input tap "$x" "$y"
  wait_for_keyboard_visible
  sleep 0.6
  echo "$label: entering exact address; hyphens use Android KEYCODE_MINUS."
  type_text_in_chunks "$url"
  wait_for_focused_edit_text_exact "$url" "$label-address-entered"
  adb shell input keyevent 66
  wait_for_ui_text "$marker" "$label"
}

read_browser_prefs() {
  adb shell run-as com.milagro.browser cat shared_prefs/mila_browser_v1.xml 2>/dev/null | tr -d '\r'
}

active_tab_thumbnail_path() {
  python3 - "$1" <<'PY'
import json, sys, xml.etree.ElementTree as ET
root = ET.fromstring(sys.argv[1])
def value(name, default=""):
    node = next((item for item in root.findall("string") if item.attrib.get("name") == name), None)
    return node.text if node is not None and node.text is not None else default
active_id = value("activeTabId")
tabs = json.loads(value("tabs", "[]") or "[]")
active = next((tab for tab in tabs if tab.get("id") == active_id), None)
print(active.get("thumbnail", "") if active else "")
PY
}

wait_for_active_tab_thumbnail_change() {
  local previous_path="$1" label="$2" state="" current_path=""
  for attempt in $(seq 1 30); do
    state="$(read_browser_prefs || true)"
    current_path="$(active_tab_thumbnail_path "$state" 2>/dev/null || true)"
    if [[ -n "$current_path" && "$current_path" != "$previous_path" ]]; then
      printf '%s\n' "$state" > "$OUT/$label-preferences.xml"
      printf '%s\n' "$current_path"
      return 0
    fi
    sleep 1
  done
  printf '%s\n' "$state" > "$OUT/$label-preferences.xml"
  echo "The active tab thumbnail did not update for $label (previous=$previous_path current=$current_path)." >&2
  return 1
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
python3 -m http.server 8765 --directory tools/browser-fixtures > /tmp/mila-browser-fixtures.log 2>&1 &
FIXTURE_SERVER_PID=$!
adb reverse tcp:8765 tcp:8765

echo "[1/9] Install clean source build"
adb push "$APK_PATH" /data/local/tmp/mila-browse-debug.apk
install_out="$(adb shell pm install -t -r /data/local/tmp/mila-browse-debug.apk 2>&1)"
printf '%s\n' "$install_out"
grep -q '^Success' <<< "$install_out"

echo "[2/9] Verify the Mila logo and single pill address toolbar"
adb shell am force-stop com.milagro.browser
start_out="$(start_activity com.milagro.browser/.browser.BrowserActivity 2>&1)"
printf '%s\n' "$start_out"
grep -q 'Starting: Intent' <<< "$start_out"
assert_browser_activity "Initial cold launch"
wait_for_ui_text "Mila Browse" "initial-home"
api_level="$(adb shell getprop ro.build.version.sdk | tr -d '\r')"
ime_policy_seen=false
for attempt in $(seq 1 20); do
  timeout -k 2 6 adb logcat -d -s MilaBrowseIme:D > "$OUT/webview-ime-policy.log" 2>&1 || true
  if grep -Fq 'WEBVIEW_IME_POLICY' "$OUT/webview-ime-policy.log"; then
    ime_policy_seen=true
    break
  fi
  sleep 0.25
done
if [[ "$ime_policy_seen" != true ]]; then
  echo "Mila did not report which WebView IME viewport strategy it selected."
  cat "$OUT/webview-ime-policy.log"
  exit 1
fi

if ! grep -Fq 'WINDOW_IME_POLICY' "$OUT/webview-ime-policy.log"; then
  echo "Mila did not report its Android window keyboard adjustment."
  cat "$OUT/webview-ime-policy.log"
  exit 1
fi
if grep -Fq 'mode=LEGACY_IME_FOCUS_SCROLL' "$OUT/webview-ime-policy.log"; then
  if [[ "$api_level" -lt 30 ]]; then
    grep -Fq 'adjustment=ADJUST_PAN_PRE_API_30' "$OUT/webview-ime-policy.log" || {
      echo "Legacy WebView before API 30 must use the platform pan fallback."
      cat "$OUT/webview-ime-policy.log"
      exit 1
    }
  else
    grep -Fq 'adjustment=ADJUST_NOTHING_WITH_FOCUS_SCROLL' "$OUT/webview-ime-policy.log" || {
      echo "Legacy WebView on API 30+ must use non-resizing window mode plus focused-page scrolling."
      cat "$OUT/webview-ime-policy.log"
      exit 1
    }
  fi
elif grep -Fq 'mode=NATIVE_VISUAL_VIEWPORT' "$OUT/webview-ime-policy.log"; then
  grep -Fq 'adjustment=ADJUST_NOTHING_NATIVE_VISUAL_VIEWPORT' "$OUT/webview-ime-policy.log" || {
    echo "M139+ WebView must receive IME insets without Activity window resizing."
    cat "$OUT/webview-ime-policy.log"
    exit 1
  }
else
  echo "Unknown WebView keyboard policy."
  cat "$OUT/webview-ime-policy.log"
  exit 1
fi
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
import sys, xml.etree.ElementTree as ET
root=ET.parse(sys.argv[1]).getroot()
texts={n.attrib.get("text","") for n in root.iter("node")}
descriptions={n.attrib.get("content-desc","") for n in root.iter("node")}
raise SystemExit(
    0 if "Mila Browse" in texts
    and "Search or type URL" in texts
    and "Address bar" in descriptions
    and "Bookmarks" not in texts else 1
)
PY
  then
    home_layout_ready=true
    break
  fi
  sleep 1
done
if [[ "$home_layout_ready" != true ]]; then
  python3 - "$OUT/home.xml" <<'PY'
import sys, xml.etree.ElementTree as ET
root=ET.parse(sys.argv[1]).getroot()
texts={n.attrib.get("text","") for n in root.iter("node")}
descriptions={n.attrib.get("content-desc","") for n in root.iter("node")}
print("Brand visible:", "Mila Browse" in texts)
print("Address placeholder visible:", "Search or type URL" in texts)
print("Address bar control visible:", "Address bar" in descriptions)
raise SystemExit("Pill toolbar address field or New Tab brand is missing.")
PY
fi
python3 - "$OUT/home.xml" <<'PY'
import sys, xml.etree.ElementTree as ET, re
root=ET.parse(sys.argv[1]).getroot()
nodes=[]
for node in root.iter("node"):
    label=node.attrib.get("text","")
    if label in ("Mila Browse","Search or type URL"):
        bounds=list(map(int,re.findall(r"-?\d+",node.attrib.get("bounds",""))))
        if len(bounds)==4:
            nodes.append((label,(bounds[1]+bounds[3])//2))
print("Brand/search positions:",nodes)
PY
adb shell screencap -p /sdcard/mila-home.png
adb pull /sdcard/mila-home.png "$OUT/home.png" >/dev/null
for toolbar_control in 'content-desc="Home"' 'content-desc="Choose search engine"' 'content-desc="Profiles"' 'content-desc="More tools"'; do
  if ! grep -Fq "$toolbar_control" "$OUT/home.xml"; then
    echo "Required toolbar control is missing from the initial browser hierarchy: $toolbar_control"
    exit 1
  fi
done
if grep -Fq 'Bookmarks' "$OUT/home.xml"; then
  echo "The default Mila Browse start page still contains a Bookmarks section."
  exit 1
fi
assert_not_black_screen "$OUT/home.png" "New Tab"

echo "[3/10] Verify Profiles opens the combined profile-and-tabs bottom sheet"
open_profile_menu "browser-tools-sheet"
grep -q 'Profiles' "$OUT/browser-tools-sheet-profile-menu.xml"
grep -q 'Personal' "$OUT/browser-tools-sheet-profile-menu.xml"
grep -Fq 'content-desc="Edit profile"' "$OUT/browser-tools-sheet-profile-menu.xml"
grep -Fq 'content-desc="Add profile (' "$OUT/browser-tools-sheet-profile-menu.xml"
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
# A hosted Pixel emulator can raise a transient Pixel Launcher ANR dialog
# between the hierarchy capture and the tap. dump_ui dismisses that system
# overlay and returns a fresh app hierarchy. If the Tools transition did not
# happen, re-tap the still-visible More tools control instead of waiting for
# a transition whose original touch may have been consumed by the overlay.
tools_opened=false
for attempt in $(seq 1 12); do
  sleep 1
  dump_ui "/data/local/tmp/mila-browser-tools-actions.xml" "$OUT/browser-tools-actions.xml"
  if grep -Fq 'content-desc="Back to profiles"' "$OUT/browser-tools-actions.xml"; then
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
# This initial snapshot captures the first viewport only. Tab preview sizing
# controls live lower in the same scrollable screen and are asserted below after
# deliberately scrolling them into view.
grep -Fq 'text="Customizations"' "$OUT/customizations-screen.xml"
grep -Fq 'Toolbar size' "$OUT/customizations-screen.xml"
grep -Fq 'Dynamic palette' "$OUT/customizations-screen.xml"
grep -Fq 'Accent strength' "$OUT/customizations-screen.xml"
if grep -Eq 'Search engine|Safe Browsing|Pop-up windows' "$OUT/customizations-screen.xml"; then
  echo "Search/privacy/website behavior settings leaked into Customizations."
  exit 1
fi
press_system_back
assert_browser_activity "Back from Customizations"
wait_for_ui_text "Search or type URL" "home-after-customizations"

# Reopen the shared tools sheet and scroll its grid until the exact
# clickable Settings item is exposed. The first visible viewport may contain
# only the profile tools; tapping before scrolling is a false test failure.
open_more_menu "settings-split"
settings_split_xml="$OUT/settings-split-more.xml"
settings_split_visible=false
for attempt in $(seq 1 10); do
  if grep -Fq 'content-desc="Settings"' "$settings_split_xml" &&
     node_inside_safe_tap_area "$settings_split_xml" desc "Settings"; then
    settings_split_visible=true
    break
  fi
  # Keep the gesture inside the Tools sheet's scrollable region. Ending
  # above the sheet boundary turned the previous swipe into a sheet dismissal.
  adb shell input swipe "$((display_width / 2))" "$((display_height * 86 / 100))" "$((display_width / 2))" "$((display_height * 64 / 100))" 450
  sleep 0.5
  dump_ui "/data/local/tmp/mila-settings-split-visible.xml" "$OUT/settings-split-visible.xml"
  settings_split_xml="$OUT/settings-split-visible.xml"
done
if [[ "$settings_split_visible" != true ]]; then
  echo "Settings clickable item did not become visible in the shared tools sheet."
  echo "Visible tool nodes:"
  grep -E 'content-desc="(Home|Find in page|Site information|New tab|Bookmark page|Bookmarks|History|Downloads|User scripts|Private browsing|Customizations|Settings)"' "$settings_split_xml" || true
  exit 1
fi
tap_node "$settings_split_xml" desc "Settings"
wait_for_ui_text "Search engine" "settings-screen"
dump_ui "/data/local/tmp/mila-settings-screen.xml" "$OUT/settings-screen.xml"
for settings_header in 'text="Settings"' 'text="General"' 'text="Customizations"' 'Search engine' 'Safe Browsing'; do
  if ! grep -Fq "$settings_header" "$OUT/settings-screen.xml"; then
    echo "Settings hub is missing its visible title, tab or initial General control: $settings_header"
    exit 1
  fi
done

# Pop-up windows is deliberately below the first viewport. Scroll the General
# panel before asserting it exists; never interpret an off-screen control as a
# missing setting on either API level.
settings_general_snapshot="$OUT/settings-screen.xml"
popups_setting_visible=false
for attempt in $(seq 1 7); do
  if grep -Fq 'Pop-up windows' "$settings_general_snapshot"; then
    popups_setting_visible=true
    break
  fi
  adb_swipe_with_retry "$((display_width / 2))" "$((display_height * 4 / 5))" "$((display_width / 2))" "$((display_height / 4))"
  sleep 0.5
  dump_ui "/data/local/tmp/mila-settings-screen-visible.xml" "$OUT/settings-screen-visible.xml"
  settings_general_snapshot="$OUT/settings-screen-visible.xml"
done
if [[ "$popups_setting_visible" != true ]]; then
  echo "Pop-up windows was not reachable by scrolling the General Settings panel."
  grep -E 'text=|content-desc=' "$settings_general_snapshot" | head -n 80 || true
  exit 1
fi
if grep -Eq 'Toolbar size|Dynamic palette|Accent strength|Tab previews' "$OUT/settings-screen.xml" "$OUT/settings-screen-visible.xml"; then
  echo "Appearance/toolbar/layout controls leaked into the General Settings tab."
  exit 1
fi
press_system_back
assert_browser_activity "Back from Settings"
wait_for_ui_text "Search or type URL" "home-after-settings"

# System Back from More Tools returns to Profiles; a second Back closes the hub.
open_more_menu "tools-back-navigation"
wait_for_ui_text "Back to profiles" "tools-back-navigation-open"
assert_browser_activity "More tools sheet"
press_system_back
wait_for_ui_text "Edit profile" "profiles-after-tools-back"
assert_browser_activity "Back from More tools to Profiles"
press_system_back
assert_browser_activity "Back from Profiles to Browser"
wait_for_ui_text "Search or type URL" "home-after-browser-tools"

echo "[4/10] Verify keyboard, search submission and persisted page navigation"
center="$(find_center "$OUT/home.xml" text "Search or type URL")"
read -r sx sy <<< "$center"
adb shell input tap "$sx" "$sy"
wait_for_keyboard_visible
# mShowRequested can become true before the first InputConnection is ready.
# Keep the measured keyboard-open duration above separate from typing readiness.
sleep 0.6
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

echo "Verify SPA pushState/replaceState and live tab-preview thumbnail updates"
# A URL-only SPA transition does not finish a document load. The tab must
# refresh both its stored URL/title and its screenshot after Chromium paints
# each route. Capture the prior thumbnail so we can observe each real update.
spa_previous_preview="$(active_tab_thumbnail_path "$(read_browser_prefs)")"
dump_ui "/sdcard/mila-spa-source-toolbar.xml" "$OUT/spa-source-toolbar.xml"
tap_node "$OUT/spa-source-toolbar.xml" desc "Home"
wait_for_ui_text "Search or type URL" "spa-history-home"
dump_ui "/sdcard/mila-spa-home.xml" "$OUT/spa-history-home.xml"
center="$(find_center "$OUT/spa-history-home.xml" text "Search or type URL")"
read -r spa_x spa_y <<< "$center"
adb shell input tap "$spa_x" "$spa_y"
# This is a fresh address-editor InputConnection, so wait until Android reports
# the actual visible IME window before injecting. mShowRequested alone can race
# the first characters and turn a URL into an unrelated search query.
wait_for_keyboard_visible
sleep 0.6
spa_test_url='http://127.0.0.1:8765/search-target.html?spa-test=1'
type_text_in_chunks "$spa_test_url"
wait_for_focused_edit_text_exact "$spa_test_url" "spa-address-entered"
adb logcat -c
adb shell input keyevent 66
wait_for_saved_url "spa-test=1" "spa-test-fixture-loaded"
spa_initial_preview="$(wait_for_active_tab_thumbnail_change "$spa_previous_preview" "spa-initial-preview")"
wait_for_web_console_marker "MILA_SPA_PUSH_STATE_UPDATED" "spa-pushstate"
wait_for_navigation_log_marker "spa-route-from-pushstate" "spa-pushstate"
wait_for_saved_url "spa-route-from-pushstate" "spa-pushstate-persisted"
spa_push_preview="$(wait_for_active_tab_thumbnail_change "$spa_initial_preview" "spa-pushstate-preview")"
wait_for_web_console_marker "MILA_SPA_REPLACE_STATE_UPDATED" "spa-replacestate"
wait_for_navigation_log_marker "spa-route-from-replacestate" "spa-replacestate"
wait_for_saved_url "spa-route-from-replacestate" "spa-replacestate-persisted"
spa_replace_preview="$(wait_for_active_tab_thumbnail_change "$spa_push_preview" "spa-replacestate-preview")"

# Background the Activity and prove that onStop() completed its per-tab
# WebView navigation save before terminating the process. "am kill" only kills
# processes Android currently considers safe to kill; a foreground-service or
# transient process state can make it a no-op. Once the stopped-state and its
# durable SAVE_STATE write are observed, force-stop is safe for this restart test.
echo "Verify per-tab Back/Forward history survives process restart"
adb logcat -c
adb shell input keyevent 3
activity_stopped=false
preview_lifecycle_log="$OUT/history-activity-stopped-before-kill.log"
for attempt in $(seq 1 20); do
  timeout -k 2 6 adb logcat -d -s MilaBrowsePreview:D > "$preview_lifecycle_log" 2>&1 || true
  if grep -Fq "ACTIVITY_STOPPED" "$preview_lifecycle_log"; then
    activity_stopped=true
    echo "BrowserActivity onStop() completed before process termination."
    break
  fi
  sleep 0.5
done
if [[ "$activity_stopped" != true ]]; then
  echo "BrowserActivity did not report ACTIVITY_STOPPED before process termination."
  cat "$preview_lifecycle_log"
  exit 1
fi
navigation_save_log="$OUT/history-save-before-process-stop.log"
timeout -k 2 6 adb logcat -d -s MilaBrowseNavigation:D > "$navigation_save_log" 2>&1 || true
if ! grep -F "SAVE_STATE" "$navigation_save_log" | grep -Fq "saved=true"; then
  echo "Activity stopped, but no per-tab navigation Bundle was durably saved."
  cat "$navigation_save_log"
  exit 1
fi
adb shell am force-stop com.milagro.browser
process_stopped=false
for attempt in $(seq 1 20); do
  app_pid="$(adb shell pidof com.milagro.browser | tr -d '\\r' || true)"
  if [[ -z "$app_pid" ]]; then
    process_stopped=true
    break
  fi
  sleep 0.5
done
if [[ "$process_stopped" != true ]]; then
  echo "The already-stopped Mila Browse process survived am force-stop."
  adb shell pidof com.milagro.browser || true
  exit 1
fi
# Clear all previous-process callbacks before the new Activity starts. Without
# this boundary, a stale pre-restart SPA log can falsely satisfy a Back check.
adb logcat -c
start_activity com.milagro.browser/.browser.BrowserActivity
wait_for_ui_text "Mila Browser Render Check" "history-restored-after-relaunch"
wait_for_navigation_log_marker "RESTORE_STATE" "history-state-restore"
if ! grep -F "RESTORE_STATE" "$OUT/history-state-restore-navigation.log" | grep -Fq "restored=true"; then
  echo "The tab did not restore a WebView navigation-state Bundle after process restart."
  cat "$OUT/history-state-restore-navigation.log"
  exit 1
fi
if ! grep -F "RESTORE_STATE" "$OUT/history-state-restore-navigation.log" | grep -Fq "back=true"; then
  echo "Restored WebView history has no Back entry after process restart."
  cat "$OUT/history-state-restore-navigation.log"
  exit 1
fi
wait_for_navigation_log_marker "BROWSER_BACK_DISPATCHER enabled=true" "history-back-dispatch-ready"
wait_for_saved_url "spa-route-from-replacestate" "history-url-after-relaunch"
assert_browser_activity "history-browser-before-back"
# Clear once more so only the actual post-relaunch Back traversal can satisfy
# the expected prior SPA URL and Forward capability assertion below.
adb logcat -c
press_system_back
wait_for_navigation_log_marker "spa-test=1" "history-back-after-relaunch"
wait_for_saved_url "spa-test=1" "history-back-url-after-relaunch"
assert_browser_activity "history-browser-after-back"
# Verify the fresh post-relaunch Back callback actually published Forward.
# The logcat buffer was cleared immediately before the gesture, so this cannot
# be satisfied by the pre-restart SPA callbacks.
if ! grep -F "spa-test=1" "$OUT/history-back-after-relaunch-navigation.log" | grep -Fq "forward=true"; then
  echo "Restored WebView history did not expose Forward after the actual Back gesture."
  cat "$OUT/history-back-after-relaunch-navigation.log"
  exit 1
fi
open_more_menu "history-forward-after-relaunch"
forward_menu_xml="$OUT/history-forward-after-relaunch-more.xml"
forward_item_visible=false
for attempt in $(seq 1 8); do
  if grep -Fq 'content-desc="Forward"' "$forward_menu_xml"; then
    forward_item_visible=true
    break
  fi
  adb shell input swipe "$((display_width / 2))" "$((display_height * 4 / 5))" "$((display_width / 2))" "$((display_height / 4))" 450
  sleep 0.5
  dump_ui "/data/local/tmp/mila-history-forward-more.xml" "$OUT/history-forward-more.xml"
  forward_menu_xml="$OUT/history-forward-more.xml"
done
if [[ "$forward_item_visible" != true ]]; then
  echo "Restored tab did not retain its Forward history after process restart."
  exit 1
fi
tap_node "$forward_menu_xml" desc "Forward"
wait_for_navigation_log_marker "spa-route-from-replacestate" "history-forward-after-relaunch"
wait_for_saved_url "spa-route-from-replacestate" "history-forward-url-after-relaunch"

# DOM accessibility may become visible before Chromium has committed a frame
# to the Android surface. Wait for the app visual-state callback before taking
# passive screenshots. This must run before keyboard timing so an IME delay
# cannot prevent the WebView/Compose surface from being visually verified.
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

# The address editor should transfer focus to Android's standard IME on
# initial activation and after the keyboard is dismissed and reopened. No
# artificial response-time threshold is imposed.
dump_ui "/sdcard/mila-search-toolbar-ready.xml" "$OUT/search-toolbar-ready.xml"
keyboard_address_init_started_ms="$(host_monotonic_ms)"
tap_node "$OUT/search-toolbar-ready.xml" desc "Address bar"
wait_for_keyboard_visible "$keyboard_address_init_started_ms" 2>&1 | tee "$OUT/keyboard-address-editor-init.txt"
press_system_back
wait_for_keyboard_hidden
sleep 0.25
dump_ui "/sdcard/mila-search-toolbar-warm.xml" "$OUT/search-toolbar-warm.xml"
keyboard_address_warm_started_ms="$(host_monotonic_ms)"
tap_node "$OUT/search-toolbar-warm.xml" desc "Address bar"
wait_for_keyboard_visible "$keyboard_address_warm_started_ms" 2>&1 | tee "$OUT/keyboard-address-editor-warm.txt"
press_system_back
wait_for_keyboard_hidden
sleep 0.25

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
press_system_back
sleep 1
# The local rich composer is already visible at the page's bottom on load.
# WebView exposes this focused editable as android.widget.EditText on Android 9+
# but newer providers may omit its HTML id from resource-id. Its class is unique
# on this page, so use the native accessibility class across API levels.
dump_ui /sdcard/mila-keyboard-editor.xml "$OUT/keyboard-editor.xml"

# This fixture intentionally places its rich composer below a tall spacer.
# Scroll the actual WebView content until Chromium exposes the focused editable
# as a native accessibility node; never tap a nonexistent/off-screen field.
keyboard_composer_selector=""
for attempt in $(seq 1 6); do
  if grep -Fq 'class="android.widget.EditText"' "$OUT/keyboard-editor.xml"; then
    keyboard_composer_selector="class"
    break
  fi
  if grep -Fq 'content-desc="Message composer"' "$OUT/keyboard-editor.xml"; then
    keyboard_composer_selector="desc"
    break
  fi
  adb_swipe_with_retry "$((display_width / 2))" "$((display_height * 9 / 10))" "$((display_width / 2))" "$((display_height * 3 / 10))"
  sleep 0.5
  dump_ui /sdcard/mila-keyboard-editor-scroll.xml "$OUT/keyboard-editor.xml"
done
if [[ -z "$keyboard_composer_selector" ]]; then
  # Older Android System WebView providers can render a contenteditable editor
  # correctly without publishing its HTML accessibility node as EditText or
  # exposing the aria-label in UiAutomator. Do not skip the input test or treat
  # the missing node as success: tap the fixture's known, visible composer area
  # after the same real page-scroll gestures and require the page's JS focus and
  # input markers below. This remains an actual touchscreen + Android IME test.
  echo "WebView accessibility tree omitted the contenteditable node; trying its measured fixture position."
  adb shell screencap -p /sdcard/mila-keyboard-editor-before-coordinate-tap.png
  adb pull /sdcard/mila-keyboard-editor-before-coordinate-tap.png "$OUT/keyboard-editor-before-coordinate-tap.png" >/dev/null
  keyboard_composer_selector="coordinate"
fi
keyboard_composer_started_ms="$(host_monotonic_ms)"
if [[ "$keyboard_composer_selector" == "class" ]]; then
  tap_node "$OUT/keyboard-editor.xml" class "android.widget.EditText"
elif [[ "$keyboard_composer_selector" == "desc" ]]; then
  tap_node "$OUT/keyboard-editor.xml" desc "Message composer"
else
  composer_x="$((display_width / 2))"
  composer_y="$((display_height * 4 / 5))"
  echo "Tapping contenteditable composer at screen coordinates ($composer_x,$composer_y)."
  adb shell input tap "$composer_x" "$composer_y"
fi
wait_for_keyboard_visible "$keyboard_composer_started_ms" 2>&1 | tee "$OUT/keyboard-composer-focus.txt"
wait_for_ui_text "COMPOSER_IN_VIEWPORT_LAYOUT_STABLE" "web-composer-visible"
type_text_in_chunks 'mila-composer-accepted'
wait_for_ui_text "COMPOSER_TEXT_ACCEPTED_LAYOUT_STABLE" "web-composer-input"

# Transfer focus to a second webpage field without dismissing the native IME.
dump_ui "/data/local/tmp/mila-keyboard-followup-picker.xml" "$OUT/keyboard-followup-picker.xml"
tap_node "$OUT/keyboard-followup-picker.xml" text "Focus follow-up field"
wait_for_keyboard_visible
wait_for_ui_text "FOLLOWUP_FIELD_IN_VIEWPORT_LAYOUT_STABLE" "web-followup-visible"
type_text_in_chunks 'mila-followup-accepted'
wait_for_ui_text "FOLLOWUP_TEXT_ACCEPTED_LAYOUT_STABLE" "web-followup-input"
if grep -Fq 'mode=LEGACY_IME_FOCUS_SCROLL' "$OUT/webview-ime-policy.log"; then
  timeout -k 2 6 adb logcat -d -s MilaBrowseIme:D > "$OUT/legacy-ime-focus-scroll.log" 2>&1 || true
  if ! grep -Fq 'IME_FOCUS_SCROLL occlusionPx=' "$OUT/legacy-ime-focus-scroll.log"; then
    echo "Legacy WebView did not receive measured keyboard overlap for the focused-input scroll."
    cat "$OUT/legacy-ime-focus-scroll.log"
    exit 1
  fi
fi
if grep -Fq 'COMPOSER_LAYOUT_VIEWPORT_SHRANK' "$OUT/wait-web-composer-input.xml"; then
  echo "The webpage layout viewport shrank while the Android keyboard was visible."
  exit 1
fi
if ! grep -Fq 'imeOcclusion=' "$OUT/wait-web-composer-input.xml"; then
  echo "The webpage did not receive the native keyboard occlusion boundary."
  exit 1
fi
if ! grep -Fq 'pageContextVisible=true' "$OUT/wait-web-composer-input.xml"; then
  echo "The page context is not visible above the floating keyboard."
  cat "$OUT/wait-web-composer-input.xml"
  exit 1
fi
if ! grep -Fq 'editorVisible=true' "$OUT/wait-web-composer-input.xml"; then
  echo "The focused webpage editor is not visible above the floating keyboard."
  cat "$OUT/wait-web-composer-input.xml"
  exit 1
fi
assert_focused_editor_above_keyboard "$OUT/wait-web-composer-input.xml"
adb shell screencap -p /sdcard/mila-keyboard-ime-overlay.png
adb pull /sdcard/mila-keyboard-ime-overlay.png "$OUT/keyboard-ime-overlay.png" >/dev/null
assert_not_black_screen "$OUT/keyboard-ime-overlay.png" "WebView page with the keyboard overlaying it"
press_system_back
wait_for_keyboard_hidden
dump_ui /sdcard/mila-keyboard-after-back.xml "$OUT/keyboard-after-back.xml"
tap_node "$OUT/keyboard-after-back.xml" text "Finish input session"
wait_for_ui_text "COMPOSER_IME_CLOSED_STABLE" "web-composer-ime-dismissed"

# Keep the same page foregrounded for five minutes after the native IME closes.
# The fixture records any later WebView visual-viewport jump, including the
# delayed 2-5 minute resize regression reported on physical devices.
echo "Holding the page for five minutes to detect a delayed stale IME viewport..."
sleep 312
dump_ui /sdcard/mila-keyboard-after-idle.xml "$OUT/keyboard-after-idle.xml"
if grep -Fq "COMPOSER_VIEWPORT_CHANGED_AFTER_CLOSE" "$OUT/keyboard-after-idle.xml"; then
  echo "The WebView viewport changed again after the keyboard had closed."
  exit 1
fi
if ! grep -Fq "COMPOSER_VIEWPORT_STABLE_AFTER_FIVE_MINUTES" "$OUT/keyboard-after-idle.xml"; then
  echo "The five-minute WebView viewport stability checkpoint did not complete."
  cat "$OUT/keyboard-after-idle.xml"
  exit 1
fi
adb shell screencap -p /sdcard/mila-keyboard-after-idle.png
adb pull /sdcard/mila-keyboard-after-idle.png "$OUT/keyboard-after-idle.png" >/dev/null
assert_not_black_screen "$OUT/keyboard-after-idle.png" "WebView page after five-minute keyboard idle"
assert_toolbar_visible "$OUT/keyboard-after-idle.png"

open_profile_menu "keyboard-after"
keyboard_tabs_after="$(grep -o 'content-desc="Close tab"' "$OUT/keyboard-after-profile-menu.xml" | wc -l)"
press_system_back
if [[ "$keyboard_tabs_after" != "$keyboard_tabs_before" ]]; then
  echo "Focusing the page composer changed the tab count: before=$keyboard_tabs_before after=$keyboard_tabs_after"
  exit 1
fi
# The fixture never requests a popup. Any popup callback during composer focus
# indicates an unexpected blank browser window and fails this regression.
if timeout -k 2 10 adb logcat -d -t 20000 | grep -F 'MilaBrowseWindows' | grep -E 'CREATE|CLOSE' | grep -F 'keyboard-editor.html' >/dev/null; then
  echo "Unexpected WebView popup activity occurred while the composer fixture was foregrounded."
  exit 1
fi

echo "[5/10] Verify profile and tab switching preserve live pages"
start_activity com.milagro.browser/.browser.BrowserActivity -a android.intent.action.VIEW -d 'http://127.0.0.1:8765/tab-live-target.html' >/dev/null
wait_for_saved_url "tab-live-target.html" "tab-live-target"
wait_for_ui_text "TAB_STATE_" "tab-live-target"
dump_ui "/data/local/tmp/mila-tab-live-initial.xml" "$OUT/tab-live-initial.xml"
live_tab_state="$(grep -o 'TAB_STATE_[0-9][0-9]*' "$OUT/tab-live-initial.xml" | head -n 1)"
if [[ -z "$live_tab_state" ]]; then
  echo "Tab live-state fixture did not expose its unique document token."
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
if ! grep -Fq 'Mila Browse preview' "$OUT/tabs-1.xml"; then
  echo "A newly opened blank tab did not expose the Mila Browse preview in its tab card."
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
  # The title must be visible as the card caption, not merely embedded in the
  # preview image's accessible description. Keep scrolling until that Text node
  # itself enters the viewport on both compact and tall emulator layouts.
  if grep -Fq "text=\"$live_tab_state\"" "$OUT/tabs-1.xml"; then
    live_tab_visible=true
    break
  fi
  adb_swipe_with_retry "$((display_width / 2))" "$((display_height * 4 / 5))" "$((display_width / 2))" "$((display_height / 4))"
  sleep 0.5
  dump_ui /sdcard/mila-tabs-scroll.xml "$OUT/tabs-1.xml"
done
if [[ "$live_tab_visible" != true ]]; then
  echo "Vertical scrolling did not bring the live tab's page-title caption into view."
  grep -E 'text=|content-desc=' "$OUT/tabs-1.xml" | grep -F "$live_tab_state" || true
  exit 1
fi
# The same title is available on the preview image for accessible tab selection.
tap_node "$OUT/tabs-1.xml" desc "Preview of $live_tab_state"
sleep 3
dump_ui "/data/local/tmp/mila-tab-live-restored.xml" "$OUT/tab-live-restored.xml"
grep -Fq "$live_tab_state" "$OUT/tab-live-restored.xml" || {
  echo "Switching back to a tab recreated its WebView or reloaded its document."
  exit 1
}
# Browsers and WebView providers may throttle background-page timers.
# The exact per-document token above is the state-preservation assertion: if
# switching tabs recreated or reloaded this page, its Date.now() token would differ.
open_tabs_from_toolbar "tabs-final"
cp "$OUT/tabs-final-tabs.xml" "$OUT/tabs-1.xml"
press_system_back
sleep 1
# Profile chips select a profile without dismissing the sheet or recreating pages.
open_profile_menu "profile-menu-personal"
grep -q 'Personal' "$OUT/profile-menu-personal-profile-menu.xml"
if ADD_PROFILE_LABEL="$(python3 - "$OUT/profile-menu-personal-profile-menu.xml" <<'PY'
import sys, xml.etree.ElementTree as ET
root=ET.parse(sys.argv[1]).getroot()
node=next((n for n in root.iter("node") if n.attrib.get("content-desc","").startswith("Add profile (")),None)
if node is None:
    raise SystemExit("The profile manager has no Add profile accessibility control.")
if node.attrib.get("enabled")!="true" or node.attrib.get("clickable")!="true":
    print("Named profile creation is correctly disabled because this WebView provider lacks isolated-profile support.",file=sys.stderr)
    raise SystemExit(1)
print(node.attrib["content-desc"])
PY
)"; then
  tap_node "$OUT/profile-menu-personal-profile-menu.xml" desc "$ADD_PROFILE_LABEL"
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
press_system_back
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

echo "[6/10] Verify Customizations and the Settings hub are functional destinations"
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
cp "$OUT/wait-customizations-screen.xml" "$OUT/customizations.xml"
grep -q 'Settings' "$OUT/customizations.xml"
grep -q 'General' "$OUT/customizations.xml"
grep -q 'Customizations' "$OUT/customizations.xml"

echo "Verify Accent Strength changes and persists per profile"
tap_node "$OUT/customizations.xml" text "Accent strength"
wait_for_ui_text "Soft" "accent-strength-options"
cp "$OUT/wait-accent-strength-options.xml" "$OUT/accent-strength-options.xml"
tap_node "$OUT/accent-strength-options.xml" text "Soft"
sleep 1
dump_ui "/sdcard/mila-accent-strength-soft.xml" "$OUT/accent-strength-soft.xml"
grep -q 'text="Soft"' "$OUT/accent-strength-soft.xml" || {
  echo "Selecting Soft did not update the visible Accent Strength selection."
  exit 1
}
preferences_state="$(read_browser_prefs || true)"
printf '%s\n' "$preferences_state" > "$OUT/accent-strength-personal-preferences.xml"
grep -Fq '<string name="accentStrength:personal">Soft</string>' <<< "$preferences_state" || {
  echo "Soft Accent Strength was not persisted under the Personal profile key."
  exit 1
}
if [[ "$PROFILE_CREATED" == true ]]; then
  python3 - "$preferences_state" <<'PY'
import json, sys, xml.etree.ElementTree as ET
root=ET.fromstring(sys.argv[1])
entry=next((node for node in root.findall("string") if node.attrib.get("name")=="profiles"),None)
profiles=json.loads(entry.text or "[]") if entry is not None else []
qa=next((p for p in profiles if p.get("name")=="QAProfile"),None)
if qa is None: raise SystemExit("QAProfile missing from persisted profile state.")
key="accentStrength:"+qa["id"]
saved=next((node.text for node in root.findall("string") if node.attrib.get("name")==key),None)
if saved!="Strong":
    raise SystemExit(f"QAProfile Accent Strength should remain Strong, got {saved!r}")
print("QAProfile Accent Strength remains Strong and independent from Personal.")
PY
fi

for customizations_label in "Dark appearance" "Dynamic palette" "Accent strength" "Toolbar size" "Toolbar height" "Toolbar corner radius" "Toolbar gradient" "Restore toolbar defaults" "Home button" "Search engine control" "Tab counter" "More tools" "Tab preview height" "Tab preview width" "Tab previews" "Confirm closing tabs"; do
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
  if grep -Fq '<string name="toolbarDensity:personal">Comfortable</string>' <<< "$preferences_state" &&
     grep -Eq 'name="toolbarHeightDp:personal" value="72"' <<< "$preferences_state"; then
    toolbar_density_saved=true
    break
  fi
  sleep 1
done
if [[ "$toolbar_density_saved" != true ]]; then
  echo "Selecting Comfortable did not persist toolbarDensity."
  exit 1
fi
# Set the profile-specific toolbar height and corner radius through their DP controls.
toolbar_height_visible=false
for attempt in $(seq 1 10); do
  dump_ui "/data/local/tmp/mila-toolbar-height.xml" "$OUT/toolbar-height.xml"
  if node_inside_safe_tap_area "$OUT/toolbar-height.xml" desc "Toolbar height"; then
    toolbar_height_visible=true
    break
  fi
  adb shell input swipe "$((display_width / 2))" "$((display_height * 4 / 5))" "$((display_width / 2))" "$((display_height / 4))" 450
  sleep 0.5
done
if [[ "$toolbar_height_visible" != true ]]; then
  echo "Profile toolbar height slider never became visible."
  exit 1
fi
toolbar_height_center="$(find_center "$OUT/toolbar-height.xml" desc "Toolbar height")"
read -r toolbar_height_x toolbar_height_y <<< "$toolbar_height_center"
adb shell input swipe "$toolbar_height_x" "$toolbar_height_y" "$((display_width * 9 / 10))" "$toolbar_height_y" 300
toolbar_height_saved=false
for attempt in $(seq 1 15); do
  preferences_state="$(read_browser_prefs || true)"
  if grep -Eq 'name="toolbarHeightDp:personal" value="(8[0-4])"' <<< "$preferences_state"; then
    toolbar_height_saved=true
    break
  fi
  sleep 1
done
if [[ "$toolbar_height_saved" != true ]]; then
  echo "Changing toolbar height did not persist a profile-specific dp value."
  printf '%s\\n' "$preferences_state"
  exit 1
fi

toolbar_radius_visible=false
for attempt in $(seq 1 10); do
  dump_ui "/data/local/tmp/mila-toolbar-corner-radius.xml" "$OUT/toolbar-corner-radius.xml"
  if node_inside_safe_tap_area "$OUT/toolbar-corner-radius.xml" desc "Toolbar corner radius"; then
    toolbar_radius_visible=true
    break
  fi
  adb shell input swipe "$((display_width / 2))" "$((display_height * 4 / 5))" "$((display_width / 2))" "$((display_height / 4))" 450
  sleep 0.5
done
if [[ "$toolbar_radius_visible" != true ]]; then
  echo "Profile toolbar corner-radius slider never became visible."
  exit 1
fi
toolbar_radius_center="$(find_center "$OUT/toolbar-corner-radius.xml" desc "Toolbar corner radius")"
read -r toolbar_radius_x toolbar_radius_y <<< "$toolbar_radius_center"
adb shell input swipe "$toolbar_radius_x" "$toolbar_radius_y" "$((display_width * 9 / 10))" "$toolbar_radius_y" 300
toolbar_radius_saved=false
for attempt in $(seq 1 15); do
  preferences_state="$(read_browser_prefs || true)"
  if grep -Eq 'name="toolbarCornerRadiusDp:personal" value="(4[3-8])"' <<< "$preferences_state"; then
    toolbar_radius_saved=true
    break
  fi
  sleep 1
done
if [[ "$toolbar_radius_saved" != true ]]; then
  echo "Changing toolbar corner radius did not persist a profile-specific dp value."
  printf '%s\\n' "$preferences_state"
  exit 1
fi

# Choose and persist the selected profile's toolbar gradient.
gradient_visible=false
for attempt in $(seq 1 8); do
  dump_ui "/data/local/tmp/mila-toolbar-gradient.xml" "$OUT/toolbar-gradient.xml"
  if node_inside_safe_tap_area "$OUT/toolbar-gradient.xml" desc "Toolbar gradient Sunset"; then
    gradient_visible=true
    break
  fi
  adb shell input swipe "$((display_width / 2))" "$((display_height * 4 / 5))" "$((display_width / 2))" "$((display_height / 4))" 450
  sleep 0.5
done
if [[ "$gradient_visible" != true ]]; then
  echo "Toolbar gradient presets never became visible."
  exit 1
fi
tap_node "$OUT/toolbar-gradient.xml" desc "Toolbar gradient Sunset"
gradient_saved=false
for attempt in $(seq 1 15); do
  preferences_state="$(read_browser_prefs || true)"
  if grep -Eq 'name="toolbarGradientIndex:personal" value="1"' <<< "$preferences_state"; then
    gradient_saved=true
    break
  fi
  sleep 1
done
if [[ "$gradient_saved" != true ]]; then
  echo "Selecting Sunset did not persist the active profile's toolbar gradient."
  exit 1
fi

# Change the profile-specific tab preview size, then verify persistence in dp.
height_visible=false
for attempt in $(seq 1 10); do
  dump_ui "/data/local/tmp/mila-tab-preview-height.xml" "$OUT/tab-preview-height.xml"
  if grep -Fq 'content-desc="Tab preview height"' "$OUT/tab-preview-height.xml"; then
    height_visible=true
    break
  fi
  adb shell input swipe "$((display_width / 2))" "$((display_height * 4 / 5))" "$((display_width / 2))" "$((display_height / 4))" 450
  sleep 0.5
done
if [[ "$height_visible" != true ]]; then
  echo "Profile tab preview height slider never became visible."
  exit 1
fi
height_center="$(find_center "$OUT/tab-preview-height.xml" desc "Tab preview height")"
read -r height_x height_y <<< "$height_center"
adb shell input swipe "$height_x" "$height_y" "$((display_width * 4 / 5))" "$height_y" 300
height_saved=false
saved_height=""
for attempt in $(seq 1 15); do
  preferences_state="$(read_browser_prefs || true)"
  # A swipe ending at 80% of screen width lands around 188dp on this slider,
  # not at its 208dp maximum. Require a changed, profile-scoped value within
  # the supported range instead of assuming the gesture hit the final thumb stop.
  saved_height="$(python3 - "$preferences_state" <<'PY'
import re, sys
match = re.search(r'<int name="tabPreviewHeightDp:personal" value="(\d+)"', sys.argv[1])
print(match.group(1) if match else "")
PY
)"
  if [[ "$saved_height" =~ ^[0-9]+$ ]] && (( saved_height > 112 && saved_height <= 208 && saved_height >= 96 )); then
    height_saved=true
    break
  fi
  sleep 1
done
if [[ "$height_saved" != true ]]; then
  echo "Changing tab preview height did not persist a changed profile-specific dp value in range 96..208 (got ${saved_height:-missing})."
  printf '%s\\n' "$preferences_state"
  exit 1
fi
echo "Personal tab-preview height persisted at ${saved_height}dp."

# Verify preview width independently. Width and height are profile-owned dp
# values, so this check must read the owning profile key after the real slider gesture.
width_visible=false
for attempt in $(seq 1 10); do
  dump_ui "/data/local/tmp/mila-tab-preview-width.xml" "$OUT/tab-preview-width.xml"
  if grep -Fq 'content-desc="Tab preview width"' "$OUT/tab-preview-width.xml"; then
    width_visible=true
    break
  fi
  adb shell input swipe "$((display_width / 2))" "$((display_height * 4 / 5))" "$((display_width / 2))" "$((display_height / 4))" 450
  sleep 0.5
done
if [[ "$width_visible" != true ]]; then
  echo "Profile tab preview width slider never became visible."
  exit 1
fi
width_center="$(find_center "$OUT/tab-preview-width.xml" desc "Tab preview width")"
read -r width_x width_y <<< "$width_center"
adb shell input swipe "$width_x" "$width_y" "$((display_width * 4 / 5))" "$width_y" 300
width_saved=false
saved_width=""
for attempt in $(seq 1 15); do
  preferences_state="$(read_browser_prefs || true)"
  saved_width="$(python3 - "$preferences_state" <<'PY'
import re, sys
match = re.search(r'<int name="tabPreviewWidthDp:personal" value="(\d+)"', sys.argv[1])
print(match.group(1) if match else "")
PY
)"
  if [[ "$saved_width" =~ ^[0-9]+$ ]] && (( saved_width > 128 && saved_width <= 240 && saved_width >= 112 )); then
    width_saved=true
    break
  fi
  sleep 1
done
if [[ "$width_saved" != true ]]; then
  echo "Changing tab preview width did not persist a changed profile-specific dp value in range 112..240 (got ${saved_width:-missing})."
  printf '%s\\n' "$preferences_state"
  exit 1
fi
echo "Personal tab-preview width persisted at ${saved_width}dp."

restore_action_visible=false
for attempt in $(seq 1 8); do
  dump_ui "/data/local/tmp/mila-toolbar-restore.xml" "$OUT/toolbar-restore.xml"
  if grep -Fq 'Restore toolbar defaults' "$OUT/toolbar-restore.xml"; then
    restore_action_visible=true
    break
  fi
  # Restore toolbar defaults appears directly after the toolbar gradient,
  # above the profile tab-layout section. We are at the bottom after changing
  # the tab height, so scroll back toward the top instead of deeper downward.
  adb shell input swipe "$((display_width / 2))" "$((display_height / 4))" "$((display_width / 2))" "$((display_height * 4 / 5))" 450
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
  if grep -Fq '<string name="toolbarDensity:personal">Compact</string>' <<< "$preferences_state" &&
     grep -Eq 'name="toolbarHeightDp:personal" value="64"' <<< "$preferences_state" &&
     grep -Eq 'name="toolbarCornerRadiusDp:personal" value="36"' <<< "$preferences_state" &&
     grep -Eq 'name="toolbarGradientIndex:personal" value="-1"' <<< "$preferences_state"; then
    toolbar_defaults_restored=true
    break
  fi
  sleep 1
done
if [[ "$toolbar_defaults_restored" != true ]]; then
  echo "Restore toolbar defaults did not reset the profile's density, height, corner radius and gradient."
  exit 1
fi
# Capture Customizations while that screen is still displayed.
adb shell screencap -p /sdcard/mila-customizations.png
adb pull /sdcard/mila-customizations.png "$OUT/customizations.png" >/dev/null
assert_not_black_screen "$OUT/customizations.png" "Customizations"

# One Back returns from Customizations to the still-live browser tab.
# Verify the real page toolbar and keep the Activity open for the next tools check.
press_system_back
wait_for_ui_text "Address bar" "toolbar-defaults-home"
dump_ui "/data/local/tmp/mila-toolbar-defaults-home.xml" "$OUT/toolbar-defaults-home.xml"
grep -Fq 'content-desc="Address bar"' "$OUT/toolbar-defaults-home.xml"
grep -Fq 'content-desc="Home"' "$OUT/toolbar-defaults-home.xml"
grep -Fq 'content-desc="Profiles"' "$OUT/toolbar-defaults-home.xml"
grep -Fq 'content-desc="More tools"' "$OUT/toolbar-defaults-home.xml"

# Do not send a second Back here: with no page history it correctly exits the
# browser Activity. Open the tools sheet directly from the still-active page.
# Settings opens the General tab of the same Settings hub as Customizations.
open_more_menu "settings-entry"
settings_menu_xml="$OUT/settings-entry-more.xml"
settings_entry_visible=false
for attempt in $(seq 1 12); do
  # Require a clickable Settings node whose center is inside the safe content area.
  # A node clipped by the gesture-navigation region is visible to UiAutomator but
  # the center tap is intercepted by the system bar and never reaches Compose.
  settings_center_y="$(python3 - "$settings_menu_xml" <<'PY'
import re, sys, xml.etree.ElementTree as ET
try:
    root = ET.parse(sys.argv[1]).getroot()
except Exception:
    raise SystemExit(0)
for node in root.iter("node"):
    if node.attrib.get("content-desc") == "Settings" and node.attrib.get("clickable") == "true":
        bounds = list(map(int, re.findall(r"-?\d+", node.attrib.get("bounds", ""))))
        if len(bounds) == 4:
            print((bounds[1] + bounds[3]) // 2)
            raise SystemExit(0)
raise SystemExit(0)
PY
)"
  safe_tap_y="$((display_height * 88 / 100))"
  if [[ "$settings_center_y" =~ ^[0-9]+$ ]] && (( settings_center_y <= safe_tap_y )); then
    settings_entry_visible=true
    break
  fi
  adb shell input swipe "$((display_width / 2))" "$((display_height * 86 / 100))" "$((display_width / 2))" "$((display_height * 64 / 100))" 450
  sleep 0.5
  dump_ui "/data/local/tmp/mila-settings-menu-visible.xml" "$OUT/settings-menu-visible.xml"
  settings_menu_xml="$OUT/settings-menu-visible.xml"
done
if [[ "$settings_entry_visible" != true ]]; then
  echo "Settings accessibility control is missing from the toolbar browser-tools sheet."
  echo "Visible tool nodes:"
  grep -E 'content-desc="(Home|Find in page|Site information|New tab|Bookmark page|Bookmarks|History|Downloads|User scripts|Private browsing|Customizations|Settings)"' "$settings_menu_xml" || true
  exit 1
fi
set -x
tap_node "$settings_menu_xml" desc "Settings"
wait_for_ui_text "Search engine" "settings-screen"
settings_source="$OUT/wait-settings-screen.xml"
echo "Settings hub snapshot: source=$settings_source output=$OUT/settings.xml"
if [[ ! -s "$settings_source" ]]; then
  echo "Settings hierarchy snapshot is missing after the Search engine marker."
  ls -la "$OUT" || true
  exit 1
fi
cp "$settings_source" "$OUT/settings.xml" || {
  echo "Could not copy the captured Settings hierarchy."
  ls -la "$OUT" || true
  exit 1
}
for settings_header in "Settings" "General" "Customizations"; do
  if grep -Fq "$settings_header" "$OUT/settings.xml"; then
    echo "Settings hub header confirmed: $settings_header"
  else
    echo "Settings hub header missing: $settings_header"
    grep -E 'text=|content-desc=' "$OUT/settings.xml" | head -n 60 || true
    exit 1
  fi
done
set +x

# Verify every General setting, scrolling only when a control is outside the
# captured viewport. Keep the latest snapshot for subsequent checks.
settings_snapshot="$OUT/settings.xml"
for settings_label in "Search engine" "Safe Browsing" "Third-party cookies" "JavaScript" "Pop-up windows" "Load images" "Page text size"; do
  settings_found=false
  echo "Checking General Settings control: $settings_label"
  if grep -Fq "$settings_label" "$settings_snapshot"; then
    settings_found=true
  else
    for attempt in 1 2 3 4 5 6 7; do
      adb_swipe_with_retry "$((display_width / 2))" "$((display_height * 4 / 5))" "$((display_width / 2))" "$((display_height / 4))"
      sleep 0.5
      dump_ui "/data/local/tmp/mila-settings-visible.xml" "$OUT/settings-visible.xml"
      settings_snapshot="$OUT/settings-visible.xml"
      if grep -Fq "$settings_label" "$settings_snapshot"; then
        settings_found=true
        break
      fi
    done
  fi
  if [[ "$settings_found" != true ]]; then
    echo "Settings is missing a browser/privacy control: $settings_label"
    exit 1
  fi
done
if grep -Eq 'Dark appearance|Dynamic palette|Accent strength|Toolbar size|Tab previews|Confirm closing tabs' "$OUT/settings.xml" "$OUT/settings-visible.xml"; then
  echo "Appearance/toolbar/layout controls leaked into the General Settings tab."
  exit 1
fi

# Switch to Customizations within the same Settings surface, verify it is a real
# second panel, then return to General without dismissing/recreating the screen.
tap_node "$settings_snapshot" text "Customizations"
wait_for_ui_text "Toolbar size" "settings-hub-customizations"
cp "$OUT/wait-settings-hub-customizations.xml" "$OUT/settings-hub-customizations.xml"
grep -q 'Settings' "$OUT/settings-hub-customizations.xml"
grep -q 'General' "$OUT/settings-hub-customizations.xml"
grep -q 'Customizations' "$OUT/settings-hub-customizations.xml"
grep -q 'Toolbar size' "$OUT/settings-hub-customizations.xml"
grep -q 'Dynamic palette' "$OUT/settings-hub-customizations.xml"
if grep -Eq 'Search engine|Safe Browsing|Pop-up windows|Page text size' "$OUT/settings-hub-customizations.xml"; then
  echo "General browsing controls remained in the Customizations panel."
  exit 1
fi
tap_node "$OUT/settings-hub-customizations.xml" text "General"
# General's scroll position is intentionally retained across the in-place tab
# switch. Wait for the General tab itself, then verify a General control is visible
# either at the remembered position or after a bounded scroll to an available control.
wait_for_ui_text "General" "settings-hub-general-restored"
cp "$OUT/wait-settings-hub-general-restored.xml" "$OUT/settings-hub-general-restored.xml"
grep -q 'Settings' "$OUT/settings-hub-general-restored.xml"
grep -q 'Customizations' "$OUT/settings-hub-general-restored.xml"
general_control_visible=false
for attempt in $(seq 1 7); do
  if grep -Eq 'Search engine|Page text size|JavaScript|Pop-up windows' "$OUT/settings-hub-general-restored.xml"; then
    general_control_visible=true
    break
  fi
  adb_swipe_with_retry "$((display_width / 2))" "$((display_height / 4))" "$((display_width / 2))" "$((display_height * 4 / 5))"
  sleep 0.5
  dump_ui "/data/local/tmp/mila-settings-hub-general-visible.xml" "$OUT/settings-hub-general-restored.xml"
done
if [[ "$general_control_visible" != true ]]; then
  echo "Returning to General did not restore its browsing settings content."
  grep -E 'text=|content-desc=' "$OUT/settings-hub-general-restored.xml" | head -n 80 || true
  exit 1
fi
adb shell screencap -p /sdcard/mila-settings.png
adb pull /sdcard/mila-settings.png "$OUT/settings.png" >/dev/null
assert_not_black_screen "$OUT/settings.png" "Settings"
press_system_back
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
center="$(find_center "$OUT/script-editor.xml" text "Match pattern")"
read -r mx my <<< "$center"
adb shell input tap "$mx" "$my"
type_text_in_chunks 'http://127.0.0.1/userscript-target.html'
press_system_back
sleep 1
dump_ui "/data/local/tmp/mila-script-editor-pattern.xml" "$OUT/script-editor-pattern.xml"
center="$(find_center "$OUT/script-editor-pattern.xml" text "JavaScript")"
read -r jx jy <<< "$center"
adb shell input tap "$jx" "$jy"
type_text_in_chunks 'document.body.innerHTML=12345'
press_system_back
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
# Record the opener URL before closing the popup. WebView providers do not
# consistently expose anchor text from the restored opener in UiAutomator,
# so prove return by active-tab URL/title and a real rendered page capture.
popup_opener_url="popup-launch.html"
tap_node "$OUT/popup-target.xml" text "Close popup"
wait_for_saved_url "$popup_opener_url" "popup-return-to-opener"
wait_for_ui_text "Popup test" "popup-opener-restored"
assert_browser_activity "Popup opener restored"
adb shell screencap -p /sdcard/mila-popup-return.png
adb pull /sdcard/mila-popup-return.png "$OUT/popup-return.png" >/dev/null
assert_not_black_screen "$OUT/popup-return.png" "Popup opener restored"
dump_ui /sdcard/mila-popup-return.xml "$OUT/popup-return.xml"
grep -q 'Popup test' "$OUT/popup-return.xml"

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
center="$(find_center "$OUT/personal-seed-home.xml" text "Search or type URL")"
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
  center="$(find_center "$OUT/qa-profile-home.xml" text "Search or type URL")"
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
  center="$(find_center "$OUT/personal-check-home.xml" text "Search or type URL")"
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
center="$(find_center "$OUT/private-home.xml" text "Search or type URL")"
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
grep -Fq 'Private session only' "$OUT/private-downloads-created.xml" || {
  echo "The private download opened a non-private Downloads queue."
  exit 1
}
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
dump_ui /sdcard/mila-private-close-toolbar.xml "$OUT/private-close-toolbar.xml"
tap_node "$OUT/private-close-toolbar.xml" desc "Close private mode"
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
dump_ui /sdcard/mila-private-second-close.xml "$OUT/private-second-close.xml"
tap_node "$OUT/private-second-close.xml" desc "Close private mode"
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

echo "[10/10] Check crash log and save report"
timeout -k 2 10 adb logcat -d -t 12000 > "$OUT/logcat.txt"
if grep -A6 'FATAL EXCEPTION' "$OUT/logcat.txt" | grep -q 'com.milagro.browser'; then
  echo "Mila Browse fatal exception detected"
  exit 1
fi
{
  echo "# Mila Browse v0.48.0 Android emulator smoke tests"
  echo
  echo "- Debug APK install via Android PackageManager: passed"
  echo "- New Tab brand and single rounded pill toolbar with Home, address, tab count and overflow: passed"
  echo "- Search and keyboard submission loaded visible local WebView HTML content: passed"
  echo "- The focused WebView contenteditable composer remained in the visible viewport with the software keyboard open: passed"
  echo "- The WebView contenteditable composer accepted typed text with the software keyboard open: passed"
  echo "- The keyboard overlay did not shrink the webpage layout viewport while editing: passed"
  echo "- The WebView visual/layout viewports remained stable for five minutes after IME dismissal: passed"
  echo "- Page and address toolbar pixels both visible after WebView visual-state completion: passed; inspect page.png"
  echo "- Native Android IME opened for the browser address editor and reopened after dismissal: passed"
  echo "- Native Android IME opened for the webpage contenteditable composer and accepted typed input with the page layout stable: passed"
  IME_POLICY_LINE="$(grep -F 'WEBVIEW_IME_POLICY' "$OUT/webview-ime-policy.log" | tail -n 1)"
  if [[ -z "$IME_POLICY_LINE" ]]; then
    echo "The WebView IME viewport policy was not recorded in the emulator evidence."
    exit 1
  fi
  echo "- WebView keyboard viewport strategy: ${IME_POLICY_LINE#*WEBVIEW_IME_POLICY }"
  echo "- Profile icon opened the combined Profiles sheet with colored horizontal profiles and two-column vertical tab previews: passed"
  echo "- Settings kept General and Customizations in one in-place hub: passed"
  echo "- General settings contained search, privacy and website-content controls: passed"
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
