#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
TEMP="$(mktemp -d)"
trap 'rm -rf "$TEMP"' EXIT
kotlinc "$ROOT"/engine/src/main/kotlin/de/dartvision/neo/domain/*.kt "$ROOT"/tools/RunCoreChecks.kt -include-runtime -d "$TEMP/neo-checks.jar"
java -jar "$TEMP/neo-checks.jar"
