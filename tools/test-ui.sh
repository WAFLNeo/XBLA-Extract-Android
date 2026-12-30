#!/usr/bin/env bash
# Runs the JVM (Robolectric) tests: real Activity, real DocumentsProvider, real extraction code.
set -euo pipefail
cd "$(dirname "$0")/.."

if [ ! -f "tools/fixtures/Synthetic Arcade Game" ]; then
    python3 tools/make_fixtures.py
fi

cd tools/uismoke
mvn -B -q test
