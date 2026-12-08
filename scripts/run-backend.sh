#!/usr/bin/env sh
# Starts the Tradefy backend (Spring Boot, port 8082) after loading ".env".
# Usage (from the repository root):  sh scripts/run-backend.sh [profile]
#   e.g. sh scripts/run-backend.sh local   (H2 file database, no MySQL needed)
set -e
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"

if [ -f .env ]; then
  # Export non-empty KEY=VALUE lines; empty values keep the defaults of application.properties.
  while IFS= read -r line || [ -n "$line" ]; do
    line="$(printf '%s' "$line" | tr -d '\r')"
    case "$line" in ''|'#'*) continue ;; esac
    key="${line%%=*}"
    value="${line#*=}"
    [ "$key" = "$line" ] && continue
    value="$(printf '%s' "$value" | sed -e 's/^"//' -e 's/"$//')"
    [ -n "$value" ] && export "$key=$value"
  done < .env
  echo "Loaded settings from .env"
else
  echo "No .env file found: using the defaults of application.properties (see .env.example)."
fi

if [ -n "$1" ]; then
  exec sh ./mvnw spring-boot:run "-Dspring-boot.run.profiles=$1"
else
  exec sh ./mvnw spring-boot:run
fi
