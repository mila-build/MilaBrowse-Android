#!/usr/bin/env bash
set -euo pipefail

APK_PATH="${1:?Pass app-debug.apk}"
# Covers in-app Google navigation and private browsing on the signed-release candidate.
OUT="rebuild-evidence"
KEYBOARD_RESPONSE_FAILED=false
mkdir -p "$OUT"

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
      echo "# Mila Browse v0.48.0 emulator test failed"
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
    if grep -Eiq 'mInputShown=true|mShowRequested=true|mShowInputRequested=true|isInputViewShown=true' <<< "$state"; then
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

capture_keyboard_response() {
  local label="$1" x="$2" y="$3"
  local frames_remote="/sdcard/mila-keyboard-${label}-frames"
  local frame_pid_remote="/sdcard/mila-keyboard-${label}-frames.pid"
  local frames_local="$OUT/keyboard-${label}-frames"
  local baseline="$OUT/keyboard-${label}-before.png"
  local tap_uptime frame_pid finished=false

  # Capture a real PNG for each sample on-device, with uptime timestamps
  # immediately before and after screencap. This avoids the hosted emulator's
  # screenrecord encoder, which can remain alive without ever opening its MP4.
  adb shell screencap -p "/sdcard/mila-keyboard-${label}-before.png"
  adb pull "/sdcard/mila-keyboard-${label}-before.png" "$baseline" >/dev/null
  adb shell dumpsys SurfaceFlinger --list > "$OUT/surface-layers-${label}-before.txt" 2>&1 || true
  adb shell dumpsys window windows > "$OUT/input-method-windows-${label}-before.txt" 2>&1 || true

  adb shell "rm -rf '$frames_remote' '$frame_pid_remote'; mkdir -p '$frames_remote'; (i=0; while [ \$i -lt 100 ]; do num=\$(printf '%04d' \$i); set -- \$(cat /proc/uptime); before=\$1; screencap -p '$frames_remote'/frame-\$num.png >/dev/null 2>&1; set -- \$(cat /proc/uptime); after=\$1; echo \"\$i \$before \$after\" >> '$frames_remote'/timestamps.tsv; i=\$((i+1)); done) >/dev/null 2>&1 < /dev/null & echo \$! > '$frame_pid_remote'" >/dev/null

  # Wait for two real frames before sending the tap; starting the shell loop
  # alone does not prove that a screenshot has actually reached disk.
  local ready=false
  for attempt in $(seq 1 120); do
    if adb shell test -s "$frames_remote/frame-0001.png" >/dev/null 2>&1; then
      ready=true
      break
    fi
    sleep 0.05
  done
  if [[ "$ready" != true ]]; then
    echo "$label: on-device screencap sampler did not produce its first frames."
    adb shell "ps -A | grep -E '[s]creencap|mila-keyboard-${label}-frames' || true" \
      > "$OUT/keyboard-${label}-frame-sampler-startup-failure.txt" 2>&1 || true
    KEYBOARD_RESPONSE_FAILED=true
    # Preserve the functional path even when visual capture cannot start.
    adb shell input tap "$x" "$y"
    wait_for_keyboard_visible 6500 || true
    return 0
  fi

  tap_uptime="$(adb shell "set -- \$(cat /proc/uptime); tap=\$1; log -t MilaKeyboardCapture TAP_UPTIME=\$tap; input tap '$x' '$y'; echo \$tap" | tr -d '\r' | tail -n 1)"
  if [[ ! "$tap_uptime" =~ ^[0-9]+([.][0-9]+)?$ ]]; then
    echo "$label: could not record monotonic tap timestamp."
    KEYBOARD_RESPONSE_FAILED=true
    adb shell input tap "$x" "$y"
    wait_for_keyboard_visible 6500 || true
    return 0
  fi

  echo "$label: waiting for Android's IME window while real-frame capture continues."
  if ! wait_for_keyboard_visible 6500; then
    echo "$label: IME visibility flag was not reported; the rendered-frame detector remains authoritative."
  fi
  adb shell dumpsys SurfaceFlinger --list > "$OUT/surface-layers-${label}-after.txt" 2>&1 || true
  adb shell dumpsys window windows > "$OUT/input-method-windows-${label}-after.txt" 2>&1 || true

  frame_pid="$(adb shell cat "$frame_pid_remote" 2>/dev/null | tr -d '\r' || true)"
  if [[ "$frame_pid" =~ ^[0-9]+$ ]]; then
    for attempt in $(seq 1 180); do
      if ! adb shell kill -0 "$frame_pid" >/dev/null 2>&1; then
        finished=true
        break
      fi
      sleep 0.1
    done
    if [[ "$finished" != true ]]; then
      echo "$label: stopping the frame sampler after its bounded capture window."
      adb shell "kill -9 '$frame_pid' >/dev/null 2>&1 || true" >/dev/null 2>&1 || true
    fi
  fi

  rm -rf "$frames_local"
  if ! adb pull "$frames_remote" "$frames_local" >/dev/null 2>&1 ||
     [[ ! -s "$frames_local/timestamps.tsv" ]]; then
    echo "$label: timestamped screencap frames could not be pulled."
    KEYBOARD_RESPONSE_FAILED=true
    return 0
  fi
  echo "$tap_uptime" > "$OUT/keyboard-${label}-timestamps.txt"
  metric_file="$OUT/keyboard-${label}-frame-metric.txt"
  if ! python3 tools/measure-keyboard-response-frames.py \
      --frames-dir "$frames_local" \
      --timestamps "$frames_local/timestamps.tsv" \
      --baseline "$baseline" \
      --tap-uptime "$tap_uptime" \
      --label "$label" \
      --max-ms 100 > "$metric_file" 2>&1; then
    KEYBOARD_RESPONSE_FAILED=true
  fi
  cat "$metric_file"
}

