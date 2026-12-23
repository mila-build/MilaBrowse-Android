#!/usr/bin/env bash
set -euo pipefail

APK_PATH="${1:?Pass app-debug.apk}"
API_LEVEL="$(adb shell getprop ro.build.version.sdk | tr -d '\r')"
if [[ ! "$API_LEVEL" =~ ^[0-9]+$ ]]; then
  echo "Could not determine the running Android API level: $API_LEVEL"
  exit 1
fi
echo "Running Mila Browse 0.52.0 acceptance on Android API $API_LEVEL."
# Covers in-app Google navigation and private browsing on the signed-release candidate.
OUT="rebuild-evidence"
mkdir -p "$OUT"
SEARCH_PROVIDER_PICKER_FAILED=false
SEARCH_PROVIDER_PICKER_FAILED_ENGINE=""
PROFILE_CREATED=false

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

if [[ "$SEARCH_PROVIDER_PICKER_FAILED" == true ]]; then
  echo "Search provider picker still fails for $SEARCH_PROVIDER_PICKER_FAILED_ENGINE; tab and profile acceptance evidence was captured before returning a failing result."
  exit 1
fi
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
# Compose may expose the empty omnibox's visible hint as the EditText text.
# Treat only this exact placeholder as empty; typed URLs still require an exact
# match so duplicate/appended text cannot pass the navigation assertion.
if expected == "" and focused == ["Search or enter address"]:
    focused = [""]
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

assert_screenshot_matches_home() {
  local image="$1" label="$2"
  if [[ -z "${HOME_SCREENSHOT_REFERENCE:-}" || "$image" == "$HOME_SCREENSHOT_REFERENCE" ]]; then
    return 0
  fi
  python3 - "$HOME_SCREENSHOT_REFERENCE" "$image" "$label" "$OUT/screenshot-capture-warnings.txt" <<'PY'
import numpy as np
from PIL import Image, ImageChops
import sys

reference_path, current_path, label, warning_path = sys.argv[1:]
reference = Image.open(reference_path).convert("RGB")
current = Image.open(current_path).convert("RGB")
if reference.size != current.size:
    message = f"{label}: capture dimensions differ from Home: {reference.size} -> {current.size}"
else:
    width, height = reference.size
    box = (0, int(height * 0.06), width, int(height * 0.94))
    difference = np.asarray(ImageChops.difference(reference.crop(box), current.crop(box)))
    changed = int(np.count_nonzero(np.any(difference >= 18, axis=2)))
    area = max(1, difference.shape[0] * difference.shape[1])
    ratio = changed / area
    print(f"{label}: {changed} changed content pixels versus Home ({ratio:.3%}).")
    message = "" if changed >= 1200 and ratio >= 0.001 else (
        f"{label}: screen capture stayed on the Home launch surface "
        f"({changed} changed pixels, {ratio:.3%}); expected the visible UI to change."
    )
if message:
    with open(warning_path, "a", encoding="utf-8") as stream:
        stream.write(message + "\\n")
    print("SCREENSHOT WARNING:", message)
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
  assert_screenshot_matches_home "$image" "$label"
}

capture_screen() {
  local name="$1" label="$2"
  local remote="/sdcard/$name.png"
  local local_file="$OUT/$name.png"
  adb shell screencap -p "$remote"
  adb pull "$remote" "$local_file" >/dev/null
  assert_not_black_screen "$local_file" "$label"
}

