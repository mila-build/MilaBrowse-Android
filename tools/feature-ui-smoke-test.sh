#!/usr/bin/env bash
set -euo pipefail

APK_PATH="${1:?Pass app-debug.apk}"
OUT="${GITHUB_WORKSPACE:-$PWD}/build-evidence/emulator"
mkdir -p "$OUT"
SERVER_PID=""

finish() {
  local rc=$?
  if [[ -n "$SERVER_PID" ]]; then
    kill "$SERVER_PID" >/dev/null 2>&1 || true
    wait "$SERVER_PID" >/dev/null 2>&1 || true
  fi
  timeout 20 adb logcat -d -t 12000 > "$OUT/logcat.txt" 2>&1 || true
  if [[ "$rc" -ne 0 ]]; then
    {
      echo "# Browser retention emulator test failed"
      echo
      echo "- Exit code: $rc"
      echo "- See ui hierarchy snapshots and logcat.txt."
    } > "$OUT/EMULATOR_RETENTION_REPORT.md"
  fi
  exit "$rc"
}
trap finish EXIT

test -s "$APK_PATH"

cat > "$RUNNER_TEMP/mila-retention-server.py" <<'PY'
import json
import secrets
import threading
import urllib.parse
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

state = {"page_loads": 0, "pings": [], "documents": []}
lock = threading.Lock()

class Handler(BaseHTTPRequestHandler):
    def log_message(self, *_):
        pass

    def _json(self, value):
        body = json.dumps(value).encode()
        self.send_response(200)
        self.send_header("Content-Type", "application/json")
        self.send_header("Cache-Control", "no-store")
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)

    def do_GET(self):
        parsed = urllib.parse.urlparse(self.path)
        query = urllib.parse.parse_qs(parsed.query)
        if parsed.path == "/state":
            with lock:
                self._json(state.copy())
            return
        if parsed.path == "/ping":
            session = query.get("session", [""])[0]
            document = query.get("document", [""])[0]
            with lock:
                state["pings"].append({"session": session, "document": document})
            self._json({"ok": True})
            return
        if parsed.path == "/fixture":
            session = query.get("session", [""])[0]
            document = secrets.token_hex(12)
            with lock:
                state["page_loads"] += 1
                state["documents"].append(document)
            html = f"""<!doctype html>
<html><head><meta name="viewport" content="width=device-width,initial-scale=1">
<title>Mila Fixture Page</title>
<style>
body{{font:18px sans-serif;padding:24px;background:#f5f7f5;color:#202124}}
main{{max-width:600px;margin:20px auto;padding:24px;background:white;border-radius:18px}}
#heartbeat{{font-weight:600;color:#18864b}}
button{{padding:14px 20px;font-size:16px}}
#context-link{{display:inline-block;margin:16px 0;padding:10px 14px;border-radius:12px;background:#e8efff;color:#244f9a}}
</style></head>
<body><main>
<h1>Runtime page retained</h1>
<p id="heartbeat">Starting page heartbeat…</p>
<p id="document">Document marker: {document}</p>
<a id="context-link" href="https://example.com/context-target">Long press target link</a>
<button id="page-button" onclick="document.getElementById('click').textContent='Page button works'">Fixture button</button>
<p id="click">Not clicked</p>
</main>
<script>
const session = {json.dumps(session)};
const documentId = {json.dumps(document)};
let beats = 0;
async function beat() {{
  beats++;
  document.getElementById('heartbeat').textContent = 'Heartbeat ' + beats;
  try {{
    await fetch('/ping?session=' + encodeURIComponent(session) +
      '&document=' + encodeURIComponent(documentId), {{cache:'no-store'}});
  }} catch (e) {{}}
}}
beat();
setInterval(beat, 500);
</script></body></html>""".encode()
            self.send_response(200)
            self.send_header("Content-Type", "text/html; charset=utf-8")
            self.send_header("Cache-Control", "no-store, no-cache, must-revalidate")
            self.send_header("Pragma", "no-cache")
            self.send_header("Content-Length", str(len(html)))
            self.end_headers()
            self.wfile.write(html)
            return
        self.send_error(404)

ThreadingHTTPServer(("127.0.0.1", 8765), Handler).serve_forever()
PY

