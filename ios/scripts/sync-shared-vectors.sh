#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
IOS_DIR="$(cd "$SCRIPT_DIR/.." && pwd)"
SHARED_DIR="$(cd "$IOS_DIR/../shared" && pwd)"
DEST_DIR="$IOS_DIR/Tests/HearthCoreTests/Resources"

mkdir -p "$DEST_DIR"
cp "$SHARED_DIR/routing-policy.json" "$DEST_DIR/routing-policy.json"
cp "$SHARED_DIR/router-test-vectors.json" "$DEST_DIR/router-test-vectors.json"
cp "$SHARED_DIR/redaction-test-vectors.json" "$DEST_DIR/redaction-test-vectors.json"

echo "Synced shared JSON vectors into $DEST_DIR"
