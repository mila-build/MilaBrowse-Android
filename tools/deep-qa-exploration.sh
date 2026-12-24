#!/usr/bin/env bash
set -uo pipefail
OUT="${RUNNER_TEMP:?}/deep-qa-evidence"
PIERRI="${GITHUB_WORKSPACE:?}/.qa/mobile-agent-testers"
ECR="${GITHUB_WORKSPACE}/.qa/explore-compile-replay"
APP_APK="${APP_APK:?}"
APP_ID="${APP_ID:?}"
ANDROID_SERIAL="${ANDROID_SERIAL:-emulator-5554}"
export ANDROID_SERIAL
mkdir -p "$OUT/pierridotite-map" "$OUT/kea2" "$OUT/replay-input-all/anna" "$OUT/replay-input-repair/anna" "$OUT/replay-all" "$OUT/auto-repair"
INSTALL_EXIT=0
MAP_EXIT=0
REPLAY_EXIT=0
REPAIR_EXIT=0
KEA2_EXIT=4
TRACE_COUNT=0
REPAIR_TRACE_COUNT=0
REPAIR_ATTEMPTS="${AUTO_REPAIR_ATTEMPTS:-2}"
REPAIR_LIMIT="${AUTO_REPAIR_TRACE_LIMIT:-8}"
REPAIR_ENABLED=false
MAP_FIRST_EXIT=0
MAP_RETRY_EXIT=not-run
KEA2_RETRY_EXIT=0
REAL_ADB="$(command -v adb)"
ADB_RETRY_DIR="$RUNNER_TEMP/deep-qa-bin"
mkdir -p "$ADB_RETRY_DIR"
cat > "$ADB_RETRY_DIR/adb" <<'ADB_RETRY'
#!/usr/bin/env bash
REAL="$DEEP_QA_REAL_ADB"
TMP="$RUNNER_TEMP/adb-retry-$.log"
attempt=1
rc=1
while (( attempt <= 3 )); do
  "$REAL" "$@" > "$TMP" 2>&1
  rc=$?
  cat "$TMP"
  [[ "$rc" -eq 0 ]] && { rm -f "$TMP"; exit 0; }
  if ! grep -Eiq 'device offline|no devices/emulators found|device not found|transport.*closed' "$TMP"; then
    rm -f "$TMP"
    exit "$rc"
  fi
  "$REAL" start-server >/dev/null 2>&1 || true
  "$REAL" reconnect offline >/dev/null 2>&1 || true
  sleep 1
  attempt=$((attempt + 1))
done
rm -f "$TMP"
exit "$rc"
ADB_RETRY
chmod 700 "$ADB_RETRY_DIR/adb"
export DEEP_QA_REAL_ADB="$REAL_ADB"
PATH="$ADB_RETRY_DIR:$PATH"
export PATH

adb_recover() {
  for attempt in 1 2 3 4 5 6; do
    {
      echo "ADB recovery attempt $attempt"
      adb start-server
      adb reconnect offline
      timeout 15 adb -s "$ANDROID_SERIAL" wait-for-device || true
      state="$(adb -s "$ANDROID_SERIAL" get-state 2>/dev/null || true)"
      boot="$(adb -s "$ANDROID_SERIAL" shell getprop sys.boot_completed 2>/dev/null | tr -d '\r' || true)"
      echo "state=$state boot_completed=$boot"
      if [[ "$state" == "device" && "$boot" == "1" ]]; then
        echo "ADB device is online and Android boot is complete."
        return 0
      fi
    } >> "$OUT/adb-recovery.log" 2>&1
    adb kill-server >/dev/null 2>&1 || true
    sleep 2
  done
  echo "ADB recovery exhausted six attempts." >> "$OUT/adb-recovery.log"
  return 1
}

adb_recover > "$OUT/adb-wait.log" 2>&1
if [[ "$?" -ne 0 ]]; then
  INSTALL_EXIT=1
else
  adb install -r -g "$APP_APK" > "$OUT/install.log" 2>&1
  INSTALL_EXIT=$?
  if [[ "$INSTALL_EXIT" -ne 0 ]]; then
    adb_recover >> "$OUT/install.log" 2>&1 || true
    adb install -r -g "$APP_APK" >> "$OUT/install.log" 2>&1
    INSTALL_EXIT=$?
  fi
fi