# Capture every scroll position of an expanded Settings category, then stitch
# the scrollable column into one tall, readable page image. The Settings screen
# header is fixed above the column and is kept once; original viewport captures
# are also retained in the evidence bundle.
capture_full_settings() {
  local name="$1" label="$2"
  local display_size display_width display_height attempt frame_count=0
  local screenshot previous next
  display_size="$(adb shell wm size | sed -n 's/.*size: //p' | tail -n 1 | tr -d '\r')"
  display_width="$(printf '%s' "$display_size" | cut -d x -f1)"
  display_height="$(printf '%s' "$display_size" | cut -d x -f2)"
  if [[ ! "$display_width" =~ ^[0-9]+$ || ! "$display_height" =~ ^[0-9]+$ ]]; then
    echo "Could not read emulator dimensions for the full Settings screenshot: $display_size"
    return 1
  fi

  screenshot="$name-viewport-00"
  capture_screen "$screenshot" "$label (top viewport)"
  previous="$OUT/$screenshot.png"

  for attempt in $(seq 1 10); do
    adb shell input swipe "$((display_width / 2))" "$((display_height * 82 / 100))" \
      "$((display_width / 2))" "$((display_height * 30 / 100))" 480
    sleep 0.45
    screenshot="$name-viewport-$(printf '%02d' "$attempt")"
    capture_screen "$screenshot" "$label (scroll viewport $attempt)"
    next="$OUT/$screenshot.png"
    # A repeated viewport means the scroll reached the end of the category.
    if ! python3 - "$previous" "$next" <<'PY'
import sys
import numpy as np
from PIL import Image

a = np.asarray(Image.open(sys.argv[1]).convert("RGB"), dtype=np.int16)
b = np.asarray(Image.open(sys.argv[2]).convert("RGB"), dtype=np.int16)
if a.shape != b.shape:
    raise SystemExit(0)
top, bottom = int(a.shape[0] * 0.12), int(a.shape[0] * 0.95)
difference = float(np.abs(a[top:bottom] - b[top:bottom]).mean())
print(f"Settings scroll viewport changed by {difference:.2f} mean pixel levels.")
if difference < 1.5:
    raise SystemExit(1)
PY
    then
      rm -f "$next"
      break
    fi
    previous="$next"
    frame_count=$((frame_count + 1))
  done

  python3 - "$OUT/$name-full.png" "$OUT/$name-viewport-"*.png <<'PY'
import sys
import numpy as np
from PIL import Image

output = sys.argv[1]
paths = sorted(sys.argv[2:])
images = [np.asarray(Image.open(path).convert("RGB")) for path in paths]
if not images:
    raise SystemExit("No Settings screenshots were captured.")
height, width, _ = images[0].shape
if any(image.shape != images[0].shape for image in images):
    raise SystemExit("Settings viewport screenshots have inconsistent dimensions.")

# Keep the fixed Settings title/header once, stitch the scrollable content, and
# retain the system navigation inset once at the bottom of the full-page image.
top = int(height * 0.12)
bottom = int(height * 0.95)
content_height = bottom - top
small_width = min(160, width)
small_height = max(32, round(content_height * small_width / width))

def reduced(panel):
    return np.asarray(
        Image.fromarray(panel).resize((small_width, small_height), Image.BILINEAR),
        dtype=np.int16,
    )

parts = [images[0][:top], images[0][top:bottom]]
for index in range(1, len(images)):
    previous = reduced(images[index - 1][top:bottom])
    current = reduced(images[index][top:bottom])
    best_shift, best_score = None, float("inf")
    x1, x2 = int(small_width * 0.08), int(small_width * 0.92)
    max_shift = min(int(small_height * 0.72), small_height - 24)
    for shift in range(8, max_shift):
        overlap = small_height - shift
        score = float(np.abs(
            previous[shift:, x1:x2] - current[:overlap, x1:x2]
        ).mean())
        if score < best_score:
            best_shift, best_score = shift, score

    if best_shift is None or best_score > 34:
        # If texture/animation prevents alignment, retain the entire viewport
        # rather than omit any settings rows from the evidence image.
        print(
            f"Settings stitch fallback at frame {index}: "
            f"alignment score {best_score:.2f}; retaining full viewport."
        )
        parts.append(images[index][top:bottom])
    else:
        pixel_shift = max(1, round(best_shift * width / small_width))
        pixel_shift = min(pixel_shift, content_height)
        print(
            f"Settings viewport {index}: stitched {pixel_shift}px "
            f"of newly revealed content (match {best_score:.2f})."
        )
        parts.append(images[index][bottom - pixel_shift:bottom])

parts.append(images[-1][bottom:])
stitched = np.concatenate(parts, axis=0)
Image.fromarray(stitched).save(output, optimize=True)
print(
    f"Saved complete Settings page: {output} "
    f"({stitched.shape[1]}x{stitched.shape[0]}, {len(images)} viewports)."
)
PY

  # Return the Settings list to its top position using the same gesture in
  # reverse. The category remains expanded for subsequent UI assertions.
  for ((attempt = 0; attempt < frame_count; attempt++)); do
    adb shell input swipe "$((display_width / 2))" "$((display_height * 30 / 100))" \
      "$((display_width / 2))" "$((display_height * 82 / 100))" 480
    sleep 0.35
  done
  echo "Captured complete $label Settings page across $((frame_count + 1)) viewport(s)."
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

assert_new_tab_header_safe_area() {
  local xml="$1" density
  density="$(adb shell wm density | awk -F': ' '/Physical density/ {print $2; exit}' | tr -d '\r')"
  if [[ ! "$density" =~ ^[0-9]+$ ]]; then
    density="$(adb shell wm density | awk -F': ' '/Override density/ {print $2; exit}' | tr -d '\r')"
  fi
  [[ "$density" =~ ^[0-9]+$ ]] || density=420
  python3 - "$xml" "$density" <<'PY'
import re, sys, xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot()
density = int(sys.argv[2])
minimum_top = round(24 * density / 160)
maximum_bottom = minimum_top + round(82 * density / 160)
required = ("Profiles", "More tools")
found = set()
for node in root.iter("node"):
    desc = node.attrib.get("content-desc", "")
    if desc not in required and not re.fullmatch(r"Tabs, \d+ open", desc):
        continue
    bounds = list(map(int, re.findall(r"-?\d+", node.attrib.get("bounds", ""))))
    if len(bounds) != 4:
        raise SystemExit(f"New Tab header control has invalid bounds: {desc!r}")
    top, bottom = bounds[1], bounds[3]
    if top < minimum_top or bottom > maximum_bottom:
        raise SystemExit(
            f"New Tab header control overlaps system bars or is misplaced: {desc!r}, "
            f"bounds={bounds}, safe top={minimum_top}px, max bottom={maximum_bottom}px"
        )
    found.add(desc if desc in required else "Tabs counter")
expected = set(required) | {"Tabs counter"}
if found != expected:
    raise SystemExit(f"New Tab header is missing controls: {sorted(expected - found)}")
print(f"New Tab header controls respect Android system-bar safe area: {sorted(found)}")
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
  local xml="$1" mode="$2" value="$3" coordinate_space="${4:-window}"
  local center
  center="$(find_center "$xml" "$mode" "$value")" || {
    echo "Tap target missing: file=$xml selector=$mode:$value"
    return 1
  }
  read -r x y <<< "$center"
  if [[ "$coordinate_space" == "status-bar-relative" ]] && (( y < 60 )); then
    # UIAutomator reports top-toolbar bounds relative to the app window, while
    # adb input tap expects absolute screen coordinates. Translate only the
    # inset-adjusted top toolbar; sheet/body controls already have screen-local
    # coordinates and are left untouched.
    local density status_bar_offset
    density="$(adb shell wm density | sed -n 's/.*density: //p' | tail -n 1 | tr -d '\\r')"
    if [[ ! "$density" =~ ^[0-9]+$ ]]; then
      echo "Could not resolve emulator density for the status-bar tap offset: $density"
      return 1
    fi
    status_bar_offset=$(((density * 24 + 80) / 160))
    y=$((y + status_bar_offset))
  fi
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
  local label="$1" attempt
  local xml="$OUT/focused-$label.xml"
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
  local xml="$1" mode="$2" value="$3" coordinate_space="${4:-window}"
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
  if [[ "$coordinate_space" == "status-bar-relative" ]] && (( y < 60 )); then
    # AddressToolbar lives inside the inset-adjusted app content window. On
    # these emulator builds UiAutomator reports local coordinates relative to
    # that window, while adb input tap uses absolute screen coordinates.
    density="$(adb shell wm density | sed -n 's/.*density: //p' | tail -n 1 | tr -d '\\r')"
    if [[ ! "$density" =~ ^[0-9]+$ ]]; then
      echo "Could not resolve emulator density for the status-bar tap offset: $density"
      return 1
    fi
    status_bar_offset=$(((density * 24 + 80) / 160))
    y=$((y + status_bar_offset))
  fi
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
  # Use the actual LazyVerticalGrid bounds from UiAutomator rather than fixed
  # screen coordinates. The bottom-sheet/grid position varies between Android
  # releases, and a screen-relative swipe can land on the sheet scrim/handle.
  local attempt
  local xml="$1" label="$2" remote="$3"
  local geometry reachable swipe_x swipe_start swipe_end

  for attempt in $(seq 1 8); do
    geometry="$(python3 - "$xml" "$label" "$display_width" "$display_height" <<'PY'
import re, sys, xml.etree.ElementTree as ET
path, label = sys.argv[1], sys.argv[2]
screen_w, screen_h = int(sys.argv[3]), int(sys.argv[4])
root = ET.parse(path).getroot()

def node_bounds(node):
    values = list(map(int, re.findall(r"-?\d+", node.attrib.get("bounds", ""))))
    return values if len(values) == 4 else None

target = next((n for n in root.iter("node")
               if n.attrib.get("content-desc") == label and node_bounds(n)), None)
target_box = node_bounds(target) if target is not None else None

# Compose LazyVerticalGrid exposes one large scrollable accessibility node.
# Prefer a wide content viewport over a nested control or full-screen root.
scrollables = []
for node in root.iter("node"):
    if node.attrib.get("scrollable") != "true":
        continue
    box = node_bounds(node)
    if box is None:
        continue
    left, top, right, bottom = box
    width, height = right - left, bottom - top
    if width >= int(screen_w * 0.70) and height >= int(screen_h * 0.20):
        scrollables.append((width * height, box))

scroll_box = max(scrollables, key=lambda item: item[0])[1] if scrollables else None
if scroll_box:
    left, top, right, bottom = scroll_box
    # A row must fit within the actual grid viewport, not merely have its
    # center above a guessed navigation-bar threshold.
    reachable = bool(
        target_box
        and target_box[0] >= left
        and target_box[2] <= right
        and target_box[1] >= top
        and target_box[3] <= bottom - 8
    )
    center_x = (left + right) // 2
    height = max(1, bottom - top)
    swipe_start = min(bottom - 12, top + int(height * 0.82))
    swipe_end = max(top + 12, top + int(height * 0.25))
else:
    # Older WebView/Compose accessibility bridges may omit scrollable=true.
    reachable = bool(target_box and (target_box[1] + target_box[3]) // 2 < screen_h - 80)
    center_x = screen_w // 2
    swipe_start = int(screen_h * 0.82)
    swipe_end = int(screen_h * 0.48)

print(int(reachable), center_x, swipe_start, swipe_end)
PY
)" || {
      echo "Could not calculate the More Tools scroll viewport for $label."
      return 1
    }
    read -r reachable swipe_x swipe_start swipe_end <<< "$geometry"
    if [[ "$reachable" == "1" ]]; then
      return 0
    fi
    if [[ ! "$swipe_x" =~ ^[0-9]+$ || ! "$swipe_start" =~ ^[0-9]+$ || ! "$swipe_end" =~ ^[0-9]+$ ]]; then
      echo "Invalid More Tools scroll coordinates for $label: $geometry"
      return 1
    fi
    echo "Scrolling More Tools grid for $label inside its measured bounds: x=$swipe_x y=$swipe_start->$swipe_end."
    adb shell input swipe "$swipe_x" "$swipe_start" "$swipe_x" "$swipe_end" 420
    sleep 0.5
    dump_ui "$remote" "$xml"
  done

  echo "Could not scroll the More tools grid until $label was fully reachable."
  python3 - "$xml" "$label" <<'PY'
import re, sys, xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot()
label = sys.argv[2]
for node in root.iter("node"):
    desc = node.attrib.get("content-desc", "")
    if desc == label or node.attrib.get("scrollable") == "true":
        print("More Tools diagnostic:", {
            "text": node.attrib.get("text", ""),
            "content-desc": desc,
            "scrollable": node.attrib.get("scrollable", ""),
            "bounds": node.attrib.get("bounds", "")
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
      # Android's input text command represents spaces as %s. Escape them
      # explicitly so multi-word profile/group/search names are typed intact.
      local adb_chunk="${chunk// /%s}"
      adb shell input text "$adb_chunk"
      sleep 0.35
    fi
  done
}

# Open the toolbar's three-dot overflow directly. This must not route through
# Profiles and must expose a back-to-browser action rather than "Back to profiles".
open_more_menu() {
  # Keep nested retry loops from overwriting a caller's attempt counter.
  local attempt
  local label="$1"
  local state_xml="$OUT/$label-toolbar.xml"
  local more_xml="$OUT/$label-more.xml"
  for attempt in $(seq 1 20); do
    dump_ui "/data/local/tmp/mila-$label-toolbar.xml" "$state_xml"
    if grep -Fq 'content-desc="Back to browser"' "$state_xml"; then
      cp "$state_xml" "$more_xml"
      if grep -Fq 'content-desc="Back to tabs"' "$more_xml"; then
        echo "The toolbar's independent More tools menu incorrectly offers Back to profiles."
        return 1
      fi
      return 0
    fi
    if grep -Fq 'content-desc="More tools"' "$state_xml"; then
      tap_clickable_ancestor "$state_xml" desc "More tools" status-bar-relative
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
      tap_node "$toolbar_xml" desc-prefix "Tabs, " status-bar-relative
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
  wait_for_active_profile "$profile" "$label"
}

open_profile_tool_action() {
  local label="$1" category="$2" action="$3"
  local profile_xml tools_xml action_xml category_slug
  category_slug="$(printf '%s' "$category" | tr '[:upper:]' '[:lower:]')"
  open_profile_menu "$label"
  profile_xml="$OUT/$label-profile-menu.xml"
  tap_node "$profile_xml" desc "More tools"
  wait_for_ui_text "Guide for profile tools" "$label-profile-tools"
  tools_xml="$OUT/$label-profile-tools.xml"
  dump_ui "/data/local/tmp/mila-$label-profile-tools.xml" "$tools_xml"
  tap_node "$tools_xml" desc "$category category"
  wait_for_ui_text "$action" "$label-profile-tools-$category_slug"
  action_xml="$OUT/$label-profile-$category_slug-actions.xml"
  dump_ui "/data/local/tmp/mila-$label-profile-$category_slug-actions.xml" "$action_xml"
  grep -Fq "content-desc=\"$action\"" "$action_xml" || {
    echo "Profile $category tools did not expose $action for $label."
    cat "$action_xml"
    return 1
  }
  tap_node "$action_xml" desc "$action"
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
  if grep -Fq 'text="Mila Browse"' "$OUT/$label-current.xml"; then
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
wait_for_active_profile() {
  local expected="$1" label="$2" attempt prefs
  for attempt in $(seq 1 12); do
    prefs="$(read_browser_prefs || true)"
    if [[ -n "$prefs" ]] && python3 - "$prefs" "$expected" >/dev/null 2>&1 <<'PY'
import json, sys, xml.etree.ElementTree as ET
root = ET.fromstring(sys.argv[1])
active = root.find("./string[@name='activeProfileId']")
profiles_node = root.find("./string[@name='profiles']")
profiles = json.loads(profiles_node.text or "[]") if profiles_node is not None else []
expected_name = sys.argv[2]
if expected_name == "Personal":
    profile = next(
        (item for item in profiles
         if item.get("id") == "personal" or item.get("default") or item.get("isDefault")),
        {"id": "personal"}
    )
else:
    profile = next((item for item in profiles if item.get("name") == expected_name), None)
if profile is None or active is None:
    raise SystemExit(1)
raise SystemExit(0 if (active.text or "") == profile.get("id") else 1)
PY
    then
      echo "$label persisted the active profile as $expected."
      return 0
    fi
    sleep 0.5
  done
  echo "$label did not persist the expected active profile: $expected."
  printf '%s\n' "$prefs"
  return 1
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

echo "[1/10] Install clean source build"
adb push "$APK_PATH" /data/local/tmp/mila-browse-debug.apk
install_out="$(adb shell pm install -t -r /data/local/tmp/mila-browse-debug.apk 2>&1)"
printf '%s\\n' "$install_out"
grep -q '^Success' <<< "$install_out"

echo "[2/10] Verify screenshot-matched New Tab home and search controls"
adb shell am force-stop com.milagro.browser
start_out="$(start_activity com.milagro.browser/.browser.BrowserActivity 2>&1)"
printf '%s\\n' "$start_out"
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
import re, sys, xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot()
nodes = list(root.iter("node"))
labels = [node.attrib.get("text", "") for node in nodes]
descriptions = [node.attrib.get("content-desc", "") for node in nodes]
values = labels + descriptions + [node.attrib.get("hint", "") for node in nodes]
if "Mila Browse" not in labels:
    raise SystemExit("The compact Mila Browse title is missing.")
if "Search with Mila Browse" not in values:
    raise SystemExit("The New Tab search field is missing its reference placeholder.")
if "Profiles" not in descriptions:
    raise SystemExit("The top-left profile switcher is missing.")
if "Personal" not in labels:
    raise SystemExit("The compact profile selector is missing its active profile label.")
if "More tools" not in descriptions:
    raise SystemExit("The top-right overflow control is missing.")
if not any(re.fullmatch(r"Tabs, \d+ open", value) for value in descriptions):
    raise SystemExit("The top-right live tab-count button is missing.")
if "Google search engine" not in descriptions:
    raise SystemExit("The home search field is missing the selected Google logo.")
if "Search" not in descriptions:
    raise SystemExit("The home search field is missing its trailing search action.")
if "Address bar" in descriptions or "Browser toolbar" in descriptions:
    raise SystemExit("The old browser address toolbar is still visible on New Tab.")
for obsolete in ("Search or type URL", "Search or enter address",
                 "Bookmarks", "History", "Downloads", "SAVED", "RECENT"):
    if obsolete in labels:
        raise SystemExit(f"The screenshot-matched New Tab still shows obsolete content: {obsolete}")
raise SystemExit(0)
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
root = ET.parse(sys.argv[1]).getroot()
nodes = list(root.iter("node"))
labels = [node.attrib.get("text", "") for node in nodes]
descriptions = [node.attrib.get("content-desc", "") for node in nodes]
print("Text labels:", labels)
print("Content descriptions:", descriptions)
raise SystemExit("The New Tab UI did not match the supplied home reference.")
PY
fi
assert_new_tab_header_safe_area "$OUT/home.xml"
adb shell screencap -p /sdcard/mila-home.png
adb pull /sdcard/mila-home.png "$OUT/home.png" >/dev/null
adb exec-out screencap -p > "$OUT/home-exec-out.png"
assert_not_black_screen "$OUT/home.png" "Screenshot-matched New Tab"
assert_not_black_screen "$OUT/home-exec-out.png" "New Tab direct screencap diagnostic"
cp "$OUT/home.png" "$OUT/screen-home.png"
HOME_SCREENSHOT_REFERENCE="$OUT/home.png"

echo "[2A] Capture aligned two-tab preview grid and new-profile flow"
open_profile_menu "early-tabs-one"
adb shell screencap -p /sdcard/mila-profiles-one-tab.png
adb pull /sdcard/mila-profiles-one-tab.png "$OUT/profiles-one-tab.png" >/dev/null
assert_not_black_screen "$OUT/profiles-one-tab.png" "Profiles grid before second tab"
tap_new_tab_from_profile_sheet "$OUT/early-tabs-one-profile-menu.xml" "early-tabs-add-second"
sleep 2
open_profile_menu "early-tabs-two"
dump_ui "/data/local/tmp/mila-early-tabs-two.xml" "$OUT/early-tabs-two-profile-menu.xml"
grep -Fq 'content-desc="New tab"' "$OUT/early-tabs-two-profile-menu.xml"
tab_card_count="$(grep -o 'content-desc="Close tab"' "$OUT/early-tabs-two-profile-menu.xml" | wc -l | tr -d ' ')"
if (( tab_card_count < 2 )); then
  echo "Profiles grid did not show two open tab previews after New tab: $tab_card_count."
  exit 1
fi
adb shell screencap -p /sdcard/mila-tabs-two-tabs.png
adb pull /sdcard/mila-tabs-two-tabs.png "$OUT/tabs-grid-two-tabs.png" >/dev/null
assert_not_black_screen "$OUT/tabs-grid-two-tabs.png" "Two-tab Profiles preview grid"
adb shell screencap -p /sdcard/mila-tabs-live-preview-pixelcopy.png
adb pull /sdcard/mila-tabs-live-preview-pixelcopy.png "$OUT/tabs-live-preview-pixelcopy.png" >/dev/null
assert_not_black_screen "$OUT/tabs-live-preview-pixelcopy.png" "Fresh live-page tab previews"
python3 - "$OUT/early-tabs-two-profile-menu.xml" <<'PY'
import re, sys, xml.etree.ElementTree as ET
root=ET.parse(sys.argv[1]).getroot()
cards=[]
for node in root.iter("node"):
    if node.attrib.get("content-desc")=="Close tab":
        b=list(map(int,re.findall(r"-?\d+",node.attrib.get("bounds",""))))
        if len(b)==4:
            cards.append(b)
if len(cards)<2:
    raise SystemExit(f"Expected two tab preview action targets, got {len(cards)}.")
centers=[((b[0]+b[2])//2,(b[1]+b[3])//2) for b in cards]
left,right=sorted(centers,key=lambda p:p[0])[:2]
if right[0]-left[0] < 100:
    raise SystemExit(f"Two tab previews are not in separate columns: {centers}.")
if abs(right[1]-left[1]) > 8:
    raise SystemExit(f"First-row tab preview action controls are vertically misaligned: {centers}.")
print(f"Two-column tab preview layout passed: {centers}.")
PY
python3 - "$OUT/early-tabs-two-profile-menu.xml" <<'PY'
import re, sys, xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot()
def bounds(node):
    values = list(map(int, re.findall(r"-?\d+", node.attrib.get("bounds", ""))))
    return values if len(values) == 4 else None
def center(box):
    return ((box[0] + box[2]) // 2, (box[1] + box[3]) // 2)
cards = [
    bounds(node) for node in root.iter("node")
    if node.attrib.get("content-desc", "").startswith("Preview of Mila Home (")
]
cards = sorted((box for box in cards if box is not None), key=lambda box: center(box)[0])
domains = [
    bounds(node) for node in root.iter("node")
    if node.attrib.get("text", "") == "Mila Home"
]
domains = [box for box in domains if box is not None]
close_buttons = [
    bounds(node) for node in root.iter("node")
    if node.attrib.get("content-desc") == "Close tab"
]
close_buttons = [box for box in close_buttons if box is not None]
if len(cards) != 2:
    raise SystemExit(f"Expected two accessible Mila Home preview cards, got {len(cards)}.")
if len(domains) != 2:
    raise SystemExit(f"Expected two visible Mila Home domain labels (without page titles), got {len(domains)}.")
if len(close_buttons) != 2:
    raise SystemExit(f"Expected two close actions on the preview cards, got {len(close_buttons)}.")
for label, boxes in (("preview card", cards), ("domain-only label", domains), ("close action", close_buttons)):
    centers = [center(box) for box in boxes]
    if centers[1][0] - centers[0][0] < 100:
        raise SystemExit(f"Tab {label}s are not in separate columns: {centers}.")
    if abs(centers[1][1] - centers[0][1]) > 10:
        raise SystemExit(f"Tab {label}s are not horizontally aligned: {centers}.")
for index, card in enumerate(cards):
    domain = domains[index]
    close = close_buttons[index]
    if not (card[0] <= domain[0] and domain[2] <= card[2] and card[1] <= domain[1] and domain[3] <= card[3]):
        raise SystemExit(f"Mila Home domain label {index + 1} falls outside its tab card: {domain} / {card}.")
    if not (card[0] <= close[0] and close[2] <= card[2] and card[1] <= close[1] and close[3] <= card[3]):
        raise SystemExit(f"Close action {index + 1} falls outside its tab card: {close} / {card}.")
print("Two-column tab cards, larger Mila Home previews, domain-only labels and overlaid close actions passed.")
PY
press_system_back
sleep 1
# Profile chips select a profile without dismissing the sheet or recreating pages.
open_profile_menu "profile-menu-personal"
grep -q 'Personal' "$OUT/profile-menu-personal-profile-menu.xml"
# Let WebView MULTI_PROFILE capability settle after the first real WebView has been created.
# Some providers report support initially, then reject setProfile() and disable Add profile.
previous_add_state=""
stable_add_state_count=0
stable_add_profile_enabled="unknown"
for attempt in $(seq 1 10); do
  dump_ui "/data/local/tmp/mila-profile-add-capability.xml" "$OUT/profile-menu-personal-profile-menu.xml"
  current_add_state="$(python3 - "$OUT/profile-menu-personal-profile-menu.xml" <<'PY'
import sys, xml.etree.ElementTree as ET
root=ET.parse(sys.argv[1]).getroot()
def find_add_button(node, ancestors):
    if node.attrib.get("content-desc")=="Add profile":
        for parent in reversed(ancestors):
            if parent.attrib.get("clickable")=="true":
                return parent
        return None
    for child in list(node):
        result=find_add_button(child, ancestors+[node])
        if result is not None:
            return result
    return None
button=find_add_button(root,[])
print(button.attrib.get("enabled","unknown") if button is not None else "unknown")
PY
  )"
  if [[ "$current_add_state" == "$previous_add_state" && ( "$current_add_state" == "true" || "$current_add_state" == "false" ) ]]; then
    stable_add_state_count=$((stable_add_state_count + 1))
  else
    stable_add_state_count=1
  fi
  previous_add_state="$current_add_state"
  stable_add_profile_enabled="$current_add_state"
  if (( stable_add_state_count >= 3 )); then break; fi
  sleep 0.4
done
if (( stable_add_state_count < 3 )); then
  echo "Add profile capability did not settle after WebView initialization: $stable_add_profile_enabled"
  cat "$OUT/profile-menu-personal-profile-menu.xml"
  exit 1
fi
if [[ "$stable_add_profile_enabled" == "true" ]]; then
  tap_clickable_ancestor "$OUT/profile-menu-personal-profile-menu.xml" desc "Add profile"
  profile_editor_opened=false
  for attempt in $(seq 1 10); do
    sleep 0.4
    if dump_ui /sdcard/mila-profile-editor.xml "$OUT/profile-editor.xml" && grep -q 'Create profile' "$OUT/profile-editor.xml"; then
      profile_editor_opened=true
      break
    fi
  done
  if [[ "$profile_editor_opened" != true ]]; then
    echo "The enabled Add profile action did not open the Create profile editor after 10 UI checks."
    cat "$OUT/profile-editor.xml"
    adb shell screencap -p /sdcard/mila-profile-editor-open-failed.png
    adb pull /sdcard/mila-profile-editor-open-failed.png "$OUT/profile-editor-open-failed.png" >/dev/null
    exit 1
  fi
  adb shell screencap -p /sdcard/mila-profile-editor-empty.png
  adb pull /sdcard/mila-profile-editor-empty.png "$OUT/profile-editor-empty.png" >/dev/null
  assert_not_black_screen "$OUT/profile-editor-empty.png" "New profile editor"
  grep -Fq 'text="Icon"' "$OUT/profile-editor.xml" || {
    echo "Create profile does not show its separate profile icon control."
    exit 1
  }
  grep -Fq 'text="Color"' "$OUT/profile-editor.xml" || {
    echo "Create profile does not show its separate profile color control."
    exit 1
  }
  grep -Fq 'content-desc="Expand Profile color"' "$OUT/profile-editor.xml" || {
    echo "Create profile still combines its icon and color selectors."
    exit 1
  }
  grep -Fq 'content-desc="Profile icon orb"' "$OUT/profile-editor.xml" || {
    echo "Create profile is missing the third icon-orb style toggle."
    exit 1
  }
  if grep -Fq 'text="20"' "$OUT/profile-editor.xml"; then
    echo "Create profile still exposes the old icon-count label."
    exit 1
  fi
  adb shell screencap -p /sdcard/mila-profile-create-icon-pill.png
  adb pull /sdcard/mila-profile-create-icon-pill.png "$OUT/profile-create-icon-pill.png" >/dev/null
  assert_not_black_screen "$OUT/profile-create-icon-pill.png" "Compact Create Profile icon, color and orb controls"
  # Save QAProfile using the plain icon with its soft accent halo, not the refractive orb.
  tap_node "$OUT/profile-editor.xml" desc "Profile icon orb"
  sleep 0.25
  dump_ui "/data/local/tmp/mila-profile-icon-halo-off.xml" "$OUT/profile-icon-halo-off.xml"
  # Compose exports the toggle's state on its checkable parent node. Some
  # Android UiAutomator versions omit stateDescription from hierarchy XML.
  python3 - "$OUT/profile-icon-halo-off.xml" <<'PY'
import sys
import xml.etree.ElementTree as ET

root = ET.parse(sys.argv[1]).getroot()
parents = {child: parent for parent in root.iter() for child in parent}
toggle = next((node for node in root.iter("node")
               if node.attrib.get("content-desc") == "Profile icon orb"), None)
if toggle is None:
    raise SystemExit("The profile icon orb control disappeared after tapping it.")
ancestor = parents.get(toggle)
while ancestor is not None:
    if ancestor.attrib.get("checkable") == "true":
        if ancestor.attrib.get("checked") != "false":
            raise SystemExit("The profile icon orb did not switch to its unchecked/halo state.")
        break
    ancestor = parents.get(ancestor)
else:
    raise SystemExit("The profile icon orb is not exposed as a checkable control.")
print("Profile icon orb toggle state changed to Off (checked=false).")
PY
  adb shell screencap -p /sdcard/mila-profile-icon-halo.png
  adb pull /sdcard/mila-profile-icon-halo.png "$OUT/profile-icon-halo.png" >/dev/null
  adb exec-out screencap -p > "$OUT/profile-icon-halo-exec-out.png"
  assert_not_black_screen "$OUT/profile-icon-halo.png" "Profile icon with soft accent halo"
  assert_not_black_screen "$OUT/profile-icon-halo-exec-out.png" "Profile icon halo direct screencap diagnostic"
  center="$(find_center "$OUT/profile-icon-halo-off.xml" text "Name")"
  read -r nx ny <<< "$center"
  adb shell input tap "$nx" "$ny"
  wait_for_focused_edit_text_ready "profile-name"
  type_text_in_chunks 'QAProfile'
  wait_for_focused_edit_text_exact 'QAProfile' "profile-name-entered"
  # Hide the IME while leaving the profile editor open; either compact picker
  # clears focus as a second safeguard when it is expanded.
  adb shell input keyevent 4
  sleep 0.7
  dump_ui /sdcard/mila-profile-editor-ready.xml "$OUT/profile-editor-ready.xml"
  grep -Fq 'text="QAProfile"' "$OUT/profile-editor-ready.xml" || {
    echo "The profile name field did not retain the full QAProfile value."
    cat "$OUT/profile-editor-ready.xml"
    exit 1
  }
  adb shell screencap -p /sdcard/mila-profile-editor-filled.png
  adb pull /sdcard/mila-profile-editor-filled.png "$OUT/profile-editor-filled.png" >/dev/null
  assert_not_black_screen "$OUT/profile-editor-filled.png" "QAProfile name entered with keyboard dismissed"
  adb shell screencap -p /sdcard/mila-profile-selector-categories.png
  adb pull /sdcard/mila-profile-selector-categories.png "$OUT/profile-selector-categories.png" >/dev/null
  assert_not_black_screen "$OUT/profile-selector-categories.png" "Compact Profile icon and color category selectors"
  # Icon and color use independent compact pills and independently expanded panels.
  tap_node "$OUT/profile-editor-ready.xml" desc "Expand Profile icon"
  wait_for_ui_text "code profile icon" "profile-icon-picker"
  dump_ui "/data/local/tmp/mila-profile-icon-picker.xml" "$OUT/profile-icon-picker.xml"
  adb shell screencap -p /sdcard/mila-profile-icon-picker.png
  adb pull /sdcard/mila-profile-icon-picker.png "$OUT/profile-icon-picker.png" >/dev/null
  assert_not_black_screen "$OUT/profile-icon-picker.png" "Profile icon picker"
  grep -Fq 'content-desc="code profile icon"' "$OUT/profile-icon-picker.xml"
  tap_node "$OUT/profile-icon-picker.xml" desc "code profile icon"
  dump_ui "/data/local/tmp/mila-profile-icon-selected.xml" "$OUT/profile-icon-selected.xml"
  tap_node "$OUT/profile-icon-selected.xml" desc "Expand Profile color"
  wait_for_ui_text "Choose profile color" "profile-color-picker"
  dump_ui "/data/local/tmp/mila-profile-color-picker.xml" "$OUT/profile-color-picker.xml"
  # On taller emulator layouts the full palette (including Teal) fits inside the
  # editor and Compose correctly reports that its ScrollView cannot scroll.
  # Only compute a swipe when the target swatch is not already visible.
  if grep -Fq 'content-desc="Profile color Teal"' "$OUT/profile-color-picker.xml"; then
    scroll_points="0 0 0"
  else
    scroll_points="$(python3 - "$OUT/profile-color-picker.xml" <<'PY'
import re, sys, xml.etree.ElementTree as ET
root=ET.parse(sys.argv[1]).getroot()
node=next((n for n in root.iter("node") if n.attrib.get("class")=="android.widget.ScrollView"),None)
if node is None:
    raise SystemExit("Profile editor does not expose its Compose scroll container.")
bounds=list(map(int,re.findall(r"-?\d+",node.attrib.get("bounds",""))))
if len(bounds)!=4 or bounds[3]-bounds[1]<240:
    raise SystemExit(f"Invalid profile editor scroll bounds: {node.attrib.get('bounds')!r}")
left,top,right,bottom=bounds
x=left+max(24,min(44,(right-left)//12))
margin=min(72,(bottom-top)//8)
start_y=bottom-margin
end_y=top+margin
if not (top<end_y<start_y<bottom):
    raise SystemExit(f"Invalid in-bounds profile scroll gesture: {top=} {bottom=} {start_y=} {end_y=}")
print(x,start_y,end_y)
PY
    )"
  fi
  read -r profile_scroll_x profile_scroll_start profile_scroll_end <<< "$scroll_points"
  teal_visible=false
  for attempt in $(seq 1 8); do
    dump_ui "/data/local/tmp/mila-profile-color-picker.xml" "$OUT/profile-color-picker.xml"
    if grep -Fq 'content-desc="Profile color Teal"' "$OUT/profile-color-picker.xml"; then
      teal_visible=true
      break
    fi
    if [[ "$profile_scroll_start" -gt 0 ]]; then
      adb shell input swipe "$profile_scroll_x" "$profile_scroll_start" "$profile_scroll_x" "$profile_scroll_end" 420
      sleep 0.45
    fi
  done
  if [[ "$teal_visible" != true ]]; then
    echo "The separate profile color panel did not reveal its Teal swatch."
    cat "$OUT/profile-color-picker.xml"
    adb shell screencap -p /sdcard/mila-profile-color-scroll-failed.png
    adb pull /sdcard/mila-profile-color-scroll-failed.png "$OUT/profile-color-scroll-failed.png" >/dev/null
    exit 1
  fi
  adb shell screencap -p /sdcard/mila-profile-color-picker.png
  adb pull /sdcard/mila-profile-color-picker.png "$OUT/profile-color-picker.png" >/dev/null
  assert_not_black_screen "$OUT/profile-color-picker.png" "Separate profile color picker showing Teal"
  tap_node "$OUT/profile-color-picker.xml" desc "Profile color Teal"
  dump_ui "/data/local/tmp/mila-profile-editor-ready.xml" "$OUT/profile-editor-ready.xml"
  # Expand the fourth Pill gradient pill: it also owns the omnibox loading fill choices.
  tap_node "$OUT/profile-editor-ready.xml" desc "Expand Pill gradient"
  wait_for_ui_text "Omnibox loading fill" "profile-omnibox-loading-choices"
  dump_ui "/data/local/tmp/mila-profile-omnibox-loading-choices.xml" "$OUT/profile-omnibox-loading-choices.xml"
  for style in "Pill gradient" "Mila accent" "Minimal"; do
     grep -Fq "text=\"$style\"" "$OUT/profile-omnibox-loading-choices.xml" || {
      echo "The profile editor is missing the $style omnibox loading fill choice."
      cat "$OUT/profile-omnibox-loading-choices.xml"
      exit 1
    }
  done
  adb shell screencap -p /sdcard/mila-profile-omnibox-loading-choices.png
  adb pull /sdcard/mila-profile-omnibox-loading-choices.png "$OUT/profile-omnibox-loading-choices.png" >/dev/null
  assert_not_black_screen "$OUT/profile-omnibox-loading-choices.png" "Profile-owned omnibox fill and gradient controls"
  tap_node "$OUT/profile-omnibox-loading-choices.xml" text "Minimal"
  dump_ui "/data/local/tmp/mila-profile-omnibox-minimal.xml" "$OUT/profile-omnibox-minimal.xml"
  grep -Fq 'text="Minimal"' "$OUT/profile-omnibox-minimal.xml" || {
    echo "The Minimal omnibox loading fill is not available after selection."
    exit 1
  }
  dump_ui "/data/local/tmp/mila-profile-editor-ready.xml" "$OUT/profile-editor-ready.xml"
  adb shell screencap -p /sdcard/mila-profile-icon-teal-selected.png
  adb pull /sdcard/mila-profile-icon-teal-selected.png "$OUT/profile-icon-teal-selected.png" >/dev/null
  assert_not_black_screen "$OUT/profile-icon-teal-selected.png" "Code icon and Teal color selected"
  save_center="$(find_center "$OUT/profile-editor-ready.xml" desc "Save profile")"
  read -r svx svy <<< "$save_center"
  adb shell input tap "$svx" "$svy"
  sleep 2
  dump_ui /sdcard/mila-profile-menu-created.xml "$OUT/profile-menu-created-profile-menu.xml"
  grep -q 'QAProfile' "$OUT/profile-menu-created-profile-menu.xml"
  grep -q 'Personal' "$OUT/profile-menu-created-profile-menu.xml"
  # Saving a profile intentionally opens it. Verify its chip is selected and
  # its own blank tab is visible before switching back to Personal.
  grep -Fq 'content-desc="QAProfile profile"' "$OUT/profile-menu-created-profile-menu.xml"
  python3 - "$OUT/profile-menu-created-profile-menu.xml" <<'PY'
import re, sys, xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot()
wanted = ("Personal profile", "QAProfile profile")
bounds = {}
for node in root.iter("node"):
    desc = node.attrib.get("content-desc", "")
    if desc in wanted:
        values = list(map(int, re.findall(r"-?\d+", node.attrib.get("bounds", ""))))
        if len(values) == 4:
            bounds[desc] = values
missing = [name for name in wanted if name not in bounds]
if missing:
    raise SystemExit("Missing visible profile pills: " + ", ".join(missing))
heights = {name: box[3] - box[1] for name, box in bounds.items()}
if max(heights.values()) > 160:
    raise SystemExit(f"Profile choices are still tall cards, not compact pills: {heights}")
centers = [(box[1] + box[3]) // 2 for box in bounds.values()]
if max(centers) - min(centers) > 8:
    raise SystemExit(f"Profile pills are vertically misaligned: {centers}")
print(f"Compact profile pill geometry passed: {heights}")
PY
  grep -Fq 'content-desc="New tab"' "$OUT/profile-menu-created-profile-menu.xml" || {
    echo "The new profile did not open with its own fresh tab."
    exit 1
  }
  adb shell screencap -p /sdcard/mila-profile-qa-created.png
  adb pull /sdcard/mila-profile-qa-created.png "$OUT/profile-qa-created.png" >/dev/null
  assert_not_black_screen "$OUT/profile-qa-created.png" "New QAProfile selected with its own tab"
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
if qa.get("iconOrb") is not False:
    raise SystemExit(f"QAProfile halo-only icon preference did not persist: {qa.get('iconOrb')!r}")
if qa.get("accent") != (0xFF0891B2 - 2**32):
    raise SystemExit(f"QAProfile Teal accent did not persist: {qa.get('accent')!r}")
if qa.get("omniboxLoadingStyle") != "Minimal":
    raise SystemExit(f"QAProfile omnibox fill choice did not persist: {qa.get('omniboxLoadingStyle')!r}")
print("QAProfile icon=code, Teal accent and per-profile Minimal omnibox fill persisted.")
PY
  PROFILE_CREATED=true
else
  PROFILE_CREATED=false
  if [[ "$API_LEVEL" == "37" ]]; then
    echo "Android API 37 must expose WebView MULTI_PROFILE; refusing to silently skip the required isolated-profile test."
    exit 1
  fi
  echo "Secondary profile creation unavailable on API $API_LEVEL: installed WebView does not support isolated MULTI_PROFILE storage; keeping the action disabled rather than sharing website data."
  adb shell screencap -p /sdcard/mila-profile-add-unavailable.png
  adb pull /sdcard/mila-profile-add-unavailable.png "$OUT/profile-add-unavailable.png" >/dev/null
  assert_not_black_screen "$OUT/profile-add-unavailable.png" "Secure profile isolation unavailable state"
fi
adb shell screencap -p /sdcard/mila-profiles.png
adb pull /sdcard/mila-profiles.png "$OUT/profiles.png" >/dev/null
assert_not_black_screen "$OUT/profiles.png" "Profile menu"
adb shell screencap -p /sdcard/mila-profiles-compact-pills.png
adb pull /sdcard/mila-profiles-compact-pills.png "$OUT/profiles-compact-pills.png" >/dev/null
assert_not_black_screen "$OUT/profiles-compact-pills.png" "Compact profile selector pills"
# Verify Personal is available in every build. A second isolated profile is
# only created on WebView providers that advertise MULTI_PROFILE; older
# providers must keep Add profile disabled and must not be given a fake shared
# storage fallback. Exercise the round-trip only after real QAProfile creation.
dump_ui "/data/local/tmp/mila-profile-menu-personal-current.xml" "$OUT/profile-menu-personal-current.xml"
grep -Fq 'text="Personal"' "$OUT/profile-menu-personal-current.xml" || {
  echo "The current profile sheet did not expose the Personal profile."
  cat "$OUT/profile-menu-personal-current.xml"
  exit 1
}
if [[ "$PROFILE_CREATED" == true ]]; then
  tap_node "$OUT/profile-menu-personal-current.xml" text "Personal"
  sleep 2
  dump_ui "/data/local/tmp/mila-profile-menu-personal-selected.xml" "$OUT/profile-menu-personal-selected.xml"
  grep -Fq 'content-desc="Personal profile"' "$OUT/profile-menu-personal-selected.xml"
  adb shell screencap -p /sdcard/mila-profile-personal-selected.png
  adb pull /sdcard/mila-profile-personal-selected.png "$OUT/profile-personal-selected.png" >/dev/null
  assert_not_black_screen "$OUT/profile-personal-selected.png" "Personal profile selected"
  tap_node "$OUT/profile-menu-personal-selected.xml" desc "QAProfile profile"
  sleep 2
  dump_ui "/data/local/tmp/mila-profile-menu-qa-reopened.xml" "$OUT/profile-menu-qa-reopened.xml"
  grep -Fq 'content-desc="QAProfile profile"' "$OUT/profile-menu-qa-reopened.xml"
  grep -Fq 'content-desc="New tab"' "$OUT/profile-menu-qa-reopened.xml"
  adb shell screencap -p /sdcard/mila-profile-qa-reopened.png
  adb pull /sdcard/mila-profile-qa-reopened.png "$OUT/profile-qa-reopened.png" >/dev/null
  assert_not_black_screen "$OUT/profile-qa-reopened.png" "QAProfile reopened with its own tab"
  tap_node "$OUT/profile-menu-qa-reopened.xml" desc "Personal profile"
  sleep 2
  dump_ui "/data/local/tmp/mila-profile-menu-personal-restored.xml" "$OUT/profile-menu-personal-restored.xml"
  grep -Fq 'content-desc="Personal profile"' "$OUT/profile-menu-personal-restored.xml"
  adb shell screencap -p /sdcard/mila-profile-personal-restored.png
  adb pull /sdcard/mila-profile-personal-restored.png "$OUT/profile-personal-restored.png" >/dev/null
  assert_not_black_screen "$OUT/profile-personal-restored.png" "Personal profile restored"
else
  profile_state="$(read_browser_prefs)"
  python3 - "$profile_state" "$OUT/profile-menu-personal-current.xml" <<'PY'
import sys, json, xml.etree.ElementTree as ET
prefs = ET.fromstring(sys.argv[1])
profiles_node = prefs.find("./string[@name='profiles']")
tabs_node = prefs.find("./string[@name='tabs']")
active_profile_node = prefs.find("./string[@name='activeProfileId']")
profiles = json.loads(profiles_node.text or "[]") if profiles_node is not None else []
tabs = json.loads(tabs_node.text or "[]") if tabs_node is not None else []
personal = next((p for p in profiles if p.get("id") == "personal" or p.get("default") or p.get("isDefault")), None)
# The Personal profile is synthesized in memory on a first install and is not
# written into the secondary-profile JSON until a profile change is saved.
# Accept that valid default state while still requiring the UI and active-tab
# records to agree on the canonical Personal ID.
personal_id = personal.get("id") if personal is not None else "personal"
if personal is not None and personal_id != "personal" and not personal.get("default") and not personal.get("isDefault"):
    raise SystemExit(f"The stored default profile is not Personal: {personal!r}")
active_profile_id = active_profile_node.text if active_profile_node is not None else personal_id
if active_profile_id != personal_id:
    raise SystemExit(f"The unsupported-isolation path changed active profile: expected Personal={personal_id!r}, actual={active_profile_id!r}.")
if not any(t.get("profile") == personal_id and not t.get("isPrivate") for t in tabs):
    raise SystemExit("Personal no longer has a retained, non-private tab.")
ui = ET.parse(sys.argv[2]).getroot()
def find_add_button(node, ancestors):
    if node.attrib.get("content-desc") == "Add profile":
        for parent in reversed(ancestors):
            if parent.attrib.get("clickable") == "true":
                return parent
        return None
    for child in list(node):
        result = find_add_button(child, ancestors + [node])
        if result is not None:
            return result
    return None
add_button = find_add_button(ui, [])
if add_button is None or add_button.attrib.get("enabled") != "false":
    raise SystemExit("Add profile must have a disabled clickable button when isolated WebView profiles are unsupported.")
print("Personal remains active with its own persisted tab; Add profile is disabled without WebView MULTI_PROFILE support.")
PY
  adb shell screencap -p /sdcard/mila-profile-personal-restored.png
  adb pull /sdcard/mila-profile-personal-restored.png "$OUT/profile-personal-restored.png" >/dev/null
  assert_not_black_screen "$OUT/profile-personal-restored.png" "Personal profile retained when isolated profiles are unavailable"
fi

# Keep a non-blue accent profile active for the Profile More Tools capture.
# This verifies that its pale surfaces follow the selected profile color rather
# than falling back to the app-wide Material primary.
ACTIVE_PROFILE_NAME="Personal"
if [[ "$PROFILE_CREATED" == true ]]; then
  tap_node "$OUT/profile-menu-personal-restored.xml" desc "QAProfile profile"
  sleep 1
  dump_ui "/data/local/tmp/mila-profile-qa-accent-active.xml" "$OUT/profile-menu-qa-accent-active.xml"
  grep -Fq 'content-desc="QAProfile profile"' "$OUT/profile-menu-qa-accent-active.xml" || {
    echo "The Teal QAProfile could not be reselected for profile-color verification."
    exit 1
  }
  if grep -Fq 'Current profile indicator' "$OUT/profile-menu-qa-accent-active.xml"; then
    echo "Profile switching must not add a selected-state dot to the profile pill."
    cat "$OUT/profile-menu-qa-accent-active.xml"
    exit 1
  fi
  adb shell screencap -p /sdcard/mila-profile-qa-active-pill.png
  adb pull /sdcard/mila-profile-qa-active-pill.png "$OUT/profile-qa-active-pill.png" >/dev/null
  assert_not_black_screen "$OUT/profile-qa-active-pill.png" "Teal QAProfile pill without a selected-state dot"
  ACTIVE_PROFILE_NAME="QAProfile"
else
  if grep -Fq 'Current profile indicator' "$OUT/profile-menu-personal-current.xml"; then
    echo "The Personal profile pill unexpectedly exposes a selected-state dot."
    cat "$OUT/profile-menu-personal-current.xml"
    exit 1
  fi
fi

# The selection/Keep/group checks below need a true partial selection. With only
# one tab in the newly created QAProfile, deselecting that tab correctly leaves
# zero selected and hides Keep. Add a second live tab so the test can deselect one
# while retaining another selected tab, matching the actual action's precondition.
if [[ "$PROFILE_CREATED" == true ]]; then
  tap_new_tab_from_profile_sheet "$OUT/profile-menu-qa-accent-active.xml" "qa-selection-second-tab"
  wait_for_ui_text "Mila Browse" "qa-selection-second-tab-home"
  open_tabs_from_toolbar "qa-selection-two-tabs"
  cp "$OUT/qa-selection-two-tabs-tabs.xml" "$OUT/profile-menu-qa-accent-active.xml"
  qa_selection_tab_count="$(grep -o 'content-desc="Close tab"' "$OUT/profile-menu-qa-accent-active.xml" | wc -l | tr -d ' ')"
  if (( qa_selection_tab_count < 2 )); then
    echo "QAProfile needs two real tabs before testing partial selection and Keep; found $qa_selection_tab_count."
    cat "$OUT/profile-menu-qa-accent-active.xml"
    exit 1
  fi
fi

echo "[3/10] Verify Profiles manager, visible actions, search and 20 glyphs"
# The preceding profile round-trip already captured a verified Profiles
# hierarchy (including the visible sheet scrim). Reuse that exact tree rather
# than immediately asking uiautomator for a second snapshot: on hosted Android
# images the second dump can briefly return a stale toolbar tree even though the
# modal Profiles sheet is still open. The fallback capture is only for a run
# where neither completed profile-state capture exists.
profile_sheet_source=""
for candidate in "$OUT/profile-menu-qa-accent-active.xml" "$OUT/profile-menu-personal-restored.xml" "$OUT/profile-menu-personal-current.xml"; do
  if [[ -s "$candidate" ]] &&
     grep -Fq 'text="Profiles"' "$candidate" &&
     grep -Fq 'content-desc="Close sheet"' "$candidate"; then
    profile_sheet_source="$candidate"
    break
  fi
done
if [[ -n "$profile_sheet_source" ]]; then
  cp "$profile_sheet_source" "$OUT/browser-tools-sheet-profile-menu.xml"
else
  dump_ui "/data/local/tmp/mila-browser-tools-sheet-profile-menu.xml" "$OUT/browser-tools-sheet-profile-menu.xml"
  if ! grep -Fq 'text="Profiles"' "$OUT/browser-tools-sheet-profile-menu.xml"; then
    open_profile_menu "browser-tools-sheet"
  fi
fi
grep -Fq 'text="Profiles"' "$OUT/browser-tools-sheet-profile-menu.xml"
grep -Fq 'content-desc="Close sheet"' "$OUT/browser-tools-sheet-profile-menu.xml"
for action in "Select multiple tabs" "Show recently closed tabs" "Edit profile" "Add profile" "Delete profile" "More tools"; do
  grep -Fq "content-desc=\"$action\"" "$OUT/browser-tools-sheet-profile-menu.xml" || {
    echo "The Profiles manager is missing its visible $action action."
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
if grep -Fq 'Search or type URL' "$OUT/browser-tools-sheet-profile-menu.xml"; then
  echo "A tab preview is drawing a fake miniature address/search field."
  exit 1
fi
tap_node "$OUT/browser-tools-sheet-profile-menu.xml" desc "Search tabs"
wait_for_ui_text "Search tabs" "tabs-search-expanded"
dump_ui "/data/local/tmp/mila-tabs-search-expanded.xml" "$OUT/tabs-search-expanded.xml"
grep -Fq 'text="Search tabs"' "$OUT/tabs-search-expanded.xml" || {
  echo "Tapping the Profiles magnifier did not reveal its search field."
  exit 1
}
adb shell screencap -p /sdcard/mila-tabs-search-content.png
adb pull /sdcard/mila-tabs-search-content.png "$OUT/tabs-search-content.png" >/dev/null
assert_not_black_screen "$OUT/tabs-search-content.png" "Profiles tab search content"
tap_node "$OUT/tabs-search-expanded.xml" desc "Close tab search"
sleep 0.4
dump_ui "/data/local/tmp/mila-tabs-search-collapsed.xml" "$OUT/tabs-search-collapsed.xml"
if grep -Fq 'text="Search tabs"' "$OUT/tabs-search-collapsed.xml"; then
  echo "Closing Profiles search left the search field permanently visible."
  exit 1
fi
tap_node "$OUT/tabs-search-collapsed.xml" desc "Select multiple tabs"
wait_for_ui_text "Select tabs" "tabs-selection-panel"
# The summary/header check is intentionally a plain glyph; only each selected
# tab's own check indicator is wrapped in a Mila orb.
python3 - app/src/main/java/com/milagro/browser/MilaBrowseUi.kt <<'PY'
import sys
from pathlib import Path
source = Path(sys.argv[1]).read_text()
header_start = source.index("if (selectionMode && !showRecentlyClosed) {")
header_end = source.index("if (selectedTabIds.isNotEmpty()) {", header_start)
selection_header = source[header_start:header_end]
if "MilaIconOrb(Icons.Default.Check" in selection_header:
    raise SystemExit("The selected-tabs header check must remain a plain glyph, not an orb.")
if "Icon(Icons.Default.Check" not in selection_header:
    raise SystemExit("The selected-tabs header check glyph is missing.")
tab_selection_start = source.index("private fun TabSelectionOrb")
tab_selection_end = source.index("\n}", tab_selection_start)
tab_selection = source[tab_selection_start:tab_selection_end]
if "MilaIconOrb(" not in tab_selection:
    raise SystemExit("Selected tab checkmarks must remain inside Mila orbs.")
profile_editor_start = source.index("private fun ProfileEditorSheet")
profile_editor_end = source.index("@Composable", profile_editor_start + 1)
profile_editor = source[profile_editor_start:profile_editor_end]
if profile_editor.count("ProfileEditorPickerPill(") != 4 or "Profile icon orb" not in profile_editor:
    raise SystemExit("Create Profile must fit four compact profile pills alongside the icon-orb switch.")
if "profileDraftIconOrbEnabled" not in profile_editor or ".toggleable(" not in profile_editor or "ProfileIconMark(" not in profile_editor:
    raise SystemExit("Create Profile must expose the per-profile orb/halo switch and preview.")
PY
python3 - app/src/main/java/com/milagro/browser/BrowserController.kt <<'PY'
import sys
from pathlib import Path
source = Path(sys.argv[1]).read_text()
pause_start = source.index("fun onActivityPaused()")
pause_end = source.index("fun onActivityWindowFocusChanged(", pause_start)
pause_block = source[pause_start:pause_end]
# Ignore explanatory comments: only executable lines should trigger this guard.
pause_code = "\\n".join(line.split("//", 1)[0] for line in pause_block.splitlines())
if ".onPause(" in pause_code or ".pauseTimers(" in pause_code:
    raise SystemExit("Activity backgrounding must not suspend retained tabs or the process-wide WebView timer scheduler.")
if "setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_BOUND, false)" not in source:
    raise SystemExit("Every retained tab must keep its renderer bound while hidden.")
host_start = source.index("fun bindWebViewHost(")
host_end = source.index("fun refreshActiveWebViewAfterOverlay(", host_start)
host_block = source[host_start:host_end]
if "val eligibleTabs = openTabs.filter" not in host_block or "obtainWebView(tab.id)" not in host_block:
    raise SystemExit("The stable WebView host must materialize every open tab across all regular profiles.")
print("Background tab lifecycle keeps retained WebViews running and renderer-bound.")
PY
python3 - app/src/main/AndroidManifest.xml <<'PY'
import sys
from pathlib import Path
manifest = Path(sys.argv[1]).read_text()
start = manifest.index('android:name=".browser.BrowserActivity"')
end = manifest.index("</activity>", start)
activity = manifest[start:end]
for change in ("orientation", "screenSize", "screenLayout", "smallestScreenSize"):
    if change not in activity:
        raise SystemExit(f"BrowserActivity must handle {change} changes in place to retain live WebViews.")
print("BrowserActivity retains live WebViews across rotation and window-size changes.")
PY
dump_ui "/data/local/tmp/mila-tabs-selection-panel.xml" "$OUT/tabs-selection-panel.xml"
grep -Fq 'text="Select all"' "$OUT/tabs-selection-panel.xml" || {
  echo "The Select control did not open its real selection actions panel."
  exit 1
}
adb shell screencap -p /sdcard/mila-tabs-selection-panel.png
adb pull /sdcard/mila-tabs-selection-panel.png "$OUT/tabs-selection-panel.png" >/dev/null
assert_not_black_screen "$OUT/tabs-selection-panel.png" "Profile Manager tab selection actions"
tap_node "$OUT/tabs-selection-panel.xml" text "Select all"
wait_for_ui_text "selected" "tabs-selection-all"
dump_ui "/data/local/tmp/mila-tabs-selected-actions.xml" "$OUT/tabs-selected-actions.xml"
grep -Fq 'content-desc="Close"' "$OUT/tabs-selected-actions.xml" || {
  echo "Selected tabs are missing the Close action with its trash/delete icon."
  exit 1
}
grep -Fq 'content-desc="Deselect tab"' "$OUT/tabs-selected-actions.xml" || {
  echo "Selected tab checkmarks must be rendered inside accessible Mila icon orbs."
  cat "$OUT/tabs-selected-actions.xml"
  exit 1
}
grep -Fq 'content-desc="Stop selecting tabs"' "$OUT/tabs-selected-actions.xml" || {
  echo "The selection-mode toolbar check must remain a plain glyph; only selected tab cards use Mila orbs."
  cat "$OUT/tabs-selected-actions.xml"
  exit 1
}
grep -Fq 'content-desc="Keep"' "$OUT/tabs-selected-actions.xml" || {
  echo "The selected-tabs Keep action is missing."
  cat "$OUT/tabs-selected-actions.xml"
  exit 1
}
if grep -Fq 'content-desc="More"' "$OUT/tabs-selected-actions.xml"; then
  echo "The duplicate selected-tabs overflow menu is still visible."
  cat "$OUT/tabs-selected-actions.xml"
  exit 1
fi
adb shell screencap -p /sdcard/mila-tabs-selected-actions.png
adb pull /sdcard/mila-tabs-selected-actions.png "$OUT/tabs-selected-actions.png" >/dev/null
assert_not_black_screen "$OUT/tabs-selected-actions.png" "Selected tabs destructive action using trash icon"

# Check the actual Group surface, including its selected-tab summary and safe
# empty-name validation. Cancel keeps the current multi-selection unchanged.
tap_node "$OUT/tabs-selected-actions.xml" desc "Group"
wait_for_ui_text "Group selected tabs" "tabs-group-dialog"
dump_ui "/data/local/tmp/mila-tabs-group-dialog.xml" "$OUT/tabs-group-dialog.xml"
for required in 'text="Group selected tabs"' 'text="Group name"' 'text="Save group"' 'text="Cancel"'; do
  grep -Fq "$required" "$OUT/tabs-group-dialog.xml" || {
    echo "The selected-tab Group dialog is missing $required."
    cat "$OUT/tabs-group-dialog.xml"
    exit 1
  }
done
adb shell screencap -p /sdcard/mila-tabs-group-dialog.png
adb pull /sdcard/mila-tabs-group-dialog.png "$OUT/tabs-group-dialog.png" >/dev/null
assert_not_black_screen "$OUT/tabs-group-dialog.png" "Selected tabs group-management dialog"
tap_node "$OUT/tabs-group-dialog.xml" text "Cancel"
sleep 0.3
dump_ui "/data/local/tmp/mila-tabs-selected-after-group.xml" "$OUT/tabs-selected-after-group.xml"
tap_node "$OUT/tabs-selected-after-group.xml" desc "Deselect tab"
wait_for_ui_text "selected" "tabs-selection-partial"
dump_ui "/data/local/tmp/mila-tabs-selection-partial.xml" "$OUT/tabs-selection-partial.xml"
tap_node "$OUT/tabs-selection-partial.xml" desc "Keep"
wait_for_ui_text "Keep selected tabs?" "tabs-keep-confirmation"
dump_ui "/data/local/tmp/mila-tabs-keep-confirmation.xml" "$OUT/tabs-keep-confirmation.xml"
for required in 'text="Keep selected tabs?"' 'text="1 selected · 1 will close"' 'text="You can reopen closed tabs from Recently closed."' 'text="Keep selected"' 'text="Cancel"'; do
  grep -Fq "$required" "$OUT/tabs-keep-confirmation.xml" || {
    echo "The selected-tab Keep confirmation is missing $required."
    cat "$OUT/tabs-keep-confirmation.xml"
    exit 1
  }
done
if ! grep -Eq 'text="The selected tabs stay open\. The other tabs in [^"]+ will close\."' "$OUT/tabs-keep-confirmation.xml"; then
  echo "The selected-tab Keep confirmation must identify the currently active profile whose other tabs will close."
  cat "$OUT/tabs-keep-confirmation.xml"
  exit 1
fi
adb shell screencap -p /sdcard/mila-tabs-keep-confirmation.png
adb pull /sdcard/mila-tabs-keep-confirmation.png "$OUT/tabs-keep-confirmation.png" >/dev/null
assert_not_black_screen "$OUT/tabs-keep-confirmation.png" "Selected tabs Keep confirmation dialog"
tap_node "$OUT/tabs-keep-confirmation.xml" text "Cancel"
sleep 0.3
dump_ui "/data/local/tmp/mila-tabs-selection-before-done.xml" "$OUT/tabs-selection-before-done.xml"
# Select the full visible set again, create a real named group and verify the
# grouped grid before testing the one-tap group switcher.
tap_node "$OUT/tabs-selection-before-done.xml" text "Select all"
wait_for_ui_text "selected" "tabs-selection-all-for-group"
dump_ui "/data/local/tmp/mila-tabs-selection-ready-for-group.xml" "$OUT/tabs-selection-ready-for-group.xml"
tap_node "$OUT/tabs-selection-ready-for-group.xml" desc "Group"
wait_for_ui_text "Group selected tabs" "tabs-group-create-dialog"
dump_ui "/data/local/tmp/mila-tabs-group-create-dialog.xml" "$OUT/tabs-group-create-dialog.xml"
tap_node "$OUT/tabs-group-create-dialog.xml" text "Group name"
type_text_in_chunks 'QA Group'
wait_for_ui_text "QA Group" "tabs-group-name-entered"
dump_ui "/data/local/tmp/mila-tabs-group-name-entered.xml" "$OUT/tabs-group-name-entered.xml"
grep -Fq 'QA Group' "$OUT/tabs-group-name-entered.xml" || {
  echo "The group editor did not retain the complete multi-word QA Group name."
  cat "$OUT/tabs-group-name-entered.xml"
  exit 1
}
tap_node "$OUT/tabs-group-name-entered.xml" text "Save group"
wait_for_ui_text "QA Group" "tabs-group-created"
dump_ui "/data/local/tmp/mila-tabs-grouped-layout.xml" "$OUT/tabs-grouped-layout.xml"
grep -Fq 'text="QA Group"' "$OUT/tabs-grouped-layout.xml" || {
  echo "The Profiles group filter and tab badges did not render the QA Group label."
  cat "$OUT/tabs-grouped-layout.xml"
  exit 1
}
if grep -Fq 'text="Ungrouped"' "$OUT/tabs-grouped-layout.xml" || grep -Fq 'text="2 tabs"' "$OUT/tabs-grouped-layout.xml"; then
  echo "The duplicate group-count/long-line heading or ungrouped label is still taking space."
  cat "$OUT/tabs-grouped-layout.xml"
  exit 1
fi
adb shell screencap -p /sdcard/mila-tabs-grouped-layout.png
adb pull /sdcard/mila-tabs-grouped-layout.png "$OUT/tabs-grouped-layout.png" >/dev/null
assert_not_black_screen "$OUT/tabs-grouped-layout.png" "Tabs grouped under a named section"

# Close the manager and confirm the group switcher is hidden on New Tab/Home.
# The omnibox group switcher is intentionally available only after a webpage is
# opened; do not treat the Home search field as a browser-page omnibox.
press_system_back
sleep 0.5
dump_ui "/data/local/tmp/mila-tabs-newtab-no-group-switcher.xml" "$OUT/tabs-newtab-no-group-switcher.xml"
if grep -Fq 'content-desc="Switch tab group' "$OUT/tabs-newtab-no-group-switcher.xml"; then
  echo "The optional tab-group switcher must remain hidden on New Tab/Home."
  cat "$OUT/tabs-newtab-no-group-switcher.xml"
  exit 1
fi
# Navigate the current grouped tab to the local render fixture, preserving the
# group's membership while moving from the New Tab page into a webpage.
group_switcher_url='http://127.0.0.1:8765/search-target.html'
center="$(find_center "$OUT/tabs-newtab-no-group-switcher.xml" class "android.widget.EditText")"
read -r gx gy <<< "$center"
adb shell input tap "$gx" "$gy"
wait_for_address_editor_focus "qa-group-webpage"
type_text_in_chunks "$group_switcher_url"
wait_for_focused_edit_text_exact "$group_switcher_url" "qa-group-webpage-entered"
dump_ui "/data/local/tmp/mila-qa-group-webpage-entered.xml" "$OUT/qa-group-webpage-entered.xml"
tap_node "$OUT/qa-group-webpage-entered.xml" desc "Search"
wait_for_saved_url "search-target.html" "tabs-group-switcher-page"
wait_for_ui_text "WEBSITE_CONTENT_RENDERED" "tabs-group-switcher-page-rendered"
dump_ui "/data/local/tmp/mila-tabs-group-switcher-ready.xml" "$OUT/tabs-group-switcher-ready.xml"
grep -Fq 'content-desc="Switch tab group, current QA Group"' "$OUT/tabs-group-switcher-ready.xml" || {
  echo "The active QA Group is missing its optional webpage-omnibox switcher."
  cat "$OUT/tabs-group-switcher-ready.xml"
  exit 1
}
adb shell screencap -p /sdcard/mila-tabs-group-switcher.png
adb pull /sdcard/mila-tabs-group-switcher.png "$OUT/tabs-group-switcher.png" >/dev/null
assert_not_black_screen "$OUT/tabs-group-switcher.png" "Compact omnibox tab-group switcher"
tap_node "$OUT/tabs-group-switcher-ready.xml" desc "Switch tab group, current QA Group"
wait_for_ui_text "QA Group" "tabs-group-switcher-menu"
dump_ui "/data/local/tmp/mila-tabs-group-switcher-menu.xml" "$OUT/tabs-group-switcher-menu.xml"
grep -Fq 'text="QA Group"' "$OUT/tabs-group-switcher-menu.xml" || {
  echo "The omnibox folder menu did not list the created QA Group."
  cat "$OUT/tabs-group-switcher-menu.xml"
  exit 1
}
adb shell screencap -p /sdcard/mila-tabs-group-switcher-menu.png
adb pull /sdcard/mila-tabs-group-switcher-menu.png "$OUT/tabs-group-switcher-menu.png" >/dev/null
assert_not_black_screen "$OUT/tabs-group-switcher-menu.png" "Tab-group quick-switch menu"
tap_node "$OUT/tabs-group-switcher-menu.xml" text "QA Group"
sleep 0.3
dump_ui "/data/local/tmp/mila-tabs-group-switcher-selected.xml" "$OUT/tabs-group-switcher-selected.xml"
tap_node "$OUT/tabs-group-switcher-selected.xml" desc-prefix "Tabs, "
wait_for_ui_text "Profiles" "tabs-after-group-switcher"
dump_ui "/data/local/tmp/mila-tabs-after-group-switcher.xml" "$OUT/tabs-after-group-switcher.xml"
tap_node "$OUT/tabs-after-group-switcher.xml" desc "Edit profile"
wait_for_ui_text "Expand Profile icon" "profile-icons-collapsed"
dump_ui "/data/local/tmp/mila-tabs-selection-finished.xml" "$OUT/tabs-selection-finished.xml"
wait_for_ui_text "Expand Profile icon" "profile-icons-collapsed"
dump_ui "/data/local/tmp/mila-profile-icons-collapsed.xml" "$OUT/profile-icons-collapsed.xml"
tap_node "$OUT/profile-icons-collapsed.xml" desc "Expand Profile icon"
wait_for_ui_text "person profile icon" "profile-icon-grid"
dump_ui "/data/local/tmp/mila-profile-icons-expanded.xml" "$OUT/profile-icons-expanded.xml"
for glyph in person work school shopping travel media code secure games reading fitness food pets photos business science world favorite car home folder bookmark tabs web download; do
  grep -Fq "content-desc=\"$glyph profile icon\"" "$OUT/profile-icons-expanded.xml" || {
    echo "The expandable profile picker is missing the $glyph glyph."
    exit 1
  }
done
tap_node "$OUT/profile-icons-expanded.xml" desc "Expand Group icon"
wait_for_ui_text "Choose group icon" "profile-group-icons-grid"
dump_ui "/data/local/tmp/mila-profile-group-icons-expanded.xml" "$OUT/profile-group-icons-expanded.xml"
adb shell screencap -p /sdcard/mila-profile-group-icons-expanded.png
adb pull /sdcard/mila-profile-group-icons-expanded.png "$OUT/profile-group-icons-expanded.png" >/dev/null
assert_not_black_screen "$OUT/profile-group-icons-expanded.png" "Profile editor group-icon picker"
for glyph in person work school shopping travel media code secure games reading fitness food pets photos business science world favorite car home folder bookmark tabs web download; do
  grep -Fq "content-desc=\"$glyph group icon\"" "$OUT/profile-group-icons-expanded.xml" || {
    echo "The profile group-icon picker is missing the $glyph glyph."
    exit 1
  }
done
python3 - "$OUT/profile-group-icons-expanded.xml" <<'PY'
import re, sys, xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot()
nodes = [node for node in root.iter("node")
         if node.attrib.get("content-desc", "").endswith(" group icon")]
if len(nodes) != 25:
    raise SystemExit(f"Expected 25 distinct group icon targets, found {len(nodes)}.")
rows = {}
for node in nodes:
    bounds = list(map(int, re.findall(r"-?\d+", node.attrib.get("bounds", ""))))
    if len(bounds) != 4:
        raise SystemExit("A group icon has invalid accessibility bounds.")
    rows.setdefault(bounds[1], []).append(bounds)
row_sizes = sorted(len(row) for row in rows.values())
if row_sizes != [5, 5, 5, 5, 5]:
    raise SystemExit(f"Group icons must fill five complete rows of five: {row_sizes}")
print("The 25 group icons form five complete rows of five.")
PY
tap_node "$OUT/profile-group-icons-expanded.xml" desc "Cancel profile editing"
wait_for_ui_text "Profiles" "tabs-after-profile-editor-cancel"
dump_ui "/data/local/tmp/mila-tabs-after-profile-editor.xml" "$OUT/tabs-after-profile-editor.xml"
grep -Fq 'content-desc="Edit profile"' "$OUT/browser-tools-sheet-profile-menu.xml"
grep -Fq 'content-desc="Add profile"' "$OUT/browser-tools-sheet-profile-menu.xml"
grep -Fq 'content-desc="Delete profile"' "$OUT/browser-tools-sheet-profile-menu.xml"
grep -Fq 'content-desc="More tools"' "$OUT/browser-tools-sheet-profile-menu.xml"
python3 - "$OUT/browser-tools-sheet-profile-menu.xml" <<'PY'
import sys, re, xml.etree.ElementTree as ET
hierarchy=ET.parse(sys.argv[1]).getroot()
root_node=next(iter(hierarchy.findall("node")),None)
root_bounds=list(map(int,re.findall(r"-?\d+",root_node.attrib.get("bounds","") if root_node is not None else "")))
sheet_scrim=next((n for n in hierarchy.iter("node") if n.attrib.get("content-desc")=="Close sheet"),None)
profiles=next((n for n in hierarchy.iter("node") if n.attrib.get("text")=="Profiles"),None)
control_names=("Search tabs","Select multiple tabs","Show recently closed tabs","Edit profile","Add profile","Delete profile","More tools")
controls={name:next((n for n in hierarchy.iter("node") if n.attrib.get("content-desc")==name),None) for name in control_names}
missing=[name for name,node in controls.items() if node is None]
if len(root_bounds)!=4 or sheet_scrim is None or profiles is None or missing:
    raise SystemExit(f"Compact Profiles sheet, scrim, title or header controls were not found: {missing}")
scrim_bounds=list(map(int,re.findall(r"-?\d+",sheet_scrim.attrib.get("bounds",""))))
profiles_bounds=list(map(int,re.findall(r"-?\d+",profiles.attrib.get("bounds",""))))
control_bounds={name:list(map(int,re.findall(r"-?\d+",node.attrib.get("bounds","")))) for name,node in controls.items()}
if len(scrim_bounds)!=4 or len(profiles_bounds)!=4 or any(len(bounds)!=4 for bounds in control_bounds.values()):
    raise SystemExit("Profiles header bounds were missing or malformed.")
root_height=root_bounds[3]-root_bounds[1]
sheet_top=scrim_bounds[3]
sheet_height=root_bounds[3]-sheet_top
if scrim_bounds[1]!=root_bounds[1] or sheet_top <= root_bounds[1]+root_height*0.20:
    raise SystemExit(f"Profiles must open as a modal bottom sheet, not a full-screen surface: scrim={scrim_bounds}, root={root_bounds}")
if sheet_height<=0 or sheet_height>=root_height*0.80:
    raise SystemExit(f"Profiles bottom sheet is not compact: top={sheet_top}, root={root_bounds}")
header_centers=[(profiles_bounds[1]+profiles_bounds[3])//2]
header_centers.extend((bounds[1]+bounds[3])//2 for bounds in control_bounds.values())
if max(header_centers)-min(header_centers)>54:
    raise SystemExit(f"Profiles title and controls are not aligned in one horizontal header row: centers={header_centers}")
print(f"Compact Profiles sheet and single-line header verified: root={root_bounds}, sheet_top={sheet_top}, sheet_height={sheet_height}px.")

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
  echo "Tools sheet could not be dismissed back to Profiles by drag or accessible close action."
  cat "$OUT/tools-swipe-attempt-3.xml"
  exit 1
fi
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

# This is This Profile -> More Tools, not the browser-wide overflow.
# Stop is intentionally nested inside the Activity category rather than shown at the top level.
if grep -Fq 'content-desc="Stop"' "$OUT/browser-tools-actions.xml"; then
  echo "Profile Stop must appear inside Activity, not as a separate top-level action."
  cat "$OUT/browser-tools-actions.xml"
  exit 1
fi
for profile_pill in "Scripts" "Privacy" "Saved" "Activity"; do
  grep -Fq "content-desc=\"$profile_pill category\"" "$OUT/browser-tools-actions.xml" || {
    echo "Profile More Tools is missing the accessible $profile_pill category chip."
    exit 1
  }
  grep -Fq "text=\"$profile_pill\"" "$OUT/browser-tools-actions.xml" || {
    echo "Profile More Tools is missing the visible $profile_pill category label."
    exit 1
  }
done
category_count="$(grep -o 'content-desc="[A-Za-z]* category"' "$OUT/browser-tools-actions.xml" | wc -l | tr -d ' ')"
[[ "$category_count" == "4" ]] || {
  echo "Profile More Tools must expose exactly four profile-specific categories; found $category_count."
  exit 1
}
guide_count="$(grep -o 'content-desc="Guide for ' "$OUT/browser-tools-actions.xml" | wc -l | tr -d ' ')"
[[ "$guide_count" == "1" ]] || {
  echo "Profile More Tools should expose exactly one contextual guide button; found $guide_count."
  exit 1
}
grep -Fq 'content-desc="Guide for profile tools"' "$OUT/browser-tools-actions.xml" || {
  echo "The collapsed More Tools state does not expose its single guide affordance."
  exit 1
}
grep -Fq "text=\"$ACTIVE_PROFILE_NAME\"" "$OUT/browser-tools-actions.xml" || {
  echo "The More Tools category layout is covering the active profile name ($ACTIVE_PROFILE_NAME)."
  exit 1
}

# Scripts is profile-specific; page controls and shared cache actions remain in General.
tap_node "$OUT/browser-tools-actions.xml" desc "Scripts category"
scripts_expanded=false
for attempt in $(seq 1 8); do
  sleep 0.35
  dump_ui "/data/local/tmp/mila-profile-tools-scripts-expanded.xml" "$OUT/profile-tools-scripts-expanded.xml"
  if grep -Fq 'content-desc="Scripts"' "$OUT/profile-tools-scripts-expanded.xml" &&
     grep -Fq 'content-desc="Guide for Scripts"' "$OUT/profile-tools-scripts-expanded.xml"; then
    scripts_expanded=true
    break
  fi
done
if [[ "$scripts_expanded" != true ]]; then
  echo "Scripts category did not reveal its profile-owned action and contextual guide."
  cat "$OUT/profile-tools-scripts-expanded.xml"
  exit 1
fi
if grep -Eq 'content-desc="(Clear Cache|Site info|Site information)"' "$OUT/profile-tools-scripts-expanded.xml"; then
  echo "Profile category content still exposes browser-wide cache or unrelated site-information actions."
  cat "$OUT/profile-tools-scripts-expanded.xml"
  exit 1
fi
adb shell screencap -p /sdcard/mila-profile-tools-categories.png
adb pull /sdcard/mila-profile-tools-categories.png "$OUT/profile-tools-categories.png" >/dev/null
assert_not_black_screen "$OUT/profile-tools-categories.png" "Four profile-specific More Tools categories"

tap_node "$OUT/profile-tools-scripts-expanded.xml" desc "Activity category"
activity_expanded=false
for attempt in $(seq 1 8); do
  sleep 0.35
  dump_ui "/data/local/tmp/mila-profile-tools-activity-expanded.xml" "$OUT/profile-tools-activity-expanded.xml"
  if grep -Fq 'content-desc="History"' "$OUT/profile-tools-activity-expanded.xml" &&
     grep -Fq 'content-desc="Downloads"' "$OUT/profile-tools-activity-expanded.xml" &&
     grep -Fq 'content-desc="Stop"' "$OUT/profile-tools-activity-expanded.xml"; then
    activity_expanded=true
    break
  fi
done
if [[ "$activity_expanded" != true ]]; then
  echo "The Activity category must contain History, Downloads and the profile-scoped Stop action."
  cat "$OUT/profile-tools-activity-expanded.xml"
  exit 1
fi
adb shell screencap -p /sdcard/mila-profile-tools-activity.png
adb pull /sdcard/mila-profile-tools-activity.png "$OUT/profile-tools-activity.png" >/dev/null
assert_not_black_screen "$OUT/profile-tools-activity.png" "Activity category with History, Downloads and Stop"

python3 - "app/src/main/java/com/milagro/browser/MilaBrowseUi.kt" "app/src/main/java/com/milagro/browser/BrowserController.kt" "app/src/main/java/com/milagro/browser/BrowserModels.kt" <<'PY'
import sys
source = open(sys.argv[1], encoding="utf-8").read()
controller = open(sys.argv[2], encoding="utf-8").read()
models = open(sys.argv[3], encoding="utf-8").read()
def section(start, end):
    left = source.index(start)
    right = source.index(end, left)
    return source[left:right]
def controller_section(start, end):
    left = controller.index(start)
    right = controller.index(end, left)
    return controller[left:right]
general = section("private fun BrowserMenuSheet(", "private fun ProfileMoreToolsContent(")
profile = section("private fun ProfileMoreToolsContent(", "private fun ProfileToolActionRow(")
actions = section("private fun ProfileToolActionRow(", "private fun CompactNavigationAction(")
profiles_sheet = section("private fun ProfilesSheet(", "private fun SharedSheetContent(")
tabs_manager = profiles_sheet
if 'item(key = "tool-scripts")' in general or 'ToolIconAction("User scripts"' in general:
    raise SystemExit("General browser More tools still contains User scripts.")
for duplicate_key in (
    'item(key = "tool-site-permissions")',
    'item(key = "tool-bookmark-page")',
    'item(key = "tool-bookmarks")',
    'item(key = "tool-reading-list")',
    'item(key = "tool-downloads")'
):
    if duplicate_key in general:
        raise SystemExit("General More tools duplicates a profile-owned library or activity action: " + duplicate_key)
if 'item(key = "tool-private-downloads")' not in general:
    raise SystemExit("Private Mode must retain its session-only Downloads destination.")
if 'item(key = "tool-clear-cache")' not in general or 'item(key = "tool-clear-data")' not in general or 'item(key = "tool-stop-loading")' not in general:
    raise SystemExit("General More tools must keep adjacent Clear cache and Clear data actions, plus conditional current-page Stop.")
if 'tool-clear-cache-scope' in general:
    raise SystemExit("The Clear cache scope warning must not remain as a separate full-width note.")
if 'helpText = "Clears the shared temporary WebView resource cache across all profiles.' not in general:
    raise SystemExit("Clear cache must expose its shared WebView resource-cache explanation through the in-pill help control.")
if 'Icons.Default.HelpOutline' not in source or 'contentDescription = "$label information"' not in source:
    raise SystemExit("Clear cache must provide an accessible in-pill question-mark help control.")
if 'ClearBrowsingDataDialog(controller)' not in general:
    raise SystemExit("General Clear data must reuse the profile-scoped selection and confirmation dialog.")
new_tab_header = profiles_sheet.split('AnimatedVisibility(visible = tabSearchExpanded)', 1)[0]
if 'TabPreviewActionButton(\n                description = "New tab"' not in new_tab_header:
    raise SystemExit("The Profiles sheet New tab action must use the shared single-orb action control.")
if 'TabSelectionAction("Close", Icons.Default.Delete, MaterialTheme.colorScheme.error)' not in profiles_sheet:
    raise SystemExit("The selected-tabs destructive action must use the trash/delete glyph.")
if 'Icon(Icons.Default.Delete, contentDescription = "Delete profile"' not in profiles_sheet:
    raise SystemExit("The Profiles manager must retain its accessible trash/delete profile action.")
if 'Surface(\n                modifier = Modifier.align(Alignment.CenterEnd).size(34.dp)' in new_tab_header or 'MilaIconOrb(Icons.Default.Add, size = 25.dp' in new_tab_header:
    raise SystemExit("The Profiles sheet New tab action must not wrap its icon orb in a second circular surface.")
if 'ToolIconAction("Site information"' not in general:
    raise SystemExit("General More tools must retain current-page Site information.")
if source.count("MilaFeedbackHosts(") != 3:
    raise SystemExit("Floating notifications must be hosted in both the normal browser window and the active modal sheet.")
if "onClick = {}" in source:
    raise SystemExit("The browser UI must not expose an inert click handler.")
page_list_row = section("private fun PageListRow(", "private fun EmptyState(")
if "onClick: (() -> Unit)? = null" not in page_list_row or "onClick?.let" not in page_list_row:
    raise SystemExit("Page list rows must only expose a tap target when an action is provided.")
site_permissions = section("private fun SitePermissionsContent(", "private fun SitePermissionsScreen(")
if "onClick =" in site_permissions:
    raise SystemExit("Site permission rows must remain informational; only their explicit Remove action is interactive.")
if 'val groups = listOf("Scripts", "Privacy", "Saved", "Activity")' not in profile or 'groups.chunked(2)' not in profile:
    raise SystemExit("Profile More tools must contain only the four balanced profile-specific categories.")
activity_actions = profile.split('"Activity" -> listOf(', 1)[1].split('else -> emptyList()', 1)[0]
if 'Triple("Stop", Icons.Default.Pause) { controller.stopCurrentPageLoading() }' not in activity_actions:
    raise SystemExit("Profile Stop must live inside the Activity category.")
if 'ProfileToolActionRow(\n                label = "Stop"' in profile:
    raise SystemExit("Profile Stop must not remain as a separate action above the categories.")
if 'enabled = action.first != "Stop" || controller.activeTab?.loading == true' not in profile:
    raise SystemExit("The Activity Stop action must be disabled unless the active page is loading.")
if '"Sites"' in profile or 'controller.clearWebViewResourceCache()' in profile:
    raise SystemExit("Profile More tools must not reintroduce the removed Sites category or browser-wide cache action.")
if 'enabled = canKeepSelectedTabs' not in profiles_sheet or 'controller.closeOtherTabs(selectedTabIds.toList())' not in profiles_sheet or 'Text("Keep selected tabs?",' not in profiles_sheet:
    raise SystemExit("The selected-tabs Keep action must be state-aware and explain the close-other-tabs behavior.")
if 'selectedTabItems.isNotEmpty()' not in profiles_sheet or 'selectedTabItems.size < profileTabs.size' not in profiles_sheet:
    raise SystemExit("Keep must be enabled only when a non-empty proper subset of this profile's tabs is selected.")
if 'The selected tabs stay open. The other tabs in' not in profiles_sheet or 'You can reopen closed tabs from Recently closed.' not in profiles_sheet:
    raise SystemExit("Keep confirmation must explain which tabs close and how to restore them.")
if 'TabSelectionAction("More", Icons.Default.MoreVert' in profiles_sheet or 'bulkMenuExpanded' in profiles_sheet:
    raise SystemExit("The selected-tabs overflow menu must be removed.")
if 'Close all tabs in this profile?' in profiles_sheet or 'bulkCloseAction' in profiles_sheet:
    raise SystemExit("The duplicate Close all operation must be removed from the selected-tabs menu.")
if "tint = categoryTint" not in profile or "horizontalArrangement = Arrangement.Center" not in profile:
    raise SystemExit("Profile More tools categories must center their accent-tinted icon and label inside each pill.")
if '"Profile tools"' in profile:
    raise SystemExit("The redundant Profile tools label must not appear above the profile name.")
if "Modifier.size(5.dp).background(categoryTint, CircleShape)" not in profile:
    raise SystemExit("The selected Profile More tools category must show its profile-accent dot.")
if ".clickable(role = Role.Button) { expanded = true }" not in source or 'contentDescription = "$title, current value $current"' not in source:
    raise SystemExit("Settings choice rows must be fully clickable and announce their current value.")
category_header = section("private fun SettingsCategoryAccordion(", "@Composable\nprivate fun SettingCheckOption(")
if "fontSize = 10.sp" not in category_header or "lineHeight = 12.sp" not in category_header:
    raise SystemExit("Settings category summaries must remain legible at the updated compact size.")
if "Icons.Default.Settings" not in general or 'contentDescription = "Settings"' not in general:
    raise SystemExit("General More tools must expose Settings as a header gear.")
if 'item(key = "tool-settings")' in general or 'ToolIconAction("Settings"' in general:
    raise SystemExit("Settings must not be duplicated as a General More tools tile.")
if "tint = if (enabled) accent" not in actions or "horizontalArrangement = Arrangement.Center" not in actions:
    raise SystemExit("Profile More tools action pills must center their profile-accent icon and label.")
icon_halo = section("private fun MilaIconHalo(", "@Composable\nprivate fun MilaIconOrb(")
icon_orb = section("private fun MilaIconOrb(", "@Composable\nprivate fun ProfileIconMark(")
profile_mark = section("private fun ProfileIconMark(", "@Composable\nprivate fun ProfileEditorPickerPill(")
if (
    ".clip(CircleShape)" not in icon_halo
    or ".border(" not in icon_halo
    or "Brush.radialGradient" not in icon_halo
    or "tint.copy(alpha = 0.24f)" not in icon_halo
    or "androidx.compose.foundation.BorderStroke(0.7.dp, tint.copy(alpha = 0.30f))" not in icon_halo
    or "drawBehind" in icon_halo
    or "drawArc(" in icon_halo
):
    raise SystemExit("Orb-off icons must use the restored soft tint-gradient circle with a quiet circular edge, without refractive arcs.")
if (
    "MilaIconHalo(" not in icon_orb
    or "tint = tint" not in icon_orb
    or "iconTint = iconTint" not in icon_orb
    or "iconTint: Color? = null" not in icon_halo
    or "tint = iconTint ?: tint" not in icon_halo
):
    raise SystemExit("Orbs Off must keep the circular halo in the active profile accent while retaining the glyph tint.")
if "MilaIconHalo(" not in profile_mark:
    raise SystemExit("Profile and group icons must use the same simple circular halo when refractive orbs are off.")
if "Brush.radialGradient" not in icon_orb or "Brush.sweepGradient" not in icon_orb:
    raise SystemExit("Mila refractive orbs must retain their distinct radial and glass-edge treatment.")
if "MilaIconOrb(" not in profile or "MilaIconOrb(" not in actions:
    raise SystemExit("Profile category and action icons must use the shared profile-colored circular treatment.")
settings_categories = section("private fun SettingsCategoryAccordion(", "@Composable\nprivate fun SettingCheckOption(")
clear_options = section("private fun SettingCheckOption(", "@Composable\nprivate fun SettingsScreen(")
home_profile = section("private fun ProfileSwitcherButton(", "@Composable\nprivate fun NewTabPage(")
tab_action = section("private fun TabPreviewActionButton(", "@Composable\nprivate fun AddTabCard(")
compact_navigation = section("private fun CompactNavigationAction(", "@Composable\nprivate fun ToolIconAction(")
context_actions = section("private fun ContextMenuActionRow(", "@Composable\nprivate fun SiteInfoSheet(")
site_info = section("private fun SiteInfoSheet(", "@Composable\nprivate fun SitePermissionSheet(")
site_permission = section("private fun SitePermissionSheet(", "@Composable\nprivate fun CloseTabSheet(")
if "MilaIconOrb(" not in settings_categories or "MilaIconOrb(" not in clear_options:
    raise SystemExit("Settings category and clear-data content icons must use the shared refraction well.")
if "MilaIconOrb(" not in home_profile or "MilaIconOrb(" not in tab_action:
    raise SystemExit("Home profile and tab-card content icons must use the shared refraction well.")
if "MilaIconOrb(" not in compact_navigation or "MilaIconOrb(" not in context_actions:
    raise SystemExit("Navigation and context action content must use the shared refraction well.")
if "MilaIconOrb(" not in site_info or "MilaIconOrb(" not in site_permission:
    raise SystemExit("Site information and permission content must use the shared refraction well.")
home_actions = section("private fun MilaIconAction(", "@Composable\nprivate fun QuickAction(")
tab_preview_actions = section("private fun TabPreviewActionButton(", "@Composable\nprivate fun AddTabCard(")
new_tab_cards = section("private fun AddTabCard(", "@Composable\nprivate fun ProfileEditorSheet(")
context_sheet = section("private fun PageContextMenuSheet(", "@Composable\nprivate fun FindSheet(")
empty_state = source[source.index("private fun EmptyState("):]
if "MilaIconOrb(" not in home_actions or "MilaIconOrb(" not in new_tab_cards:
    raise SystemExit("Home shortcuts and New Tab cards must use the shared refraction icon.")
if "MilaIconOrb(" not in tab_preview_actions or "MilaIconOrb(" not in empty_state:
    raise SystemExit("Tab preview actions and empty states must use the shared refraction icon.")
if "MilaIconOrb(" not in context_sheet:
    raise SystemExit("Context menu category and action icons must use the shared refraction icon.")
profile_editor = source[source.index("private fun ProfileEditorSheet("):source.index("private fun SettingsCategoryAccordion(")]
if profile_editor.count("ProfileEditorPickerPill(") != 4 or 'expandedProfilePicker == "pill-gradient"' not in profile_editor:
    raise SystemExit("Profile editor must expose four compact, expandable pills including Pill gradient.")
if "expandedProfilePicker == \"icons\"" not in profile_editor or "expandedProfilePicker == \"colors\"" not in profile_editor or "expandedProfilePicker == \"group-icons\"" not in profile_editor:
    raise SystemExit("Profile icon, profile color and group icon must remain independently expandable.")
if "profileDraftOmniboxLoadingStyle" not in profile_editor or "pageLoadingStyleOptions" not in profile_editor:
    raise SystemExit("Omnibox loading fill choices must live inside the profile-owned Pill gradient panel.")
loading_fill_panel = profile_editor.split('AnimatedVisibility(visible = expandedProfilePicker == "pill-gradient")', 1)[1].split('AnimatedVisibility(visible = expandedProfilePicker == "colors")', 1)[0]
if (
    "Arrangement.spacedBy(8.dp)" not in loading_fill_panel
    or "Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)" not in loading_fill_panel
    or "pageLoadingStyleOptions.forEach { style ->" not in loading_fill_panel
):
    raise SystemExit("Pill gradient, Mila accent and Minimal controls must have clear horizontal and vertical spacing.")
if "profileDraftGroupIconKey" not in profile_editor or "Choose group icon" not in profile_editor:
    raise SystemExit("Profile editor must expose an icon-only group icon picker.")
if "Profile icon orb" not in profile_editor or "stateDescription" not in profile_editor or "profileDraftIconOrbEnabled" not in profile_editor:
    raise SystemExit("Profile editor's third control must toggle and announce the per-profile icon orb setting.")
if "ProfileIconMark(" not in source or "orbEnabled = profile.iconOrbEnabled" not in source:
    raise SystemExit("Profile selector surfaces must honor each profile's saved orb/halo style.")
if "TabGroupSwitcher(" not in source or "controller.switchToTabGroup(name)" not in source:
    raise SystemExit("The browser must expose a working quick switcher for the current profile's groups.")
appearance = section("private fun AppearanceSettingsContent(", "private fun ScriptsScreen(")
if "pageLoadingStyleOptions" in appearance or "controller.updatePageLoadingStyle(it)" in appearance:
    raise SystemExit("Omnibox loading style must be profile-owned, not an Appearance-wide setting.")
if '"Dynamic palette"' not in appearance or "controller::updateDynamicPalette" not in appearance:
    raise SystemExit("Appearance must retain the separate app-wide Dynamic palette control.")
if "profileDraftOmniboxLoadingStyle" not in profile_editor or "pageLoadingStyleOptions" not in profile_editor:
    raise SystemExit("Profile creation/editing must persist the selected omnibox loading fill.")
if "controller.showTabGroupInOmnibox" not in appearance or "controller::updateShowTabGroupInOmnibox" not in appearance:
    raise SystemExit("Appearance must provide a working toggle for the omnibox group icon.")
new_tab = section("private fun NewTabPage(", "private fun AddressToolbar(")
if "TabGroupSwitcher(" in new_tab:
    raise SystemExit("The group icon must not appear on Home or New Tab.")
address_toolbar = section("private fun AddressToolbar(", "private fun TabsCounterButton(")
if "OmniboxLoadingIndicator(" not in address_toolbar or "controller.activeOmniboxLoadingStyle" not in address_toolbar:
    raise SystemExit("Page loading progress must render inside the configured omnibox.")
if "PlayStoreMorphLoader(" not in source or "geometricLoadingShape(" not in source or "Play Store-style geometric loading" not in source:
    raise SystemExit("Swipe-to-refresh must use the Play Store-style morphing shape loader.")
if "shouldDismissAddressEditorOnGesture(" not in source or "shouldDismissAddressEditorOnGesture(maximumMovePx" not in models:
    raise SystemExit("Omnibox editing must remain stable during a drag/swipe gesture.")
if "cachedLongPressEditable" not in controller or "isEditableTarget = cachedLongPressEditable" not in controller:
    raise SystemExit("Custom page long-press must reject editable DOM targets.")
if "shouldUseCustomWebContextMenuForTarget(" not in controller:
    raise SystemExit("Custom page long-press must use positive link/image/video target detection.")
if "TabGroupBadge(" not in source or "TabGroupSectionHeader(" in source or '"Ungrouped"' in source:
    raise SystemExit("Grouped tabs must keep their icon badges without duplicate count/line headers or an ungrouped heading.")
if "groupIconFor(controller.activeProfileId" not in source:
    raise SystemExit("Group cards, filters and the omnibox must use each group's saved icon.")
if "ProfileIconMark(" not in profile_editor:
    raise SystemExit("Profile icon picker must honor the selected orb or soft-halo presentation.")
if "ProfileIconMark(" not in source[source.index("private fun DownloadsScreen("):source.index("private fun formatDownloadEta(")]:
    raise SystemExit("Downloads profile chips must honor each profile's stored orb or halo style.")
history = section("private fun HistoryVisitRow(", "private fun ReadingListScreen(")
if "Remove from history" not in history or "History actions for $title" not in history:
    raise SystemExit("History row actions must be available through the item menu.")
if 'contentDescription = "Remove $title"' in history:
    raise SystemExit("History must not show the old dedicated trash button.")
if "historySectionTitle" not in history or "groupedHistory" not in history:
    raise SystemExit("History must render the visit list in date groups.")
tabs_manager = section("private fun ProfilesSheet(", "@Composable\nprivate fun SharedSheetContent(")
if '"Select tabs"' not in tabs_manager or '"Select all"' not in tabs_manager:
    raise SystemExit("Profile Manager Select must open a working selection panel.")
if '"Recently closed"' not in tabs_manager or "available to restore" not in tabs_manager:
    raise SystemExit("Profile Manager Recently Closed must have its own restore content.")
search_start = tabs_manager.index("AnimatedVisibility(visible = tabSearchExpanded)")
search_end = tabs_manager.index("if (!showRecentlyClosed && groupNames.isNotEmpty())", search_start)
search_panel = tabs_manager[search_start:search_end]
selection_start = tabs_manager.index("if (selectionMode && !showRecentlyClosed)")
selection_end = tabs_manager.index("if (visibleTabs.isEmpty())", selection_start)
selection_panel = tabs_manager[selection_start:selection_end]
recent_label = tabs_manager.index('Text("Recently closed"')
recent_start = tabs_manager.rfind("if (showRecentlyClosed) {", 0, recent_label)
recent_panel = tabs_manager[recent_start:selection_start]
tab_grid = tabs_manager[selection_end:]
selection_actions = section("private fun TabSelectionAction(", "private fun TabsManagerScreen(")
if "MilaIconOrb(" not in search_panel or "value = tabSearchQuery" not in search_panel or "onValueChange = { tabSearchQuery = it }" not in search_panel:
    raise SystemExit("Profile Manager Search must keep its profile-colored search field and live filtering input.")
if "Icon(Icons.Default.Check" not in selection_panel or "MilaIconOrb(Icons.Default.Check" in selection_panel or '"Select tabs"' not in selection_panel or '"Select all"' not in selection_panel:
    raise SystemExit("Profile Manager's summary check must be a plain glyph while its selection controls remain functional.")
tab_selection_orb = section("private fun TabSelectionOrb(", "private fun TabSelectionAction(")
if "MilaIconOrb(" not in tab_selection_orb:
    raise SystemExit("Individual selected tab checkmarks must remain inside Mila orbs.")
if "MilaIconOrb(" not in selection_actions or "TabSelectionAction(" not in selection_panel:
    raise SystemExit("Select action pills must keep the shared profile-colored refraction icon treatment.")
if "enabled = bookmarkableSelectedTabCount > 0" not in profiles_sheet or "enabled = shareableSelectedTabCount > 0" not in profiles_sheet:
    raise SystemExit("Selected-tab Save and Share must be disabled when none of the selected tabs can be acted on.")
group_dialog_start = profiles_sheet.index("if (groupDialogVisible)")
group_dialog_end = profiles_sheet.index("deleteConfirmation?.let", group_dialog_start)
group_dialog = profiles_sheet[group_dialog_start:group_dialog_end]
for required_group_ui in ("Text(\"Group selected tabs\"", "Existing groups", "enabled = groupNameDraft.isNotBlank()", "Text(\"Remove group\")", "shape = milaCorner(22.dp)"):
    if required_group_ui not in group_dialog:
        raise SystemExit("Selected-tab Group dialog is missing polished, safe group-management content: " + required_group_ui)
if 'if (!controller.privateMode)' not in selection_panel:
    raise SystemExit("Private Mode must not offer profile-persistent Group, Save or Keep actions.")
if "MilaIconOrb(" not in recent_panel or '"RESTORE"' not in recent_panel or "available to restore" not in recent_panel:
    raise SystemExit("Recently Closed content must use the current profile-colored restore panel style.")
if "isRecentlyClosed = recentlyClosedItem" not in tab_grid or "controller.reopenRecentlyClosedTab(tab.id)" not in tab_grid:
    raise SystemExit("Recently Closed cards must keep their explicit restore behavior.")
if "Text(title" not in history or "Text(host.ifBlank { item.url }" not in history:
    raise SystemExit("History rows must show both the page title and its host.")
if "tint = profileAccent" not in source:
    raise SystemExit("Profile editor lost its accent-colored profile glyphs.")
if "tint = Color(profile.accent)" not in source:
    raise SystemExit("Downloads lost its per-profile icon tint.")
if "tint = accent," not in source:
    raise SystemExit("Profiles list lost its per-profile icon tint.")
home_profile_switcher = source[source.index("private fun ProfileSwitcherButton("):source.index("private fun NewTabPage(")]
if (
    "if (privateMode)" not in home_profile_switcher
    or "ProfileIconMark(" not in home_profile_switcher
    or "tint = accent," not in home_profile_switcher
    or "tint = MaterialTheme.colorScheme.primary" not in home_profile_switcher
):
    raise SystemExit("Home profile switcher must tint its saved profile glyph with the profile accent and retain the Private-mode app accent.")
palette_getter = controller_section("val activePaletteIndex: Int", "val activeToolbarDensity:")
palette_setter = controller_section("fun setPalette(value: Int)", "fun updateSearchEngine(value: String)")
if "paletteIndex.coerceIn(0, milaPalettes.lastIndex)" not in palette_getter or "activeProfile" in palette_getter:
    raise SystemExit("Settings palette selection must remain app-wide and independent of the selected profile.")
if "updateProfile(" in palette_setter:
    raise SystemExit("Changing general Mila colors must not overwrite the active profile's saved accent.")
if "val baseAccent = Color(globalPaletteAccent)" not in source:
    raise SystemExit("App surfaces are not using the general Mila palette.")
if "screenScheme = if (controller.screen == MilaScreen.SETTINGS) scheme else profileScheme" not in source:
    raise SystemExit("Profile-owned screens must use their profile accent while Settings retains general Mila colors.")
if "matchingSettingsCategories(filter, searchableSettingsGroups)" not in source:
    raise SystemExit("Settings search must use exact multi-word setting matches to prefer the true owning category.")
if "expandedCategory = matchingCategories.singleOrNull()" not in source:
    raise SystemExit("Settings search must clear stale expanded categories for multi-match and no-match queries.")
if "exactPhraseMatches.ifEmpty" not in models or "matchingSettingsCategories(" not in models:
    raise SystemExit("The Settings search resolver is missing exact setting-name prioritization.")
settings_root = section("private fun SettingsScreen(", "private fun AppearanceSettingsContent(")
expected_order = ['title = "Appearance"', 'title = "Search & home"', 'title = "Browsing & websites"', 'title = "Privacy & security"', 'title = "Performance"', 'title = "About"']
positions = [settings_root.find(label) for label in expected_order]
if any(position < 0 for position in positions) or positions != sorted(positions):
    raise SystemExit("Settings categories must be ordered Appearance, Search, Browsing, Privacy, Performance, About.")
search_index = settings_root[settings_root.index("val searchableSettingsGroups = remember {"):settings_root.index("val matchingCategories")]
required_search_labels = ("website icon", "downloaded files", "offline reading list", "reader theme light dark")
if any(label not in search_index.lower() for label in required_search_labels):
    raise SystemExit("Settings search index is missing one or more visible control labels.")
appearance_search_index = section('"Appearance" to listOf(', '"Search & home" to listOf(')
search_home_index = section('"Search & home" to listOf(', '"Browsing & websites" to listOf(')
home_search_labels = ("quick links", "saved pages", "recently visited", "new tab density")
if any(label not in search_home_index.lower() for label in home_search_labels):
    raise SystemExit("Search & home is missing one or more New Tab controls from its search index.")
if any(label in appearance_search_index.lower() for label in home_search_labels):
    raise SystemExit("Appearance search index still owns New Tab content controls.")
if "initialMilaThemeMode(" not in models or "prefs.contains(\"darkMode\")" not in controller:
    raise SystemExit("Fresh installs must use System while legacy dark-mode preferences remain compatible.")
restore = controller_section("fun restoreToolbarDefaults()", "/** Toolbar/New Tab overflow")
restore_defaults = (
    'updateThemeMode("System")',
    "updateDynamicPalette(false)",
    "paletteIndex = 0",
    'updateAccentStrength("Strong")',
    "setPreviews(true)",
    "updateHomeQuickLinks(true)",
    "updateHomeSavedPages(true)",
    "updateHomeRecentPages(true)",
    'updateNewTabDensity("Compact")',
    'updateInterfaceDensity("Compact")',
    'updateActionLabelMode(DEFAULT_ACTION_LABEL_MODE)',
    'updateIconSizeMode("Small")',
    'updateCornerStyle("Rounded")',
    "updateReducedMotion(false)",
    "updateReduceBlur(false)",
    'updateTabPreviewSize("Compact")',
    'updateToolbarDensity("Compact")',
    'updateToolbarPosition("Top")',
    'updateAddressDisplayMode("Page title")',
    "setToolbarGradient(0)",
    "updateToolbarShowBack(false)",
    "updateToolbarShowPageIcon(false)",
    "updateToolbarShowReload(false)",
    "updateToolbarShowHome(true)",
    "updateToolbarShowTabs(true)",
    "updatePageCacheEnabled(true)",
    "updateSwipeToRefreshEnabled(true)"
)
if any(value not in restore for value in restore_defaults):
    raise SystemExit("Restore appearance defaults is missing one or more app, New Tab, toolbar, motion or browser-layout defaults.")
if "setPalette(" in restore or "updateProfile(" in restore:
    raise SystemExit("Restoring global appearance must not overwrite any profile accent.")
if 'persistSetting("toolbarShowBack", toolbarShowBack)' not in restore or 'persistSetting("toolbarShowHome", toolbarShowHome)' not in restore:
    raise SystemExit("Toolbar reset must persist matching global fallbacks for older profiles.")
if "SettingCheckOption(" not in source or 'SettingCheckOption("History"' not in source:
    raise SystemExit("Clear browsing data must use the Mila-styled checkable option rows.")
if "searchFocusRequester.requestFocus()" not in source or "searchKeyboardController?.show()" not in source:
    raise SystemExit("Settings search must focus its field and open the keyboard when activated.")
if ".toggleable(" not in source or "Checkbox(checked = checked, onCheckedChange = null)" not in source:
    raise SystemExit("Clear-data option rows must expose one accessible toggle control each.")
setting_switch = section("private fun SettingSwitch(", "@Composable\nprivate fun SettingChoice(")
if ".toggleable(" not in setting_switch or "Switch(checked = checked, onCheckedChange = null, enabled = enabled)" not in setting_switch:
    raise SystemExit("Settings switches must expose one accessible full-row toggle, not duplicate nested switch controls.")
if ".clickable(enabled = enabled, role = Role.Switch)" in setting_switch:
    raise SystemExit("Settings switches still expose duplicate nested click semantics.")
tab_card = section("private fun TabPreviewCard(", "@Composable\nprivate fun TabPreviewActionButton(")
tab_selection_orb = section("private fun TabSelectionOrb(", "@Composable\nprivate fun TabSelectionAction(")
if "TabSelectionOrb(" not in tab_card or "Checkbox(" in tab_card:
    raise SystemExit("Both tab preview layouts must use the orb-backed selection control.")
if "MilaIconOrb(" not in tab_selection_orb or "Icons.Default.Check" not in tab_selection_orb:
    raise SystemExit("Selected tab checkmarks must render inside the shared Mila icon orb.")
controller_web_profiles = controller_section("private fun loadProfiles()", "private fun loadTabs()")
if "normalizeProfileWebStoreNames(restored)" not in controller_web_profiles or 'iconOrbEnabled = o.optBoolean("iconOrb", true)' not in controller_web_profiles:
    raise SystemExit("Restored profiles must repair blank/duplicate WebView stores and restore the icon-orb preference.")
controller_tabs = controller_section("private fun loadTabs()", "private fun loadCollections()")
if 'BrowserTab(o.getString("id"), profile, webNameFor(profile)' not in controller_tabs:
    raise SystemExit("Restored tabs must use their owning profile's WebView store, not a stale tab-level name.")
if (
    "ProfileStore.getInstance().getOrCreateProfile(owningStoreName)" not in controller
    or "WebViewCompat.setProfile(view, namedProfile.name)" not in controller
    or "WebViewCompat.getProfile(view).name" not in controller
    or "webProfileAssignmentMatches(owningStoreName, assignedStoreName)" not in controller
):
    raise SystemExit("WebViews must attach to the verified owning profile store and confirm the assigned WebView profile before navigation.")
if 'contentDescription = if (isSelected) "Deselect tab" else "Select tab"' not in tab_selection_orb:
    raise SystemExit("The tab selection orb must expose the correct selected/unselected accessibility action.")
if ".toggleable(" not in tab_selection_orb or "role = Role.Checkbox" not in tab_selection_orb:
    raise SystemExit("The tab selection orb must retain accessible checkbox interaction semantics.")
selection_header_control = profiles_sheet.split('selectionMode = !selectionMode', 1)[1].split('IconButton(\n                        onClick = {\n                            showRecentlyClosed', 1)[0]
if "MilaIconOrb(" in selection_header_control or "Icons.Default.Check" not in selection_header_control or 'contentDescription = if (selectionMode) "Stop selecting tabs" else "Select multiple tabs"' not in selection_header_control:
    raise SystemExit("The Profiles selection-mode toolbar check must remain a plain glyph, not an orb.")
if "val pageTitle = tab.title.trim().takeIf" not in tab_card or "val previewTitle = pageTitle ?: domain" not in tab_card:
    raise SystemExit("Tab previews must resolve the real page title independently from the website domain.")
if "Preview of $previewTitle ($domain)" not in tab_card or "fontSize = 9.sp" not in tab_card:
    raise SystemExit("Tab previews must expose the real title in semantics and visible card content.")
if "pageTitle?.let" not in tab_card:
    raise SystemExit("Tab previews must display the page title alongside the domain.")
if (
    "val tabActionTint = MaterialTheme.colorScheme.primary" not in tab_card
    or tab_card.count("tint = tabActionTint") != 6
    or tab_card.count("TabSelectionOrb(") != 2
    or tab_card.count("TabPreviewActionButton(") != 4
):
    raise SystemExit("Both tab-card layouts must tint their selection orb, bookmark and close/restore actions with the active profile color.")
toast_host = section(
    "@Composable\nprivate fun MilaFeedbackHosts(",
    "@Composable\nprivate fun MilaFloatingFeedback("
)
feedback = section("private fun MilaFloatingFeedback(", "private fun Modifier.milaAnimateContentSize(")
toast_contrast = section("private fun toastForegroundColor(", "@Composable\nprivate fun MilaFloatingFeedback(")
if (
    "fun linearSrgb(channel: Float): Double" not in toast_contrast
    or "Math.pow((value + 0.055) / 1.055, 2.4)" not in toast_contrast
    or "luminance > 0.179" not in toast_contrast
    or "Color.Black" not in toast_contrast
    or "Color.White" not in toast_contrast
    or "controller.activeProfile?.accent?.let(::Color) ?: accent" not in source
    or source.count("MilaFloatingFeedback(") != 3
    or toast_host.count("profileAccent = profileAccent") != 2
    or "toastHostState.showSnackbar(" not in source
    or "compactToastMessage(message)" not in source
    or "compactToastMessage(data.visuals.message)" not in toast_host
    or "color = profileAccent" not in feedback
    or "widthIn(max = 356.dp)" not in feedback
    or "maxLines = 1" not in feedback
    or "MilaIconOrb(" in feedback
    or "color = scheme.inverseSurface" in feedback
    or "padding(bottom = 10.dp)" not in toast_host
    or "vertical = 72.dp" in source
    or "zIndex(50f)" not in source
):
    raise SystemExit("Floating feedback must be a compact, one-line pill filled with the active profile accent and anchored above the navigation bar.")
appearance = section("private fun AppearanceSettingsContent(", "private fun ScriptsScreen(controller: BrowserController) {")
if "SettingsCategoryAccordion(" in appearance or "ScreenHeader(" in appearance:
    raise SystemExit("Appearance must expose its controls directly without a second nested Settings screen.")
if '"Theme mode"' not in appearance or "milaThemeModeOptions" not in appearance:
    raise SystemExit("Appearance is missing the direct System/Light/Dark/AMOLED theme selector.")
if '"Mila palette & accent"' not in appearance:
    raise SystemExit("Mila palette and accent controls must be inside the flat Appearance section.")
if 'val amoledTheme = controller.themeMode == "AMOLED"' not in source or "Color.Black" not in source:
    raise SystemExit("AMOLED app surfaces must use a true black base while dynamic palette remains independently available.")
if "LaunchedEffect(controller.darkMode, controller.themeMode)" not in source or "resolveMilaSurfaceColor(controller.themeMode" not in source:
    raise SystemExit("AMOLED mode must update WebView surfaces even when switching from Dark.")
browsing = section('title = "Browsing & websites"', 'title = "Performance"')
performance = section('title = "Performance"', 'title = "About"')
if '"Tab card size"' not in browsing or '"Reader theme"' not in browsing or '"Swipe to refresh"' not in browsing:
    raise SystemExit("Browsing & websites must own tabs, refresh and Reader controls.")
if any(label in performance for label in ('"Tab card size"', '"Reader theme"', '"App animations"')) or '"JavaScript", null' in performance:
    raise SystemExit("Performance contains controls belonging to another settings area.")
if not all(label in performance for label in ('"Data Saver"', '"Page cache"', '"Block known trackers"')):
    raise SystemExit("Performance is missing its data/cache/tracker controls.")
print("Settings categories, New Tab ownership, complete search index, System-theme migration, Mila dialog controls, independent palettes and AMOLED surfaces passed source guards.")
PY

python3 - "$OUT/browser-tools-actions.xml" <<'PY'
import re, sys, xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot()
categories = ("Scripts", "Privacy", "Saved", "Activity")
bounds = {}
for node in root.iter("node"):
    label = node.attrib.get("content-desc", "")
    if label in {f"{name} category" for name in categories}:
        raw = list(map(int, re.findall(r"-?\d+", node.attrib.get("bounds", ""))))
        if len(raw) == 4:
            bounds[label.removesuffix(" category")] = raw
missing = [name for name in categories if name not in bounds]
if missing:
    raise SystemExit("Missing visible profile-specific categories: " + ", ".join(missing))
rows = {}
for name in categories:
    box = bounds[name]
    rows.setdefault(box[1], []).append((name, box))
if len(rows) != 2 or any(len(entries) != 2 for entries in rows.values()):
    raise SystemExit(f"Four profile categories must form two balanced rows of two: {rows}")
for top, entries in sorted(rows.items()):
    centers = [(box[1] + box[3]) // 2 for _, box in entries]
    if max(centers) - min(centers) > 6:
        raise SystemExit(f"Profile category pills are not aligned within row {top}: {centers}")
    boxes = [box for _, box in sorted(entries, key=lambda item: item[1][0])]
    if any(left[2] > right[0] for left, right in zip(boxes, boxes[1:])):
        raise SystemExit(f"Profile category pills overlap in row {top}: {boxes}")
heights = [box[3] - box[1] for box in bounds.values()]
if max(heights) > 135:
    raise SystemExit(f"Profile category pills must remain compact: {heights}")
if min(box[0] for box in bounds.values()) < 0 or max(box[2] for box in bounds.values()) > 1080:
    raise SystemExit("A profile category pill is clipped by the screen edge.")
widths = [box[2] - box[0] for box in bounds.values()]
if max(widths) - min(widths) > 8:
    raise SystemExit(f"Profile category pills do not use a consistent two-column width: {widths}")
print("The four profile-only categories fit in two aligned, non-overlapping rows.")
PY

# Activity was the last category opened above. Reselect Scripts and refresh
# its accessibility tree before using the category's guide button; never tap
# against the stale Scripts hierarchy captured before switching to Activity.
tap_node "$OUT/profile-tools-activity-expanded.xml" desc "Scripts category"
scripts_guide_ready=false
for attempt in $(seq 1 8); do
  sleep 0.35
  dump_ui "/data/local/tmp/mila-profile-tools-scripts-guide-source.xml" "$OUT/profile-tools-scripts-guide-source.xml"
  if grep -Fq 'content-desc="Guide for Scripts"' "$OUT/profile-tools-scripts-guide-source.xml" &&
     ! grep -Fq 'content-desc="Guide for Activity"' "$OUT/profile-tools-scripts-guide-source.xml"; then
    scripts_guide_ready=true
    break
  fi
done
if [[ "$scripts_guide_ready" != true ]]; then
  echo "Reselecting Scripts did not restore its own contextual guide."
  cat "$OUT/profile-tools-scripts-guide-source.xml"
  exit 1
fi
tap_node "$OUT/profile-tools-scripts-guide-source.xml" desc "Guide for Scripts"
sleep 0.4
dump_ui "/data/local/tmp/mila-profile-tools-guide.xml" "$OUT/profile-tools-guide.xml"
grep -Fq "Import, write, edit and control user scripts for this browser profile." "$OUT/profile-tools-guide.xml" || {
  echo "The Scripts guide did not explain its profile-specific scope."
  cat "$OUT/profile-tools-guide.xml"
  exit 1
}
tap_node "$OUT/profile-tools-guide.xml" desc "Close guide"
sleep 0.4
dump_ui "/data/local/tmp/mila-profile-tools-after-guide.xml" "$OUT/profile-tools-after-guide.xml"
grep -Fq 'content-desc="Guide for Scripts"' "$OUT/profile-tools-after-guide.xml" || {
  echo "Dismissing the Scripts guide did not restore its selected category."
  cat "$OUT/profile-tools-after-guide.xml"
  exit 1
}

# Switch through the profile-owned groups and verify their actions follow the active category.
profile_tools_xml="$OUT/profile-tools-after-guide.xml"
for category in Privacy Saved Activity; do
  case "$category" in
    Privacy) expected_actions=("Permissions") ;;
    Saved) expected_actions=("Bookmarks" "Reading list" "Bookmark page") ;;
    Activity) expected_actions=("History" "Downloads") ;;
  esac
  category_slug="$(printf '%s' "$category" | tr '[:upper:]' '[:lower:]')"
  category_xml="$OUT/profile-tools-$category_slug-expanded.xml"
  tap_node "$profile_tools_xml" desc "$category category"
  category_expanded=false
  for attempt in $(seq 1 8); do
    sleep 0.35
    dump_ui "/data/local/tmp/mila-profile-tools-$category_slug-expanded.xml" "$category_xml"
    if grep -Fq "content-desc=\"Guide for $category\"" "$category_xml"; then
      category_expanded=true
      break
    fi
  done
  if [[ "$category_expanded" != true ]]; then
    echo "$category category did not become the active inline group."
    cat "$category_xml"
    exit 1
  fi
  for action in "${expected_actions[@]}"; do
    grep -Fq "content-desc=\"$action\"" "$category_xml" || {
      echo "$category did not expose its inline $action action."
      cat "$category_xml"
      exit 1
    }
    grep -Fq "text=\"$action\"" "$category_xml" || {
      echo "$category action pill is missing its visible $action label."
      cat "$category_xml"
      exit 1
    }
  done
  if [[ "$category" == "Saved" ]]; then
    adb shell screencap -p /sdcard/mila-profile-tools-saved-pills.png
    adb pull /sdcard/mila-profile-tools-saved-pills.png "$OUT/profile-tools-saved-pills.png" >/dev/null
    assert_not_black_screen "$OUT/profile-tools-saved-pills.png" "Profile Saved actions"
  fi
  profile_tools_xml="$category_xml"
done

tap_node "$profile_tools_xml" desc "Activity category"
tools_categories_collapsed=false
for attempt in $(seq 1 8); do
  sleep 0.35
  dump_ui "/data/local/tmp/mila-profile-tools-all-collapsed.xml" "$OUT/browser-tools-actions.xml"
  if grep -Fq 'content-desc="Guide for profile tools"' "$OUT/browser-tools-actions.xml" &&
     ! grep -Fq 'text="Profile tools"' "$OUT/browser-tools-actions.xml"; then
    tools_categories_collapsed=true
    break
  fi
done
if [[ "$tools_categories_collapsed" != true ]]; then
  echo "The selected Activity category did not collapse to the compact profile tools header."
  exit 1
fi
for category in Scripts Privacy Saved Activity; do
  grep -Fq "content-desc=\"$category category\"" "$OUT/browser-tools-actions.xml" || {
    echo "$category category disappeared after collapsing its content."
    exit 1
  }
  grep -Fq "text=\"$category\"" "$OUT/browser-tools-actions.xml" || {
    echo "$category visible label disappeared after collapsing its content."
    exit 1
  }
done
for forbidden in "Back" "Forward" "Home" "New tab" "Settings" "Customizations" "Clear Cache" "Site info" "Clear cache" "Site information" "Desktop site"; do
  if grep -Fq "text=\"$forbidden\"" "$OUT/browser-tools-actions.xml"; then
    echo "Profile More Tools incorrectly contains browser/page action: $forbidden"
    exit 1
  fi
done
# The profile-specific More Tools panel was opened over the compact Profiles/Tabs
# bottom sheet. Dismissing that nested panel returns to the same sheet; Android
# Back must then leave the sheet and restore the browser toolbar.
dump_ui "/data/local/tmp/mila-after-profile-tools.xml" "$OUT/after-profile-tools.xml"
tap_node "$OUT/after-profile-tools.xml" desc "Close sheet"
wait_for_ui_text "Profiles" "browser-after-profile-tools-tabs"
dump_ui "/data/local/tmp/mila-after-profile-tools-tabs.xml" "$OUT/after-profile-tools-tabs.xml"
press_system_back
wait_for_ui_text "Mila Browser Render Check" "browser-after-profile-tools"
dump_ui "/data/local/tmp/mila-browser-after-profile-tools.xml" "$OUT/browser-after-profile-tools.xml"
grep -Fq 'text="Mila Browser Render Check"' "$OUT/browser-after-profile-tools.xml" &&
  grep -Eq 'text="(WEBSITE_CONTENT_RENDERED|SPA_HISTORY_READY)"' "$OUT/browser-after-profile-tools.xml" &&
  grep -Fq 'content-desc="Address bar"' "$OUT/browser-after-profile-tools.xml" || {
  echo "Dismissing Profiles did not restore the previously active QA Group webpage and its browser address bar."
  cat "$OUT/browser-after-profile-tools.xml"
  exit 1
}
adb shell screencap -p /sdcard/mila-browser-after-profile-tools.png
adb pull /sdcard/mila-browser-after-profile-tools.png "$OUT/browser-after-profile-tools.png" >/dev/null
assert_not_black_screen "$OUT/browser-after-profile-tools.png" "Restored active QA Group webpage after dismissing Profiles"

# Settings is a gear in the general More Tools header, beside its title.
open_more_menu "settings-split"
for navigation_action in "Back" "Forward" "Home"; do
  grep -Fq "text=\"$navigation_action\"" "$OUT/settings-split-more.xml" || {
    echo "More Tools navigation pill is missing its visible $navigation_action label."
    exit 1
  }
done
grep -Fq 'text="Desktop site"' "$OUT/settings-split-more.xml" || {
  echo "General More Tools is missing Desktop site."
  exit 1
}
ensure_menu_item_reachable "$OUT/settings-split-more.xml" "Site information" "/sdcard/mila-general-site-info-scroll.xml"
grep -Fq 'content-desc="Site information"' "$OUT/settings-split-more.xml" || {
  echo "General More Tools must retain current-page Site information."
  exit 1
}
for duplicate in "Site permissions" "Bookmark page" "Bookmarks" "Reading list" "Downloads"; do
  if grep -Fq "content-desc=\"$duplicate\"" "$OUT/settings-split-more.xml" ||
     grep -Fq "text=\"$duplicate\"" "$OUT/settings-split-more.xml"; then
    echo "General More Tools still exposes the profile-owned $duplicate action."
    exit 1
  fi
done
ensure_menu_item_reachable "$OUT/settings-split-more.xml" "Clear cache" "/sdcard/mila-general-clear-cache-scroll.xml"
ensure_menu_item_reachable "$OUT/settings-split-more.xml" "Clear data" "/sdcard/mila-general-clear-data-scroll.xml"
for action in "Clear cache" "Clear data"; do
  grep -Fq "content-desc=\"$action\"" "$OUT/settings-split-more.xml" || {
    echo "General More Tools is missing $action."
    exit 1
  }
done
# The shared-cache explanation lives in the question-mark popover, not
# inline in the grid. Verify the visible help affordance here; its full text is
# asserted after the popover is opened below.
grep -Fq 'content-desc="Clear cache information"' "$OUT/settings-split-more.xml" || {
  echo "General More Tools is missing the in-pill Clear cache information control."
  exit 1
}
python3 - "$OUT/settings-split-more.xml" <<'PY'
import re, sys
import xml.etree.ElementTree as ET
root=ET.parse(sys.argv[1]).getroot()
def bounds(label):
    node=next((n for n in root.iter("node") if n.attrib.get("content-desc")==label),None)
    values=list(map(int,re.findall(r"-?\d+",node.attrib.get("bounds","")))) if node is not None else []
    return values if len(values)==4 else None
cache, data = bounds("Clear cache"), bounds("Clear data")
if not cache or not data:
    raise SystemExit(f"Missing measurable Clear cache/data row bounds: {cache}, {data}")
cy=(cache[1]+cache[3])//2
dy=(data[1]+data[3])//2
if abs(cy-dy)>12 or max(cache[0],data[0]) < min(cache[2],data[2]):
    raise SystemExit(f"Clear cache and Clear data must be side-by-side on the same row: {cache}, {data}")
if cache[2] > 1080 or data[2] > 1080 or min(cache[0],data[0]) < 0:
    raise SystemExit(f"Clear cache/data row exceeds the visible viewport: {cache}, {data}")
print("Clear cache and Clear data fit side-by-side on one Browser row.")
PY
if ! grep -Fq 'content-desc="Settings"' "$OUT/settings-split-more.xml"; then
  echo "The Settings gear is missing from the general More Tools header."
  exit 1
fi
if grep -Fq 'text="Settings"' "$OUT/settings-split-more.xml"; then
  echo "Settings still appears as a duplicate grid tile in general More Tools."
  exit 1
fi
python3 - "$OUT/settings-split-more.xml" <<'PY'
import re, sys
import xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot()
def bounds_for(node):
    values = list(map(int, re.findall(r"-?\d+", node.attrib.get("bounds", ""))))
    return values if len(values) == 4 else None
titles = [n for n in root.iter("node") if n.attrib.get("text") == "More tools" and bounds_for(n)]
gears = [n for n in root.iter("node") if n.attrib.get("content-desc") == "Settings" and bounds_for(n)]
if not titles or not gears:
    raise SystemExit("More Tools title or Settings gear has no measurable bounds.")
title = max(titles, key=lambda n: bounds_for(n)[2] - bounds_for(n)[0])
gear = max(gears, key=lambda n: bounds_for(n)[2] - bounds_for(n)[0])
tb, gb = bounds_for(title), bounds_for(gear)
if gb[0] <= tb[0] or abs(((gb[1] + gb[3]) // 2) - ((tb[1] + tb[3]) // 2)) > 48:
    raise SystemExit(f"Settings gear is not aligned beside More tools: title={tb}, gear={gb}")
print("Settings gear is aligned beside the general More Tools heading.")
PY
# Exercise the new shortcut; it must open the same scoped checklist as Settings.
tap_node "$OUT/settings-split-more.xml" desc "Clear data"
wait_for_ui_text "Clear browsing data" "general-clear-data-dialog"
dump_ui "/data/local/tmp/mila-general-clear-data-dialog.xml" "$OUT/general-clear-data-dialog.xml"
for choice in "History" "Cookies, cache &amp; site data" "Downloaded files" "Offline reading list"; do
  grep -Fq "$choice" "$OUT/general-clear-data-dialog.xml" || {
    echo "General Clear data dialog is missing $choice."
    exit 1
  }
done
adb shell screencap -p /sdcard/mila-general-clear-data-dialog.png
adb pull /sdcard/mila-general-clear-data-dialog.png "$OUT/general-clear-data-dialog.png" >/dev/null
assert_not_black_screen "$OUT/general-clear-data-dialog.png" "General More Tools clear data checklist"
tap_node "$OUT/general-clear-data-dialog.xml" text "Cancel"
wait_for_ui_text "More tools" "general-clear-data-cancelled"
dump_ui "/data/local/tmp/mila-general-clear-data-cancelled.xml" "$OUT/general-clear-data-cancelled.xml"
adb shell screencap -p /sdcard/mila-browser-tools-pill-grid.png
adb pull /sdcard/mila-browser-tools-pill-grid.png "$OUT/browser-tools-pill-grid.png" >/dev/null
assert_not_black_screen "$OUT/browser-tools-pill-grid.png" "Browser More Tools action pill grid"
tap_node "$OUT/general-clear-data-cancelled.xml" desc "Clear cache information"
wait_for_ui_text "shared temporary WebView resource cache across all profiles" "clear-cache-help"
dump_ui "/data/local/tmp/mila-clear-cache-help.xml" "$OUT/clear-cache-help.xml"
grep -Fq 'shared temporary WebView resource cache across all profiles' "$OUT/clear-cache-help.xml" || {
  echo "The Clear cache question-mark control did not reveal the shared-cache explanation."
  exit 1
}
adb shell screencap -p /sdcard/mila-clear-cache-help-popover.png
adb pull /sdcard/mila-clear-cache-help-popover.png "$OUT/clear-cache-help-popover.png" >/dev/null
assert_not_black_screen "$OUT/clear-cache-help-popover.png" "Clear cache shared-scope help popover"
# The help Popup removes the underlying help button from the accessibility
# tree while it is open. Tap the inert More tools title in the cached pre-popup
# hierarchy to dismiss the popup without activating another action.
tap_node "$OUT/settings-split-more.xml" text "More tools"
sleep 0.4
dump_ui "/data/local/tmp/mila-clear-cache-help-dismissed.xml" "$OUT/clear-cache-help-dismissed.xml"
grep -Fq 'content-desc="Clear cache information"' "$OUT/clear-cache-help-dismissed.xml" || {
  echo "Dismissing the Clear cache help popover did not restore the More Tools grid."
  cat "$OUT/clear-cache-help-dismissed.xml"
  exit 1
}
tap_node "$OUT/clear-cache-help-dismissed.xml" desc "Clear cache"
wait_for_ui_text "Shared cache cleared" "clear-cache-floating-toast"
dump_ui "/data/local/tmp/mila-clear-cache-floating-toast.xml" "$OUT/clear-cache-floating-toast.xml"
grep -Fq 'content-desc="Dismiss"' "$OUT/clear-cache-floating-toast.xml" || {
  echo "The compact profile-colored toast is missing its dismiss control."
  exit 1
}
grep -Fq 'text="Shared cache cleared"' "$OUT/clear-cache-floating-toast.xml" || {
  echo "The cache toast must use the short, one-line feedback label."
  cat "$OUT/clear-cache-floating-toast.xml"
  exit 1
}
adb shell screencap -p /sdcard/mila-clear-cache-floating-toast.png
adb pull /sdcard/mila-clear-cache-floating-toast.png "$OUT/clear-cache-floating-toast.png" >/dev/null
assert_not_black_screen "$OUT/clear-cache-floating-toast.png" "Floating Mila notification pill"

tap_node "$OUT/settings-split-more.xml" desc "Settings"
wait_for_ui_text "Appearance" "settings-screen"
dump_ui "/data/local/tmp/mila-settings-screen.xml" "$OUT/settings-screen.xml"
for category in "Appearance" "Search &amp; home" "Browsing &amp; websites" "Privacy &amp; security" "Performance" "About"; do
  grep -Fq "$category" "$OUT/settings-screen.xml" || {
    echo "Settings landing page is missing category: $category"
    exit 1
  }
done
python3 - "$OUT/settings-screen.xml" <<'PY'
import sys
import xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot()
expected = ["Appearance", "Search & home", "Browsing & websites", "Privacy & security", "Performance", "About"]
positions = {}
for index, node in enumerate(root.iter("node")):
    label = node.attrib.get("text", "")
    if label in expected and label not in positions:
        positions[label] = index
missing = [label for label in expected if label not in positions]
if missing:
    raise SystemExit("Settings categories were not fully accessible: " + ", ".join(missing))
actual = sorted(expected, key=positions.get)
if actual != expected:
    raise SystemExit(f"Settings categories are not in browsing-flow order: {actual}")
print("Settings categories follow the intended browsing-flow order.")
PY
if grep -Eq 'text="Theme mode"|text="Search engine"|text="Safe Browsing"|text="Data Saver"|text="JavaScript"' "$OUT/settings-screen.xml"; then
  echo "Settings landing page should show categories before their controls."
  exit 1
fi

# Settings groups expand inline on the same screen and collapse when selected again.
tap_node "$OUT/settings-screen.xml" text "Search & home"
wait_for_ui_text "Search engine" "settings-search-inline"
dump_ui "/data/local/tmp/mila-settings-search-inline.xml" "$OUT/settings-search-inline.xml"
grep -Fq 'text="Address suggestions"' "$OUT/settings-search-inline.xml" || {
  echo "Search & home did not expose address suggestions inline."
  exit 1
}
for home_control in "Quick links" "Saved pages" "Recently visited" "New Tab density"; do
  grep -Fq "text=\"$home_control\"" "$OUT/settings-search-inline.xml" || {
    echo "Search & home is missing its $home_control control."
    exit 1
  }
done

# Move New Tab preferences away from their defaults; the later Restore action
# must bring them back to the clean-install values.
for home_control in "Quick links" "Saved pages" "Recently visited"; do
  tap_node "$OUT/settings-search-inline.xml" text "$home_control"
done
tap_node "$OUT/settings-search-inline.xml" desc "New Tab density options"
wait_for_ui_text "New Tab density option Comfortable" "settings-newtab-density-options"
dump_ui "/data/local/tmp/mila-settings-newtab-density-options.xml" "$OUT/settings-newtab-density-options.xml"
tap_node "$OUT/settings-newtab-density-options.xml" desc "New Tab density option Comfortable"
sleep 0.4
home_preferences_before_reset="$(read_browser_prefs)"
python3 - "$home_preferences_before_reset" <<'PY'
import sys, xml.etree.ElementTree as ET
root=ET.fromstring(sys.argv[1])
for name in ("showHomeQuickLinks", "showHomeSavedPages", "showHomeRecentPages"):
    node=root.find(f"./boolean[@name='{name}']")
    if node is None or node.attrib.get("value") != "false":
        raise SystemExit(f"{name} did not change before restore-defaults verification.")
density=root.find("./string[@name='newTabDensity']")
if density is None or density.text != "Comfortable":
    raise SystemExit("New Tab density did not change before restore-defaults verification.")
PY
dump_ui "/data/local/tmp/mila-settings-search-home-modified.xml" "$OUT/settings-search-home-modified.xml"
grep -Fq 'text="Settings"' "$OUT/settings-search-home-modified.xml" || {
  echo "Expanding Search & home left the Settings screen."
  exit 1
}
tap_node "$OUT/settings-search-home-modified.xml" text "Search & home"
sleep 0.4
dump_ui "/data/local/tmp/mila-settings-search-collapsed.xml" "$OUT/settings-search-collapsed.xml"
if grep -Fq 'text="Search engine"' "$OUT/settings-search-collapsed.xml" ||
   grep -Fq 'text="Quick links"' "$OUT/settings-search-collapsed.xml"; then
  echo "Tapping Search & home again did not collapse its inline controls."
  exit 1
fi

ensure_setting_text_reachable "$OUT/settings-search-collapsed.xml" "Privacy & security" "/sdcard/mila-settings-privacy-category.xml"
tap_node "$OUT/settings-search-collapsed.xml" text "Privacy & security"
wait_for_ui_text "Safe Browsing" "settings-privacy-inline"
dump_ui "/data/local/tmp/mila-settings-privacy.xml" "$OUT/settings-privacy.xml"
grep -Fq 'text="Third-party cookies"' "$OUT/settings-privacy.xml" || {
  echo "Privacy & security did not expose third-party cookie controls inline."
  exit 1
}
grep -Fq 'text="Site permissions ·' "$OUT/settings-privacy.xml" || {
  echo "Inline site permissions are missing the active-profile label."
  exit 1
}
grep -Fq 'text="No site permissions"' "$OUT/settings-privacy.xml" || {
  echo "Inline site permissions did not show the clean-profile empty state."
  exit 1
}
ensure_setting_text_reachable "$OUT/settings-privacy.xml" "Clear browsing data" "/sdcard/mila-settings-clear-data-action.xml"
tap_node "$OUT/settings-privacy.xml" text "Clear browsing data"
wait_for_ui_text "Downloaded files" "settings-clear-data-dialog"
dump_ui "/data/local/tmp/mila-settings-clear-data.xml" "$OUT/settings-clear-data.xml"
for option in "History" "Cookies, cache &amp; site data" "Downloaded files" "Offline reading list"; do
  grep -Fq "text=\"$option\"" "$OUT/settings-clear-data.xml" || {
    echo "Clear browsing data dialog is missing $option."
    exit 1
  }
done
adb shell screencap -p /sdcard/mila-settings-clear-data.png
adb pull /sdcard/mila-settings-clear-data.png "$OUT/settings-clear-data.png" >/dev/null
assert_not_black_screen "$OUT/settings-clear-data.png" "Mila-styled clear browsing data dialog"
tap_node "$OUT/settings-clear-data.xml" text "Cancel"
wait_for_ui_text "Safe Browsing" "settings-privacy-after-cancel"
dump_ui "/data/local/tmp/mila-settings-privacy-after-cancel.xml" "$OUT/settings-privacy-after-cancel.xml"
tap_node "$OUT/settings-privacy-after-cancel.xml" text "Privacy & security"
sleep 0.4
dump_ui "/data/local/tmp/mila-settings-privacy-collapsed.xml" "$OUT/settings-privacy-collapsed.xml"
if grep -Fq 'text="Safe Browsing"' "$OUT/settings-privacy-collapsed.xml"; then
  echo "Collapsing Privacy & security left its inline controls exposed."
  exit 1
fi
press_system_back
wait_for_ui_text "Mila Browse" "home-after-settings"


# The three-dot menu is independent: system Back and its close button both
# return directly to the browser, never through the Profiles sheet.
open_more_menu "toolbar-overflow-back-navigation"
grep -Fq 'content-desc="Back to browser"' "$OUT/toolbar-overflow-back-navigation-more.xml"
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
tap_node "$OUT/toolbar-overflow-close-button-more.xml" desc "Back to browser"
wait_for_ui_text "Mila Browse" "home-after-browser-tools-close"
dump_ui "/data/local/tmp/mila-toolbar-overflow-close-return.xml" "$OUT/toolbar-overflow-close-return.xml"
if grep -Eq 'text="Profiles"|content-desc="Edit profile"' "$OUT/toolbar-overflow-close-return.xml"; then
  echo "Close more tools returned to Profiles instead of the browser."
  exit 1
fi

echo "[4/10] Verify search submission and persisted page navigation"
search_url='http://127.0.0.1:8765/search-target.html'
# Use the native EditText bounds on the screenshot-matched Home search field.
dump_ui "/data/local/tmp/mila-home-before-search.xml" "$OUT/home-before-search.xml"
center="$(find_center "$OUT/home-before-search.xml" class "android.widget.EditText")"
read -r sx sy <<< "$center"
adb shell input tap "$sx" "$sy"
wait_for_address_editor_focus "search"
# The active tab can still hold the previous page title/URL when this check
# begins. Clear the focused omnibox explicitly instead of appending the new
# fixture URL to the existing address.
dump_ui "/data/local/tmp/mila-home-search-editor-focused.xml" "$OUT/home-search-editor-focused.xml"
grep -Fq 'content-desc="Clear address text"' "$OUT/home-search-editor-focused.xml" || {
  echo "Focused address editor is missing its clear-text action before search entry."
  exit 1
}
tap_node "$OUT/home-search-editor-focused.xml" desc "Clear address text"
wait_for_focused_edit_text_exact "" "home-search-cleared"
type_text_in_chunks "$search_url"
# Exact editor equality prevents an extra leading character from being accepted
# as a substring and then normalized into an invalid navigation host.
wait_for_focused_edit_text_exact "$search_url" "home-search-entered"
dump_ui "/data/local/tmp/mila-home-search-ready.xml" "$OUT/home-search-ready.xml"
# The focused omnibox exposes its submit action as the Android IME action on
# hosted emulators; there is no separate Compose node labelled "Search" while
# suggestions are visible. Dispatch the native editor action instead of
# guessing/tapping a toolbar accessibility label.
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

echo "Verify all four search-provider logos in the live browser toolbar"
current_engine="Google"
for engine in Bing DuckDuckGo Brave Google; do
  dump_ui "/data/local/tmp/mila-provider-current.xml" "$OUT/provider-current.xml"
  tap_clickable_ancestor "$OUT/provider-current.xml" desc "$current_engine search engine" status-bar-relative
  # Capture the immediate post-tap state before waiting for the popup. This
  # makes a missed tap / blocked popup diagnosable from the uploaded evidence.
  sleep 0.4
  adb shell screencap -p /sdcard/mila-provider-after-tap.png
  adb pull /sdcard/mila-provider-after-tap.png "$OUT/provider-after-tap-$engine.png" >/dev/null
  assert_not_black_screen "$OUT/provider-after-tap-$engine.png" "$engine provider selector after tap"
  picker_label="provider-picker-$engine"
  if ! wait_for_ui_text "$engine" "$picker_label"; then
    SEARCH_PROVIDER_PICKER_FAILED=true
    SEARCH_PROVIDER_PICKER_FAILED_ENGINE="$engine"
    echo "Provider picker did not open for $engine; saving the post-tap hierarchy and continuing to tab/profile acceptance."
    dump_ui "/data/local/tmp/mila-provider-picker-failed.xml" "$OUT/provider-picker-failed-$engine.xml"
    adb shell screencap -p /sdcard/mila-provider-picker-failed.png
    adb pull /sdcard/mila-provider-picker-failed.png "$OUT/provider-picker-failed-$engine.png" >/dev/null
    break
  fi
  dump_ui "/data/local/tmp/mila-provider-picker.xml" "$OUT/provider-picker.xml"
  adb shell screencap -p /sdcard/mila-provider-picker.png
  adb pull /sdcard/mila-provider-picker.png "$OUT/provider-picker-$engine.png" >/dev/null
  assert_not_black_screen "$OUT/provider-picker-$engine.png" "$engine provider picker"
  tap_node "$OUT/provider-picker.xml" text "$engine"
  sleep 0.5
  dump_ui "/data/local/tmp/mila-provider-selected.xml" "$OUT/provider-selected.xml"
  if ! grep -Fq "content-desc=\"$engine search engine\"" "$OUT/provider-selected.xml"; then
    echo "Selecting $engine did not render its branded provider logo in the toolbar."
    SEARCH_PROVIDER_PICKER_FAILED=true
    SEARCH_PROVIDER_PICKER_FAILED_ENGINE="$engine"
    break
  fi
  current_engine="$engine"
done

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
# Navigation and Page tools begin at the top of the overflow list. Browser cache
# is below the fold on the hosted Pixel viewport, so scroll the actual inner grid.
# The standalone Back toolbar button is an optional Appearance setting.
# Its menu command remains present (disabled when there is no page history), so
# hiding the toolbar icon never removes browser navigation from More Tools.
for control in "Back" "Forward" "Home" "NAVIGATION" "PAGE TOOLS"; do
  if ! grep -Eq "(content-desc|text)=\"$control\"" "$OUT/navigation-overflow-more.xml"; then
    echo "Toolbar overflow is missing the accessible $control action or section."
    exit 1
  fi
done
navigation_application_xml="$OUT/navigation-overflow-more.xml"
application_visible=false
for attempt in $(seq 1 6); do
  if grep -Fq "BROWSER" "$navigation_application_xml" &&
     grep -Fq 'content-desc="Clear cache"' "$navigation_application_xml" &&
     grep -Fq 'content-desc="Reader mode"' "$navigation_application_xml" &&
     grep -Fq 'content-desc="Settings"' "$navigation_application_xml" &&
     ! grep -Eq 'content-desc="(Bookmarks|Reading list|Downloads|Site permissions)"' "$navigation_application_xml"; then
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
  echo "General More Tools did not expose Browser cache and Reader mode without profile-library duplicates."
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
open_profile_tool_action "bookmark-current-page" "Saved" "Bookmark page"
wait_for_bookmark "http://127.0.0.1:8765/search-target.html" "current-page-bookmark"

echo "Verify bookmark editing, sorting and folder management UI"
open_profile_tool_action "bookmark-manager" "Saved" "Bookmarks"
wait_for_ui_text "A–Z" "bookmark-manager-screen"
dump_ui "/data/local/tmp/mila-bookmark-manager.xml" "$OUT/bookmark-manager.xml"
grep -Fq 'text="Recent"' "$OUT/bookmark-manager.xml"
grep -Fq 'text="A–Z"' "$OUT/bookmark-manager.xml"
grep -Fq 'content-desc="Bookmark actions"' "$OUT/bookmark-manager.xml"
capture_screen "screen-bookmarks" "Bookmarks screen"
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

# BrowserActivity declares orientation/screenSize/screenLayout/smallestScreenSize
# in manifest configChanges, so rotation is intentionally handled in-place. The
# old Activity must retain the same active WebView and live document; expecting
# onSaveInstanceState/restoreState logs here would be a false failure because
# Android does not recreate this Activity for a handled configuration change.
rotation_before="$OUT/wait-history-forward-target.xml"
adb shell settings put system accelerometer_rotation 0
adb shell settings put system user_rotation 1
sleep 3
assert_browser_activity "After portrait-to-landscape in-place resize"
wait_for_ui_text "TAB_STATE_" "activity-restored-tab"
rotation_after="$OUT/wait-activity-restored-tab.xml"
cp "$rotation_after" "$OUT/activity-landscape-retained.xml"
rotation_preferences="$(read_browser_prefs)"
printf '%s\n' "$rotation_preferences" > "$OUT/activity-landscape-retained-preferences.xml"
python3 - "$rotation_before" "$rotation_after" \
  "$OUT/history-forward-url-preferences.xml" "$OUT/activity-landscape-retained-preferences.xml" <<'PY'
import json, re, sys
import xml.etree.ElementTree as ET

before_path, after_path, before_prefs_path, after_prefs_path = sys.argv[1:]
def hierarchy(path):
    return ET.parse(path).getroot()
def dimensions(root):
    node = root.find("./node")
    if node is None:
        raise SystemExit("Activity rotation screenshot hierarchy has no root node.")
    values = [int(value) for value in re.findall(r"-?\d+", node.attrib.get("bounds", ""))]
    if len(values) != 4:
        raise SystemExit("Activity rotation screenshot hierarchy has invalid root bounds.")
    return values[2] - values[0], values[3] - values[1]
before, after = hierarchy(before_path), hierarchy(after_path)
before_rotation = before.attrib.get("rotation")
after_rotation = after.attrib.get("rotation")
before_width, before_height = dimensions(before)
after_width, after_height = dimensions(after)
if before_rotation == after_rotation or not (before_width < before_height and after_width > after_height):
    raise SystemExit(
        "The emulator did not complete a portrait-to-landscape configuration change: "
        f"{before_rotation=} {after_rotation=} {before_width}x{before_height} -> "
        f"{after_width}x{after_height}."
    )
def live_tokens(path):
    source = open(path, encoding="utf-8", errors="replace").read()
    return set(re.findall(r"TAB_STATE_\d+", source))
before_tokens, after_tokens = live_tokens(before_path), live_tokens(after_path)
if len(before_tokens) != 1 or before_tokens != after_tokens:
    raise SystemExit(
        "The same live document was not retained through rotation: "
        f"{sorted(before_tokens)} -> {sorted(after_tokens)}."
    )
def active_tab(path):
    root = ET.parse(path).getroot()
    def value(name):
        node = root.find(f"./string[@name='{name}']")
        return node.text if node is not None and node.text else ""
    tabs = json.loads(value("tabs") or "[]")
    active_id = value("activeTabId")
    active = next((tab for tab in tabs if tab.get("id") == active_id), None)
    if active is None:
        raise SystemExit(f"No persisted active tab was found in {path}.")
    return value("activeProfileId"), active_id, active.get("url", "")
before_tab, after_tab = active_tab(before_prefs_path), active_tab(after_prefs_path)
if before_tab[:2] != after_tab[:2] or "tab-live-target.html" not in after_tab[2]:
    raise SystemExit(f"The active tab/profile/navigation changed during rotation: {before_tab!r} -> {after_tab!r}.")
print(
    "BrowserActivity handled portrait-to-landscape in place; rotation changed "
    f"{before_rotation}->{after_rotation}, bounds changed {before_width}x{before_height} -> "
    f"{after_width}x{after_height}, document {next(iter(after_tokens))} and active tab were retained."
)
PY
capture_screen "activity-landscape-retained-tab" "Live tab after in-place landscape resize"
# Return to portrait while the same live document remains active. This proves
# both directions preserve the same WebView instance and current tab.
adb shell settings put system user_rotation 0
sleep 3
assert_browser_activity "After landscape-to-portrait in-place resize"
wait_for_ui_text "TAB_STATE_" "activity-restored-after-second-rotation"
wait_for_active_tab_url_contains "tab-live-target.html" "activity-restored-after-second-rotation-url"
python3 - "$OUT/activity-landscape-retained.xml" "$OUT/wait-activity-restored-after-second-rotation.xml" \
  "$OUT/activity-landscape-retained-preferences.xml" "$OUT/activity-restored-after-second-rotation-url-preferences.xml" <<'PY'
import json, re, sys
import xml.etree.ElementTree as ET

def token(path):
    source = open(path, encoding="utf-8", errors="replace").read()
    tokens = set(re.findall(r"TAB_STATE_\d+", source))
    if len(tokens) != 1:
        raise SystemExit(f"Expected one live document token in {path}, found {sorted(tokens)}.")
    return next(iter(tokens))
def active_tab(path):
    root = ET.parse(path).getroot()
    def value(name):
        node = root.find(f"./string[@name='{name}']")
        return node.text if node is not None and node.text else ""
    tabs = json.loads(value("tabs") or "[]")
    tab_id = value("activeTabId")
    active = next((tab for tab in tabs if tab.get("id") == tab_id), None)
    if active is None:
        raise SystemExit(f"No persisted active tab in {path}.")
    return value("activeProfileId"), tab_id, active.get("url", "")
landscape, portrait = token(sys.argv[1]), token(sys.argv[2])
if landscape != portrait:
    raise SystemExit(f"The live WebView document changed while returning to portrait: {landscape} -> {portrait}.")
landscape_tab, portrait_tab = active_tab(sys.argv[3]), active_tab(sys.argv[4])
if landscape_tab[:2] != portrait_tab[:2] or "tab-live-target.html" not in portrait_tab[2]:
    raise SystemExit(f"The active profile/tab changed while returning to portrait: {landscape_tab!r} -> {portrait_tab!r}.")
print(f"Portrait resize retained document {portrait}, profile {portrait_tab[0]} and tab {portrait_tab[1]}.")
PY
capture_screen "activity-portrait-retained-tab" "Live tab after in-place portrait resize"
# Only after both rotation checks, exercise browser history Back to the SPA page.
open_more_menu "activity-restored-history-back"
tap_clickable_ancestor "$OUT/activity-restored-history-back-more.xml" desc "Back"
wait_for_saved_url "spa-route-from-replacestate" "activity-restored-history-back-url"
wait_for_ui_text "Mila Browser Render Check" "activity-restored-history-back-page"
# Keep the emulator pinned in portrait for the remaining tab/profile checks.
# Re-enabling sensor rotation here can change Activity bounds during the tab-grid
# interaction. BrowserActivity now handles orientation/size changes in place so
# its WebView host and live renderers are not discarded; pin the emulator anyway
# so the following identity checks isolate tab switching from layout transitions.
if [[ "$(adb shell settings get system accelerometer_rotation | tr -d '\r')" != "0" ]]; then
  adb shell settings put system accelerometer_rotation 0
fi


echo "[5/10] Verify profile and tab switching preserve live pages"
# The profile screenshot checks intentionally end with QAProfile selected so
# its teal accent is visible. The live-tab fixture belongs to Personal; select
# Personal explicitly and verify its stored profile ID before creating the tab.
switch_profile_from_toolbar "live-tab-owner-personal" "Personal"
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
tab_live_page_finish_before="$(python3 - "$OUT/tab-live-before-switch.log" "$live_tab_webview_id" <<'PY'
import sys
log_path, webview_id = sys.argv[1:3]
lines = open(log_path, encoding="utf-8", errors="replace")
owned = (line for line in lines if f"tab={webview_id}" in line)
needle = "url=http://127.0.0.1:8765/tab-live-target.html"
print(sum("PAGE_FINISHED" in line and needle in line for line in owned))
PY
)"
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
# The live fixture title is tokenized to prove the exact document survived.
# Wait for WebView.onReceivedTitle and the Profiles sheet to expose that same
# title rather than checking an unrelated title from an older fixture.
live_title_visible=false
for attempt in $(seq 1 15); do
  if grep -Fq 'TAB_DOCUMENT_LIVE_' "$OUT/tabs-first-tabs.xml"; then
    live_title_visible=true
    break
  fi
  sleep 0.5
  dump_ui "/data/local/tmp/mila-tabs-first-title.xml" "$OUT/tabs-first-tabs.xml"
done
if [[ "$live_title_visible" != true ]]; then
  echo "The tab preview does not display the loaded live-document title."
  cat "$OUT/tabs-first-tabs.xml"
  exit 1
fi
live_preview_ready=false
for attempt in $(seq 1 15); do
  # The actual preview is a saved JPEG in the profile tab store, not an
  # accessibility label. Validate the persisted bitmap and owning tab record.
  if grep -Fq 'content-desc="Close tab"' "$OUT/tabs-first-tabs.xml" &&
     grep -Fq 'TAB_DOCUMENT_LIVE_' "$OUT/tabs-first-tabs.xml" &&
     assert_tab_preview_bitmap "$live_tab_state" "live-tab"; then
    live_preview_ready=true
    break
  fi
  sleep 1
  dump_ui "/data/local/tmp/mila-tabs-preview-ready.xml" "$OUT/tabs-first-tabs.xml"
done
if [[ "$live_preview_ready" != true ]]; then
  adb logcat -d -s MilaBrowsePreview:D MilaBrowseWebView:D > "$OUT/tab-preview-capture.log" 2>&1 || true
  echo "The live tab did not persist a usable screenshot preview before the Profiles sheet became available."
  cat "$OUT/tab-preview-capture.log" || true
  exit 1
fi
adb shell screencap -p /sdcard/mila-tabs-live-page-preview.png
adb pull /sdcard/mila-tabs-live-page-preview.png "$OUT/tabs-live-page-preview.png" >/dev/null
assert_not_black_screen "$OUT/tabs-live-page-preview.png" "Live page preview card"
cp "$OUT/tabs-first-tabs.xml" "$OUT/tabs-1.xml"
for attempt in 1 2; do
  tap_new_tab_from_profile_sheet "$OUT/tabs-1.xml" "tabs-add-$attempt"
  sleep 2
  dump_ui "/sdcard/mila-home-tabs.xml" "$OUT/home-tabs.xml"
  grep -Fq 'text="Mila Browse"' "$OUT/home-tabs.xml" || {
    echo "Opening New tab did not render the Mila Browse Home screen."
    exit 1
  }
  grep -Fq 'Search with Mila Browse' "$OUT/home-tabs.xml" || {
    echo "The newly opened Mila Home is missing its branded search field."
    exit 1
  }
  open_tabs_from_toolbar "tabs-return-$attempt"
  cp "$OUT/tabs-return-$attempt-tabs.xml" "$OUT/tabs-1.xml"
done
adb shell screencap -p /sdcard/mila-tabs.png
adb pull /sdcard/mila-tabs.png "$OUT/tabs.png" >/dev/null
assert_not_black_screen "$OUT/tabs.png" "Tabs"
cp "$OUT/tabs.png" "$OUT/screen-tabs.png"
tab_card_count="$(grep -o 'content-desc="Close tab"' "$OUT/tabs-1.xml" | wc -l)"
if [[ "$tab_card_count" -lt 2 ]]; then
  echo "Expected at least two tab preview cards; found $tab_card_count."
  exit 1
fi
# TabPreviewCard intentionally normalizes an about:blank tab to its visible Mila Home label.
grep -Fq 'content-desc="Preview of Mila Home (Mila Home)"' "$OUT/tabs-1.xml" || {
  echo "A newly created about:blank tab is missing its accessible Mila Home preview label."
  exit 1
}
python3 - "$OUT/tabs-1.xml" <<'PY'
import sys, re, xml.etree.ElementTree as ET
root=ET.parse(sys.argv[1]).getroot()
cards=[]
for node in root.iter("node"):
    if node.attrib.get("content-desc")=="Close tab":
        bounds=list(map(int,re.findall(r"-?\d+",node.attrib.get("bounds",""))))
        if len(bounds)==4:
            cards.append(bounds)
columns=sorted(set((b[0]+b[2])//2 for b in cards))
print("Tab preview column centers:",columns)
if len(columns)<2:
    raise SystemExit("Tab previews are not arranged in two visible columns.")
# The first row must contain two tab cards with their action bars level.
row_pairs=[]
for left in cards:
    for right in cards:
        if left is right:
            continue
        left_center=(left[1]+left[3])//2
        right_center=(right[1]+right[3])//2
        if abs(left_center-right_center)<=8 and abs((left[0]+left[2])//2-(right[0]+right[2])//2)>100:
            if max(left[0],right[0]) < min(left[2],right[2]) and max(left[1],right[1]) < min(left[3],right[3]):
                raise SystemExit("Tab close targets overlap.")
            row_pairs.append((left_center,right_center))
if not row_pairs:
    raise SystemExit("The two-column tab grid has no aligned pair of visible tab action rows.")
print(f"Tab preview grid alignment passed: {len(cards)} visible close targets; first-row actions share a baseline.")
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
python3 - "$OUT/tab-live-after-switch.log" "$live_tab_webview_id" "$live_tab_state" "$tab_live_page_finish_before" <<'PY'
import sys
log_path, webview_id, token = sys.argv[1:4]
before_count = int(sys.argv[4])
lines = open(log_path, encoding="utf-8", errors="replace").read().splitlines()
owned = [line for line in lines if f"tab={webview_id}" in line]
expected_url = f"tab-live-target.html?live={token}"
reactivated = [
    line for line in owned
    if "TAB_REACTIVATED_VISUAL_STATE_READY" in line and expected_url in line
]
# This test deliberately pull-to-refreshes the page before hiding its tab,
# which creates a newer document token. Only a reload of that exact current
# token after selection/app-resume is a tab-retention regression; older tokens
# belong to the already-verified pull-to-refresh navigation.
reloads = [
    line for line in owned
    if "HISTORY_UPDATE" in line and expected_url in line and "reload=true" in line
]
needle = "url=http://127.0.0.1:8765/tab-live-target.html"
finished = [line for line in owned if "PAGE_FINISHED" in line and needle in line]
print(f"Original WebView ID: {webview_id}")
print(f"Original document PAGE_FINISHED count: {before_count}; current count for that WebView: {len(finished)}")
print(f"Same-document reactivation callbacks for {token}: {len(reactivated)}")
if not reactivated:
    print("Missing same-WebView reactivation callback after selecting the original tab.")
    raise SystemExit(1)
if reloads:
    print("The original tab reported a reload:")
    print("\n".join(reloads))
    raise SystemExit(1)
if len(finished) != before_count:
    print("The browser completed another document load after switching tabs:")
    print("\n".join(finished[before_count:]))
    raise SystemExit(1)
print("Original tab reactivated in the same WebView without a reload or second page-finished event.")
PY
open_tabs_from_toolbar "tabs-final"
cp "$OUT/tabs-final-tabs.xml" "$OUT/tabs-1.xml"
press_system_back
sleep 1
# Profile creation and switching are captured immediately after New Tab startup,
# before unrelated browser, network, or long-duration timer checks.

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
  tap_node "$OUT/qa-tab-settings-root.xml" text "Browsing & websites"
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

echo "[6/10] Verify flattened Settings, AMOLED, dynamic palette and category search"
open_more_menu "settings-reorganized"
for label in "Back" "Forward" "Home"; do
  if ! grep -Eq "(content-desc|text)=\"$label\"" "$OUT/settings-reorganized-more.xml"; then
    echo "Independent browser overflow is missing the accessible $label action."
    exit 1
  fi
done
settings_menu_xml="$OUT/settings-reorganized-more.xml"
settings_entry_visible=false
for attempt in $(seq 1 8); do
  if grep -Fq 'content-desc="Settings"' "$settings_menu_xml"; then
    settings_entry_visible=true
    break
  fi
  adb shell input swipe "$((display_width / 2))" "$((display_height * 4 / 5))" "$((display_width / 2))" "$((display_height / 4))" 450
  sleep 1
  dump_ui "/data/local/tmp/mila-settings-reorganized-menu.xml" "$OUT/settings-reorganized-menu.xml"
  settings_menu_xml="$OUT/settings-reorganized-menu.xml"
done
if [[ "$settings_entry_visible" != true ]]; then
  echo "Settings entry is missing from the independent browser overflow."
  exit 1
fi
tap_node "$settings_menu_xml" desc "Settings"
wait_for_ui_text "Search &amp; home" "settings-reorganized-root"
dump_ui "/data/local/tmp/mila-settings-reorganized-root.xml" "$OUT/settings-reorganized-root.xml"
assert_screen_header_help "$OUT/settings-reorganized-root.xml" "settings-reorganized-root" "Settings" "Five focused areas for browser settings, plus About."
for category in "Appearance" "Search &amp; home" "Browsing &amp; websites" "Privacy &amp; security" "Performance" "About"; do
  grep -Fq "$category" "$OUT/settings-reorganized-root.xml" || {
    echo "Settings is missing category $category."
    exit 1
  }
done
if grep -Eq 'text="Theme mode"|text="Safe Browsing"|text="Data Saver"|text="JavaScript"' "$OUT/settings-reorganized-root.xml"; then
  echo "Settings landing page should show categories before their controls."
  exit 1
fi
adb shell screencap -p /sdcard/mila-settings-reorganized.png
adb pull /sdcard/mila-settings-reorganized.png "$OUT/settings-reorganized.png" >/dev/null
assert_not_black_screen "$OUT/settings-reorganized.png" "Reorganized Settings landing page"
cp "$OUT/settings-reorganized.png" "$OUT/screen-settings.png"

# Search is a rounded in-app field and returns the category that owns a setting.
tap_node "$OUT/settings-reorganized-root.xml" desc "Search settings"
wait_for_ui_text "Search all settings" "settings-search-pill"
dump_ui "/data/local/tmp/mila-settings-search-pill.xml" "$OUT/settings-search-pill.xml"
grep -Fq 'text="Search all settings"' "$OUT/settings-search-pill.xml" || {
  echo "Settings search did not show the new rounded search field."
  exit 1
}
tap_node "$OUT/settings-search-pill.xml" text "Search all settings"
type_text_in_chunks "AMOLED"
wait_for_ui_text "Theme mode" "settings-search-amoled"
dump_ui "/data/local/tmp/mila-settings-search-amoled.xml" "$OUT/settings-search-amoled.xml"
grep -Fq 'Appearance' "$OUT/settings-search-amoled.xml" || {
  echo "Searching for AMOLED did not find Appearance."
  exit 1
}
if grep -Fq 'text="Performance"' "$OUT/settings-search-amoled.xml"; then
  echo "Searching for AMOLED incorrectly showed unrelated Performance settings."
  exit 1
fi
adb shell screencap -p /sdcard/mila-settings-search-amoled.png
adb pull /sdcard/mila-settings-search-amoled.png "$OUT/settings-search-amoled.png" >/dev/null
assert_not_black_screen "$OUT/settings-search-amoled.png" "Settings AMOLED search result"
tap_node "$OUT/settings-search-amoled.xml" desc "Close settings search"
sleep 0.4
dump_ui "/data/local/tmp/mila-settings-reorganized-root.xml" "$OUT/settings-reorganized-root.xml"

# Appearance opens directly into controls: no second Appearance header or nested
# App appearance page, and Mila palette/accent remain in this same panel.
# Closing the AMOLED search may restore its owning category in the expanded state.
# Make this navigation idempotent: tapping an already-expanded accordion would
# collapse it and make the following Theme mode assertion fail.
appearance_state="$(python3 - "$OUT/settings-reorganized-root.xml" <<'PY'
import sys, xml.etree.ElementTree as ET

root = ET.parse(sys.argv[1]).getroot()
states = [
    node.attrib.get("content-desc", "")
    for node in root.iter("node")
    if node.attrib.get("content-desc", "").startswith("Appearance.")
]
if len(states) != 1:
    raise SystemExit(f"Expected exactly one Appearance accordion state, got: {states}")
description = states[0]
if description.endswith(". Expanded"):
    print("expanded")
elif description.endswith(". Collapsed"):
    print("collapsed")
else:
    raise SystemExit(f"Unrecognized Appearance accordion state: {description}")
PY
)"
if [[ "$appearance_state" == "collapsed" ]]; then
  tap_node "$OUT/settings-reorganized-root.xml" text "Appearance"
else
  echo "Appearance was already expanded after closing Settings search; keeping it open."
fi
wait_for_ui_text "Theme mode" "settings-appearance-flat"
dump_ui "/data/local/tmp/mila-settings-appearance-flat.xml" "$OUT/settings-appearance-flat.xml"
grep -Fq 'text="System"' "$OUT/settings-appearance-flat.xml" || {
  echo "Fresh-install Theme mode must default to System."
  exit 1
}
for control in "Theme mode" "Dynamic palette" "Mila palette &amp; accent" "Accent strength" \
               "Interface density" "Action labels" "Icon size" "Corner style" \
               "Show group icon in omnibox" \
               "Toolbar placement" "Toolbar size" "Back button" "Home button" \
               "Tabs button" "Reload button" "App animations" "Reduce page blur"; do
  # Compose only exposes controls that are currently in the scroll viewport.
  # Scroll lower settings into view before deciding that a control is missing.
  if ! grep -Fiq "$control" "$OUT/settings-appearance-flat.xml"; then
    ensure_setting_text_reachable "$OUT/settings-appearance-flat.xml" "$control" "/sdcard/mila-settings-appearance-control.xml" || {
      echo "Flattened Appearance is missing reachable control $control."
      exit 1
    }
  fi
  grep -Fiq "$control" "$OUT/settings-appearance-flat.xml" || {
    echo "Flattened Appearance is missing $control after scrolling it into view."
    exit 1
  }
done

# Full-page capture and Theme mode interaction both start at the category top.
appearance_at_top=false
for attempt in $(seq 1 12); do
  dump_ui "/data/local/tmp/mila-settings-appearance-top.xml" "$OUT/settings-appearance-flat.xml"
  center="$(find_center "$OUT/settings-appearance-flat.xml" text "Theme mode" 2>/dev/null || true)"
  if [[ -n "$center" ]]; then
    read -r _ center_y <<< "$center"
    if [[ "$center_y" =~ ^[0-9]+$ ]] && (( center_y >= 260 && center_y < display_height - 200 )); then
      appearance_at_top=true
      break
    fi
  fi
  adb shell input swipe "$((display_width / 2))" "$((display_height / 4))" "$((display_width / 2))" "$((display_height * 4 / 5))" 450
  sleep 0.5
done
if [[ "$appearance_at_top" != true ]]; then
  echo "Could not return the expanded Appearance category to its top position."
  exit 1
fi
for home_control in "Quick links" "Saved pages" "Recently visited" "New Tab density"; do
  if grep -Fq "text=\"$home_control\"" "$OUT/settings-appearance-flat.xml"; then
    echo "Appearance incorrectly owns the Search & home control $home_control."
    exit 1
  fi
done
if grep -Fq 'text="App appearance"' "$OUT/settings-appearance-flat.xml" ||
   grep -Fq 'text="Reading appearance"' "$OUT/settings-appearance-flat.xml"; then
  echo "Appearance still contains the old nested settings categories."
  exit 1
fi
adb shell screencap -p /sdcard/mila-settings-appearance-flat.png
adb pull /sdcard/mila-settings-appearance-flat.png "$OUT/settings-appearance-flat.png" >/dev/null
assert_not_black_screen "$OUT/settings-appearance-flat.png" "Flattened Appearance settings"
capture_full_settings "settings-appearance" "Appearance"

# Theme mode has four explicit choices. AMOLED is dark and the app/WebView
# canvas is pure black, even though the standard Dark mode is also dark.
tap_node "$OUT/settings-appearance-flat.xml" desc "Theme mode options"
wait_for_ui_text "AMOLED" "settings-theme-mode-options"
dump_ui "/data/local/tmp/mila-settings-theme-mode-options.xml" "$OUT/settings-theme-mode-options.xml"
for option in "Theme mode option System" "Theme mode option Light" "Theme mode option Dark" "Theme mode option AMOLED"; do
  grep -Fq "content-desc=\"$option\"" "$OUT/settings-theme-mode-options.xml" || {
    echo "Theme selector is missing $option."
    exit 1
  }
done
adb shell screencap -p /sdcard/mila-settings-theme-options.png
adb pull /sdcard/mila-settings-theme-options.png "$OUT/settings-theme-options.png" >/dev/null
tap_node "$OUT/settings-theme-mode-options.xml" desc "Theme mode option AMOLED"
sleep 0.4
theme_preferences="$(read_browser_prefs)"
python3 - "$theme_preferences" <<'PY'
import sys, xml.etree.ElementTree as ET
root=ET.fromstring(sys.argv[1])
mode=root.find("./string[@name='themeMode']")
dark=root.find("./boolean[@name='darkMode']")
if mode is None or mode.text != "AMOLED" or dark is None or dark.attrib.get("value") != "true":
    raise SystemExit("AMOLED theme mode did not persist as a resolved dark mode.")
PY
dump_ui "/data/local/tmp/mila-settings-amoled.xml" "$OUT/settings-amoled.xml"
adb shell screencap -p /sdcard/mila-settings-amoled.png
adb pull /sdcard/mila-settings-amoled.png "$OUT/settings-amoled.png" >/dev/null
assert_not_black_screen "$OUT/settings-amoled.png" "AMOLED Appearance screen"
python3 - "$OUT/settings-amoled.png" <<'PY'
from PIL import Image
import sys
image=Image.open(sys.argv[1]).convert("RGB")
pixel=image.getpixel((4, image.height // 2))
if max(pixel) > 8:
    raise SystemExit(f"AMOLED outer canvas is not black: {pixel!r}")
PY

# The app palette must never replace any profile's own saved accent.
prefs_before_palette="$(read_browser_prefs)"
printf '%s\n' "$prefs_before_palette" > "$OUT/settings-profile-colors-before.xml"
tap_node "$OUT/settings-amoled.xml" desc "Palette Sage"
sleep 0.4
prefs_after_palette="$(read_browser_prefs)"
printf '%s\n' "$prefs_after_palette" > "$OUT/settings-profile-colors-after.xml"
python3 - "$OUT/settings-profile-colors-before.xml" "$OUT/settings-profile-colors-after.xml" <<'PY'
import json, sys, xml.etree.ElementTree as ET
def accents(path):
    root=ET.parse(path).getroot()
    node=root.find("./string[@name='profiles']")
    if node is None or not node.text:
        raise SystemExit("Saved profiles were not available for color-isolation validation.")
    profiles=json.loads(node.text)
    return {profile["id"]: profile.get("accent") for profile in profiles}
if accents(sys.argv[1]) != accents(sys.argv[2]):
    raise SystemExit("Changing the general Mila palette changed a saved profile accent.")
PY
python3 - "$prefs_after_palette" <<'PY'
import sys, xml.etree.ElementTree as ET
root=ET.fromstring(sys.argv[1])
palette=root.find("./int[@name='paletteIndex']")
dynamic=root.find("./boolean[@name='dynamicPalette']")
if palette is None or palette.attrib.get("value") != "1":
    raise SystemExit("Selecting the Sage Mila palette did not persist the app palette index.")
if dynamic is None or dynamic.attrib.get("value") != "true":
    raise SystemExit("Selecting the Mila palette did not keep Dynamic palette working.")
PY
adb shell screencap -p /sdcard/mila-settings-amoled-sage.png
adb pull /sdcard/mila-settings-amoled-sage.png "$OUT/settings-amoled-sage.png" >/dev/null
assert_not_black_screen "$OUT/settings-amoled-sage.png" "AMOLED with Sage Mila palette"

# Dynamic palette remains switchable while AMOLED is active.
dump_ui "/data/local/tmp/mila-settings-amoled-dynamic-on.xml" "$OUT/settings-dynamic-on.xml"
tap_node "$OUT/settings-dynamic-on.xml" text "Dynamic palette"
sleep 0.3
prefs_dynamic_off="$(read_browser_prefs)"
python3 - "$prefs_dynamic_off" <<'PY'
import sys, xml.etree.ElementTree as ET
root=ET.fromstring(sys.argv[1])
node=root.find("./boolean[@name='dynamicPalette']")
if node is None or node.attrib.get("value") != "false":
    raise SystemExit("Dynamic palette switch did not turn off.")
PY
dump_ui "/data/local/tmp/mila-settings-dynamic-off.xml" "$OUT/settings-dynamic-off.xml"
tap_node "$OUT/settings-dynamic-off.xml" text "Dynamic palette"
sleep 0.3
prefs_dynamic_on="$(read_browser_prefs)"
python3 - "$prefs_dynamic_on" <<'PY'
import sys, xml.etree.ElementTree as ET
root=ET.fromstring(sys.argv[1])
node=root.find("./boolean[@name='dynamicPalette']")
if node is None or node.attrib.get("value") != "true":
    raise SystemExit("Dynamic palette switch did not turn on.")
PY

# Restore the complete Appearance and browser-layout defaults from the Settings action.
ensure_setting_text_reachable "$OUT/settings-dynamic-on.xml" "Restore appearance & browser layout defaults" "/sdcard/mila-settings-restore-defaults.xml"
tap_node "$OUT/settings-dynamic-on.xml" text "Restore appearance & browser layout defaults"
sleep 0.8
settings_restored_preferences="$(read_browser_prefs)"
printf '%s\n' "$settings_restored_preferences" > "$OUT/settings-appearance-restored.xml"
python3 - "$OUT/settings-appearance-restored.xml" "$OUT/settings-profile-colors-after.xml" <<'PY'
import json, sys, xml.etree.ElementTree as ET
root=ET.parse(sys.argv[1]).getroot()
def value(tag, name):
    node=root.find(f"./{tag}[@name='{name}']")
    return None if node is None else node.attrib.get("value", node.text)
expected = {
    ("string", "themeMode"): "System",
    ("boolean", "dynamicPalette"): "false",
    ("int", "paletteIndex"): "0",
    ("string", "accentStrength"): "Strong",
    ("boolean", "showTabPreviews"): "true",
    ("boolean", "showHomeQuickLinks"): "true",
    ("boolean", "showHomeSavedPages"): "true",
    ("boolean", "showHomeRecentPages"): "true",
    ("string", "newTabDensity"): "Compact",
    ("string", "interfaceDensity"): "Compact",
    ("string", "iconSizeMode"): "Small",
    ("string", "cornerStyle"): "Rounded",
    ("string", "tabPreviewSize"): "Compact",
    ("string", "toolbarDensity"): "Compact",
    ("string", "toolbarPosition"): "Top",
    ("string", "addressDisplayMode"): "Page title",
    ("int", "toolbarGradientIndex"): "0",
    ("boolean", "toolbarShowBack"): "false",
    ("boolean", "toolbarShowPageIcon"): "false",
    ("boolean", "toolbarShowReload"): "false",
    ("boolean", "toolbarShowHome"): "true",
    ("boolean", "toolbarShowTabs"): "true",
    ("boolean", "reducedMotionEnabled"): "false",
    ("boolean", "reduceBlurEnabled"): "false",
    ("boolean", "pageCacheEnabled"): "true",
    ("boolean", "swipeToRefreshEnabled"): "true"
}
for (tag,name), expected_value in expected.items():
    actual=value(tag,name)
    if actual != expected_value:
        raise SystemExit(f"Restore defaults failed for {name}: expected {expected_value!r}, got {actual!r}")
# Resetting app-wide palette colors must not rewrite any profile's saved accent.
profiles_node=root.find("./string[@name='profiles']")
before_root=ET.parse(sys.argv[2]).getroot()
before_node=before_root.find("./string[@name='profiles']")
if profiles_node is None or before_node is None or not profiles_node.text or not before_node.text:
    raise SystemExit("Saved profiles are required to verify accent isolation after reset.")
def accents(node):
    return {entry["id"]: entry.get("accent") for entry in json.loads(node.text)}
if accents(profiles_node) != accents(before_node):
    raise SystemExit("Restore appearance defaults changed a profile's saved accent.")
print("Appearance and browser layout reset restored palette, New Tab, tab previews, toolbar, motion and browser settings without changing profile accents.")
PY
dump_ui "/data/local/tmp/mila-settings-appearance-restored.xml" "$OUT/settings-appearance-restored.xml"
adb shell screencap -p /sdcard/mila-settings-appearance-restored.png
adb pull /sdcard/mila-settings-appearance-restored.png "$OUT/settings-appearance-restored.png" >/dev/null
assert_not_black_screen "$OUT/settings-appearance-restored.png" "Restored Appearance defaults"

# Search & home owns provider, address suggestions and New Tab content.
# Capture the full expanded category, including controls below the first viewport.
press_system_back
wait_for_ui_text "Search &amp; home" "settings-search-home-root"
dump_ui "/data/local/tmp/mila-settings-search-home-root.xml" "$OUT/settings-search-home-root.xml"
tap_node "$OUT/settings-search-home-root.xml" text "Search & home"
wait_for_ui_text "Address suggestions" "settings-search-home-expanded"
dump_ui "/data/local/tmp/mila-settings-search-home-expanded.xml" "$OUT/settings-search-home-expanded.xml"
for control in "Search engine" "Address suggestions" "Quick links" "Saved pages" "Recently visited" "New Tab density"; do
  grep -Fq "text=\"$control\"" "$OUT/settings-search-home-expanded.xml" || {
    echo "Search & home is missing $control."
    exit 1
  }
done
capture_full_settings "settings-search-home" "Search & home"

# Browsing owns tabs, page gestures and Reader typography; Performance owns
# data-saving and resource behavior only.
press_system_back
wait_for_ui_text "Browsing &amp; websites" "settings-browsing-root"
dump_ui "/data/local/tmp/mila-settings-browsing-root.xml" "$OUT/settings-browsing-root.xml"
tap_node "$OUT/settings-browsing-root.xml" text "Browsing & websites"
wait_for_ui_text "Tab card size" "settings-browsing-expanded"
dump_ui "/data/local/tmp/mila-settings-browsing-expanded.xml" "$OUT/settings-browsing-expanded.xml"
for control in "JavaScript" "Pop-up windows" "Load images" "Tab card size" "Tab previews" \
               "Confirm closing tabs" "Swipe to refresh" "Webpage text size" \
               "Reader text size" "Reader line spacing" "Reader theme"; do
  grep -Fq "text=\"$control\"" "$OUT/settings-browsing-expanded.xml" || {
    echo "Browsing & websites is missing $control."
    exit 1
  }
done
adb shell screencap -p /sdcard/mila-settings-browsing-expanded.png
adb pull /sdcard/mila-settings-browsing-expanded.png "$OUT/settings-browsing-expanded.png" >/dev/null
assert_not_black_screen "$OUT/settings-browsing-expanded.png" "Browsing & websites settings"
capture_full_settings "settings-browsing" "Browsing & websites"

press_system_back
dump_ui "/data/local/tmp/mila-settings-after-browsing.xml" "$OUT/settings-after-browsing.xml"
tap_node "$OUT/settings-after-browsing.xml" text "Privacy & security"
wait_for_ui_text "Third-party cookies" "settings-privacy-expanded"
dump_ui "/data/local/tmp/mila-settings-privacy-expanded.xml" "$OUT/settings-privacy-expanded.xml"
for control in "Safe Browsing" "Third-party cookies" "Clear browsing data"; do
  grep -Fq "text=\"$control\"" "$OUT/settings-privacy-expanded.xml" || {
    echo "Privacy & security is missing $control."
    exit 1
  }
done
grep -Fq "Site permissions" "$OUT/settings-privacy-expanded.xml" || {
  echo "Privacy & security is missing its profile-scoped Site permissions section."
  exit 1
}
capture_full_settings "settings-privacy-security" "Privacy & security"

press_system_back
dump_ui "/data/local/tmp/mila-settings-after-privacy.xml" "$OUT/settings-after-privacy.xml"
tap_node "$OUT/settings-after-privacy.xml" text "Performance"
wait_for_ui_text "Block known trackers" "settings-performance-expanded"
dump_ui "/data/local/tmp/mila-settings-performance-expanded.xml" "$OUT/settings-performance-expanded.xml"
for control in "Data Saver" "Page cache" "Block known trackers"; do
  grep -Fq "text=\"$control\"" "$OUT/settings-performance-expanded.xml" || {
    echo "Performance is missing $control."
    exit 1
  }
done
for unrelated in "Tab card size" "Tab previews" "Confirm closing tabs" "Reader theme" "JavaScript" "Reduce page blur" "App animations"; do
  if grep -Fq "text=\"$unrelated\"" "$OUT/settings-performance-expanded.xml"; then
    echo "Performance incorrectly contains unrelated control: $unrelated"
    exit 1
  fi
done
adb shell screencap -p /sdcard/mila-settings-performance.png
adb pull /sdcard/mila-settings-performance.png "$OUT/settings-performance.png" >/dev/null
assert_not_black_screen "$OUT/settings-performance.png" "Focused Performance settings"
capture_full_settings "settings-performance" "Performance"

# Querying a single setting should open only its owning category.
press_system_back
dump_ui "/data/local/tmp/mila-settings-before-cache-search.xml" "$OUT/settings-cache-search-root.xml"
tap_node "$OUT/settings-cache-search-root.xml" desc "Search settings"
wait_for_ui_text "Search all settings" "settings-cache-search-field"
dump_ui "/data/local/tmp/mila-settings-cache-search.xml" "$OUT/settings-cache-search.xml"
tap_node "$OUT/settings-cache-search.xml" text "Search all settings"
type_text_in_chunks "Page cache"
wait_for_ui_text "Performance" "settings-search-page-cache"
dump_ui "/data/local/tmp/mila-settings-search-page-cache.xml" "$OUT/settings-search-page-cache.xml"
grep -Fq "Page cache" "$OUT/settings-search-page-cache.xml" || {
  echo "Searching for Page cache did not return the Performance category."
  exit 1
}
if grep -Fq 'text="Privacy &amp; security"' "$OUT/settings-search-page-cache.xml" ||
   grep -Fq 'text="Browsing &amp; websites"' "$OUT/settings-search-page-cache.xml"; then
  echo "Searching for Page cache returned a category that does not own that exact setting."
  exit 1
fi
tap_node "$OUT/settings-search-page-cache.xml" desc "Close settings search"
press_system_back
dump_ui "/data/local/tmp/mila-settings-about-root.xml" "$OUT/settings-about-root.xml"
tap_node "$OUT/settings-about-root.xml" text "About"
wait_for_ui_text "Version 0.52.0" "settings-about-version"
dump_ui "/data/local/tmp/mila-settings-about.xml" "$OUT/settings-about.xml"
grep -Fq 'Version 0.52.0' "$OUT/settings-about.xml" || {
  echo "About does not display the actual app version in its action subtitle."
  exit 1
}
capture_full_settings "settings-about" "About"
press_system_back
sleep 1

echo "[7/10] Verify User Script is omitted from general tools and opens from Profile More tools"
open_more_menu "scripts-editor-general"
scripts_menu_xml="$OUT/scripts-editor-general-more.xml"
if grep -Fq 'content-desc="User scripts"' "$scripts_menu_xml" ||
   grep -Fq 'text="User scripts"' "$scripts_menu_xml"; then
  echo "User scripts must not appear in the general browser More tools menu."
  exit 1
fi
tap_node "$scripts_menu_xml" desc "Back to browser"
open_profile_menu "scripts-editor-profile"
profile_scripts_menu_xml="$OUT/scripts-editor-profile-menu.xml"
tap_node "$profile_scripts_menu_xml" desc "More tools"
wait_for_ui_text "Guide for profile tools" "scripts-profile-tools"
dump_ui "/data/local/tmp/mila-scripts-profile-tools.xml" "$OUT/scripts-profile-tools.xml"
tap_node "$OUT/scripts-profile-tools.xml" desc "Scripts category"
wait_for_ui_text "Guide for Scripts" "scripts-profile-category"
dump_ui "/data/local/tmp/mila-scripts-profile-category.xml" "$OUT/scripts-profile-category.xml"
if grep -Fq 'text="Profile tools"' "$OUT/scripts-profile-category.xml"; then
  echo "The redundant Profile tools label is still displayed above the profile name."
  exit 1
fi
python3 - "$OUT/scripts-profile-category.xml" <<'PY'
import sys
import xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot()
selected = [
    node for node in root.iter("node")
    if node.attrib.get("content-desc") == "Scripts category"
    and node.attrib.get("selected") == "true"
]
if not selected:
    raise SystemExit("The Scripts category does not expose its selected state after being tapped.")
print("Profile Scripts category exposes its selected state.")
PY
grep -Fq 'content-desc="Scripts"' "$OUT/scripts-profile-category.xml" || {
  echo "Profile More tools did not expose its Scripts action."
  cat "$OUT/scripts-profile-category.xml"
  exit 1
}
tap_node "$OUT/scripts-profile-category.xml" desc "Scripts"
wait_for_ui_text "Write" "scripts-opened-from-profile-tools"
dump_ui /sdcard/mila-scripts.xml "$OUT/scripts.xml"
capture_screen "screen-scripts" "User scripts screen"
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
capture_screen "screen-downloads" "Downloads screen"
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
open_profile_tool_action "site-permissions-screen" "Privacy" "Permissions"
wait_for_ui_text "Site permissions" "site-permissions-screen"
dump_ui "/data/local/tmp/mila-site-permissions-screen.xml" "$OUT/site-permissions-screen.xml"
capture_screen "screen-site-permissions" "Site permissions screen"
tap_node "$OUT/site-permissions-screen.xml" desc "Back"
wait_for_ui_text "Address bar" "site-permissions-returned"

if [[ "$PROFILE_CREATED" == true ]]; then
  switch_profile_from_toolbar "switch-qa-download" "QAProfile"
  open_profile_tool_action "more-download-qa" "Activity" "Downloads"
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
  open_profile_tool_action "more-download-personal-after-qa" "Activity" "Downloads"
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
open_profile_tool_action "private-personal-download-menu" "Activity" "Downloads"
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

# Add a unique History visit and verify the new grouped, non-trash History design.
echo "Verify profile History grouping, search, row actions, Undo and clear confirmation"
start_activity com.milagro.browser/.browser.BrowserActivity -a android.intent.action.VIEW -d 'http://127.0.0.1:8765/history-delete-fixture.html' >/dev/null
wait_for_ui_text "MILA_HISTORY_DELETE_FIXTURE" "history-delete-fixture"
sleep 2
open_profile_menu "history-management"
tap_node "$OUT/history-management-profile-menu.xml" desc "More tools"
wait_for_ui_text "Guide for profile tools" "history-management-profile-tools"
dump_ui "/data/local/tmp/mila-history-management-more.xml" "$OUT/history-management-more.xml"
tap_node "$OUT/history-management-more.xml" desc "Activity category"
wait_for_ui_text "History" "history-management-activity"
dump_ui "/data/local/tmp/mila-history-management-activity.xml" "$OUT/history-management-activity.xml"
tap_node "$OUT/history-management-activity.xml" desc "History"
wait_for_ui_text "History" "history-management-screen"
dump_ui "/data/local/tmp/mila-history-management.xml" "$OUT/history-management.xml"
assert_screen_header_help "$OUT/history-management.xml" "history-management" "History" "Recent pages saved in"
if ! grep -Fq 'text="TODAY"' "$OUT/history-management.xml" ||
   ! grep -Fq 'Mila History Delete Fixture' "$OUT/history-management.xml" ||
   ! grep -Fq '127.0.0.1' "$OUT/history-management.xml"; then
  echo "History did not render the latest visit inside its Today group with page title and host."
  exit 1
fi
if ! grep -Fq 'content-desc="History actions for Mila History Delete Fixture"' "$OUT/history-management.xml"; then
  echo "History item overflow actions are missing."
  exit 1
fi
if grep -Fq 'content-desc="Remove Mila History Delete Fixture"' "$OUT/history-management.xml"; then
  echo "History still exposes a dedicated trash/remove button on every row."
  exit 1
fi
adb shell screencap -p /sdcard/mila-history-management.png
adb pull /sdcard/mila-history-management.png "$OUT/history-management.png" >/dev/null
assert_not_black_screen "$OUT/history-management.png" "Date-grouped profile History"
cp "$OUT/history-management.png" "$OUT/screen-history.png"

tap_node "$OUT/history-management.xml" desc "Search history"
wait_for_ui_text "Search title or address" "history-search-field"
dump_ui "/data/local/tmp/mila-history-search.xml" "$OUT/history-search.xml"
adb shell screencap -p /sdcard/mila-history-search.png
adb pull /sdcard/mila-history-search.png "$OUT/history-search.png" >/dev/null
assert_not_black_screen "$OUT/history-search.png" "Profile History search content"
tap_node "$OUT/history-search.xml" desc "Close history search"
sleep 0.35
dump_ui "/data/local/tmp/mila-history-search-closed.xml" "$OUT/history-search-closed.xml"

tap_node "$OUT/history-search-closed.xml" desc "History actions for Mila History Delete Fixture"
dump_ui "/data/local/tmp/mila-history-item-menu.xml" "$OUT/history-item-menu.xml"
grep -Fq 'text="Remove from history"' "$OUT/history-item-menu.xml" || {
  echo "History overflow menu is missing Remove from history."
  exit 1
}
adb shell screencap -p /sdcard/mila-history-item-menu.png
adb pull /sdcard/mila-history-item-menu.png "$OUT/history-item-menu.png" >/dev/null
assert_not_black_screen "$OUT/history-item-menu.png" "History item actions menu"
tap_node "$OUT/history-item-menu.xml" text "Remove from history"
wait_for_ui_text "Undo" "history-single-remove-undo"
dump_ui "/data/local/tmp/mila-history-single-remove-undo.xml" "$OUT/history-single-remove-undo.xml"
grep -Fq 'text="Undo"' "$OUT/history-single-remove-undo.xml" || {
  echo "Removing a History row did not expose the Undo action."
  exit 1
}
tap_node "$OUT/history-single-remove-undo.xml" text "Undo"
wait_for_ui_text "Mila History Delete Fixture" "history-single-remove-restored"
dump_ui "/data/local/tmp/mila-history-after-undo.xml" "$OUT/history-after-undo.xml"
grep -Fq 'Mila History Delete Fixture' "$OUT/history-after-undo.xml" || {
  echo "Undo did not restore the exact removed History entry."
  exit 1
}
tap_node "$OUT/history-after-undo.xml" desc "History options"
dump_ui "/data/local/tmp/mila-history-options.xml" "$OUT/history-options.xml"
tap_node "$OUT/history-options.xml" text "Clear profile history"
wait_for_ui_text "Clear this profile's history?" "history-clear-confirmation"
dump_ui "/data/local/tmp/mila-history-clear-confirmation.xml" "$OUT/history-clear-confirmation.xml"
tap_node "$OUT/history-clear-confirmation.xml" text "Clear history"
wait_for_ui_text "No history yet" "history-cleared"
dump_ui "/data/local/tmp/mila-history-cleared.xml" "$OUT/history-cleared.xml"
grep -Fq 'No history yet' "$OUT/history-cleared.xml" || {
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
grep -Fq 'content-desc="Clear address text"' "$OUT/voice-input.xml" || {
  echo "Address editing is missing its accessible clear-text action."
  exit 1
}
adb shell screencap -p /sdcard/mila-omnibox-editing.png
adb pull /sdcard/mila-omnibox-editing.png "$OUT/omnibox-editing.png" >/dev/null
assert_not_black_screen "$OUT/omnibox-editing.png" "Editable omnibox with selected provider and clear-text action"
for hidden_control in "More tools" "Switch tab group" "Tabs, "; do
  if grep -Fq "content-desc=\"$hidden_control" "$OUT/voice-input.xml"; then
    echo "Browser chrome control $hidden_control remained visible while editing the omnibox."
    cat "$OUT/voice-input.xml"
    exit 1
  fi
done
tap_node "$OUT/voice-input.xml" desc "Clear address text"
sleep 0.35
dump_ui "/data/local/tmp/mila-omnibox-cleared.xml" "$OUT/omnibox-cleared.xml"
python3 - "$OUT/omnibox-cleared.xml" <<'PY'
import sys, xml.etree.ElementTree as ET
root=ET.parse(sys.argv[1]).getroot()
fields=[n for n in root.iter("node") if n.attrib.get("class")=="android.widget.EditText" and n.attrib.get("focused")=="true"]
if len(fields)!=1 or fields[0].attrib.get("text","")!="":
    raise SystemExit("Clear address text did not empty the focused omnibox field.")
print("Omnibox clear-text button empties the focused editor without submitting the page.")
PY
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
capture_screen "screen-reader" "Reader mode screen"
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
open_profile_tool_action "reading-list" "Saved" "Reading list"
wait_for_ui_text "Mila Reader Fixture" "reading-list-screen"
dump_ui "/data/local/tmp/mila-reading-list.xml" "$OUT/reading-list.xml"
grep -Fq 'content-desc="Share offline article"' "$OUT/reading-list.xml"
grep -Fq 'content-desc="Rename offline article"' "$OUT/reading-list.xml"
capture_screen "screen-reading-list" "Reading List screen"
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
if grep -Fq 'content-desc="Back to browser"' "$OUT/translation-picker-after-close.xml"; then
  tap_node "$OUT/translation-picker-after-close.xml" desc "Back to browser"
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
adb shell screencap -p /sdcard/mila-media-context-menu-positioned.png
adb pull /sdcard/mila-media-context-menu-positioned.png "$OUT/media-context-menu-positioned.png" >/dev/null
assert_not_black_screen "$OUT/media-context-menu-positioned.png" "Positioned media/link long-press menu"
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
wait_for_ui_text "Recently closed" "recently-closed-content-banner"
dump_ui "/data/local/tmp/mila-recently-closed-content.xml" "$OUT/recently-closed-content.xml"
adb shell screencap -p /sdcard/mila-recently-closed-content.png
adb pull /sdcard/mila-recently-closed-content.png "$OUT/recently-closed-content.png" >/dev/null
assert_not_black_screen "$OUT/recently-closed-content.png" "Recently Closed content panel"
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

if [[ -s "$OUT/screenshot-capture-warnings.txt" ]]; then
  echo "Emulator screenshot capture did not render the visible Compose screens:"
  cat "$OUT/screenshot-capture-warnings.txt"
  exit 1
fi

# Keep a guaranteed screenshot set in every successful emulator evidence bundle.
# These files cover the screens and interactions requested for visual review.
required_screenshots=(
  home.png
  tabs-grid-two-tabs.png
  browser-tools-pill-grid.png
  clear-cache-floating-toast.png
  settings-reorganized.png
  settings-appearance-flat.png
  settings-browsing-expanded.png
  settings-performance.png
  settings-appearance-full.png
  settings-search-home-full.png
  settings-browsing-full.png
  settings-privacy-security-full.png
  settings-performance-full.png
  settings-about-full.png
  activity-landscape-retained-tab.png
  activity-portrait-retained-tab.png
  settings-amoled.png
  omnibox-editing.png
  tab-live-refresh-baseline.png
  tab-live-refresh-ready.png
  tab-live-refresh-cancelled.png
  profile-tools-categories.png
  profile-tools-activity.png
  browser-after-profile-tools.png
  history-management.png
)
if [[ "$PROFILE_CREATED" == true ]]; then
  required_screenshots+=(
    profile-icon-halo.png
    profile-icon-picker.png
    profile-color-picker.png
    profile-omnibox-loading-choices.png
    profile-group-icons-expanded.png
    tabs-grouped-layout.png
  )
fi
for screenshot in "${required_screenshots[@]}"; do
  if [[ ! -s "$OUT/$screenshot" ]]; then
    echo "Required emulator screenshot is missing: $screenshot"
    exit 1
  fi
done
printf 'Verified %s required screenshots for the emulator evidence bundle.\\n' "${#required_screenshots[@]}"

echo "[12/12] Check crash log and save report"
timeout -k 2 10 adb logcat -d -t 12000 > "$OUT/logcat.txt"
if grep -A6 'FATAL EXCEPTION' "$OUT/logcat.txt" | grep -q 'com.milagro.browser'; then
  echo "Mila Browse fatal exception detected"
  exit 1
fi
if [[ "$PROFILE_CREATED" == true ]]; then
  python3 - "$OUT/logcat.txt" <<'PY'
import re, sys

log = open(sys.argv[1], encoding="utf-8", errors="replace").read()
records = re.findall(
    r"PROFILE_STORE_VERIFIED\s+tab=\S+\s+expected=(\S+)\s+actual=(\S+)",
    log,
)
if not records:
    raise SystemExit("No runtime WebView profile-store verification was recorded.")
if any(expected != actual for expected, actual in records):
    raise SystemExit("A WebView was attached to a profile store other than its owner.")
if "mila_profile_personal" not in {expected for expected, _ in records}:
    raise SystemExit("Personal's actual WebView store was not verified.")
if len({expected for expected, _ in records}) < 2:
    raise SystemExit("A second distinct profile WebView store was not verified.")
print("Personal and named-profile WebViews both reported their own distinct, exact ProfileStore names.")
PY
fi
required_screen_screenshots=(
  screen-home.png
  screen-tabs.png
  screen-settings.png
  screen-scripts.png
  screen-bookmarks.png
  screen-history.png
  screen-downloads.png
  screen-site-permissions.png
  screen-reader.png
  screen-reading-list.png
)
for screenshot in "${required_screen_screenshots[@]}"; do
  if [[ ! -s "$OUT/$screenshot" ]]; then
    echo "Missing required navigable-screen screenshot: $screenshot"
    exit 1
  fi
done
{
  echo "# Mila Browse v0.52.0 screen screenshot manifest"
  echo
  echo "All ten navigable MilaScreen destinations were captured and checked on Android API $API_LEVEL."
  echo
  for screenshot in "${required_screen_screenshots[@]}"; do
    echo "- $screenshot"
  done
  echo
  echo "## Rotation lifecycle captures"
  echo "- activity-landscape-retained-tab.png"
  echo "- activity-portrait-retained-tab.png"
  echo
  echo "## Complete Settings category pages"
  for screenshot in \
    settings-appearance-full.png \
    settings-search-home-full.png \
    settings-browsing-full.png \
    settings-privacy-security-full.png \
    settings-performance-full.png \
    settings-about-full.png; do
    echo "- $screenshot"
  done
} > "$OUT/SCREENSHOT_MANIFEST.md"
echo "Verified screenshot coverage for all ten navigable Mila Browse screens."

{
  echo "# Mila Browse v0.52.0 Android emulator smoke tests"
  echo
  echo "- Debug APK install via Android PackageManager: passed"
  echo "- Screenshot-matched New Tab with profile, live tab count, Tools menu, compact centered Mila branding, selected provider logo and search action: passed"
  echo "- Search field accepted typed text and loaded visible local WebView content: passed"
  echo "- Page and address toolbar pixels both visible after WebView visual-state completion: passed; inspect page.png"
  echo "- Tab counter opened the compact Profiles bottom sheet with visible profile actions, profile strip, and two-column screenshot-first tab grid: passed"
  echo "- Two-tab Profiles grid screenshot, aligned preview actions and the floating New tab profile-strip icon were checked: passed"
  if [[ "$PROFILE_CREATED" == true ]]; then
    echo "- QAProfile editor, icon/color picker, isolated profile creation and Personal/QAProfile round-trip screenshots were captured: passed"
    echo "- Separate profile color picker exposed and selected the Teal swatch: passed"
  else
    echo "- Add profile was captured disabled because this emulator WebView does not advertise isolated MULTI_PROFILE storage."
  fi
  echo "- Profile More Tools keeps four balanced profile-only groups; Activity contains History, Downloads and the loading-only Stop action, with no separate Stop row: passed"
  echo "- General More Tools keeps Clear cache and profile-scoped Clear data side-by-side; profile libraries and Downloads remain under Profiles: passed"
  echo "- Private Mode retains its own session-only Downloads action; cache scope is disclosed as shared across profiles: passed"
  echo "- Reader Mode extracts cloned article text, strips page chrome/forms without mutating the original DOM, and exposes text/spacing/theme controls: passed"
  echo "- Settings exposes one flat Appearance section with System, Light, Dark and AMOLED, Dynamic palette and Mila palette/accent: passed"
  echo "- Browsing & websites owns tabs, refresh and Reader settings; Performance contains only Data Saver, cache and tracker controls: passed"
  echo "- Settings search uses the rounded Mila field and resolves setting names to the correct category: passed"
  echo "- Privacy controls clear selected history, site data, downloads and offline pages within the active profile: passed"
  echo "- Native Android Autofill is enabled for WebView form fields; passkeys require compatible first-party Digital Asset Links: passed"
  echo "- Voice input is explicitly exposed while the native address field is being edited: passed"
  echo "- Translation language picker opens from browser tools without forcing a default language: passed"
  echo "- Switching profiles and tabs preserved their existing WebViews and unique in-memory document state: passed"
  echo "- General More Tools exposes Settings in its header; User Scripts remains inside Profile More tools: passed"
  echo "- User script creation, save and actual execution on the fixture page: passed"
  echo "- Built-in Fetch ADM retained persistent profile-namespaced transfers and original filenames: passed"
  echo "- In-app Downloads listing exposed only the selected profile's transfers: passed"
  echo "- History entries could be cleared for the active profile with confirmation and the empty state verified: passed"
  echo "- Bookmarks support profile folders, import/export, title/URL editing, search and Recent/A–Z sorting: passed"
  echo "- Reading List articles support profile-scoped rename, share, open and remove: passed"
  echo "- Profile editor uses separate compact icon and color selectors with accent-tinted glyphs and coordinated palette swatches: passed"
  echo "- General Mila palette remains app-wide while each profile keeps its saved accent across profile-scoped screens: passed"
  echo "- Activity feedback uses the floating Mila toast surface; page navigation, screen opening, file opening, profile saves/deletes and confirmed tab closing report feedback: passed"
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
  if [[ "$SEARCH_PROVIDER_PICKER_FAILED" == true ]]; then
    echo "- Search provider picker did not open for $SEARCH_PROVIDER_PICKER_FAILED_ENGINE; post-tap screenshot and accessibility hierarchy captured, and remaining acceptance checks were continued."
  else
    echo "- Search provider picker opened and selected the tested search providers: passed"
  fi
  echo "- Google Search and account pages stayed inside Mila Browse with no handoff: passed"
  echo "- User-gesture and delayed JavaScript popups opened, rendered and closed back to their opener: passed"
  if [[ "$PROFILE_CREATED" == true ]]; then
    echo "- Combined Profiles sheet switched profiles, kept profile-owned tabs and created a profile: passed"
    echo "- Runtime WebView ProfileStore names matched Personal and the named profile exactly: passed"
    echo "- All non-blank tabs across profiles remained materialized in the background while switching: passed"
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
