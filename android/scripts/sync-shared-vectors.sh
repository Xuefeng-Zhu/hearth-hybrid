#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ANDROID_DIR="$(cd "$SCRIPT_DIR/.." && pwd)"
SHARED_DIR="$(cd "$ANDROID_DIR/../shared" && pwd)"
DEST_DIR="$ANDROID_DIR/app/src/test/resources"

mkdir -p "$DEST_DIR"
cp "$SHARED_DIR/routing-policy.json" "$DEST_DIR/routing-policy.json"
cp "$SHARED_DIR/router-test-vectors.json" "$DEST_DIR/router-test-vectors.json"
cp "$SHARED_DIR/redaction-test-vectors.json" "$DEST_DIR/redaction-test-vectors.json"

echo "Synced shared JSON vectors into $DEST_DIR"