if [[ "$INSTALL_EXIT" -eq 0 ]]; then
  adb shell logcat -c >/dev/null 2>&1 || true
  if adb_recover; then
    (
      cd "$PIERRI" || exit 90
      export APP_ID
      ECR_REAL_ADB="$ADB_RETRY_DIR/adb"
      export ECR_REAL_ADB
      PATH="$PIERRI/scripts/android/shim:$PATH" python3 scripts/android/crawl.py "$OUT/pierridotite-map" --app-id "$APP_ID" --persona anna --taps 180 --minutes 12 --depth 10
    ) > "$OUT/pierridotite-crawler.log" 2>&1
    MAP_EXIT=$?
  else
    MAP_EXIT=1
    echo "ADB did not recover before Pierridotite exploration." > "$OUT/pierridotite-crawler.log"
  fi
  if [[ "$MAP_EXIT" -ne 0 ]]; then
    MAP_FIRST_EXIT="$MAP_EXIT"
    if adb_recover; then
      adb install -r -g "$APP_APK" > "$OUT/pierridotite-reinstall.log" 2>&1 || true
      adb shell am force-stop "$APP_ID" >/dev/null 2>&1 || true
      adb shell monkey -p "$APP_ID" -c android.intent.category.LAUNCHER 1 > "$OUT/pierridotite-relaunch.log" 2>&1 || true
      sleep 4
      (
        cd "$PIERRI" || exit 90
        export APP_ID
        ECR_REAL_ADB="$ADB_RETRY_DIR/adb"
        export ECR_REAL_ADB
        PATH="$PIERRI/scripts/android/shim:$PATH" python3 scripts/android/crawl.py "$OUT/pierridotite-map-retry" --app-id "$APP_ID" --persona anna --taps 90 --minutes 6 --depth 10
      ) > "$OUT/pierridotite-crawler-retry.log" 2>&1
      MAP_RETRY_EXIT=$?
      if [[ "$MAP_RETRY_EXIT" -eq 0 && -s "$OUT/pierridotite-map-retry/findings.json" ]]; then
        MAP_EXIT=0
      fi
    else
      MAP_RETRY_EXIT=1
    fi
  fi

  shopt -s nullglob
  INDEX=0
  for map_dir in "$OUT/pierridotite-map" "$OUT/pierridotite-map-retry"; do
    FOLDERS=("$map_dir"/map-*)
    for folder in "${FOLDERS[@]}"; do
      [[ -s "$folder/trace.json" ]] || continue
      INDEX=$((INDEX+1))
      printf -v stem 'map-%02d' "$INDEX"
      cp "$folder/trace.json" "$OUT/replay-input-all/anna/$stem.trace.json"
      if [[ -s "$folder/trace.params.json" ]]; then cp "$folder/trace.params.json" "$OUT/replay-input-all/anna/$stem.params.json"; fi
      TRACE_COUNT=$((TRACE_COUNT+1))
      if (( REPAIR_TRACE_COUNT < REPAIR_LIMIT )); then
        cp "$folder/trace.json" "$OUT/replay-input-repair/anna/$stem.trace.json"
        if [[ -s "$folder/trace.params.json" ]]; then cp "$folder/trace.params.json" "$OUT/replay-input-repair/anna/$stem.params.json"; fi
        REPAIR_TRACE_COUNT=$((REPAIR_TRACE_COUNT+1))
      fi
    done
  done
  echo "$TRACE_COUNT" > "$OUT/trace-count.txt"
  echo "$REPAIR_TRACE_COUNT" > "$OUT/repair-trace-count.txt"

  if (( TRACE_COUNT > 0 )); then
    if adb_recover; then
      (cd "$PIERRI" && python3 scripts/replay_set.py "$OUT/replay-input-all" --persona anna --ecr "$ECR" --out "$OUT/replay-all" --times 1 --repair 0 --apk "$APP_APK") > "$OUT/replay-all.log" 2>&1
      REPLAY_EXIT=$?
    else
      REPLAY_EXIT=1
      echo "ADB did not recover before no-model replay." > "$OUT/replay-all.log"
    fi
  else
    echo "No traces were produced by the crawler." > "$OUT/replay-all.log"
    REPLAY_EXIT=1
  fi

  # ECR repair only changes a failing test action and refuses weaker checks.
  # It does not edit Mila Browse source code.
  if (( REPAIR_TRACE_COUNT > 0 )) && [[ -n "${CLAUDE_CODE_OAUTH_TOKEN:-}${ANTHROPIC_API_KEY:-}" ]]; then
    REPAIR_ENABLED=true
    if adb_recover; then
      (cd "$PIERRI" && python3 scripts/replay_set.py "$OUT/replay-input-repair" --persona anna --ecr "$ECR" --out "$OUT/auto-repair" --times 1 --repair "$REPAIR_ATTEMPTS" --apk "$APP_APK") > "$OUT/auto-repair.log" 2>&1
      REPAIR_EXIT=$?
    else
      REPAIR_EXIT=1
      echo "ADB did not recover before automatic ECR repair." > "$OUT/auto-repair.log"
    fi
  elif (( REPAIR_TRACE_COUNT == 0 )); then
    echo "Skipped: no test trace available to repair." > "$OUT/auto-repair.log"
  else
    echo "Skipped: set CLAUDE_CODE_OAUTH_TOKEN or ANTHROPIC_API_KEY in GitHub Actions secrets." > "$OUT/auto-repair.log"
  fi
  if (( TRACE_COUNT > REPAIR_TRACE_COUNT )); then
    echo "Repair cap: $((TRACE_COUNT - REPAIR_TRACE_COUNT)) additional traces were still replayed and reported, but not given an AI repair attempt." >> "$OUT/auto-repair.log"
  fi
  rm -f "$OUT/auto-repair/repairs-private.json"
  find "$OUT/auto-repair" -type f -name 'agent-output.json' -delete 2>/dev/null || true

  PROJECT="${RUNNER_TEMP}/kea2-project"
  mkdir -p "$PROJECT"
  if adb_recover && (cd "$PROJECT" && kea2 init) > "$OUT/kea2-init.log" 2>&1; then
    (cd "$PROJECT" && kea2 run --serial "$ANDROID_SERIAL" -p "$APP_ID" --running-minutes 5 --max-step 300 --throttle 500 --profile-period 20 --take-screenshots --pre-failure-screenshots 8 --post-failure-screenshots 5 --output-dir "$OUT/kea2") > "$OUT/kea2-console.log" 2>&1
    KEA2_EXIT=$?
    echo "$KEA2_EXIT" > "$OUT/kea2-exit-code.txt"
    if [[ "$KEA2_EXIT" -ne 0 ]]; then
      if adb_recover; then
        adb shell am force-stop "$APP_ID" >/dev/null 2>&1 || true
        adb shell monkey -p "$APP_ID" -c android.intent.category.LAUNCHER 1 > "$OUT/kea2-relaunch.log" 2>&1 || true
        sleep 4
        mkdir -p "$OUT/kea2-retry"
        (cd "$PROJECT" && kea2 run --serial "$ANDROID_SERIAL" -p "$APP_ID" --running-minutes 2 --max-step 120 --throttle 500 --profile-period 20 --take-screenshots --pre-failure-screenshots 8 --post-failure-screenshots 5 --output-dir "$OUT/kea2-retry") > "$OUT/kea2-retry-console.log" 2>&1
        KEA2_RETRY_EXIT=$?
      else
        KEA2_RETRY_EXIT=1
        echo "ADB did not recover for the shorter Kea2 retry." > "$OUT/kea2-retry-console.log"
      fi
    fi
  else
    KEA2_EXIT=$?
    echo "Kea2 init failed; see kea2-init.log." > "$OUT/kea2-console.log"
  fi
  echo "$KEA2_EXIT" > "$OUT/kea2-exit-code.txt"
