#!/bin/sh
# Failure-tolerant Mila Browse UI exploration. Runs only in a disposable emulator.
set -u
umask 077

WORKSPACE="\${GITHUB_WORKSPACE:?}"
RUNNER_TEMP="\${RUNNER_TEMP:-/tmp}"
OUT="$RUNNER_TEMP/deep-qa-evidence"
PIERRI="$WORKSPACE/.qa/mobile-agent-testers"
ECR="$WORKSPACE/.qa/explore-compile-replay"
APK="\${APP_APK:-$WORKSPACE/deep-qa-apk/MilaBrowse-debug.apk}"
APP_ID="\${APP_ID:-com.milagro.browser}"
ADB_SERIAL="\${ANDROID_SERIAL:-emulator-5554}"
export ANDROID_SERIAL="$ADB_SERIAL"
mkdir -p "$OUT/logs" "$OUT/pierridotite-map-attempt-1" "$OUT/pierridotite-map-attempt-2" "$OUT/kea2"
: > "$OUT/stages.tsv"
: > "$OUT/maestro.tsv"
RECOVERED=0
UNRESOLVED=0
REPLAY_COUNT=0
REAL_ADB="$(command -v adb 2>/dev/null || true)"
RETRY_DIR="$RUNNER_TEMP/deep-qa-bin"
RETRY_ADB="$RETRY_DIR/adb-retry"

record() { printf '%s\t%s\t%s\t%s\t%s\n' "$1" "$2" "$3" "$4" "$5" >> "$OUT/stages.tsv"; }
record_replay() { printf '%s\t%s\t%s\t%s\n' "$1" "$2" "$3" "$4" >> "$OUT/maestro.tsv"; }

if [ -n "$REAL_ADB" ]; then
  mkdir -p "$RETRY_DIR"
  cat > "$RETRY_ADB" <<'ADB_WRAPPER'
#!/bin/sh
REAL="\${DEEP_QA_REAL_ADB:?}"
TMP="\${RUNNER_TEMP:-/tmp}/adb-retry-$$.log"
attempt=1
rc=1
while [ "$attempt" -le 3 ]; do
  "$REAL" "$@" > "$TMP" 2>&1
  rc=$?
  cat "$TMP"
  if [ "$rc" -eq 0 ]; then rm -f "$TMP"; exit 0; fi
  if ! grep -Eiq 'device offline|no devices/emulators found|device not found|transport.*closed' "$TMP"; then
    rm -f "$TMP"; exit "$rc"
  fi
  "$REAL" start-server >/dev/null 2>&1 || true
  "$REAL" reconnect offline >/dev/null 2>&1 || true
  sleep 1
  attempt=$((attempt + 1))
done
rm -f "$TMP"
exit "$rc"
ADB_WRAPPER
  chmod 700 "$RETRY_ADB"
  export DEEP_QA_REAL_ADB="$REAL_ADB" ECR_REAL_ADB="$RETRY_ADB"
fi

adb_recover() {
  [ -n "$REAL_ADB" ] || return 1
  attempt=1
  while [ "$attempt" -le 6 ]; do
    {
      echo "ADB recovery attempt $attempt"
      "$REAL_ADB" start-server
      "$REAL_ADB" reconnect offline
      if command -v timeout >/dev/null 2>&1; then
        timeout 15 "$REAL_ADB" -s "$ADB_SERIAL" wait-for-device
      else
        "$REAL_ADB" -s "$ADB_SERIAL" wait-for-device
      fi
      state="$("$REAL_ADB" -s "$ADB_SERIAL" get-state 2>/dev/null || true)"
      boot="$("$REAL_ADB" -s "$ADB_SERIAL" shell getprop sys.boot_completed 2>/dev/null | tr -d '\r' || true)"
      echo "state=$state boot_completed=$boot"
      if [ "$state" = device ] && [ "$boot" = 1 ]; then return 0; fi
    } >> "$OUT/logs/adb-recovery.log" 2>&1
    "$REAL_ADB" kill-server >/dev/null 2>&1 || true
    sleep 2
    attempt=$((attempt + 1))
  done
  echo "ADB did not recover after six attempts." >> "$OUT/logs/adb-recovery.log"
  return 1
}

