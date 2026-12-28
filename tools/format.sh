#!/usr/bin/env bash
# Puts all Java code into the one shape used here (.clang-format). "tools/format.sh check" only looks. Needs clang-format 18 or newer.
set -euo pipefail; cd "$(dirname "$0")/.."
command -v clang-format >/dev/null || { echo "clang-format is missing."; exit 1; }
mapfile -t files < <(find src radio/src tests -name '*.java' -not -path '*/build/*')
if [ "${1:-}" = check ]; then clang-format --style=file --dry-run --Werror "${files[@]}" && echo "ok  formatted"; else for _ in 1 2 3; do clang-format --style=file -i "${files[@]}"; done; fi   # it needs a second look at a few long lines
