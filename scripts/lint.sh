#!/bin/sh
# Check formatting; scripts/lint.sh --fix applies it.
set -eu
cd "$(dirname "$0")/.."
if [ "${1:-}" = "--fix" ]; then
  exec ./mvnw -q spotless:apply
fi
exec ./mvnw -q spotless:check