launch_app() {
  adb_recover || return 1
  "$REAL_ADB" -s "$ADB_SERIAL" shell pm path "$APP_ID" >/dev/null 2>&1 || {
    [ -s "$APK" ] || return 1
    "$REAL_ADB" -s "$ADB_SERIAL" install -r -g "$APK" || return 1
  }
  "$REAL_ADB" -s "$ADB_SERIAL" shell am force-stop "$APP_ID" >/dev/null 2>&1 || true
  "$REAL_ADB" -s "$ADB_SERIAL" shell monkey -p "$APP_ID" -c android.intent.category.LAUNCHER 1
  sleep 4
}

run_crawler() {
  n="$1"; dest="$2"; taps="$3"; minutes="$4"
  log="$OUT/logs/pierridotite-attempt-$n.log"
  [ -d "$PIERRI/scripts/android" ] || { echo "Pierridotite checkout missing" > "$log"; return 127; }
  (
    cd "$PIERRI" || exit 127
    PATH="$PIERRI/scripts/android/shim:$RETRY_DIR:$PATH" \
      ECR_REAL_ADB="$RETRY_ADB" DEEP_QA_REAL_ADB="$REAL_ADB" \
      ANDROID_SERIAL="$ADB_SERIAL" APP_ID="$APP_ID" \
      python3 scripts/android/crawl.py "$dest" --app-id "$APP_ID" --persona mila \
        --taps "$taps" --minutes "$minutes" --depth 12
  ) > "$log" 2>&1
  rc=$?
  [ "$rc" -eq 0 ] && [ -s "$dest/findings.json" ] && [ -s "$dest/report.md" ]
}

run_replay() {
  folder="$1"; log="$2"
  (cd "$PIERRI" && python3 scripts/ecr_replay.py "$folder" --ecr "$ECR") > "$log" 2>&1
}

run_kea2() {
  n="$1"; mins="$2"; steps="$3"
  result="$OUT/kea2/attempt-$n"
  mkdir -p "$result"
  log="$OUT/logs/kea2-attempt-$n.log"
  (cd "$RUNNER_TEMP/kea2-project" && kea2 run --serial "$ADB_SERIAL" -p "$APP_ID" \
    --running-minutes "$mins" --max-step "$steps" --throttle 500 \
    --profile-period 20 --take-screenshots --pre-failure-screenshots 8 \
    --post-failure-screenshots 5 --output-dir "$result") > "$log" 2>&1
}

echo "Mila Browse self-healing exploration on API 36" > "$OUT/STARTED.txt"
echo "APK=$APK APP_ID=$APP_ID SERIAL=$ADB_SERIAL" >> "$OUT/STARTED.txt"

# APK install: recover ADB and retry once before recording an unresolved failure.
if [ -n "$REAL_ADB" ] && adb_recover && [ -s "$APK" ]; then
  if "$REAL_ADB" -s "$ADB_SERIAL" install -r -g "$APK" > "$OUT/logs/apk-install-1.log" 2>&1; then
    record apk-install 1 PASS 0 "exact PR debug APK installed"
  else
    rc=$?
    record apk-install 1 FAIL "$rc" "first install failed; retrying after ADB recovery"
    if adb_recover && "$REAL_ADB" -s "$ADB_SERIAL" install -r -g "$APK" > "$OUT/logs/apk-install-2.log" 2>&1; then
      record apk-install 2 RECOVERED 0 "install passed after recovery"
      RECOVERED=$((RECOVERED + 1))
    else
      rc=$?
      record apk-install 2 UNRESOLVED "$rc" "APK installation still failing"
      UNRESOLVED=$((UNRESOLVED + 1))
    fi
  fi
else
  record apk-install 1 UNRESOLVED 1 "ADB not ready or exact debug APK missing"
  UNRESOLVED=$((UNRESOLVED + 1))
fi

