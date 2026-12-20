#!/bin/sh
# Test the git hooks with good and bad examples, in a throwaway repository.
set -eu
root=$(cd "$(dirname "$0")/.." && pwd)

# Keep the caller's repository and git settings out of the test.
unset $(git rev-parse --local-env-vars)
export GIT_CONFIG_GLOBAL=/dev/null GIT_CONFIG_NOSYSTEM=1

tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
failures=0

# expect <pass|fail> <description> <command...>
expect() {
  want=$1
  name=$2
  shift 2
  if "$@" >"$tmp/output" 2>&1; then got=pass; else got=fail; fi
  if [ "$got" != "$want" ]; then
    echo "FAILED: $name (wanted $want, got $got)"
    cat "$tmp/output"
    failures=$((failures + 1))
  fi
}

message() {
  printf '%s\n' "$1" >"$tmp/message"
  sh "$root/.githooks/commit-msg" "$tmp/message"
}

long=$(printf '%072d' 0 | tr 0 a)

# Commit messages
for good in \
  "feat(post): publish scheduled posts automatically" \
  "build: add a plugin" \
  "feat(api)!: rename the token field" \
  "feat(post): add GET /posts/{id}/revisions endpoint" \
  "build(deps): bump actions/checkout from 6 to 7" \
  "fix(auth): $long" \
  "fixup! feat(post): add a thing" \
  "Merge branch 'dev' into feat/1-thing"; do
  expect pass "message: $good" message "$good"
done
expect pass "message with body, footer and git comments" message "docs: add a guide

Explains why.

Refs #2
# Please enter the commit message"

for bad in \
  "add a thing" \
  "feature(post): add a thing" \
  "feat(blog): add a thing" \
  "feat (post): add a thing" \
  "feat(post):add a thing" \
  "feat(post):  add a thing" \
  "Feat(post): add a thing" \
  "feat(post): Add a thing" \
  "feat(post): add a thing." \
  "fix(auth): a$long" \
  "Revert \"feat(post): add a thing\""; do
  expect fail "message: $bad" message "$bad"
done
expect fail "message without blank line before the body" message "docs: add a guide
Explains why."

# Real commits through the installed hooks
repo="$tmp/repo"
git init -q "$repo"
cp -r "$root/.githooks" "$repo/.githooks"
mkdir "$repo/scripts"
cp "$root/scripts/setup.sh" "$root/scripts/lint-commits.sh" "$repo/scripts/"
cd "$repo"
git config user.name test
git config user.email test@example.invalid
export MII_HOOKS_NO_GITLEAKS=1

expect pass "setup.sh installs the hooks" sh scripts/setup.sh
expect pass "hooksPath is set in the repository" test "$(git config --local core.hooksPath)" = .githooks

echo one >file.txt
git add .
expect fail "commit with a bad message is rejected" git commit -qm "Bad message."
expect pass "commit with a good message is accepted" git commit -qm "chore: add files"

# commit_file <path> <line>: stage one file and try to commit it, then clean up.
commit_file() {
  mkdir -p "$(dirname "$1")"
  printf '%s\n' "$2" >"$1"
  git add -f "$1"
  if git commit -qm "chore: add a file"; then
    return 0
  fi
  git rm -qf "$1"
  return 1
}

# The fake secrets are assembled here so that no scanner flags this file.
expect fail "AWS access key" commit_file a.txt "key = AKIA""ABCDEFGHIJKLMNOP"
expect fail "private key" commit_file b.txt "-----BEGIN ""RSA PRIVATE KEY-----"
expect fail "GitHub token" commit_file c.txt "ghp_""abcdefghijklmnopqrstuvwxyz0123456789"
expect fail "password in configuration" commit_file app.yml "password: ""s3cretvalue99"
expect fail ".env file" commit_file .env "PORT=8080"
expect fail ".env file in a folder" commit_file deploy/.env.prod "PORT=8080"
expect pass ".env.example" commit_file .env.example "DB_PASSWORD=change-me"
expect pass "password from the environment" commit_file ok.yml 'password: ${DB_PASSWORD:mii}'
expect pass "password in a test resource" commit_file src/test/resources/t.yml "password: ""s3cretvalue99"
expect pass "line marked gitleaks:allow" commit_file d.txt "AKIA""QRSTUVWXYZABCDEF # gitleaks:allow"

# Spotless runs only when Java or pom.xml is staged. mvnw is a stand-in here.
printf '#!/bin/sh\nexit 1\n' >mvnw
chmod +x mvnw
expect fail "format check fails on Java" commit_file A.java "class A {}"
expect pass "format check is skipped for other files" commit_file e.txt "text"
printf '#!/bin/sh\nexit 0\n' >mvnw
expect pass "format check passes on Java" commit_file B.java "class B {}"

# gitleaks is used when present. It is a stand-in here.
mkdir "$tmp/bin"
printf '#!/bin/sh\n[ "$2" = --help ] && exit 0\necho "$@" >>"%s/gitleaks-calls"\nexit 1\n' "$tmp" \
  >"$tmp/bin/gitleaks"
chmod +x "$tmp/bin/gitleaks"
unset MII_HOOKS_NO_GITLEAKS
old_path=$PATH
PATH="$tmp/bin:$PATH"
expect fail "gitleaks finding blocks the commit" commit_file f.txt "text"
expect pass "gitleaks was called on staged changes" grep -q -- --staged "$tmp/gitleaks-calls"
PATH=$old_path

# Commit range lint, as CI runs it
expect pass "lint of good history" sh scripts/lint-commits.sh HEAD
git commit -q --allow-empty --no-verify -m "fixup! chore: add files"
expect fail "lint rejects a fixup commit" sh scripts/lint-commits.sh HEAD~1..HEAD
git commit -q --allow-empty --no-verify -m "build(deps): bump $long"
expect fail "lint rejects a long summary" sh scripts/lint-commits.sh HEAD~1..HEAD
git commit -q --allow-empty --no-verify -m "build(deps): bump $long" \
  --author "dependabot[bot] <1+dependabot[bot]@users.noreply.github.com>"
expect pass "lint allows a long Dependabot summary" sh scripts/lint-commits.sh HEAD~1..HEAD
expect fail "lint fails on an unknown range" sh scripts/lint-commits.sh no-such-ref..HEAD

if [ "$failures" -gt 0 ]; then
  echo "$failures hook test(s) failed"
  exit 1
fi
echo "All hook tests passed"
