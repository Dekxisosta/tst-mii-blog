#!/bin/sh
# Install the git hooks in this repository. Run once per clone.
# Writes core.hooksPath to the repository's own config, never the global one.
set -eu
cd "$(dirname "$0")/.."
git config --local core.hooksPath .githooks
chmod +x .githooks/*
echo "Git hooks installed from .githooks"
