#!/bin/sh
# Run all tests. Extra arguments go to Maven, e.g. -Dtest=UserRepositoryTest
set -eu
cd "$(dirname "$0")/.."
exec ./mvnw -q test "$@"
