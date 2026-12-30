#!/usr/bin/env bash
# Unified CI & local verification script for Project_Waifu_Android.
# Usage:
#   bash tools/check.sh            # Run core + app checks
#   bash tools/check.sh core       # Run pure JVM :core unit tests
#   bash tools/check.sh app        # Run unit tests, debug APK build, and lintDebug
set -euo pipefail
cd "$(dirname "$0")/.."

core() {
  ./gradlew :core:test --no-daemon --stacktrace
}

app() {
  ./gradlew :app:testDebugUnitTest :app:assembleDebug :app:lintDebug --no-daemon --stacktrace
}

steps=("$@")
[ ${#steps[@]} -eq 0 ] && steps=(core app)

for s in "${steps[@]}"; do
  case "$s" in
    core|app)
      echo "== Running check: $s =="
      "$s"
      ;;
    *)
      echo "Unknown check target: $s (choose from: core, app)" >&2
      exit 2
      ;;
  esac
done
