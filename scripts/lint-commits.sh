#!/bin/sh
# Lint the message of every commit in a range with the commit-msg hook.
# Usage: scripts/lint-commits.sh <range>    e.g. scripts/lint-commits.sh dev..HEAD
set -eu
[ $# -gt 0 ] || { echo "Usage: scripts/lint-commits.sh <range>" >&2; exit 2; }
hook="$(cd "$(dirname "$0")/.." && pwd)/.githooks/commit-msg"

commits=$(git rev-list --reverse --no-merges "$@") || exit 2
message=$(mktemp)
trap 'rm -f "$message"' EXIT

status=0
for commit in $commits; do
  git log -1 --format=%B "$commit" >"$message"
  any_length=0
  case "$(git log -1 --format=%ae "$commit")" in
    *'dependabot[bot]@users.noreply.github.com') any_length=1 ;;
  esac
  if ! MII_COMMIT_STRICT=1 MII_COMMIT_ANY_LENGTH=$any_length sh "$hook" "$message"; then
    echo "in commit $commit" >&2
    status=1
  fi
done
exit $status