# Pierridotite crawl: retry on a recovered emulator, preserving both runs.
if [ -d "$PIERRI/scripts/android" ] && [ -n "$REAL_ADB" ] && [ -s "$APK" ]; then
  MAP_ONE="$OUT/pierridotite-map-attempt-1"
  if run_crawler 1 "$MAP_ONE" 180 12; then
    record pierridotite-map 1 PASS 0 "screen map and report generated"
  else
    rc=$?
    record pierridotite-map 1 FAIL "$rc" "first crawl failed; partial evidence retained, recovering"
    if adb_recover; then
      "$REAL_ADB" -s "$ADB_SERIAL" install -r -g "$APK" > "$OUT/logs/pierridotite-reinstall.log" 2>&1 || true
      if launch_app > "$OUT/logs/pierridotite-relaunch.log" 2>&1 && run_crawler 2 "$OUT/pierridotite-map-attempt-2" 120 8; then
        record pierridotite-map 2 RECOVERED 0 "second crawl passed after recovery"
        RECOVERED=$((RECOVERED + 1))
      else
        rc=$?
        record pierridotite-map 2 UNRESOLVED "$rc" "second crawl or app relaunch failed"
        UNRESOLVED=$((UNRESOLVED + 1))
      fi
    else
      record pierridotite-map 2 UNRESOLVED 1 "ADB did not recover for retry"
      UNRESOLVED=$((UNRESOLVED + 1))
    fi
  fi
else
  record pierridotite-map 0 SKIPPED 127 "Pierridotite, ADB or APK unavailable"
  UNRESOLVED=$((UNRESOLVED + 1))
fi

# Maestro replays continue independently. Every failed trace is retried once.
if [ -d "$ECR" ] && [ -d "$PIERRI/scripts" ] && command -v node >/dev/null 2>&1 && command -v maestro >/dev/null 2>&1; then
  for map_dir in "$OUT/pierridotite-map-attempt-1" "$OUT/pierridotite-map-attempt-2"; do
    [ -d "$map_dir" ] || continue
    for folder in "$map_dir"/map-*; do
      [ -d "$folder" ] && [ -s "$folder/trace.json" ] || continue
      REPLAY_COUNT=$((REPLAY_COUNT + 1))
      name="$(basename "$map_dir")-$(basename "$folder")"
      if run_replay "$folder" "$OUT/logs/maestro-$name-1.log"; then
        record_replay "$name" PASS 0 "first replay passed"
      else
        rc=$?
        record_replay "$name" FAIL "$rc" "first replay failed; retrying after device recovery"
        [ -s "$folder/replay.json" ] && cp "$folder/replay.json" "$folder/replay-first-attempt.json" || true
        if adb_recover && launch_app > "$OUT/logs/maestro-$name-relaunch.log" 2>&1; then
          if run_replay "$folder" "$OUT/logs/maestro-$name-2.log"; then
            record_replay "$name" RECOVERED 0 "second replay passed after recovery"
            RECOVERED=$((RECOVERED + 1))
          else
            rc=$?
            record_replay "$name" UNRESOLVED "$rc" "replay still failed after recovery"
            UNRESOLVED=$((UNRESOLVED + 1))
          fi
        else
          record_replay "$name" UNRESOLVED 1 "device/app recovery failed"
          UNRESOLVED=$((UNRESOLVED + 1))
        fi
      fi
    done
  done
  [ "$REPLAY_COUNT" -gt 0 ] || record_replay none SKIPPED 0 "crawler produced no replayable traces"
else
  record_replay all SKIPPED 127 "Maestro, Node, ECR or Pierridotite unavailable"
  UNRESOLVED=$((UNRESOLVED + 1))
fi

