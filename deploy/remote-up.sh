#!/usr/bin/env bash
# Runs on the production host after CD syncs /opt/karte.
# Isolated rehearsals may set KARTE_ROOT, COMPOSE_PROJECT_NAME, KARTE_SKIP_PULL,
# and KARTE_GATEWAY_BIND (see docs/isolated-release-rehearsal.md).
set -euo pipefail

ROOT="${KARTE_ROOT:-/opt/karte}"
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

COMPOSE=(docker compose)
if [[ -n "${COMPOSE_PROJECT_NAME:-}" ]]; then
  COMPOSE+=(-p "$COMPOSE_PROJECT_NAME")
fi
COMPOSE+=(-f "$ROOT/docker-compose.yml")

# Local isolated rehearsals build images on-host; skip registry pull there.
if [[ "${KARTE_SKIP_PULL:-}" == "1" ]]; then
  echo "KARTE_SKIP_PULL=1 — skipping image pull"
else
  "${COMPOSE[@]}" pull
fi
"${COMPOSE[@]}" up -d --remove-orphans
# Nginx resolves upstream hostnames at start; recreate gateway so it picks up new
# service IPs when app containers are replaced on deploy.
"${COMPOSE[@]}" up -d --force-recreate --no-deps gateway
docker image prune -f >/dev/null || true

GATEWAY_BIND="${KARTE_GATEWAY_BIND:-127.0.0.1:8080}"
echo "Karte is up (tag=${KARTE_IMAGE_TAG}). Gateway on ${GATEWAY_BIND} — point Caddy at it (see Caddyfile.snippet)."
