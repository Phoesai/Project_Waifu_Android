#!/usr/bin/env bash
set -euo pipefail

usage() {
    echo "Usage: $0 <core|app>" >&2
    exit 1
}

if [[ $# -ne 1 ]]; then
    usage
fi

TARGET="$1"

case "$TARGET" in
    core)
        ./gradlew :core:check --no-daemon --stacktrace
        ;;
    app)
        ./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug --no-daemon --stacktrace
        ;;
    *)
        echo "Error: Unknown target '$TARGET'." >&2
        usage
        ;;
esac
