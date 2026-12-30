#!/usr/bin/env bash
# Runs the full emulator acceptance script and always prints its tail.
# Failing lines are also emitted as workflow annotations for fast reading.
set -u
APK_PATH="${1:?Pass app-debug.apk}"
LOG_FILE="/tmp/mila-smoke.log"
smoke_status=0
bash tools/rebuild-v1-smoke-test.sh "$APK_PATH" > "$LOG_FILE" 2>&1 || smoke_status=$?
tail -n 80 "$LOG_FILE" || true
if [ "$smoke_status" -ne 0 ]; then
  # GitHub keeps at most 10 annotations per step, so emit only the last lines.
  tail -n 9 "$LOG_FILE" | sed 's/^/::error::/' || true
fi
exit "$smoke_status"