# Kea2/Fastbot still runs after crawler/replay failures; retry once after recovery.
if command -v kea2 >/dev/null 2>&1 && [ -n "$REAL_ADB" ]; then
  mkdir -p "$RUNNER_TEMP/kea2-project"
  if (cd "$RUNNER_TEMP/kea2-project" && kea2 init) > "$OUT/logs/kea2-init.log" 2>&1 || [ -d "$RUNNER_TEMP/kea2-project/configs" ]; then
    if run_kea2 1 5 300; then
      echo 0 > "$OUT/kea2-first-exit.txt"
      record kea2-fastbot 1 PASS 0 "first fuzz session completed"
    else
      rc=$?
      echo "$rc" > "$OUT/kea2-first-exit.txt"
      record kea2-fastbot 1 FAIL "$rc" "first fuzz failed; preserving results and recovering"
      if adb_recover && launch_app > "$OUT/logs/kea2-relaunch.log" 2>&1; then
        if run_kea2 2 2 120; then
          echo 0 > "$OUT/kea2-second-exit.txt"
          record kea2-fastbot 2 RECOVERED 0 "short fuzz session passed after recovery; first findings retained"
          RECOVERED=$((RECOVERED + 1))
        else
          rc=$?
          echo "$rc" > "$OUT/kea2-second-exit.txt"
          record kea2-fastbot 2 UNRESOLVED "$rc" "second fuzz session also failed"
          UNRESOLVED=$((UNRESOLVED + 1))
        fi
      else
        echo adb-recovery-failed > "$OUT/kea2-second-exit.txt"
        record kea2-fastbot 2 UNRESOLVED 1 "ADB/app recovery failed"
        UNRESOLVED=$((UNRESOLVED + 1))
      fi
    fi
  else
    record kea2-fastbot 0 UNRESOLVED 1 "Kea2 project setup failed"
    UNRESOLVED=$((UNRESOLVED + 1))
  fi
else
  record kea2-fastbot 0 SKIPPED 127 "Kea2 command or ADB unavailable"
  UNRESOLVED=$((UNRESOLVED + 1))
fi

if [ -n "$REAL_ADB" ]; then
  "$REAL_ADB" -s "$ADB_SERIAL" logcat -d -t 20000 > "$OUT/logcat-final.txt" 2>&1 || true
  "$REAL_ADB" -s "$ADB_SERIAL" devices -l > "$OUT/adb-devices-final.txt" 2>&1 || true
fi

python3 - "$OUT" "$RECOVERED" "$UNRESOLVED" <<'PY'
import json, re, sys
from pathlib import Path
out = Path(sys.argv[1])
recovered, unresolved = int(sys.argv[2]), int(sys.argv[3])
stages, replays = [], []
for line in (out / "stages.tsv").read_text(encoding="utf-8", errors="replace").splitlines():
    p = line.split("\t", 4)
    if len(p) == 5:
        stages.append(dict(stage=p[0], attempt=p[1], status=p[2], exit_code=p[3], detail=p[4]))
for line in (out / "maestro.tsv").read_text(encoding="utf-8", errors="replace").splitlines():
    p = line.split("\t", 3)
    if len(p) == 4:
        replays.append(dict(trace=p[0], status=p[1], exit_code=p[2], detail=p[3]))
screens, issues, blocked, kea = [], [], [], []
for folder in sorted(out.glob("pierridotite-map-attempt-*")):
    p = folder / "findings.json"
    if not p.is_file():
        continue
    try:
        data = json.loads(p.read_text(encoding="utf-8"))
    except Exception as exc:
        issues.append(dict(source=folder.name, severity="test-data", title=f"findings.json parse error: {exc}"))
        continue
    screens += [dict(attempt=folder.name, **x) for x in data.get("screens_found", [])]
    issues += [dict(source=folder.name, **x) for x in data.get("issues", [])]
    blocked += [dict(source=folder.name, **x) for x in data.get("blocked", [])]
for p in sorted((out / "kea2").rglob("*.json")):
    try:
        kea.append(dict(file=str(p.relative_to(out)), result=json.loads(p.read_text(encoding="utf-8", errors="replace"))))
    except Exception:
        pass
pngs = sorted(p for p in out.rglob("*.png") if p.is_file())
pattern = re.compile(r"FATAL EXCEPTION|ANR in |has died|Process .* has died|CRASH|Traceback|AssertionError", re.I)
errors = []
for p in sorted((out / "logs").glob("*.log")) + [out / "logcat-final.txt"]:
    if p.is_file():
        for n, line in enumerate(p.read_text(encoding="utf-8", errors="replace").splitlines(), 1):
            if pattern.search(line):
                errors.append(dict(file=str(p.relative_to(out)), line=n, text=line[:500]))