else
  echo "APK installation failed. Device tests were skipped." > "$OUT/DEVICE_TESTS_SKIPPED.txt"
  MAP_EXIT=1
  REPLAY_EXIT=1
  REPAIR_EXIT=1
fi

adb devices -l > "$OUT/adb-devices.txt" 2>&1 || true
adb logcat -d -t 25000 > "$OUT/logcat.txt" 2>&1 || true
grep -E -i 'FATAL EXCEPTION|ANR in |am_crash|am_anr|Fatal signal|Process .* has died' "$OUT/logcat.txt" > "$OUT/crash-anr-summary.txt" || true

APP_FINDINGS_COUNT=0
for map_report in "$OUT/pierridotite-map/findings.json" "$OUT/pierridotite-map-retry/findings.json"; do
  if [[ -s "$map_report" ]]; then
    count="$(python3 -c 'import json,sys; print(len(json.load(open(sys.argv[1])).get("issues", [])))' "$map_report" 2>/dev/null || echo 0)"
    APP_FINDINGS_COUNT=$((APP_FINDINGS_COUNT + count))
  fi
done
APP_FINDINGS_EXIT=0
if [[ "$APP_FINDINGS_COUNT" -gt 0 || -s "$OUT/crash-anr-summary.txt" ]]; then
  APP_FINDINGS_EXIT=1
