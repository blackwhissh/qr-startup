#!/usr/bin/env bash
# Runs on the production host after CD syncs /opt/karte.
set -euo pipefail

ROOT=/opt/karte
cd "$ROOT"

if [[ ! -f .env ]]; then
  echo "Missing $ROOT/.env — create it with at least:" >&2
  echo "  POSTGRES_PASSWORD=…" >&2
  echo "  INTERNAL_TOKEN=…" >&2
  echo "  MANAGE_PASSWORD=…" >&2
  exit 1
fi

if [[ ! -f image.env ]]; then
  echo "Missing $ROOT/image.env (CD should write KARTE_IMAGE_PREFIX / KARTE_IMAGE_TAG)" >&2
  exit 1
fi

set -a
# shellcheck disable=SC1091
source .env
# shellcheck disable=SC1091
source image.env
set +a

test -n "${KARTE_IMAGE_PREFIX:-}"
test -n "${KARTE_IMAGE_TAG:-}"

docker compose -f "$ROOT/docker-compose.yml" pull
docker compose -f "$ROOT/docker-compose.yml" up -d --remove-orphans
# Nginx resolves upstream hostnames at start; recreate gateway so it picks up new
# service IPs when app containers are replaced on deploy.
docker compose -f "$ROOT/docker-compose.yml" up -d --force-recreate --no-deps gateway
docker image prune -f >/dev/null || true

echo "Karte is up (tag=${KARTE_IMAGE_TAG}). Gateway on 127.0.0.1:8080 — point Caddy at it (see Caddyfile.snippet)."
