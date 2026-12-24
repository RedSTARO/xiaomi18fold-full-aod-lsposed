#!/usr/bin/env bash
# Install only. Configure scope and reload targets manually in LSPosed.
set -euo pipefail
SERIAL="${1:-${ANDROID_SERIAL:-}}"
if [[ -z "$SERIAL" || $# -gt 1 ]]; then
    echo 'Usage: scripts/deploy.sh <adb_serial> (or set ANDROID_SERIAL)' >&2
    exit 2
fi
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
"${GRADLE:-gradle}" -p "$ROOT" :app:assembleDebug --console=plain -q
adb -s "$SERIAL" install -r "$ROOT/app/build/outputs/apk/debug/app-debug.apk"