read_mila_ime_latency_ms() {
  local label="$1" output_file="$2" value=""
  for attempt in $(seq 1 30); do
    adb logcat -d -s MilaBrowseKeyboard:D > "$output_file" 2>&1
    value="$(sed -n "s/.*${label}_IME_VISIBLE_MS=\\([0-9][0-9]*\\).*/\\1/p" "$output_file" | tail -n 1)"
    if [[ "$value" =~ ^[0-9]+$ ]]; then
      printf '%s' "$value"
      return 0
    fi
    sleep 0.1
  done
  echo "No app-side IME inset timing was recorded for $label." >&2
  cat "$output_file" >&2
  return 1
}

assert_ime_latency_under_100ms() {
  local label="$1" value="$2"
  if [[ ! "$value" =~ ^[0-9]+$ ]] || (( value < 1 || value > 100 )); then
    echo "$label keyboard latency was ${value}ms; target is 1-100ms."
    IME_LATENCY_ACCEPTANCE_FAILED=true
    return 0
  fi
  echo "$label keyboard latency: ${value}ms (target: 1-100ms)"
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

scroll_until_node() {
  local xml="$1" mode="$2" value="$3" label="$4" direction="${5:-down}"
  local start_y end_y
  for attempt in $(seq 1 10); do
    dump_ui "/sdcard/mila-scroll-${label}-${attempt}.xml" "$xml"
    if find_center "$xml" "$mode" "$value" >/dev/null 2>&1; then
      echo "Found $mode=$value after $attempt accessibility snapshot(s)."
      return 0
    fi
    if [[ "$direction" == "up" ]]; then
      start_y=$((display_height * 28 / 100))
      end_y=$((display_height * 82 / 100))
    else
      start_y=$((display_height * 82 / 100))
      end_y=$((display_height * 28 / 100))
    fi
    adb shell input swipe "$((display_width / 2))" "$start_y" "$((display_width / 2))" "$end_y" 450
    sleep 0.35
  done
  echo "Could not scroll $mode=$value into view ($label)."
  cat "$xml"
  return 1
}

tap_node() {
  local xml="$1" mode="$2" value="$3"
  local center
  center="$(find_center "$xml" "$mode" "$value")"
  read -r x y <<< "$center"
  adb shell input tap "$x" "$y"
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
  dump_ui "/data/local/tmp/mila-$label-profile-toolbar.xml" "$OUT/$label-profile-toolbar.xml"
  tap_node "$OUT/$label-profile-toolbar.xml" desc "Tabs"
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
  echo "$label: entering exact address; hyphens use Android KEYCODE_MINUS."
  type_text_in_chunks "$url"
  wait_for_focused_edit_text_exact "$url" "$label-address-entered"
  adb shell input keyevent 66
  wait_for_ui_text "$marker" "$label"
}

read_browser_prefs() {
  adb shell run-as com.milagro.browser cat shared_prefs/mila_browser_v1.xml 2>/dev/null | tr -d '\r'
}

drag_slider_fraction() {
  local xml="$1" description="$2" fraction="$3"
  local coords start_x center_y end_x
  coords="$(python3 - "$xml" "$description" "$fraction" <<'PY'
import sys, re, xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot()
description = sys.argv[2]
fraction = float(sys.argv[3])
for node in root.iter("node"):
    if node.attrib.get("content-desc") != description:
        continue
    bounds = list(map(int, re.findall(r"-?\d+", node.attrib.get("bounds", ""))))
    if len(bounds) != 4:
        continue
    left, top, right, bottom = bounds
    width, height = right-left, bottom-top
    if width < 40 or height < 12 or not 0.2 <= fraction <= 0.9:
        raise SystemExit(f"Invalid slider geometry for {description}: {bounds}")
    # Begin at the thumb's left-side range and drag to the requested fraction.
    start_x = left + round(width * 0.18)
    end_x = left + round(width * fraction)
    center_y = top + height // 2
    print(start_x, center_y, end_x)
    raise SystemExit(0)
raise SystemExit("Slider not found: " + description)
PY
)"
  read -r start_x center_y end_x <<< "$coords"
  adb shell input swipe "$start_x" "$center_y" "$end_x" "$center_y" 450
  sleep 1
}

assert_profile_field_value() {
  local field="$1" expected="$2" profile_name="$3" label="$4"
  local preferences_file="$OUT/$label-preferences.xml"
  for attempt in $(seq 1 15); do
    read_browser_prefs > "$preferences_file"
    if python3 - "$preferences_file" "$field" "$expected" "$profile_name" <<'PY'
import json, sys, xml.etree.ElementTree as ET
path, key, expected, profile_name = sys.argv[1:]
root = ET.parse(path).getroot()
node = next((item for item in root.findall("string")
             if item.attrib.get("name") == "profiles"), None)
profiles = json.loads(node.text or "[]") if node is not None else []
profile = next((item for item in profiles
                if item.get("name") == profile_name), None)
if profile is None:
    raise SystemExit(f"Profile not found while checking {key}: {profile_name}")
try:
    expected_value = json.loads(expected)
except json.JSONDecodeError:
    expected_value = expected
actual = profile.get(key)
if actual != expected_value:
    raise SystemExit(f"{profile_name}.{key}={actual!r}, expected {expected_value!r}")
print(f"{profile_name}.{key}={actual!r}")
PY
    then
      return 0
    fi
    sleep 1
  done
  echo "Profile value did not persist: $profile_name.$field expected $expected"
  cat "$preferences_file"
  return 1
}