fi

REPLAY_FAILURE_COUNT=0
REPLAY_RECOVERED_COUNT=0
REPLAY_UNRESOLVED_COUNT=0
python3 - "$OUT/replay-all/replays.json" "$OUT/auto-repair/replays.json" "$TRACE_COUNT" "$OUT/replay-unresolved.txt" <<'PY'
import json, sys
from pathlib import Path

all_path, repair_path, expected_traces, unresolved_path = Path(sys.argv[1]), Path(sys.argv[2]), int(sys.argv[3]), Path(sys.argv[4])
def read(path):
    try:
        data = json.loads(path.read_text(encoding="utf-8"))
        return data if isinstance(data, dict) else {}
    except (OSError, ValueError):
        return {}
original = read(all_path)
repaired = read(repair_path)
repairs = {str(item.get("id")): item for item in repaired.get("repairs", []) if isinstance(item, dict)}
failed_ids, recovered_ids, unresolved_ids = [], [], []
traces = original.get("traces", [])
for item in traces:
    if not isinstance(item, dict):
        continue
    recorded = item.get("recorded")
    replays = item.get("replays") if isinstance(item.get("replays"), list) else []
    mismatch = item.get("status") != "replayed" or not replays or any(
        not isinstance(replay, dict) or replay.get("outcome") != recorded for replay in replays
    )
    if not mismatch:
        continue
    trace_id = str(item.get("id") or item.get("sha256") or "unknown")
    failed_ids.append(trace_id)
    repair = repairs.get(trace_id, {})
    attempts = repair.get("attempts") if isinstance(repair.get("attempts"), list) else []
    stable = any(
        attempt.get("result") == "accepted"
        and attempt.get("oraclesKept") is True
        and len(attempt.get("replaysAfter") or []) == 3
        and all(outcome == recorded for outcome in attempt.get("replaysAfter") or [])
        for attempt in attempts if isinstance(attempt, dict)
    )
    if stable:
        recovered_ids.append(trace_id)
    else:
        unresolved_ids.append(trace_id)
if expected_traces > len(traces):
    unresolved_ids.extend(f"trace-{index+1}-not-replayed" for index in range(len(traces), expected_traces))
unresolved_path.write_text("\n".join(unresolved_ids) + ("\n" if unresolved_ids else ""), encoding="utf-8")
print(len(failed_ids), len(recovered_ids), len(unresolved_ids), sep="\t")
PY
read -r REPLAY_FAILURE_COUNT REPLAY_RECOVERED_COUNT REPLAY_UNRESOLVED_COUNT < <(
  python3 -c 'print("0\t0\t0")' 2>/dev/null
) 2>/dev/null || true
counts="$(python3 - "$OUT/replay-all/replays.json" "$OUT/auto-repair/replays.json" "$TRACE_COUNT" "$OUT/replay-unresolved.txt" <<'PY'
import json, sys
from pathlib import Path
all_path, repair_path, expected_traces, unresolved_path = Path(sys.argv[1]), Path(sys.argv[2]), int(sys.argv[3]), Path(sys.argv[4])
def read(path):
    try: return json.loads(path.read_text(encoding="utf-8"))
    except (OSError, ValueError): return {}
original, repaired = read(all_path), read(repair_path)
repairs = {str(x.get("id")): x for x in repaired.get("repairs", []) if isinstance(x, dict)}
traces = original.get("traces", []) if isinstance(original.get("traces"), list) else []
failed, recovered, unresolved = [], [], []
for item in traces:
    if not isinstance(item, dict): continue
    expected = item.get("recorded")
    attempts = item.get("replays") if isinstance(item.get("replays"), list) else []
    mismatch = item.get("status") != "replayed" or not attempts or any(not isinstance(x, dict) or x.get("outcome") != expected for x in attempts)
    if not mismatch: continue
    trace_id = str(item.get("id") or item.get("sha256") or "unknown")
    failed.append(trace_id)
    repair_attempts = repairs.get(trace_id, {}).get("attempts", [])
    stable = any(a.get("result") == "accepted" and a.get("oraclesKept") is True and
                 len(a.get("replaysAfter") or []) == 3 and
                 all(result == expected for result in a.get("replaysAfter") or [])
                 for a in repair_attempts if isinstance(a, dict))
    (recovered if stable else unresolved).append(trace_id)
