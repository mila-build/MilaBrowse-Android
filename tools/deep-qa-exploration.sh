#!/usr/bin/env bash
set -uo pipefail
OUT="${RUNNER_TEMP:?}/deep-qa-evidence"
PIERRI="${GITHUB_WORKSPACE:?}/.qa/mobile-agent-testers"
ECR="${GITHUB_WORKSPACE}/.qa/explore-compile-replay"
APP_APK="${APP_APK:?}"
APP_ID="${APP_ID:?}"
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

adb wait-for-device > "$OUT/adb-wait.log" 2>&1
if [[ "$?" -ne 0 ]]; then
  INSTALL_EXIT=1
else
  adb install -r -g "$APP_APK" > "$OUT/install.log" 2>&1
  INSTALL_EXIT=$?
  if [[ "$INSTALL_EXIT" -ne 0 ]]; then
    adb install -r "$APP_APK" >> "$OUT/install.log" 2>&1
    INSTALL_EXIT=$?
  fi
fi

if [[ "$INSTALL_EXIT" -eq 0 ]]; then
  adb shell logcat -c >/dev/null 2>&1 || true
  (
    cd "$PIERRI" || exit 90
    export APP_ID
    ECR_REAL_ADB="$(command -v adb)"
    export ECR_REAL_ADB
    PATH="$PIERRI/scripts/android/shim:$PATH" python3 scripts/android/crawl.py "$OUT/pierridotite-map" --app-id "$APP_ID" --persona anna --taps 180 --minutes 12 --depth 10
  ) > "$OUT/pierridotite-crawler.log" 2>&1
  MAP_EXIT=$?

  shopt -s nullglob
  FOLDERS=("$OUT/pierridotite-map"/map-*)
  INDEX=0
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
  echo "$TRACE_COUNT" > "$OUT/trace-count.txt"
  echo "$REPAIR_TRACE_COUNT" > "$OUT/repair-trace-count.txt"

  if (( TRACE_COUNT > 0 )); then
    (cd "$PIERRI" && python3 scripts/replay_set.py "$OUT/replay-input-all" --persona anna --ecr "$ECR" --out "$OUT/replay-all" --times 1 --repair 0 --apk "$APP_APK") > "$OUT/replay-all.log" 2>&1
    REPLAY_EXIT=$?
  else
    echo "No traces were produced by the crawler." > "$OUT/replay-all.log"
    REPLAY_EXIT=1
  fi

  # ECR repair only changes a failing test action and refuses weaker checks.
  # It does not edit Mila Browse source code.
  if (( REPAIR_TRACE_COUNT > 0 )) && [[ -n "${CLAUDE_CODE_OAUTH_TOKEN:-}${ANTHROPIC_API_KEY:-}" ]]; then
    REPAIR_ENABLED=true
    (cd "$PIERRI" && python3 scripts/replay_set.py "$OUT/replay-input-repair" --persona anna --ecr "$ECR" --out "$OUT/auto-repair" --times 1 --repair "$REPAIR_ATTEMPTS" --apk "$APP_APK") > "$OUT/auto-repair.log" 2>&1
    REPAIR_EXIT=$?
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
  if (cd "$PROJECT" && kea2 init) > "$OUT/kea2-init.log" 2>&1; then
    (cd "$PROJECT" && kea2 run --serial emulator-5554 -p "$APP_ID" --running-minutes 5 --max-step 300 --throttle 500 --profile-period 20 --take-screenshots --pre-failure-screenshots 8 --post-failure-screenshots 5 --output-dir "$OUT/kea2") > "$OUT/kea2-console.log" 2>&1
    KEA2_EXIT=$?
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

{
  echo "# Mila Browse deep QA — full findings"
  echo
  echo "- APK install exit: $INSTALL_EXIT"
  echo "- Pierridotite crawler exit: $MAP_EXIT"
  echo "- Discovered trace paths: $TRACE_COUNT"
  echo "- Replay runner exit: $REPLAY_EXIT"
  echo "- Automatic ECR repair enabled: $REPAIR_ENABLED"
  echo "- Repair proposals per failed trace: $REPAIR_ATTEMPTS"
  echo "- Traces eligible for repair: $REPAIR_TRACE_COUNT"
  echo "- Repair runner exit: $REPAIR_EXIT"
  echo "- Kea2/Fastbot exit: $KEA2_EXIT (0 success, 1 property failure, 2 crash/ANR, 3 both, 4 runner error)"
  echo
  echo "## Pierridotite screen map"
  echo
  cat "$OUT/pierridotite-map/report.md" 2>/dev/null || echo "No screen map report; inspect crawler log."
  echo
  echo "## No-model replay results"
  echo
  cat "$OUT/replay-all.log" 2>/dev/null || true
  echo
  echo "## Automatic repair results"
  echo
  cat "$OUT/auto-repair.log" 2>/dev/null || true
  echo
  echo "## Kea2/Fastbot results"
  echo
  cat "$OUT/kea2-console.log" 2>/dev/null || true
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

if [[ "$INSTALL_EXIT" -ne 0 || "$MAP_EXIT" -ne 0 || "$REPLAY_EXIT" -ne 0 || "$KEA2_EXIT" -ne 0 ]]; then
  echo "::error::One or more QA stages failed. All available stages completed; see DEEP_QA_REPORT.md and full artifact."
  exit 1
fi
exit 0
