#!/usr/bin/env bash
# Retry only transient Kotlin Compose plugin marker resolution failures.
# All compile, lint, test and unrelated dependency failures remain immediately fatal.
set -uo pipefail

if (( $# < 2 )); then
  echo "Usage: $0 <aggregate-log-path> <gradle-task> [<gradle-task> ...]" >&2
  exit 2
fi

aggregate_log="$1"
shift
max_attempts=3
mkdir -p "$(dirname "$aggregate_log")"
: > "$aggregate_log"

for attempt in $(seq 1 "$max_attempts"); do
  attempt_log="${aggregate_log%.log}-attempt-${attempt}.log"
  echo "Gradle attempt ${attempt}/${max_attempts}: $*" | tee "$attempt_log"

  set +e
  gradle --no-daemon --stacktrace "$@" 2>&1 | tee -a "$attempt_log"
  gradle_status=${PIPESTATUS[0]}
  set -e

  cat "$attempt_log" >> "$aggregate_log"
  if (( gradle_status == 0 )); then
    echo "Gradle completed successfully on attempt ${attempt}." | tee -a "$aggregate_log"
    exit 0
  fi

  retryable_plugin_marker_failure=false
  if grep -Fq "Plugin [id:" "$attempt_log" && grep -Fq "was not found" "$attempt_log"; then
    if grep -Fq "org.jetbrains.kotlin.plugin.compose" "$attempt_log" &&
       grep -Fq "2.5.0" "$attempt_log"; then
      retryable_plugin_marker_failure=true
      retryable_plugin_name="Kotlin Compose 2.5.0"
    elif grep -Fq "com.android.application" "$attempt_log" &&
         grep -Fq "9.5.0" "$attempt_log"; then
      retryable_plugin_marker_failure=true
      retryable_plugin_name="Android Gradle Plugin 9.5.0"
    fi
  fi

  if (( attempt < max_attempts )) && [[ "$retryable_plugin_marker_failure" == true ]]; then
    echo "Transient ${retryable_plugin_name} plugin marker resolution failure; retrying in 12 seconds." | tee -a "$aggregate_log"
    sleep 12
    continue
  fi

  echo "Gradle failed with exit code ${gradle_status}; this was not a recognized transient plugin marker failure." | tee -a "$aggregate_log"
  exit "$gradle_status"
done

echo "Gradle did not succeed within ${max_attempts} attempts." | tee -a "$aggregate_log"
exit 1
