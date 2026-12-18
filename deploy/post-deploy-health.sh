#!/usr/bin/env bash
# QR-20 — post-deploy Postgres + gateway probe. Fail-closed. Never prints secrets.
# Runs on the host after remote-up (production or isolated rehearsal).
set -euo pipefail

ROOT="${KARTE_ROOT:-/opt/karte}"
SKIP_COMPOSE="${KARTE_HEALTH_SKIP_COMPOSE:-0}"

log() { printf '[karte-health] %s\n' "$*"; }
die() { printf '[karte-health] ERROR: %s\n' "$*" >&2; exit 1; }

# Redact credential-looking assignments and common bearer/token shapes from stdin.
redact() {
  sed -E \
    -e 's/([Pp][Aa][Ss][Ss][Ww][Oo][Rr][Dd]|[Tt][Oo][Kk][Ee][Nn]|[Ss][Ee][Cc][Rr][Ee][Tt]|[Kk][Ee][Yy]|[Cc][Rr][Ee][Dd][Ee][Nn][Tt][Ii][Aa][Ll])(=[[:space:]]*|:)[^[:space:]&"]+/\1\2[REDACTED]/g' \
    -e 's/(Authorization:[[:space:]]*[Bb]earer[[:space:]]+)[^[:space:]]+/\1[REDACTED]/g' \
    -e 's/\b(ghp|gho|ghu|ghs|ghr)_[A-Za-z0-9_]{20,}/[REDACTED_GH_TOKEN]/g' \
    -e 's/\b(sk-|AKIA)[A-Za-z0-9\/+=]{16,}/[REDACTED_KEY]/g'
}

# HTTP-only rehearsals (CI dead probe) skip the Compose root; production always cds.
if [[ "$SKIP_COMPOSE" != "1" ]]; then
  cd "$ROOT"
  if [[ -f .env ]]; then
    set -a
    # shellcheck disable=SC1091
    source .env
    set +a
  fi
  if [[ -f image.env ]]; then
    set -a
    # shellcheck disable=SC1091
    source image.env
    set +a
  fi
fi

COMPOSE=(docker compose)
if [[ -n "${COMPOSE_PROJECT_NAME:-}" ]]; then
  COMPOSE+=(-p "$COMPOSE_PROJECT_NAME")
fi
if [[ -f "$ROOT/docker-compose.yml" ]]; then
  COMPOSE+=(-f "$ROOT/docker-compose.yml")
fi

GATEWAY_BIND="${KARTE_GATEWAY_BIND:-127.0.0.1:8080}"
BASE="${KARTE_HEALTH_BASE:-http://${GATEWAY_BIND}}"
# After compose --wait, edge probes should be quick; keep headroom for cold starts.
TRIES="${KARTE_HEALTH_TRIES:-90}"
PG_USER="${POSTGRES_USER:-qr}"

need_cmd() { command -v "$1" >/dev/null 2>&1 || die "missing dependency: $1"; }
need_cmd curl

dump_diagnostics() {
  log "redacted diagnostics (compose ps / recent service logs)"
  if [[ "$SKIP_COMPOSE" == "1" ]]; then
    echo "--- compose diagnostics skipped (KARTE_HEALTH_SKIP_COMPOSE=1) ---" | redact >&2
    return
  fi
  {
    echo "--- compose ps ---"
    "${COMPOSE[@]}" ps 2>&1 || true
    echo "--- postgres health ---"
    "${COMPOSE[@]}" exec -T postgres pg_isready -U "$PG_USER" 2>&1 || true
    echo "--- content logs (tail) ---"
    "${COMPOSE[@]}" logs --no-color --tail=60 content 2>&1 || true
    echo "--- gateway logs (tail) ---"
    "${COMPOSE[@]}" logs --no-color --tail=40 gateway 2>&1 || true
  } | redact >&2
}

# Fail closed early if an app container exited or is crash-looping.
assert_app_running() {
  local svc="$1"
  [[ "$SKIP_COMPOSE" == "1" ]] && return 0
  local cid status
  cid="$("${COMPOSE[@]}" ps -q "$svc" 2>/dev/null || true)"
  if [[ -z "$cid" ]]; then
    dump_diagnostics
    die "$svc has no container — refuse further probes"
  fi
  status="$(docker inspect -f '{{.State.Status}}' "$cid" 2>/dev/null || true)"
  if [[ "$status" != "running" ]]; then
    dump_diagnostics
    die "$svc status=${status:-unknown} (not running) — refuse further probes"
  fi
}

if [[ "$SKIP_COMPOSE" != "1" ]]; then
  need_cmd docker
  docker compose version >/dev/null || die "docker compose unavailable"

  # --- Postgres must be healthy ---
  pg_ok=0
  for ((i = 1; i <= TRIES; i++)); do
    if "${COMPOSE[@]}" exec -T postgres pg_isready -U "$PG_USER" >/dev/null 2>&1; then
      pg_ok=1
      break
    fi
    sleep 2
  done
  if [[ "$pg_ok" != "1" ]]; then
    dump_diagnostics
    die "Postgres not ready (pg_isready failed)"
  fi
  log "OK postgres ready"

  for svc in content analytics desk; do
    assert_app_running "$svc"
  done
  log "OK content/analytics/desk containers running"
else
  log "SKIP compose/postgres checks (KARTE_HEALTH_SKIP_COMPOSE=1)"
fi

wait_http() {
  local path="$1" expect_re="$2" name="$3"
  local i code
  for ((i = 1; i <= TRIES; i++)); do
    if [[ "$SKIP_COMPOSE" != "1" && $((i % 5)) -eq 0 ]]; then
      assert_app_running content
    fi
    code="$(curl -sS -o /tmp/karte-health-body -w '%{http_code}' --max-time 5 "${BASE}${path}" 2>/dev/null || true)"
    if [[ "$code" =~ ^($expect_re)$ ]]; then
      log "OK $name → HTTP $code"
      return 0
    fi
    sleep 2
  done
  dump_diagnostics
  # Body may contain app HTML only; still redact before any echo.
  body_snip="$(head -c 120 /tmp/karte-health-body 2>/dev/null | redact || true)"
  die "$name failed: path=$path last_http=${code:-none} body=${body_snip:-}"
}

log "probing gateway at $BASE (tries=$TRIES)"
wait_http "/" "200" "content via gateway"
wait_http "/places/cafe/" "200" "place page via gateway"
wait_http "/manage/login" "200|302|303" "desk via gateway"

# Edge must still deny actuator/internal (QR-14); treat unexpected exposure as deploy failure.
for path in /internal/companies /actuator/health; do
  code="$(curl -sS -o /dev/null -w '%{http_code}' --max-time 5 "${BASE}${path}" 2>/dev/null || true)"
  [[ "$code" == "403" ]] || {
    dump_diagnostics
    die "gateway must 403 $path (got HTTP ${code:-none})"
  }
  log "OK gateway denies $path → HTTP 403"
done

log "ACCEPTANCE PASS — post-deploy health"
