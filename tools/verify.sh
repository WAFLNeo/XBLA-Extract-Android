#!/usr/bin/env bash
# Compares the Java core port against the Python reference implementation on generated fixtures.
set -u
cd "$(dirname "$0")/.." || exit 1

OUT="$PWD/build/verify"
rm -rf "$OUT"
mkdir -p "$OUT/classes" "$OUT/ref" "$OUT/java"

python3 tools/make_fixtures.py >/dev/null || exit 1

javac --release 17 -Xlint:-options -d "$OUT/classes" \
    $(find app/src -path '*/core/*.java') tools/CoreTest.java || exit 1

fail=0
check() {
    if diff -r "$1" "$2" >"$OUT/diff.txt" 2>&1; then
        echo "  PASS: $3 ($(find "$1" -type f | wc -l) files, identical content)"
    else
        echo "  FAIL: $3"
        head -30 "$OUT/diff.txt"
        fail=1
    fi
}

run_stfs_case() {
    local input="$1" name="$2" label="$3"
    python3 reference/stfs_extract.py "$input" "$OUT/ref/$name" >/dev/null || fail=1
    python3 tools/clean_tree.py "$OUT/ref/$name"
    java -cp "$OUT/classes" dev.xbla.extract.core.CoreTest stfs "$input" "$OUT/java/$name" >"$OUT/$name.log" 2>&1 \
        || { echo "  java failed"; cat "$OUT/$name.log"; fail=1; }
    check "$OUT/ref/$name" "$OUT/java/$name" "$label"
}

STFS="$PWD/tools/fixtures/Synthetic Arcade Game"
STFS2="$PWD/tools/fixtures/No Arcade Info Game"
LIVE="$PWD/tools/fixtures/Live Package Game"
ISO="$PWD/tools/fixtures/Iso Game.iso"

echo "STFS package (CON, data start 0xC000)"
run_stfs_case "$STFS" stfs "CON extraction matches reference"
run_stfs_case "$STFS2" stfs2 "CON without ArcadeInfo.xml matches reference"

echo "STFS package (LIVE, data start 0xD000)"
run_stfs_case "$LIVE" live "LIVE extraction matches reference"

echo "ISO image"
python3 reference/xiso.py extract "$ISO" "$OUT/ref/iso" >/dev/null || fail=1
python3 tools/clean_tree.py "$OUT/ref/iso"
java -cp "$OUT/classes" dev.xbla.extract.core.CoreTest iso "$ISO" "$OUT/java/iso" >"$OUT/iso.log" 2>&1 \
    || { echo "  java failed"; cat "$OUT/iso.log"; fail=1; }
check "$OUT/ref/iso" "$OUT/java/iso" "ISO extraction matches reference"

echo "Cluster offset math"
python3 tools/ref_clusters.py > "$OUT/clusters.ref"
java -cp "$OUT/classes" dev.xbla.extract.core.CoreTest clusters > "$OUT/clusters.java" 2>&1
if diff "$OUT/clusters.ref" "$OUT/clusters.java" >/dev/null; then
    echo "  PASS: $(wc -l < "$OUT/clusters.ref") cluster offsets identical"
else
    echo "  FAIL: cluster offsets differ"
    diff "$OUT/clusters.ref" "$OUT/clusters.java" | head -10
    fail=1
fi

echo "Game names"
ref_names=$(python3 tools/ref_names.py "$STFS" "$STFS2")
java_names=$(cat "$OUT/stfs.log" "$OUT/stfs2.log" | grep "^game name: " | sed 's/^game name: //')
if [ "$ref_names" = "$java_names" ]; then
    echo "  PASS: $(echo "$java_names" | tr '\n' '|')"
else
    echo "  FAIL: reference='$ref_names' java='$java_names'"
    fail=1
fi

if [ $fail -eq 0 ]; then
    echo "ALL CHECKS PASSED"
else
    echo "FAILURES PRESENT"
fi
exit $fail