python3 "$RUNNER_TEMP/mila-retention-server.py" > "$OUT/fixture-server.log" 2>&1 &
SERVER_PID=$!
for attempt in $(seq 1 30); do
  if curl --silent --fail http://127.0.0.1:8765/state >/dev/null; then break; fi
  sleep 0.25
done
curl --silent --fail http://127.0.0.1:8765/state >/dev/null

echo "[1/7] Connect emulator to local fixture and install the current APK"
# The hosted Pixel 2 image can leave an unresponsive Pixel Launcher dialog
# over the app after boot. The test launches BrowserActivity explicitly and
# never navigates Home, so stop the launcher process to keep that system dialog
# from masking the in-app pull indicator and touch stream.
adb shell am force-stop com.google.android.apps.nexuslauncher >/dev/null 2>&1 || true
adb reverse tcp:8765 tcp:8765
adb shell pm clear com.milagro.browser >/dev/null 2>&1 || true
adb install -r "$APK_PATH"
adb logcat -c

SESSION="mila-retention-$(date +%s)"
FIXTURE_URL="http://127.0.0.1:8765/fixture?session=$SESSION"
echo "[2/7] Launch a live WebView fixture"
start_output="$(adb shell am start -W -n com.milagro.browser/.browser.BrowserActivity -a android.intent.action.VIEW -d "$FIXTURE_URL" 2>&1)"
printf '%s\n' "$start_output"
grep -q "Status: ok" <<< "$start_output"

