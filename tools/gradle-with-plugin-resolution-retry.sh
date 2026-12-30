#!/usr/bin/env bash
# Retry transient Gradle plugin-marker resolution failures (Android/Kotlin plugins).
# Compilation, lint, test and unrelated dependency failures remain immediately fatal.
set -euo pipefail

if (( $# < 2 )); then
  echo "Usage: $0 <aggregate-log-path> <gradle-task> [<gradle-task> ...]" >&2
  exit 2
fi

aggregate_log="$1"
shift
max_attempts=4
mkdir -p "$(dirname "$aggregate_log")"
: > "$aggregate_log"

for attempt in $(seq 1 "$max_attempts"); do
  attempt_log="${aggregate_log%.log}-attempt-${attempt}.log"
  echo "Gradle attempt ${attempt}/${max_attempts}: $*" | tee "$attempt_log"

  set +e
  gradle --no-daemon --parallel --max-workers=4 --build-cache --stacktrace "$@" 2>&1 | tee -a "$attempt_log"
  gradle_status=${PIPESTATUS[0]}
  set -e

  cat "$attempt_log" >> "$aggregate_log"
  if (( gradle_status == 0 )); then
    echo "Gradle completed successfully on attempt ${attempt}." | tee -a "$aggregate_log"
    exit 0
  fi

  retryable_plugin_marker_failure=false
  retryable_plugin_name=""
  retryable_repository_http_failure=false

  # Gradle can report temporary Google Maven / Plugin Portal failures as an
  # unresolved plugin marker ("Plugin [id: ...] was not found"). Match the
  # failure by its structure, not by a hard-coded AGP/Kotlin version.
  if grep -Fq "Plugin [id:" "$attempt_log" && grep -Fq "was not found" "$attempt_log"; then
    retryable_plugin_marker_failure=true
    plugin_line="$(grep -F "Plugin [id:" "$attempt_log" | head -n 1 || true)"
    retryable_plugin_name="${plugin_line#*Plugin [id: }"
    retryable_plugin_name="${retryable_plugin_name%%,*}"
    [[ -n "$retryable_plugin_name" ]] || retryable_plugin_name="Gradle plugin marker"
  fi

  # Maven Central and Google Maven occasionally throttle parallel GitHub
  # runners. Retry only explicit transient HTTP responses; compilation,
  # lint findings, failing tests and unresolved coordinates remain fatal.
  if grep -Eiq 'status code (429|502|503|504)|Too Many Requests|HTTP/[0-9.]+ (429|502|503|504)|Bad Gateway|Service Unavailable|Gateway Time-out' "$attempt_log"; then
    retryable_repository_http_failure=true
  fi

  if (( attempt < max_attempts )) && [[ "$retryable_plugin_marker_failure" == true ]]; then
    echo "Transient ${retryable_plugin_name} plugin marker resolution failure; retrying in 12 seconds." | tee -a "$aggregate_log"
    sleep 12
    continue
  fi

  if (( attempt < max_attempts )) && [[ "$retryable_repository_http_failure" == true ]]; then
    retry_delay=$((15 * attempt))
    echo "Transient Maven/Google Maven HTTP throttling or gateway error; retrying in ${retry_delay} seconds (attempt ${attempt}/${max_attempts})." | tee -a "$aggregate_log"
    sleep "$retry_delay"
    continue
  fi

  echo "Gradle failed with exit code ${gradle_status}; failure was not a recognized transient plugin or repository HTTP error." | tee -a "$aggregate_log"
  exit "$gradle_status"
done

echo "Gradle did not succeed within ${max_attempts} attempts." | tee -a "$aggregate_log"
exit 1
