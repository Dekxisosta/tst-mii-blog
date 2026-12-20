#!/bin/sh
# Run the app with a temporary PostgreSQL, without Docker.
# Usage: scripts/dev.sh [--] [--port <n>]
set -eu
port=8080
while [ $# -gt 0 ]; do
  case "$1" in
    --) shift ;;
    --port) port="$2"; shift 2 ;;
    *) echo "Usage: scripts/dev.sh [--] [--port <n>]" >&2; exit 2 ;;
  esac
done
cd "$(dirname "$0")/.."
exec ./mvnw -q spring-boot:test-run \
  -Dspring-boot.run.main-class=com.mii.blog.DevApplication \
  "-Dspring-boot.run.arguments=--server.port=$port --mii.site.base-url=http://localhost:$port"