if expected_traces > len(traces):
    unresolved.extend(f"trace-{i+1}-not-replayed" for i in range(len(traces), expected_traces))
unresolved_path.write_text("\n".join(unresolved) + ("\n" if unresolved else ""), encoding="utf-8")
print(f"{len(failed)} {len(recovered)} {len(unresolved)}")
PY
)" || counts="0 0 0"
read -r REPLAY_FAILURE_COUNT REPLAY_RECOVERED_COUNT REPLAY_UNRESOLVED_COUNT <<< "$counts"

{
  echo "# Mila Browse deep QA — full findings"
  echo
  echo "- APK install exit: $INSTALL_EXIT"
  echo "- Pierridotite crawler exit: $MAP_EXIT"
  echo "- Discovered trace paths: $TRACE_COUNT"
  echo "- Replay runner exit: $REPLAY_EXIT"
  echo "- Traces with first replay mismatches: $REPLAY_FAILURE_COUNT"
  echo "- Traces repaired and stably retested: $REPLAY_RECOVERED_COUNT"
  echo "- Unresolved replay traces after repair: $REPLAY_UNRESOLVED_COUNT"
  echo "- Automatic ECR repair enabled: $REPAIR_ENABLED"
  echo "- Repair proposals per failed trace: $REPAIR_ATTEMPTS"
  echo "- Traces eligible for repair: $REPAIR_TRACE_COUNT"
  echo "- Repair runner exit: $REPAIR_EXIT"
  echo "- Kea2/Fastbot first run exit: $KEA2_EXIT (0 success, 1 property failure, 2 crash/ANR, 3 both, 4 runner error)"
  echo "- Kea2/Fastbot recovery run exit: $KEA2_RETRY_EXIT (0 means the recovery run was not needed or passed)"
  echo "- Pierridotite first crawl exit: $MAP_FIRST_EXIT"
  echo "- Pierridotite recovery crawl exit: $MAP_RETRY_EXIT"
  echo "- App findings reported by screen mapper: $APP_FINDINGS_COUNT"
  echo "- Crash/ANR findings gate: $APP_FINDINGS_EXIT"
  echo
  echo "## Pierridotite screen map"
  echo
  cat "$OUT/pierridotite-map/report.md" 2>/dev/null || echo "No first screen map report; inspect crawler log."
  if [[ -s "$OUT/pierridotite-map-retry/report.md" ]]; then
    echo
    echo "### Recovery crawl"
    cat "$OUT/pierridotite-map-retry/report.md"
  fi
  echo
  echo "## Crawler logs"
  echo
  cat "$OUT/pierridotite-crawler.log" 2>/dev/null || true
  cat "$OUT/pierridotite-crawler-retry.log" 2>/dev/null || true
  echo
  echo "## No-model replay results"
  echo
  cat "$OUT/replay-all.log" 2>/dev/null || true
  if [[ -s "$OUT/replay-unresolved.txt" ]]; then
    echo
    echo "Unresolved trace IDs:"
    cat "$OUT/replay-unresolved.txt"
  fi
  echo
  echo "## Automatic repair results"
  echo
  cat "$OUT/auto-repair.log" 2>/dev/null || true
  echo
  echo "## Kea2/Fastbot results"
  echo
  cat "$OUT/kea2-console.log" 2>/dev/null || true
  cat "$OUT/kea2-retry-console.log" 2>/dev/null || true
  echo
  echo "## Crash and ANR matches"
  echo
  cat "$OUT/crash-anr-summary.txt" 2>/dev/null || echo "No matching lines captured."
  echo
  echo "## Evidence files"
  echo
  find "$OUT" -type f -printf '%P\n' | sort
  echo
  echo "ECR repair only changes replay actions; it does not edit Mila Browse source."
} > "$OUT/DEEP_QA_REPORT.md"

if [[ "$INSTALL_EXIT" -ne 0 || "$MAP_EXIT" -ne 0 || "$REPLAY_EXIT" -ne 0 || "$KEA2_EXIT" -ne 0 || "$KEA2_RETRY_EXIT" -ne 0 || "$REPLAY_UNRESOLVED_COUNT" -gt 0 || "$APP_FINDINGS_EXIT" -ne 0 || ( "$REPAIR_ENABLED" == true && "$REPAIR_EXIT" -ne 0 ) ]]; then
  echo "::error::One or more QA stages failed. All available stages completed; see DEEP_QA_REPORT.md and full artifact."
  exit 1
fi
exit 0