seen, unique = set(), []
for x in issues:
    key = (x.get("title"), x.get("severity"), tuple(x.get("screens", [])))
    if key not in seen:
        seen.add(key); unique.append(x)
overall = "PASS"
if unresolved or unique or blocked or errors:
    overall = "FAIL"
elif recovered:
    overall = "PASS_WITH_RECOVERY"
result = dict(overall_status=overall, recovered_attempts=recovered, unresolved_stages=unresolved,
              screens_found=screens, app_findings=unique, blocked_forms=blocked, maestro_replays=replays,
              kea2_json_results=kea, crash_anr_assertion_log_matches=errors,
              screenshots=[str(p.relative_to(out)) for p in pngs], stages=stages)
(out / "findings-all.json").write_text(json.dumps(result, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
lines = ["# Mila Browse — Complete deep UI exploration report", "", f"**Overall status: {overall}**", "",
 f"- Screens discovered: {len(screens)}", f"- App issue records: {len(unique)}", f"- Blocked forms: {len(blocked)}",
 f"- Maestro traces attempted: {len(replays)}",
 f"- Replays recovered: {sum(x['status']=='RECOVERED' for x in replays)}",
 f"- Unresolved replay failures: {sum(x['status']=='UNRESOLVED' for x in replays)}",
 f"- Kea2 JSON result files: {len(kea)}", f"- Crash/ANR/assertion log matches: {len(errors)}",
 f"- Screenshots captured: {len(pngs)}", f"- Successful automatic recoveries: {recovered}",
 f"- Unresolved stages: {unresolved}", "", "## Stage results", ""]
for x in stages:
    lines.append(f"- **{x['stage']} / attempt {x['attempt']} — {x['status']}** (exit {x['exit_code']}): {x['detail']}")
lines += ["", "## Every screen discovered", ""]
lines += [f"- **{x.get('name','Unnamed')}** — {x.get('path','(path unavailable)')} — {', '.join(x.get('screens',[]))}" for x in screens] or ["- No screen map was generated; inspect partial screenshots/logs."]
lines += ["", "## App findings", ""]
lines += [f"- **{x.get('severity','unclassified')} — {x.get('title','Untitled')}** — {', '.join(x.get('screens',[]))}" for x in unique] or ["- None recorded by crawler."]
lines += ["", "## Blocked forms", ""]
lines += [f"- **{x.get('name','Unnamed')}** — {x.get('path','(path unavailable)')} — {', '.join(x.get('screens',[]))}" for x in blocked] or ["- None recorded."]
lines += ["", "## Maestro replay results", ""]
lines += [f"- **{x['trace']} — {x['status']}** (exit {x['exit_code']}): {x['detail']}" for x in replays] or ["- No replayable traces were produced."]
lines += ["", "## Crash, ANR and assertion matches", ""]
lines += [f"- {x['file']}:{x['line']} — {x['text']}" for x in errors] or ["- No matching markers found in retained logs."]
lines += ["", "## Screenshot inventory", ""] + [f"- {x}" for x in result["screenshots"]]
lines += ["", "## Kea2/Fastbot JSON results", ""] + [f"- {x['file']}" for x in kea]
lines += ["", "## Recovery policy", "",
 "- Failed crawl/replay/fuzz stages are retried after ADB/app recovery; first-attempt evidence is retained.",
 "- The crawler avoids destructive actions and does not scroll below the fold.",
 "- This workflow repairs test-runner/device state and retries paths. It does not silently edit Mila Browse source code; app changes must use the captured evidence.",
 "- This additional exploration runs on API 36 only; the existing API 31/36/37 matrix remains separate.", ""]
(out / "DEEP_QA_REPORT.md").write_text("\n".join(lines), encoding="utf-8")
(out / "OVERALL_STATUS.txt").write_text(overall + "\n", encoding="utf-8")
print(f"OVERALL_STATUS={overall}")
print(f"SCREENS={len(screens)} FINDINGS={len(unique)} BLOCKED_FORMS={len(blocked)} REPLAYS={len(replays)} SCREENSHOTS={len(pngs)}")
PY

cat "$OUT/DEEP_QA_REPORT.md"
echo "All stages finished; report and evidence will be uploaded before the final pass/fail gate."
exit 0
