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

# QR-14: refuse blank or development-default credentials before containers start.
require_secret() {
  local name="$1" value="${2:-}"
  if [[ -z "$value" ]]; then
    echo "Refusing start: $name is blank or unset in $ROOT/.env" >&2
    exit 1
  fi
}

require_secret POSTGRES_PASSWORD "${POSTGRES_PASSWORD:-}"
require_secret INTERNAL_TOKEN "${INTERNAL_TOKEN:-}"
require_secret MANAGE_PASSWORD "${MANAGE_PASSWORD:-}"

if [[ "${INTERNAL_TOKEN}" == "dev-internal-token" ]]; then
  echo "Refusing start: INTERNAL_TOKEN must not be the development default" >&2
  exit 1
fi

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

# Bring Postgres up first so existing volumes can receive confined roles before apps start.
"${COMPOSE[@]}" up -d postgres
if ! "${COMPOSE[@]}" up -d --wait postgres 2>/dev/null; then
  for ((i = 1; i <= 60; i++)); do
    if "${COMPOSE[@]}" exec -T postgres pg_isready -U "${POSTGRES_USER:-qr}" >/dev/null 2>&1; then
      break
    fi
    sleep 1
  done
fi

ENSURE_ROLES="$ROOT/ensure-db-roles.sh"
if [[ ! -x "$ENSURE_ROLES" ]]; then
  echo "Missing executable $ENSURE_ROLES (CD should sync deploy/ensure-db-roles.sh)" >&2
  exit 1
fi
KARTE_ROOT="$ROOT" COMPOSE_PROJECT_NAME="${COMPOSE_PROJECT_NAME:-}" \
  POSTGRES_USER="${POSTGRES_USER:-qr}" POSTGRES_PASSWORD="$POSTGRES_PASSWORD" \
  bash "$ENSURE_ROLES"

# Wait for app healthchecks (up to ~3 min) so gateway is not recreated against a dead content.
WAIT_TIMEOUT="${KARTE_COMPOSE_WAIT_TIMEOUT:-180}"
echo "Starting app containers (wait-timeout=${WAIT_TIMEOUT}s for healthy)…"
"${COMPOSE[@]}" up -d --remove-orphans --wait --wait-timeout "$WAIT_TIMEOUT" content analytics desk

# Nginx resolves upstream hostnames at start; recreate only when apps or nginx.conf changed.
nginx_sha="$(sha256sum "$ROOT/gateway/nginx.conf" | awk '{print $1}')"
app_ids="$("${COMPOSE[@]}" ps -q content analytics desk 2>/dev/null | sort | tr '\n' ',' || true)"
prev_nginx="$(cat "$ROOT/.last-nginx.sha" 2>/dev/null || true)"
prev_apps="$(cat "$ROOT/.last-app-ids" 2>/dev/null || true)"
if [[ "$nginx_sha" != "$prev_nginx" || "$app_ids" != "$prev_apps" || -z "$prev_apps" ]]; then
  echo "Recreating gateway (nginx.conf or app container IDs changed)"
  "${COMPOSE[@]}" up -d --force-recreate --no-deps gateway
else
  echo "Gateway config and upstream IDs unchanged — ensuring gateway is up without force-recreate"
  "${COMPOSE[@]}" up -d --no-deps gateway
fi
printf '%s\n' "$nginx_sha" >"$ROOT/.last-nginx.sha"
printf '%s\n' "$app_ids" >"$ROOT/.last-app-ids"

docker image prune -f >/dev/null || true

GATEWAY_BIND="${KARTE_GATEWAY_BIND:-127.0.0.1:8080}"
echo "Karte containers started (tag=${KARTE_IMAGE_TAG}). Gateway on ${GATEWAY_BIND} — probing health before success."

# QR-20: fail closed if Postgres or gateway routes are unhealthy (no secrets in probe logs).
HEALTH="$ROOT/post-deploy-health.sh"
if [[ ! -x "$HEALTH" ]]; then
  echo "Missing executable $HEALTH (CD should sync deploy/post-deploy-health.sh) — refusing healthy deploy" >&2
  exit 1
fi
KARTE_ROOT="$ROOT" COMPOSE_PROJECT_NAME="${COMPOSE_PROJECT_NAME:-}" \
  KARTE_GATEWAY_BIND="$GATEWAY_BIND" \
  bash "$HEALTH"

echo "Karte is up (tag=${KARTE_IMAGE_TAG}). Gateway on ${GATEWAY_BIND} — point Caddy at it (see Caddyfile.snippet)."