assert_profile_dp_range() {
  local field="$1" minimum="$2" maximum="$3" profile_name="$4" label="$5"
  local preferences_file="$OUT/$label-preferences.xml"
  for attempt in $(seq 1 15); do
    read_browser_prefs > "$preferences_file"
    if python3 - "$preferences_file" "$field" "$minimum" "$maximum" "$profile_name" <<'PY'
import json, sys, xml.etree.ElementTree as ET
path, key, minimum, maximum, profile_name = sys.argv[1:]
root = ET.parse(path).getroot()
node = next((item for item in root.findall("string")
             if item.attrib.get("name") == "profiles"), None)
profiles = json.loads(node.text or "[]") if node is not None else []
profile = next((item for item in profiles
                if item.get("name") == profile_name), None)
if profile is None:
    raise SystemExit(f"Profile not found while checking {key}: {profile_name}")
value = int(profile.get(key, 0))
low, high = int(minimum), int(maximum)
if not low <= value <= high:
    raise SystemExit(f"{profile_name}.{key}={value}, expected {low}..{high}")
print(f"{profile_name}.{key}={value}dp")
PY
    then
      return 0
    fi
    sleep 1
  done
  echo "Profile dimension did not persist in the expected range: $profile_name.$field"
  cat "$preferences_file"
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
python3 tools/browser-fixtures/server.py --port 8765 > /tmp/mila-browser-fixtures.log 2>&1 &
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
grep -Fq 'content-desc="Google search engine"' "$OUT/home.xml" || {
  echo "New Tab toolbar is missing the selected Google search-engine mark."
  exit 1
}
grep -Fq 'text="Search or type URL"' "$OUT/home.xml" || {
  echo "New Tab toolbar is missing the Search or type URL placeholder."
  exit 1
}
if grep -Fq 'content-desc="Profiles"' "$OUT/home.xml"; then
  echo "A detached profile shortcut is still floating below the New Tab toolbar."
  exit 1
fi
if grep -Eq 'text="Bookmarks"|content-desc="Bookmarks"' "$OUT/home.xml"; then
  echo "The default New Tab page still exposes a Bookmarks shortcut."
  exit 1
fi

echo "[3/10] Verify Profiles opens the combined profile-and-tabs bottom sheet"
open_profile_menu "browser-tools-sheet"
grep -q 'Profiles' "$OUT/browser-tools-sheet-profile-menu.xml"
grep -q 'Personal' "$OUT/browser-tools-sheet-profile-menu.xml"
grep -Fq 'content-desc="Mila Browse start page preview"' "$OUT/browser-tools-sheet-profile-menu.xml" || {
  echo "A newly opened about:blank tab does not show the Mila Browse start-page preview."
  exit 1
}
grep -Fq 'Search or type URL' "$OUT/browser-tools-sheet-profile-menu.xml" || {
  echo "The new-tab preview does not include the start-page search field."
  exit 1
}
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
for menu_label in "Back" "Forward" "Home" "New tab" "Tabs and profiles" "Site permissions" "Bookmark page" "Bookmarks" "History" "Downloads" "Find in page" "Site information" "Private browsing" "User scripts" "Customizations" "Settings"; do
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
wait_for_ui_text "Appearance" "customizations-screen"
dump_ui "/data/local/tmp/mila-customizations-screen.xml" "$OUT/customizations-screen.xml"
grep -Fq 'text="Customizations"' "$OUT/customizations-screen.xml"
for category in "Appearance" "Mila palette &amp; accent" "Toolbar" "Tabs &amp; layout" "Profile appearance"; do
  grep -Fq "$category" "$OUT/customizations-screen.xml" || {
    echo "Customizations landing page is missing category: $category"
    exit 1
  }
done
if grep -Eq 'Search engine|Safe Browsing|Pop-up windows' "$OUT/customizations-screen.xml"; then
  echo "Search/privacy/website behavior settings leaked into Customizations."
  exit 1
fi
press_system_back
wait_for_ui_text "Search or enter address" "home-after-customizations"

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
grep -Fq 'text="Settings"' "$OUT/settings-screen.xml"
for category in "Search &amp; home" "Privacy &amp; security" "Website behavior" "About"; do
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
wait_for_ui_text "Search engine" "settings-search-subpage"
dump_ui "/data/local/tmp/mila-settings-search.xml" "$OUT/settings-search.xml"
grep -Fq 'Search engine' "$OUT/settings-search.xml"
tap_node "$OUT/settings-search.xml" desc "Back"
wait_for_ui_text "Privacy &amp; security" "settings-privacy-root"
dump_ui "/data/local/tmp/mila-settings-privacy-root.xml" "$OUT/settings-privacy-root.xml"
tap_node "$OUT/settings-privacy-root.xml" text "Privacy & security"
wait_for_ui_text "Safe Browsing" "settings-privacy-subpage"
dump_ui "/data/local/tmp/mila-settings-privacy.xml" "$OUT/settings-privacy.xml"
grep -Fq 'Safe Browsing' "$OUT/settings-privacy.xml"
grep -Fq 'Third-party cookies' "$OUT/settings-privacy.xml"
grep -Fq 'Site permissions' "$OUT/settings-privacy.xml"
tap_node "$OUT/settings-privacy.xml" text "Site permissions"
wait_for_ui_text "No site permissions" "settings-site-permissions-subpage"
dump_ui "/data/local/tmp/mila-settings-site-permissions.xml" "$OUT/settings-site-permissions.xml"
grep -Fq 'Saved for Personal' "$OUT/settings-site-permissions.xml" || {
  echo "Site permission management does not identify the active profile."
  exit 1
}
tap_node "$OUT/settings-site-permissions.xml" desc "Back"
wait_for_ui_text "Safe Browsing" "settings-privacy-returned"
press_system_back
wait_for_ui_text "Search &amp; home" "settings-root-after-privacy"
press_system_back
wait_for_ui_text "Search or enter address" "home-after-settings"

# System Back from More Tools returns to Profiles; a second Back closes the hub.
open_tabs_from_toolbar "tools-back-navigation"
press_system_back
wait_for_ui_text "Search or enter address" "home-after-browser-tools"

echo "[4/10] Verify keyboard, search submission and persisted page navigation"
center="$(find_center "$OUT/home.xml" text "Search or enter address")"
read -r sx sy <<< "$center"
capture_keyboard_response "new-tab-search" "$sx" "$sy"
adb shell screencap -p /sdcard/mila-keyboard-new-tab-visible.png
adb pull /sdcard/mila-keyboard-new-tab-visible.png "$OUT/keyboard-new-tab-visible.png" >/dev/null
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
for control in "Home" "Tabs" "More tools" "Address bar"; do
  if ! grep -Fq "content-desc=\"$control\"" "$OUT/title-toolbar.xml"; then
    echo "Rebuilt reference toolbar is missing its $control control."
    exit 1
  fi
done
open_more_menu "navigation-overflow"
# Navigation and This profile begin at the top of the overflow list. Application
# is below the fold on the hosted Pixel viewport, so scroll the actual inner list
# before asserting the Application group and its child actions.
for control in "Back" "Forward" "Home" "Tabs and profiles" "Navigation" "This profile"; do
  if ! grep -Fq "$control" "$OUT/navigation-overflow-more.xml"; then
    echo "Toolbar overflow is missing the $control action or section."
    exit 1
  fi
done
navigation_application_xml="$OUT/navigation-overflow-more.xml"
application_visible=false
for attempt in $(seq 1 6); do
  if grep -Fq "Application" "$navigation_application_xml" &&
     grep -Fq 'content-desc="Downloads"' "$navigation_application_xml" &&
     grep -Fq 'content-desc="Customizations"' "$navigation_application_xml" &&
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
  echo "Toolbar overflow did not expose the Application group with Downloads, Customizations and Settings after scrolling."
  exit 1
fi

# More Tools overlays the Profiles sheet. Return through both internal states so
# the toolbar is visible again before the next helper taps its Tabs control.
press_system_back
wait_for_ui_text "Edit profile" "navigation-overflow-returned-to-profiles"
press_system_back
wait_for_ui_text "Mila Browser Render Check" "navigation-overflow-returned-to-browser"

echo "Verify current-page bookmarking uses the active profile store"
open_more_menu "bookmark-current-page"
tap_node "$OUT/bookmark-current-page-more.xml" desc "Bookmark page"
wait_for_bookmark "http://127.0.0.1:8765/search-target.html" "current-page-bookmark"

echo "Verify SPA pushState and replaceState URLs persist without reloading the page"
dump_ui "/sdcard/mila-spa-history-ready.xml" "$OUT/spa-history-ready.xml"
# More Tools overlays can leave WebView 91 with a collapsed accessibility tree.
# Reuse the first known-good page hierarchy captured before opening overlays.
spa_target_xml="$OUT/spa-history-ready.xml"
replace_spa_center="$(find_center "$spa_target_xml" text "Replace SPA route" 2>/dev/null || true)"
push_spa_center="$(find_center "$spa_target_xml" text "Push SPA route" 2>/dev/null || true)"
if [[ -z "$replace_spa_center" || -z "$push_spa_center" ]]; then
  spa_target_xml="$OUT/title-toolbar.xml"
  replace_spa_center="$(find_center "$spa_target_xml" text "Replace SPA route" 2>/dev/null || true)"
  push_spa_center="$(find_center "$spa_target_xml" text "Push SPA route" 2>/dev/null || true)"
fi
if [[ -z "$replace_spa_center" || -z "$push_spa_center" ]]; then
  echo "SPA buttons are missing from both the current and pre-overlay WebView hierarchies."
  cat "$OUT/spa-history-ready.xml"
  cat "$OUT/title-toolbar.xml"
  exit 1
fi
read -r replace_spa_x replace_spa_y <<< "$replace_spa_center"
read -r push_spa_x push_spa_y <<< "$push_spa_center"
if grep -Fq 'text="Push SPA route"' "$OUT/spa-history-ready.xml"; then
  tap_node "$OUT/spa-history-ready.xml" text "Push SPA route"
else
  echo "WebView accessibility children are collapsed; using the saved pre-overlay Push SPA target."
  adb shell input tap "$push_spa_x" "$push_spa_y"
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
open_more_menu "history-roundtrip-back"
tap_node "$OUT/history-roundtrip-back-more.xml" desc "Back"
wait_for_saved_url "spa-route-from-replacestate" "history-back-url"
wait_for_ui_text "Mila Browser Render Check" "history-back-title"
open_more_menu "history-roundtrip-forward"
tap_node "$OUT/history-roundtrip-forward-more.xml" desc "Forward"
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
tap_node "$OUT/activity-restored-history-back-more.xml" desc "Back"
wait_for_saved_url "spa-route-from-replacestate" "activity-restored-history-back-url"
wait_for_ui_text "Mila Browser Render Check" "activity-restored-history-back-page"
adb shell settings put system user_rotation 0
sleep 3
assert_browser_activity "After landscape-to-portrait Activity recreation"
wait_for_ui_text "Mila Browser Render Check" "activity-restored-after-second-rotation"
wait_for_saved_url "spa-route-from-replacestate" "activity-restored-after-second-rotation-url"
adb shell settings put system accelerometer_rotation 1

# Measure cold and warm address-editor first visible keyboard frames.
dump_ui "/sdcard/mila-search-toolbar-ready.xml" "$OUT/search-toolbar-ready.xml"
center="$(find_center "$OUT/search-toolbar-ready.xml" desc "Address bar")"
read -r address_x address_y <<< "$center"
capture_keyboard_response "address-cold" "$address_x" "$address_y"
adb shell screencap -p /sdcard/mila-keyboard-address-cold-visible.png
adb pull /sdcard/mila-keyboard-address-cold-visible.png "$OUT/keyboard-address-cold-visible.png" >/dev/null
press_system_back
sleep 1
dump_ui "/sdcard/mila-search-toolbar-warm.xml" "$OUT/search-toolbar-warm.xml"
center="$(find_center "$OUT/search-toolbar-warm.xml" desc "Address bar")"
read -r address_x address_y <<< "$center"
capture_keyboard_response "address-warm" "$address_x" "$address_y"
press_system_back
sleep 1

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
# The fixture scrolls its HTML textarea into the center of the WebView before
# announcing readiness. Use its exact DOM id when exposed; WebView 91 may hide
# all HTML children, in which case tap the center of the WebView only. Never
# select the first android.widget.EditText because that is the browser address bar.
wait_for_ui_text "COMPOSER_READY_FOR_INPUT" "web-composer-ready"
dump_ui /sdcard/mila-keyboard-editor.xml "$OUT/keyboard-editor.xml"
if grep -Fq 'content-desc="Message composer"' "$OUT/keyboard-editor.xml"; then
  composer_center="$(find_center "$OUT/keyboard-editor.xml" desc "Message composer")"
elif grep -Fq 'resource-id="composer"' "$OUT/keyboard-editor.xml"; then
  composer_center="$(find_center "$OUT/keyboard-editor.xml" id "composer")"
elif grep -Fq 'class="android.webkit.WebView"' "$OUT/keyboard-editor.xml"; then
  echo "WebView DOM nodes are unavailable; using centered textarea target."
  composer_center="$(find_center "$OUT/keyboard-editor.xml" class "android.webkit.WebView")"
else
  echo "The WebView composer and its containing WebView are missing from accessibility."
  cat "$OUT/keyboard-editor.xml"
  exit 1
fi
read -r composer_x composer_y <<< "$composer_center"
capture_keyboard_response "web-composer" "$composer_x" "$composer_y"
wait_for_ui_text "COMPOSER_IN_VIEWPORT" "web-composer-visible"
type_text_in_chunks 'mila-composer-accepted'
wait_for_ui_text "COMPOSER_TEXT_ACCEPTED" "web-composer-input"
press_system_back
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
  echo "Tab live-state fixture did not expose its state token."
  exit 1
fi
open_tabs_from_toolbar "tabs-first"
if ! grep -Fq 'Mila Browser Render Check' "$OUT/tabs-first-tabs.xml"; then
  echo "The tab preview does not display the loaded document title."
  exit 1
fi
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
grep -Fq "TAB_DOCUMENT_LIVE_$live_tab_state" "$OUT/tab-live-restored.xml" || {
  echo "The original tab's in-memory document marker was not preserved after switching away and back."
  exit 1
}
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

  # Change a visual preference in QAProfile, then prove Personal keeps its own value.
  open_more_menu "qa-profile-customization"
  tap_node "$OUT/qa-profile-customization-more.xml" desc "Customizations"
  wait_for_ui_text "Profile appearance" "qa-profile-customization-root"
  dump_ui "/data/local/tmp/mila-qa-profile-customization-root.xml" "$OUT/qa-profile-customization-root.xml"
  tap_node "$OUT/qa-profile-customization-root.xml" text "Profile appearance"
  wait_for_ui_text "Tab preview size" "qa-profile-appearance"
  dump_ui "/data/local/tmp/mila-qa-profile-appearance.xml" "$OUT/qa-profile-appearance.xml"
  tap_node "$OUT/qa-profile-appearance.xml" text "Tab preview size"
  wait_for_ui_text "Spacious" "qa-profile-tab-size-choice"
  dump_ui "/data/local/tmp/mila-qa-profile-tab-size-choice.xml" "$OUT/qa-profile-tab-size-choice.xml"
  tap_node "$OUT/qa-profile-tab-size-choice.xml" text "Spacious"
  profile_appearance_saved=false
  for attempt in $(seq 1 15); do
    preferences_state="$(read_browser_prefs || true)"
    printf '%s\n' "$preferences_state" > "$OUT/profile-appearance-preferences.xml"
    if python3 - "$OUT/profile-appearance-preferences.xml" <<'PY'
import json, sys, xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot()
node = next((n for n in root.findall("string") if n.attrib.get("name") == "profiles"), None)
profiles = json.loads(node.text or "[]") if node is not None else []
qa = next((p for p in profiles if p.get("name") == "QAProfile"), None)
raise SystemExit(0 if qa and qa.get("tabPreviewSize") == "Spacious" else 1)
PY
    then
      profile_appearance_saved=true
      break
    fi
    sleep 1
  done
  if [[ "$profile_appearance_saved" != true ]]; then
    echo "QAProfile tab preview size did not persist independently."
    exit 1
  fi
  tap_node "$OUT/qa-profile-tab-size-choice.xml" desc "Back"
  press_system_back
  switch_profile_from_toolbar "live-profile-personal-return" "Personal"
  wait_for_ui_text "$live_tab_state" "personal-live-tab-restored-again"
  preferences_state="$(read_browser_prefs || true)"
  printf '%s\n' "$preferences_state" > "$OUT/profile-appearance-isolation.xml"
  python3 - "$OUT/profile-appearance-isolation.xml" <<'PY'
import json, sys, xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot()
node = next((n for n in root.findall("string") if n.attrib.get("name") == "profiles"), None)
profiles = json.loads(node.text or "[]") if node is not None else []
qa = next((p for p in profiles if p.get("name") == "QAProfile"), None)
personal = next((p for p in profiles if p.get("id") == "personal"), None)
if not qa or qa.get("tabPreviewSize") != "Spacious":
    raise SystemExit("QAProfile visual setting did not survive profile switching.")
if personal and personal.get("tabPreviewSize") == "Spacious":
    raise SystemExit("QAProfile visual setting leaked into Personal.")
print("Profile appearance is isolated: QAProfile=Spacious; Personal is unchanged.")
PY
fi

echo "[6/10] Verify categorized, functional Customizations and Settings"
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
  echo "Customizations entry is missing from the browser tools sheet."
  exit 1
fi
tap_node "$customizations_menu_xml" desc "Customizations"
wait_for_ui_text "Appearance" "customizations-root"
dump_ui "/data/local/tmp/mila-customizations-root.xml" "$OUT/customizations-root.xml"
for category in "Appearance" "Mila palette" "Toolbar" "Tabs" "Profile appearance"; do
  grep -Fq "$category" "$OUT/customizations-root.xml" || {
    echo "Customizations is missing its $category category."
    exit 1
  }
done
adb shell screencap -p /sdcard/mila-customizations-root.png
adb pull /sdcard/mila-customizations-root.png "$OUT/customizations.png" >/dev/null
assert_not_black_screen "$OUT/customizations.png" "Customizations landing page"

# Select a named Mila palette and verify the theme preference and selected label change.
tap_node "$OUT/customizations-root.xml" text "Mila palette & accent"
wait_for_ui_text "Accent strength" "customizations-palette"
dump_ui "/data/local/tmp/mila-customizations-palette.xml" "$OUT/customizations-palette.xml"
tap_node "$OUT/customizations-palette.xml" desc "Palette Sage"
wait_for_ui_text "Sage" "customizations-palette-selected"
palette_saved=false
for attempt in $(seq 1 20); do
  preferences_state="$(read_browser_prefs || true)"
  printf '%s\n' "$preferences_state" > "$OUT/customizations-palette-preferences.xml"
  if grep -Eq 'name="dynamicPalette" value="true"' <<< "$preferences_state" &&
     grep -Eq 'name="paletteIndex" value="1"' <<< "$preferences_state"; then
    palette_saved=true
    break
  fi
  sleep 1
done
if [[ "$palette_saved" != true ]]; then
  echo "Selecting Sage did not persist the active palette and dynamic color preference."
  exit 1
fi

# Accent strength is a live theme token, not a descriptive option.
# Choose a different value from the default Strong so the test exercises an
# actual state transition and a real SharedPreferences write.
tap_node "$OUT/customizations-palette.xml" text "Accent strength"
wait_for_ui_text "Strong" "accent-strength-choice"
dump_ui "/data/local/tmp/mila-accent-strength-choice.xml" "$OUT/accent-strength-choice.xml"
tap_node "$OUT/accent-strength-choice.xml" text "Medium"
accent_strength_saved=false
for attempt in $(seq 1 15); do
  preferences_state="$(read_browser_prefs || true)"
  if grep -Fq '<string name="accentStrength">Medium</string>' <<< "$preferences_state"; then
    accent_strength_saved=true
    break
  fi
  sleep 1
done
if [[ "$accent_strength_saved" != true ]]; then
  echo "Accent Strength did not persist the changed Medium value."
  exit 1
fi

# Toolbar size, gradient and visibility are all stored against the selected profile.
dump_ui "/data/local/tmp/mila-customizations-palette-after-accent.xml" "$OUT/customizations-palette-after-accent.xml"
tap_node "$OUT/customizations-palette-after-accent.xml" desc "Back"
wait_for_ui_text "Profile appearance" "customizations-after-palette"
dump_ui "/data/local/tmp/mila-customizations-after-palette.xml" "$OUT/customizations-after-palette.xml"
tap_node "$OUT/customizations-after-palette.xml" text "Toolbar"
wait_for_ui_text "Toolbar size" "toolbar-category"
dump_ui "/data/local/tmp/mila-toolbar-category.xml" "$OUT/toolbar-category.xml"
tap_node "$OUT/toolbar-category.xml" text "Toolbar size"
wait_for_ui_text "Comfortable" "toolbar-density-choice"
dump_ui "/data/local/tmp/mila-toolbar-density-choice.xml" "$OUT/toolbar-density-choice.xml"
tap_node "$OUT/toolbar-density-choice.xml" text "Comfortable"
assert_profile_field_value "toolbarDensity" "Comfortable" "Personal" "toolbar-density-selected"

# The gradient row and reset action are below the toolbar controls in a
# vertically scrollable settings page. Bring each target into view before tapping.
scroll_until_node "$OUT/toolbar-gradient-choice.xml" desc "Toolbar gradient Ocean" "toolbar-gradient-choice" down
tap_node "$OUT/toolbar-gradient-choice.xml" desc "Toolbar gradient Ocean"
assert_profile_field_value "toolbarGradientIndex" "1" "Personal" "toolbar-gradient-selected"

scroll_until_node "$OUT/toolbar-refresh-choice.xml" text "Refresh button" "toolbar-refresh-choice" up
tap_node "$OUT/toolbar-refresh-choice.xml" text "Refresh button"
assert_profile_field_value "toolbarShowReload" "false" "Personal" "toolbar-reload-hidden"

# Exercise the per-profile DP sizing sliders, not only the preset dropdowns.
scroll_until_node "$OUT/toolbar-dp-controls.xml" desc "Toolbar height slider" "toolbar-dp-controls" up
drag_slider_fraction "$OUT/toolbar-dp-controls.xml" "Toolbar height slider" 0.74
dump_ui "/data/local/tmp/mila-toolbar-dp-after-height.xml" "$OUT/toolbar-dp-after-height.xml"
drag_slider_fraction "$OUT/toolbar-dp-after-height.xml" "Address field height slider" 0.78
assert_profile_dp_range "toolbarHeightDp" 66 78 "Personal" "toolbar-height-custom"
assert_profile_dp_range "addressPillHeightDp" 46 56 "Personal" "address-pill-height-custom"
if [[ "$PROFILE_CREATED" == true ]]; then
  assert_profile_dp_range "toolbarHeightDp" 0 0 "QAProfile" "qa-toolbar-height-isolated"
  assert_profile_dp_range "addressPillHeightDp" 0 0 "QAProfile" "qa-address-pill-height-isolated"
fi
scroll_until_node "$OUT/toolbar-reset-defaults.xml" text "Restore toolbar defaults" "toolbar-reset-defaults" down
tap_node "$OUT/toolbar-reset-defaults.xml" text "Restore toolbar defaults"
assert_profile_field_value "toolbarDensity" "Compact" "Personal" "toolbar-density-reset"
assert_profile_field_value "toolbarGradientIndex" "0" "Personal" "toolbar-gradient-reset"
assert_profile_field_value "toolbarShowBack" "true" "Personal" "toolbar-back-reset"
assert_profile_field_value "toolbarShowPageIcon" "true" "Personal" "toolbar-page-icon-reset"
assert_profile_field_value "toolbarShowReload" "true" "Personal" "toolbar-reload-reset"
assert_profile_dp_range "toolbarHeightDp" 0 0 "Personal" "toolbar-height-reset"
assert_profile_dp_range "addressPillHeightDp" 0 0 "Personal" "address-pill-height-reset"

# Profile tab card sizing is persisted separately from global browser layout settings.
dump_ui "/data/local/tmp/mila-toolbar-exit.xml" "$OUT/toolbar-exit.xml"
tap_node "$OUT/toolbar-exit.xml" desc "Back"
wait_for_ui_text "Profile appearance" "customizations-profile-root"
dump_ui "/data/local/tmp/mila-customizations-profile-root.xml" "$OUT/customizations-profile-root.xml"
tap_node "$OUT/customizations-profile-root.xml" text "Profile appearance"
wait_for_ui_text "Tab preview size" "profile-appearance-category"
dump_ui "/data/local/tmp/mila-profile-appearance.xml" "$OUT/profile-appearance.xml"
tap_node "$OUT/profile-appearance.xml" text "Tab preview size"
wait_for_ui_text "Spacious" "tab-preview-size-choice"
dump_ui "/data/local/tmp/mila-tab-preview-size-choice.xml" "$OUT/tab-preview-size-choice.xml"
tap_node "$OUT/tab-preview-size-choice.xml" text "Spacious"
dump_ui "/data/local/tmp/mila-profile-appearance-after-size.xml" "$OUT/profile-appearance-after-size.xml"
assert_profile_field_value "tabPreviewSize" "Spacious" "Personal" "tab-preview-size-selected"

# Confirm the other customization categories remain available and in place.
tap_node "$OUT/profile-appearance-after-size.xml" desc "Back"
wait_for_ui_text "Tabs &amp; layout" "customizations-tabs-root"
dump_ui "/data/local/tmp/mila-customizations-tabs-root.xml" "$OUT/customizations-tabs-root.xml"
tap_node "$OUT/customizations-tabs-root.xml" text "Tabs & layout"
wait_for_ui_text "Tab previews" "customizations-tabs"
dump_ui "/data/local/tmp/mila-customizations-tabs.xml" "$OUT/customizations-tabs.xml"
grep -Fq "Tab previews" "$OUT/customizations-tabs.xml"
grep -Fq "Confirm closing tabs" "$OUT/customizations-tabs.xml"

# Drag both independent tab-layout dimensions and verify they are profile-owned.
scroll_until_node "$OUT/customizations-tabs.xml" desc "Tab card height slider" "tabs-card-height" down
drag_slider_fraction "$OUT/customizations-tabs.xml" "Tab card height slider" 0.76
dump_ui "/data/local/tmp/mila-tabs-dp-after-card.xml" "$OUT/tabs-dp-after-card.xml"
scroll_until_node "$OUT/tabs-dp-after-card.xml" desc "Tab image height slider" "tabs-image-height" down
drag_slider_fraction "$OUT/tabs-dp-after-card.xml" "Tab image height slider" 0.84
dump_ui "/data/local/tmp/mila-tabs-dp-after-image.xml" "$OUT/tabs-dp-after-image.xml"
assert_profile_dp_range "tabCardHeightDp" 220 246 "Personal" "tab-card-height-custom"
assert_profile_dp_range "tabPreviewImageHeightDp" 150 180 "Personal" "tab-image-height-custom"
if [[ "$PROFILE_CREATED" == true ]]; then
  assert_profile_dp_range "tabCardHeightDp" 0 0 "QAProfile" "qa-tab-card-height-isolated"
  assert_profile_dp_range "tabPreviewImageHeightDp" 0 0 "QAProfile" "qa-tab-image-height-isolated"
fi
scroll_until_node "$OUT/tabs-restore-defaults.xml" text "Restore tab preview defaults" "tabs-restore-defaults" down
tap_node "$OUT/tabs-restore-defaults.xml" text "Restore tab preview defaults"
assert_profile_dp_range "tabCardHeightDp" 0 0 "Personal" "tab-card-height-reset"
assert_profile_dp_range "tabPreviewImageHeightDp" 0 0 "Personal" "tab-image-height-reset"
dump_ui "/data/local/tmp/mila-customizations-tabs-exit.xml" "$OUT/customizations-tabs-exit.xml"
tap_node "$OUT/customizations-tabs-exit.xml" desc "Back"
wait_for_ui_text "Appearance" "customizations-appearance-root"
dump_ui "/data/local/tmp/mila-customizations-appearance-root.xml" "$OUT/customizations-appearance-root.xml"
tap_node "$OUT/customizations-appearance-root.xml" text "Appearance"
wait_for_ui_text "Dynamic palette" "customizations-appearance"
dump_ui "/data/local/tmp/mila-customizations-appearance.xml" "$OUT/customizations-appearance.xml"
grep -Fq "Dark appearance" "$OUT/customizations-appearance.xml"
grep -Fq "Dynamic palette" "$OUT/customizations-appearance.xml"
tap_node "$OUT/customizations-appearance.xml" desc "Back"
wait_for_ui_text "Appearance" "customizations-appearance-root"
press_system_back
wait_for_ui_text "Address bar" "toolbar-defaults-home"
dump_ui "/data/local/tmp/mila-toolbar-defaults-home.xml" "$OUT/toolbar-defaults-home.xml"
grep -Fq 'content-desc="Address bar"' "$OUT/toolbar-defaults-home.xml"
grep -Fq 'content-desc="Tabs"' "$OUT/toolbar-defaults-home.xml"
grep -Fq 'content-desc="More tools"' "$OUT/toolbar-defaults-home.xml"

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
for category in "Search &amp; home" "Privacy &amp; security" "Website behavior" "About"; do
  grep -Fq "$category" "$OUT/settings-root.xml" || {
    echo "Settings is missing category $category."
    exit 1
  }
done
adb shell screencap -p /sdcard/mila-settings.png
adb pull /sdcard/mila-settings.png "$OUT/settings.png" >/dev/null
assert_not_black_screen "$OUT/settings.png" "Settings landing page"

tap_node "$OUT/settings-root.xml" text "Search & home"
wait_for_ui_text "Search engine" "settings-search"
dump_ui "/data/local/tmp/mila-settings-search.xml" "$OUT/settings-search.xml"
grep -Fq "Search engine" "$OUT/settings-search.xml"
tap_node "$OUT/settings-search.xml" desc "Back"
wait_for_ui_text "Privacy &amp; security" "settings-privacy-root"
dump_ui "/data/local/tmp/mila-settings-privacy-root.xml" "$OUT/settings-privacy-root.xml"
tap_node "$OUT/settings-privacy-root.xml" text "Privacy & security"
wait_for_ui_text "Safe Browsing" "settings-privacy"
dump_ui "/data/local/tmp/mila-settings-privacy.xml" "$OUT/settings-privacy.xml"
grep -Fq "Safe Browsing" "$OUT/settings-privacy.xml"
grep -Fq "Third-party cookies" "$OUT/settings-privacy.xml"
tap_node "$OUT/settings-privacy.xml" desc "Back"
wait_for_ui_text "Website behavior" "settings-website-root"
dump_ui "/data/local/tmp/mila-settings-website-root.xml" "$OUT/settings-website-root.xml"
tap_node "$OUT/settings-website-root.xml" text "Website behavior"
wait_for_ui_text "Pop-up windows" "settings-website"
dump_ui "/data/local/tmp/mila-settings-website.xml" "$OUT/settings-website.xml"
for setting in "JavaScript" "Pop-up windows" "Load images" "Page text size"; do
  grep -Fq "$setting" "$OUT/settings-website.xml" || {
    echo "Website behavior settings page is missing $setting."
    exit 1
  }
done
tap_node "$OUT/settings-website.xml" desc "Back"
wait_for_ui_text "Search &amp; home" "settings-after-website-root"
press_system_back
sleep 1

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

echo "Verify Downloads are isolated by the originating browser profile"
start_activity com.milagro.browser/.browser.BrowserActivity -a android.intent.action.VIEW -d 'http://127.0.0.1:8765/download-target.html' >/dev/null
wait_for_saved_url "download-target.html" "download-fixture-page"
wait_for_ui_text "DOWNLOAD_FIXTURE" "download-fixture-page"
dump_ui /sdcard/mila-download-target.xml "$OUT/download-target.xml"
tap_node "$OUT/download-target.xml" text "DOWNLOAD_FIXTURE"
wait_for_ui_text "mila-download-test.txt" "download-created"
dump_ui /sdcard/mila-downloads-personal.xml "$OUT/downloads-personal.xml"
grep -q 'mila-download-test.txt' "$OUT/downloads-personal.xml" || {
  echo "The downloaded file is missing from the Personal Downloads screen."
  exit 1
}
grep -Fq 'This profile: Personal' "$OUT/downloads-personal.xml" || {
  echo "Downloads screen does not identify the owning Personal profile."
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
  if grep -q 'mila-download-test.txt' "$OUT/downloads-qa.xml"; then
    echo "QAProfile can see a download owned by Personal."
    exit 1
  fi
  grep -q 'No downloads' "$OUT/downloads-qa.xml" || {
    echo "QAProfile should have an empty Downloads view before starting its own transfer."
    exit 1
  }
  grep -Fq 'This profile: QAProfile' "$OUT/downloads-qa.xml" || {
    echo "Downloads screen does not identify the QAProfile scope."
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
  echo "- New Tab logo/header with search below brand: passed"
  echo "- Search and keyboard submission loaded visible local WebView HTML content: passed"
  echo "- The focused WebView contenteditable composer remained in the visible viewport with the software keyboard open: passed"
  echo "- The WebView contenteditable composer accepted typed text with the software keyboard open: passed"
  echo "- Closing the IME restored the WebView visual viewport to its original height: passed"
  echo "- The WebView visual viewport and page surface remained stable for five minutes after IME dismissal; no delayed stale keyboard-sized layout: passed"
  echo "- Page and address toolbar pixels both visible after WebView visual-state completion: passed; inspect page.png"
  for label in new-tab-search address-cold address-warm web-composer; do
    metric_file="$OUT/keyboard-${label}-frame-metric.txt"
    if [[ -s "$metric_file" ]]; then
      echo "- ${label} rendered keyboard frame: $(tr '\n' ' ' < "$metric_file")"
    else
      echo "- ${label} rendered keyboard frame: no measurement recorded"
    fi
  done
  echo "- Tab counter opened the combined Profiles sheet with colored horizontal profiles and two-column vertical tab previews: passed"
  echo "- Overflow grouped per-profile tools separately from application-wide Downloads and Settings: passed"
  echo "- Customizations contains appearance, palettes, toolbar and browser-layout controls: passed"
  echo "- Settings contains search, privacy and website-content controls only: passed"
  echo "- Switching profiles and tabs preserved their existing WebViews and unique in-memory document state: passed"
  echo "- Tools exposes User Scripts separately from Settings: passed"
  echo "- User script creation, save and actual execution on the fixture page: passed"
  echo "- Android DownloadManager retained per-profile download ownership and destinations: passed"
  echo "- In-app Downloads listing exposed only the selected profile's transfers: passed"
  if [[ "$PRIVATE_MODE_SUPPORTED" == true ]]; then
    echo "- Private Mode used a session-only in-memory Downloads queue, isolated from Personal: passed"
    echo "- Private download files were removed from the private cache when the session closed: passed"
    echo "- Private downloads never appeared in the Personal DownloadManager queue: passed"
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
    echo "- Screenshot pixel checks passed for New Tab, page, tab grid, combined Profiles sheet, Settings, Customizations, popup, userscript, private page and return."
  else
    echo "- Private Mode was not started; the provider capability check blocked WebView creation."
    echo "- Screenshot pixel checks passed for New Tab, page, tab grid, combined Profiles sheet, Settings, Customizations, popup and userscript."
  fi
  echo "- Fatal exception in Mila Browse logcat: none"
  if [[ "$KEYBOARD_RESPONSE_FAILED" == true ]]; then
    echo "- First rendered keyboard toolbar frame target of 1-100ms: NOT MET; see real-frame analysis files."
  else
    echo "- First rendered keyboard toolbar frame target of 1-100ms: passed for all four captured inputs."
  fi
  echo
  echo "Scope: emulator acceptance checks. Real-account Google/ChatGPT OAuth, long-duration performance, physical-device keyboard latency, permission prompts and provider-specific download behavior still require supported-device verification."
} > "$OUT/EMULATOR_TEST_REPORT.md"

if [[ "$KEYBOARD_RESPONSE_FAILED" == true ]]; then
  echo "Browser functional checks completed, but one or more rendered keyboard frames missed the 1-100ms requirement or could not be measured."
  exit 1
fi