dump_ui() {
  local name="$1"
  local remote="/sdcard/$name.xml"
  local attempt
  local dump_log="$OUT/$name-uiautomator.log"
  local pull_log="$OUT/$name-adb-pull.log"

  rm -f "$OUT/$name.xml"
  for attempt in 1 2 3 4 5; do
    # The hosted emulator can briefly report "offline" while Android is still
    # restarting services. Re-establish the device channel before asking
    # UIAutomator for a hierarchy snapshot.
    timeout 15 adb wait-for-device >/dev/null 2>&1 || {
      sleep 1
      continue
    }
    if timeout 25 adb shell uiautomator dump --compressed "$remote" >"$dump_log" 2>&1 &&
       timeout 15 adb pull "$remote" "$OUT/$name.xml" >"$pull_log" 2>&1 &&
       test -s "$OUT/$name.xml"; then
      return 0
    fi
    sleep 1
  done

  {
    echo "UI hierarchy capture failed for: $name"
    echo "ADB state:"
    timeout 10 adb get-state 2>&1 || true
    echo "UIAutomator output:"
    cat "$dump_log" 2>/dev/null || true
    echo "ADB pull output:"
    cat "$pull_log" 2>/dev/null || true
  } > "$OUT/$name-capture-failure.txt"
  echo "Could not capture a stable UI hierarchy for $name; see $OUT/$name-capture-failure.txt"
  return 1
}
node_bounds() {
  local file="$1" kind="$2" needle="$3"
  python3 - "$file" "$kind" "$needle" <<'PY'
import re, sys, xml.etree.ElementTree as ET
path, kind, needle = sys.argv[1:]
root = ET.parse(path).getroot()
for node in root.iter("node"):
    value = node.attrib.get("content-desc" if kind == "desc" else "text", "")
    matched = value == needle if kind.endswith("_exact") else value.startswith(needle)
    if matched:
        match = re.fullmatch(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", node.attrib.get("bounds", ""))
        if match:
            left, top, right, bottom = map(int, match.groups())
            print((left + right)//2, (top + bottom)//2)
            raise SystemExit(0)
raise SystemExit(1)
PY
}
webview_fixture_link_point() {
  local file="$1"
  python3 - "$file" <<'PY'
import re, sys, xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot()
for node in root.iter("node"):
    if node.attrib.get("class") != "android.webkit.WebView":
        continue
    match = re.fullmatch(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", node.attrib.get("bounds", ""))
    if not match:
        continue
    left, top, right, bottom = map(int, match.groups())
    width, height = right - left, bottom - top
    # The deterministic fixture places its anchor at x=38%, y=57% of the WebView.
    print(left + int(width * 0.38), top + int(height * 0.57))
    raise SystemExit(0)
raise SystemExit("Could not find the live WebView bounds in the UI hierarchy.")
PY
}
node_dimensions() {
  local file="$1" description="$2"
  python3 - "$file" "$description" <<'PY'
import re, sys, xml.etree.ElementTree as ET
path, description = sys.argv[1:]
root = ET.parse(path).getroot()
for node in root.iter("node"):
    if node.attrib.get("content-desc", "") == description:
        match = re.fullmatch(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", node.attrib.get("bounds", ""))
        if match:
            left, top, right, bottom = map(int, match.groups())
            print(right - left, bottom - top)
            raise SystemExit(0)
raise SystemExit(f"Could not find popup bounds for: {description}")
PY
}
node_enabled_desc() {
  local file="$1" prefix="$2"
  python3 - "$file" "$prefix" <<'PY'
import sys, xml.etree.ElementTree as ET
path, prefix = sys.argv[1:]
root = ET.parse(path).getroot()
for node in root.iter("node"):
    if node.attrib.get("content-desc", "").startswith(prefix):
        print(node.attrib.get("enabled", "false").lower())
        raise SystemExit(0)
raise SystemExit(f"Could not find accessibility node: {prefix}")
PY
}
tap_desc() {
  local prefix="$1" name="$2" point x y
  dump_ui "$name"
  if ! point="$(node_bounds "$OUT/$name.xml" desc "$prefix")"; then
    echo "Could not find clickable accessibility node with description prefix: $prefix"
    cat "$OUT/$name.xml"
    return 1
  fi
  read -r x y <<< "$point"
  echo "Tap $prefix at $x,$y"
  adb shell input tap "$x" "$y"
  sleep 1
}
tap_text() {
  local label="$1" name="$2" point x y
  dump_ui "$name"
  if ! point="$(node_bounds "$OUT/$name.xml" text_exact "$label")"; then
    echo "Could not find text node: $label"
    cat "$OUT/$name.xml"
    return 1
  fi
  read -r x y <<< "$point"
  echo "Tap text $label at $x,$y"
  adb shell input tap "$x" "$y"
  sleep 1
}
wait_for_text() {
  local needle="$1" name="$2" attempts="${3:-30}"
  local attempt
  for attempt in $(seq 1 "$attempts"); do
    dump_ui "$name"
    if grep -Fq "$needle" "$OUT/$name.xml"; then return 0; fi
    sleep 1
  done
  echo "Timed out waiting for UI text: $needle"
  cat "$OUT/$name.xml"
  return 1
}
capture_new_screen() {
  local name="$1"
  local temp="$OUT/.${name}.tmp"
  local attempt
  rm -f "$temp"
  for attempt in 1 2 3 4; do
    timeout 15 adb wait-for-device >/dev/null 2>&1 || true
    if timeout 15 adb exec-out screencap -p > "$temp" 2>"$OUT/${name}-screencap.log" &&
       python3 - "$temp" <<'PY'
import sys
from pathlib import Path
image = Path(sys.argv[1]).read_bytes()
raise SystemExit(0 if len(image) > 8 and image.startswith(b"\x89PNG\r\n\x1a\n") else 1)
PY
    then
      mv "$temp" "$OUT/$name"
      return 0
    fi
    rm -f "$temp"
    sleep 1
  done
  echo "Could not capture a valid emulator screenshot: $name"
  return 1
}
state_json() {
  curl --silent --fail http://127.0.0.1:8765/state
}
snapshot_state() {
  local label="$1"
  state_json > "$OUT/server-state-$label.json"
}
wait_for_fixture_ready() {
  local attempt state
  for attempt in $(seq 1 40); do
    state="$(state_json)"
    if python3 -c 'import json,sys; d=json.load(sys.stdin); raise SystemExit(0 if len(d["pings"]) >= 3 else 1)' <<< "$state"; then
      printf '%s' "$state" > "$OUT/server-state-initial.json"
      return 0
    fi
    sleep 0.5
  done
  echo "Fixture page did not send its initial heartbeat."
  state_json
  return 1
}

wait_for_fixture_ready
echo "[3/7] Confirm the live WebView fixture by its server heartbeat and capture the rendered page"
INITIAL_STATE="$(state_json)"
INITIAL_DOCUMENT="$(python3 -c 'import json,sys; d=json.load(sys.stdin); print(d["documents"][0] if d["documents"] else "")' <<< "$INITIAL_STATE")"
INITIAL_PINGS="$(python3 -c 'import json,sys; d=json.load(sys.stdin); print(len(d["pings"]))' <<< "$INITIAL_STATE")"
test -n "$INITIAL_DOCUMENT"
test "$INITIAL_PINGS" -ge 3
timeout 15 adb exec-out screencap -p > "$OUT/initial-page.png"
test -s "$OUT/initial-page.png"
snapshot_state initial

echo "[3b/7] Open a real link context menu and capture its compact layout"
dump_ui context-menu-link-target
CONTEXT_LINK_POINT="$(webview_fixture_link_point "$OUT/context-menu-link-target.xml")"
read -r CONTEXT_LINK_X CONTEXT_LINK_Y <<< "$CONTEXT_LINK_POINT"
adb shell input swipe "$CONTEXT_LINK_X" "$CONTEXT_LINK_Y" "$CONTEXT_LINK_X" "$CONTEXT_LINK_Y" 1100
wait_for_text "Background" page-context-menu-open 12
wait_for_text "More" page-context-menu-open 5
capture_new_screen "page-context-menu-before-refresh.png"
tap_text "More" page-context-menu-show-more
wait_for_text "Download" page-context-menu-expanded 5
wait_for_text "Less" page-context-menu-expanded 5
adb shell input keyevent 4
sleep 1
dump_ui page-context-menu-dismissed
if grep -Fq "Background" "$OUT/page-context-menu-dismissed.xml"; then
  echo "The compact page context menu did not dismiss with Back."
  exit 1
fi

# Use the emulator's actual pixel dimensions. The pull travels to the Material 3 Expressive 80 dp threshold.
DISPLAY_SIZE="$(adb shell wm size | tr -d '\r' | awk -F': ' '/Physical size:/{print $2}' | tail -1)"
if [[ ! "$DISPLAY_SIZE" =~ ^[0-9]+x[0-9]+$ ]]; then
  DISPLAY_SIZE="1080x1920"
fi
IFS=x read -r DISPLAY_WIDTH DISPLAY_HEIGHT <<< "$DISPLAY_SIZE"
SWIPE_X=$((DISPLAY_WIDTH / 2))
SWIPE_TOP=$((DISPLAY_HEIGHT * 25 / 100))
SWIPE_MORPH_END=$((DISPLAY_HEIGHT * 65 / 100))
SWIPE_BOTTOM=$((DISPLAY_HEIGHT * 75 / 100))

echo "[4] Verify upward page swipes never trigger refresh"
refresh_token_before_upward="$INITIAL_DOCUMENT"
adb shell input swipe "$SWIPE_X" "$SWIPE_BOTTOM" "$SWIPE_X" "$SWIPE_TOP" 650
sleep 1
UPWARD_STATE="$(state_json)"
refresh_token_after_upward="$(python3 -c 'import json,sys; d=json.load(sys.stdin); print(d["documents"][-1] if d["documents"] else "")' <<< "$UPWARD_STATE")"
if [[ -z "$refresh_token_after_upward" || "$refresh_token_after_upward" != "$refresh_token_before_upward" ]]; then
  echo "An upward swipe incorrectly triggered a pull-to-refresh document reload."
  printf '%s\n' "$UPWARD_STATE"
  exit 1
fi
timeout 15 adb exec-out screencap -p > "$OUT/tab-live-refresh-upward-negative.png"
test -s "$OUT/tab-live-refresh-upward-negative.png"
snapshot_state refresh-upward-negative

echo "[5] Verify Mila's Material 3 Expressive contained shape morph and refresh on release"
refresh_token_before="$refresh_token_after_upward"
adb shell input swipe "$SWIPE_X" "$SWIPE_TOP" "$SWIPE_X" "$SWIPE_MORPH_END" 8000 >/dev/null 2>&1 &
PULL_SWIPE_PID=$!
sleep 2.50
timeout 15 adb exec-out screencap -p > "$OUT/tab-live-refresh-morph-midpoint.png"
test -s "$OUT/tab-live-refresh-morph-midpoint.png"
if ! python3 - "$OUT/tab-live-refresh-morph-midpoint.png" <<'PY'
import struct
import sys
import zlib

path = sys.argv[1]
data = open(path, "rb").read()
if data[:8] != b"\x89PNG\r\n\x1a\n":
    raise SystemExit("Pull midpoint capture is not a valid PNG.")
pos, compressed = 8, bytearray()
width = height = depth = color_type = None
while pos < len(data):
    size = struct.unpack(">I", data[pos:pos+4])[0]
    kind = data[pos+4:pos+8]
    chunk = data[pos+8:pos+8+size]
    pos += size + 12
    if kind == b"IHDR":
        width, height, depth, color_type, _, _, _ = struct.unpack(">IIBBBBB", chunk)
    elif kind == b"IDAT":
        compressed.extend(chunk)
    elif kind == b"IEND":
        break
if depth != 8 or color_type not in (2, 6):
    raise SystemExit(f"Unsupported screenshot PNG format: depth={depth}, color={color_type}.")
channels = 3 if color_type == 2 else 4
stride = width * channels
raw = zlib.decompress(compressed)
previous = bytearray(stride)
offset = 0
accent_pixels = 0
roi_left, roi_right = int(width * 0.35), int(width * 0.65)
roi_top, roi_bottom = int(height * 0.12), int(height * 0.40)
for y in range(height):
    filter_type = raw[offset]
    source = raw[offset+1:offset+1+stride]
    offset += stride + 1
    row = bytearray(stride)
    for i, value in enumerate(source):
        left = row[i-channels] if i >= channels else 0
        up = previous[i]
        upper_left = previous[i-channels] if i >= channels else 0
        if filter_type == 0:
            predictor = 0
        elif filter_type == 1:
            predictor = left
        elif filter_type == 2:
            predictor = up
        elif filter_type == 3:
            predictor = (left + up) // 2
        elif filter_type == 4:
            p = left + up - upper_left
            pa, pb, pc = abs(p-left), abs(p-up), abs(p-upper_left)
            predictor = left if pa <= pb and pa <= pc else up if pb <= pc else upper_left
        else:
            raise SystemExit(f"Unknown PNG filter: {filter_type}")
        row[i] = (value + predictor) & 255
    if roi_top <= y < roi_bottom:
        for x in range(roi_left, roi_right):
            i = x * channels
            red, green, blue = row[i], row[i+1], row[i+2]
            if blue >= 130 and blue - red >= 35 and blue - green >= 20:
                accent_pixels += 1
    previous = row
if accent_pixels < 45:
    raise SystemExit(
        f"No visible Mila Material 3 Expressive pull morph in the top-center viewport: {accent_pixels} accent pixels."
    )
print(f"Mila Material 3 Expressive contained shape morph visible: {accent_pixels} accent pixels.")
PY
then
  kill "$PULL_SWIPE_PID" >/dev/null 2>&1 || true
  exit 1
fi
wait "$PULL_SWIPE_PID"
PULL_REFRESH_COMMITTED=false
for attempt in $(seq 1 40); do
  PULL_STATE="$(state_json)"
  PULL_RESULT="$(python3 -c 'import json,sys; d=json.load(sys.stdin); docs=d["documents"]; latest=docs[-1] if docs else ""; beats=sum(1 for p in d["pings"] if p["document"]==latest); print(len(docs), latest, beats)' <<< "$PULL_STATE")"
  read -r PULL_LOAD_COUNT refresh_token_after PULL_NEW_PAGE_HEARTBEATS <<< "$PULL_RESULT"
  if [[ "$refresh_token_after" != "$refresh_token_before" ]] && (( PULL_LOAD_COUNT >= 2 && PULL_NEW_PAGE_HEARTBEATS >= 2 )); then
    PULL_REFRESH_COMMITTED=true
    break
  fi
  sleep 0.5
done
if [[ "$PULL_REFRESH_COMMITTED" != true ]]; then
  echo "A downward top-edge pull did not commit a page refresh."
  printf '%s\n' "$PULL_STATE"
  exit 1
fi
python3 - "$PULL_STATE" "$refresh_token_before" "$refresh_token_after" <<'PY'
import json, sys
state = json.loads(sys.argv[1])
before, after = sys.argv[2:]
assert state["page_loads"] == 2, f"Expected exactly one refresh navigation, got {state['page_loads']} loads"
assert state["documents"] == [before, after], f"Unexpected document sequence after refresh: {state['documents']}"
PY
INITIAL_DOCUMENT="$refresh_token_after"
INITIAL_STATE="$PULL_STATE"
INITIAL_PINGS="$(python3 -c 'import json,sys; d=json.load(sys.stdin); print(sum(1 for p in d["pings"] if p["document"]==sys.argv[1]))' "$INITIAL_DOCUMENT" <<< "$INITIAL_STATE")"
snapshot_state refresh-committed
dump_ui pull-refresh-complete
timeout 15 adb exec-out screencap -p > "$OUT/tab-live-refresh-complete.png"
echo "Pull-to-refresh committed: $refresh_token_before -> $refresh_token_after."

echo "[6] Open Profiles and verify the page keeps running behind the sheet"
tap_desc "Tabs," open-profiles
wait_for_text "Profiles" profiles-open 15
capture_new_screen "profiles-manager-updated.png"
sleep 4
PROFILES_STATE="$(state_json)"
PROFILES_PINGS="$(python3 -c 'import json,sys; print(len(json.load(sys.stdin)["pings"]))' <<< "$PROFILES_STATE")"
python3 - "$INITIAL_DOCUMENT" "$INITIAL_PINGS" "$PROFILES_STATE" <<'PY'
import json, sys
initial_document, previous_pings, raw = sys.argv[1:]
state = json.loads(raw)
assert state["page_loads"] == 2, f"Unexpected extra page load while Profiles was open: {state['documents']}"
assert state["documents"] and state["documents"][-1] == initial_document, (
    f"The refreshed WebView document was not retained while Profiles was open: {state['documents']}"
)
assert len(state["pings"]) > int(previous_pings) + 2, "WebView heartbeat stopped behind Profiles"
PY
snapshot_state profiles-open
echo "[5/7] Open Profiles More tools and verify the same document remains alive"
tap_desc "More tools" open-profile-tools
wait_for_text "More tools" profile-tools-open 15
wait_for_text "Scripts" profile-tools-categories 15
capture_new_screen "profile-tools-pills-updated.png"
tap_desc "Activity profile tools" expand-profile-tools-activity
wait_for_text "History" profile-tools-activity-expanded 12
capture_new_screen "profile-tools-expanded-updated.png"
sleep 3
TOOLS_STATE="$(state_json)"
TOOLS_PINGS="$(python3 -c 'import json,sys; print(len(json.load(sys.stdin)["pings"]))' <<< "$TOOLS_STATE")"
python3 - "$INITIAL_DOCUMENT" "$PROFILES_PINGS" "$TOOLS_STATE" <<'PY'
import json, sys
initial_document, previous_pings, raw = sys.argv[1:]
state = json.loads(raw)
assert state["page_loads"] == 2, f"Unexpected extra page load while Profile More tools was open: {state['documents']}"
assert state["documents"] and state["documents"][-1] == initial_document, (
    f"The refreshed WebView document was not retained behind Profile More tools: {state['documents']}"
)
assert len(state["pings"]) > int(previous_pings) + 1, "WebView heartbeat stopped behind Profile More tools"
PY
snapshot_state profile-tools-open
echo "[6/9] Round-trip a named profile without reloading Personal's page"
tap_desc "Back to profiles" profiles-before-switch
wait_for_text "Profiles" profiles-before-switch 15
dump_ui profile-switch-availability
PROFILE_ADD_ENABLED="$(node_enabled_desc "$OUT/profile-switch-availability.xml" "Add profile")"
PROFILE_SWITCH_OUTCOME="skipped: emulator WebView does not support isolated profiles"
if [[ "$PROFILE_ADD_ENABLED" == "true" ]]; then
  tap_desc "Add profile" open-profile-editor
  wait_for_text "Name" create-profile-editor 15
  dump_ui create-profile-editor-save
  if ! grep -Fq "Save profile" "$OUT/create-profile-editor-save.xml"; then
    echo "Profile editor opened without its Save action."
    cat "$OUT/create-profile-editor-save.xml"
    exit 1
  fi
  capture_new_screen "profile-editor-icon-pill-updated.png"
  tap_text "Name" enter-profile-name
  adb shell input text "Work"
  adb shell input keyevent 4
  sleep 1
  tap_desc "Save profile" save-work-profile
  wait_for_text "Work profile" work-profile-selected 20
  sleep 2
  WORK_STATE="$(state_json)"
  python3 - "$INITIAL_DOCUMENT" "$WORK_STATE" <<'PY'
import json, sys
initial_document, raw = sys.argv[1:]
state = json.loads(raw)
assert state["page_loads"] == 2, f"Unexpected extra load after switching to Work: {state['documents']}"
assert state["documents"] and state["documents"][-1] == initial_document, (
    f"The refreshed document was not retained when switching to Work: {state['documents']}"
)
PY
  PROFILE_BASE_PINGS="$(python3 -c 'import json,sys; print(len(json.load(sys.stdin)["pings"]))' <<< "$WORK_STATE")"
  tap_desc "Personal profile" return-to-personal
  wait_for_text "Personal profile" personal-profile-selected 20
  RESUMED=false
  for attempt in $(seq 1 30); do
    PROFILE_RETURN_STATE="$(state_json)"
    if python3 - "$INITIAL_DOCUMENT" "$PROFILE_BASE_PINGS" "$PROFILE_RETURN_STATE" <<'PY'
import json, sys
initial_document, previous_pings, raw = sys.argv[1:]
state = json.loads(raw)
same_document = state["page_loads"] == 2 and bool(state["documents"]) and state["documents"][-1] == initial_document
resumed = len(state["pings"]) > int(previous_pings)
raise SystemExit(0 if same_document and resumed else 1)
PY
    then
      RESUMED=true
      break
    fi
    sleep 0.5
  done
  test "$RESUMED" = true
  PROFILE_SWITCH_OUTCOME="passed"
else
  echo "Named-profile round trip skipped: Add profile is disabled by the active WebView provider."
fi
snapshot_state profile-switch

echo "[8/9] Create a blank tab, then restore the live page tab"
tap_desc "New tab" create-second-tab
wait_for_text "Tabs, 2 open" second-tab-home 20
tap_desc "Tabs, 2 open" reopen-tab-grid
wait_for_text "Profiles" tab-grid-open 15
capture_new_screen "tabs-preview-grid-updated.png"
tap_desc "Preview of Mila Fixture Page" select-original-page
sleep 4
echo "[6/8] Verify the anchored link long-press menu stays compact"
dump_ui context-link-target
CONTEXT_LINK_POINT="$(webview_fixture_link_point "$OUT/context-link-target.xml")"
read -r CONTEXT_LINK_X CONTEXT_LINK_Y <<< "$CONTEXT_LINK_POINT"
adb shell input swipe "$CONTEXT_LINK_X" "$CONTEXT_LINK_Y" "$CONTEXT_LINK_X" "$CONTEXT_LINK_Y" 1100
wait_for_text "New tab" page-context-menu-open 12
wait_for_text "Copy link" page-context-menu-open 5
POPUP_SIZE="$(node_dimensions "$OUT/page-context-menu-open.xml" "Mila compact page context menu")"
read -r POPUP_WIDTH_PX POPUP_HEIGHT_PX <<< "$POPUP_SIZE"
DENSITY_DPI="$(adb shell wm density | tr -d '\r' | awk -F': ' '/Override density:/{value=$2} /Physical density:/{physical=$2} END{print value ? value : physical}')"
if [[ ! "$DENSITY_DPI" =~ ^[0-9]+$ ]]; then
  echo "Could not read emulator density for compact popup bounds: $DENSITY_DPI"
  exit 1
fi
POPUP_WIDTH_DP=$((POPUP_WIDTH_PX * 160 / DENSITY_DPI))
POPUP_HEIGHT_DP=$((POPUP_HEIGHT_PX * 160 / DENSITY_DPI))
echo "Compact context menu bounds: ${POPUP_WIDTH_DP}dp x ${POPUP_HEIGHT_DP}dp"
if (( POPUP_WIDTH_DP > 304 || POPUP_HEIGHT_DP > 380 )); then
  echo "The long-press menu exceeds its soft card bounds."
  cat "$OUT/page-context-menu-open.xml"
  exit 1
fi
capture_new_screen "page-context-menu-compact.png"
adb shell input keyevent 4
wait_for_text "Long press target link" context-menu-dismissed 10

FINAL_STATE="$(state_json)"
python3 - "$INITIAL_DOCUMENT" "$TOOLS_PINGS" "$FINAL_STATE" <<'PY'
import json, sys
initial_document, previous_pings, raw = sys.argv[1:]
state = json.loads(raw)
if state["page_loads"] != 2 or not state["documents"] or state["documents"][-1] != initial_document:
    raise SystemExit(f"Refreshed tab reloaded again while switching tabs: {state['documents']}")
if len(state["pings"]) <= int(previous_pings) + 2:
    raise SystemExit("Original WebView did not resume its JavaScript heartbeat after tab selection")
PY
timeout 15 adb exec-out screencap -p > "$OUT/final-page.png" 2>/dev/null || true
snapshot_state final
dump_ui final-page
capture_new_screen "webview-page-updated.png"

# Capture the real Page tools and Settings surfaces from this build. These are
# additional named screenshots; the previous run's screenshots are never reused.
tap_desc "More tools" browser-more-tools-open
wait_for_text "PAGE TOOLS" page-tools-open 15
capture_new_screen "page-tools-updated.png"
tap_desc "Settings" open-settings-updated
wait_for_text "Settings" settings-screen-updated 15
capture_new_screen "settings-overview-updated.png"
tap_text "Appearance" settings-appearance-expanded
capture_new_screen "settings-appearance-updated.png"
adb shell input swipe "$SWIPE_X" "$((DISPLAY_HEIGHT * 82 / 100))" "$SWIPE_X" "$((DISPLAY_HEIGHT * 35 / 100))" 420
wait_for_text "Interface density" settings-density-visible 15
tap_desc "Interface density, current value" settings-density-open
wait_for_text "Spacious" settings-density-options 10
capture_new_screen "settings-density-options-updated.png"

echo "[9/9] Check fatal exceptions and record results"
adb logcat -d -t 12000 > "$OUT/logcat.txt"
if grep -A5 'FATAL EXCEPTION' "$OUT/logcat.txt" | grep -q 'com.milagro.browser'; then
  echo "Mila Browse crashed during the retention test."
  exit 1
fi
{
  echo "# Mila Browse Android 15 tab/profile WebView retention smoke test"
  echo
  echo "- APK installation: passed"
  echo "- HTTPS/public network not required; local HTTP fixture reached WebView."
  echo "- Profiles modal: passed; refreshed document ID remained active and page-load count stayed at two."
  echo "- Upward swipe: passed; the document marker remained unchanged."
  echo "- Downward pull-to-refresh: passed; the Material 3 Expressive midpoint screenshot was captured and exactly one reload committed."
  echo "- Profiles More tools: passed; original document continued sending heartbeats."
  echo "- Named profile switch and return: $PROFILE_SWITCH_OUTCOME"
  echo "- Compact long-press link menu: passed; page-context-menu-compact.png captured on the restored WebView."
  echo "- New tab creation and returning to existing tab: passed."
  echo "- Existing page document ID: $INITIAL_DOCUMENT"
  echo "- Original page load count: $(python3 -c 'import json,sys; print(json.load(open(sys.argv[1]))["page_loads"])' "$OUT/server-state-final.json")"
  echo "- Original page heartbeat count: $(python3 -c 'import json,sys; print(len(json.load(open(sys.argv[1]))["pings"]))' "$OUT/server-state-final.json")"
  echo "- Mila Browse fatal exception: none"
  echo
  echo "Scope: this checks upward/downward refresh gestures, the rendered morph midpoint, document retention through Profiles and Profile More Tools, an optional named-profile round trip, and a tab switch; it does not measure button latency or validate all profile-storage APIs."
} > "$OUT/EMULATOR_RETENTION_REPORT.md"

echo "Mila Browse runtime retention smoke test passed."
