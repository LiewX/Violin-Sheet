#!/usr/bin/env bash
set -eu
cd "$(git rev-parse --show-toplevel)"
index=$(mktemp)
trap 'rm -f "$index"' EXIT
cp "$(git rev-parse --git-dir)/index" "$index"
GIT_INDEX_FILE="$index" git -c core.safecrlf=false add -A
GIT_INDEX_FILE="$index" git write-tree
