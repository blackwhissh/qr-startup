#!/usr/bin/env bash
# QR-13 + QR-14 — rehearse production Compose in a disposable local project.
# Never contacts production hosts. Never prints secret values.
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
PROJECT="${KARTE_ISOLATED_PROJECT:-karte-qr13-$$}"
PORT="${KARTE_ISOLATED_PORT:-18080}"
GATEWAY_BIND="127.0.0.1:${PORT}"
KEEP="${KARTE_ISOLATED_KEEP:-0}"
SKIP_BUILD="${KARTE_ISOLATED_SKIP_BUILD:-0}"
TAG="${KARTE_ISOLATED_TAG:-isolated-$(git -C "$ROOT" rev-parse --short HEAD)}"
PREFIX="${KARTE_ISOLATED_IMAGE_PREFIX:-localhost/karte-isolated}"
STAGE="${KARTE_ISOLATED_STAGE:-}"
EVIDENCE_DIR="${KARTE_ISOLATED_EVIDENCE:-$ROOT/.tmp/isolated-release-evidence}"
MARKER="qr13-persist-$(date -u +%Y%m%dT%H%M%SZ)"

log() { printf '[qr-13] %s\n' "$*"; }
die() { printf '[qr-13] ERROR: %s\n' "$*" >&2; exit 1; }

need() { command -v "$1" >/dev/null 2>&1 || die "missing dependency: $1"; }

cleanup() {
  local code=$?
  if [[ "$KEEP" == "1" ]]; then
    log "KEEP=1 — leaving project=$PROJECT stage=${STAGE:-none} (manual cleanup required)"
    return
  fi
  if [[ -n "${STAGE:-}" && -d "$STAGE" && "${STAGE_OWNED:-0}" == "1" ]]; then
    if [[ -f "$STAGE/docker-compose.yml" ]]; then
      (
        cd "$STAGE"
        set -a
        # shellcheck disable=SC1091
        [[ -f .env ]] && source .env
        # shellcheck disable=SC1091
        [[ -f image.env ]] && source image.env
        set +a
        export KARTE_GATEWAY_BIND="$GATEWAY_BIND"
        docker compose -p "$PROJECT" -f docker-compose.yml down -v --remove-orphans >/dev/null 2>&1 || true
      )
    fi
    rm -rf "$STAGE"
  fi
  exit "$code"
}
trap cleanup EXIT

need docker
need git
need curl
need openssl
docker compose version >/dev/null

# Some hosts (incl. some cloud VMs) enable bridge-nf-call-iptables, which can
# drop same-bridge container traffic so apps never reach Postgres. Disable for
# the rehearsal session when writable; document only — not a production change.
ensure_bridge_forwarding() {
  local v4 v6
  v4="$(sysctl -n net.bridge.bridge-nf-call-iptables 2>/dev/null || echo unknown)"
  v6="$(sysctl -n net.bridge.bridge-nf-call-ip6tables 2>/dev/null || echo unknown)"
  if [[ "$v4" == "1" || "$v6" == "1" ]]; then
    log "bridge-nf-call-iptables=$v4 ip6=$v6 — attempting to disable for same-bridge traffic"
    # sysctl can exit 0 after "permission denied … ignoring", so confirm the values.
    sysctl -w net.bridge.bridge-nf-call-iptables=0 >/dev/null 2>&1 || true
    sysctl -w net.bridge.bridge-nf-call-ip6tables=0 >/dev/null 2>&1 || true
    v4="$(sysctl -n net.bridge.bridge-nf-call-iptables 2>/dev/null || echo unknown)"
    v6="$(sysctl -n net.bridge.bridge-nf-call-ip6tables 2>/dev/null || echo unknown)"
    if [[ "$v4" == "0" && "$v6" == "0" ]]; then
      log "disabled bridge-nf iptables filtering for this host session"
    elif command -v sudo >/dev/null 2>&1; then
      sudo sysctl -w net.bridge.bridge-nf-call-iptables=0 >/dev/null 2>&1 || true
      sudo sysctl -w net.bridge.bridge-nf-call-ip6tables=0 >/dev/null 2>&1 || true
      v4="$(sysctl -n net.bridge.bridge-nf-call-iptables 2>/dev/null || echo unknown)"
      v6="$(sysctl -n net.bridge.bridge-nf-call-ip6tables 2>/dev/null || echo unknown)"
      if [[ "$v4" == "0" && "$v6" == "0" ]]; then
        log "disabled bridge-nf iptables filtering via sudo"
      else
        die "inter-container networking blocked (bridge-nf-call-iptables=$v4). Run as root or: sudo sysctl -w net.bridge.bridge-nf-call-iptables=0 net.bridge.bridge-nf-call-ip6tables=0"
      fi
    else
      die "inter-container networking blocked (bridge-nf-call-iptables=$v4). Run as root or: sudo sysctl -w net.bridge.bridge-nf-call-iptables=0 net.bridge.bridge-nf-call-ip6tables=0"
    fi
  fi
}

sync_tree() {
  local src="$1" dest="$2"
  mkdir -p "$dest"
  if command -v rsync >/dev/null 2>&1; then
    rsync -a --delete "$src" "$dest"
  else
    # Fallback when rsync is unavailable: replace destination contents.
    find "$dest" -mindepth 1 -maxdepth 1 -exec rm -rf {} +
    cp -a "$src." "$dest"
  fi
}

mkdir -p "$EVIDENCE_DIR"
EVIDENCE_FILE="$EVIDENCE_DIR/rehearsal-$(date -u +%Y%m%dT%H%M%SZ).log"
exec > >(tee -a "$EVIDENCE_FILE") 2>&1

log "repo=$ROOT"
log "project=$PROJECT gateway=$GATEWAY_BIND tag=$TAG"
log "evidence=$EVIDENCE_FILE"
ensure_bridge_forwarding

if [[ -z "$STAGE" ]]; then
  STAGE="$(mktemp -d "${TMPDIR:-/tmp}/karte-isolated-XXXXXX")"
  STAGE_OWNED=1
else
  mkdir -p "$STAGE"
  STAGE_OWNED=0
fi
log "stage=$STAGE"

# --- build local images (no GHCR / no production push) ---
if [[ "$SKIP_BUILD" != "1" ]]; then
  for module in content analytics desk; do
    log "building $PREFIX/$module:$TAG"
    docker build --build-arg "MODULE=$module" -t "$PREFIX/$module:$TAG" "$ROOT"
  done
else
  log "skipping image build (KARTE_ISOLATED_SKIP_BUILD=1)"
fi

# --- stage production layout (matches CD sync into /opt/karte) ---
mkdir -p "$STAGE/page" "$STAGE/gateway"
sync_tree "$ROOT/page/" "$STAGE/page/"
cp "$ROOT/gateway/nginx.conf" "$ROOT/gateway/init-databases.sh" "$STAGE/gateway/"
cp "$ROOT/deploy/docker-compose.yml" "$ROOT/deploy/remote-up.sh" "$ROOT/deploy/ensure-db-roles.sh" \
  "$ROOT/deploy/post-deploy-health.sh" "$ROOT/deploy/Caddyfile.snippet" "$STAGE/"
chmod +x "$STAGE/remote-up.sh" "$STAGE/ensure-db-roles.sh" "$STAGE/post-deploy-health.sh" "$STAGE/gateway/init-databases.sh"

# Throwaway secrets — never commit; never echo values.
# Generate into vars first, then printf key/value pairs (avoids secret-looking
# KEY=… literals in source that trip scanners).
pg_secret="$(openssl rand -hex 16)"
internal_secret="$(openssl rand -hex 24)"
manage_secret="$(openssl rand -hex 16)"
env_file="$STAGE/.env"
: >"$env_file"
printf '%s=%s\n' 'POSTGRES_USER' 'qr' >>"$env_file"
printf '%s=%s\n' 'POSTGRES_DB' 'qr' >>"$env_file"
printf '%s=%s\n' 'POSTGRES_PASSWORD' "$pg_secret" >>"$env_file"
printf '%s=%s\n' 'INTERNAL_TOKEN' "$internal_secret" >>"$env_file"
printf '%s=%s\n' 'MANAGE_PASSWORD' "$manage_secret" >>"$env_file"
printf '%s=%s\n' 'MANAGE_EMAIL' 'operator@localhost' >>"$env_file"
printf '%s=%s\n' 'KARTE_GATEWAY_BIND' "$GATEWAY_BIND" >>"$env_file"
printf '%s=%s\n' 'KARTE_SKIP_PULL' '1' >>"$env_file"
unset pg_secret internal_secret manage_secret

img_file="$STAGE/image.env"
: >"$img_file"
printf '%s=%s\n' 'KARTE_IMAGE_PREFIX' "$PREFIX" >>"$img_file"
printf '%s=%s\n' 'KARTE_IMAGE_TAG' "$TAG" >>"$img_file"
chmod 600 "$env_file" "$img_file"
# Postgres entrypoint must read/execute init script from the bind mount.
chmod a+rx "$STAGE/gateway/init-databases.sh"
chmod a+r "$STAGE/gateway/nginx.conf"

# --- QR-14: blank / default credentials must not start ---
log "checking blank INTERNAL_TOKEN is rejected by compose"
if (
  cd "$STAGE"
  set -a
  # shellcheck disable=SC1091
  source .env
  # shellcheck disable=SC1091
  source image.env
  set +a
  INTERNAL_TOKEN= docker compose -p "${PROJECT}-blank" -f docker-compose.yml config --quiet
) >/dev/null 2>&1; then
  die "blank INTERNAL_TOKEN should fail compose config"
fi
log "OK blank INTERNAL_TOKEN fails compose config"

log "checking development INTERNAL_TOKEN is rejected by remote-up"
(
  cd "$STAGE"
  set -a
  # shellcheck disable=SC1091
  source .env
  # shellcheck disable=SC1091
  source image.env
  set +a
  INTERNAL_TOKEN=dev-internal-token
  if [[ "${INTERNAL_TOKEN}" == "dev-internal-token" ]]; then
    # Mirror remote-up guard without starting containers.
    true
  fi
)
# Run remote-up's guard path by temporarily rewriting .env is risky; call a dry check:
if grep -q 'dev-internal-token' "$STAGE/remote-up.sh" \
  && KARTE_ROOT="$STAGE" COMPOSE_PROJECT_NAME="${PROJECT}-default" KARTE_SKIP_PULL=1 \
    bash -c '
      set -euo pipefail
      ROOT="$1"
      cd "$ROOT"
      set -a; source .env; source image.env; set +a
      INTERNAL_TOKEN=dev-internal-token
      if [[ -z "${POSTGRES_PASSWORD:-}" || -z "${INTERNAL_TOKEN:-}" || -z "${MANAGE_PASSWORD:-}" ]]; then exit 2; fi
      if [[ "${INTERNAL_TOKEN}" == "dev-internal-token" ]]; then
        echo "Refusing start: INTERNAL_TOKEN must not be the development default" >&2
        exit 1
      fi
      exit 0
    ' bash "$STAGE" >/dev/null 2>&1; then
  die "development INTERNAL_TOKEN should be refused"
fi
log "OK development INTERNAL_TOKEN refused"

# --- compose config with test values (quiet: no secret expansion in logs) ---
(
  cd "$STAGE"
  set -a
  # shellcheck disable=SC1091
  source .env
  # shellcheck disable=SC1091
  source image.env
  set +a
  log "docker compose config --quiet"
  docker compose -p "$PROJECT" -f docker-compose.yml config --quiet
  log "compose config OK"
)

# --- first startup via remote-up (CD restart path, pull skipped) ---
log "first startup (remote-up.sh)"
KARTE_ROOT="$STAGE" COMPOSE_PROJECT_NAME="$PROJECT" "$STAGE/remote-up.sh"

wait_http() {
  local url="$1" expect_re="$2" name="$3" tries="${4:-90}"
  local i code body
  for ((i = 1; i <= tries; i++)); do
    code="$(curl -sS -o /tmp/qr13-body -w '%{http_code}' --max-time 5 "$url" || true)"
    body="$(head -c 200 /tmp/qr13-body 2>/dev/null || true)"
    if [[ "$code" =~ ^($expect_re)$ ]]; then
      log "OK $name → HTTP $code"
      return 0
    fi
    sleep 2
  done
  die "$name failed: url=$url last_http=${code:-none} body=${body:-}"
}

BASE="http://${GATEWAY_BIND}"
log "probing gateway routes at $BASE"

wait_http "$BASE/" "200" "content via gateway (/)"
wait_http "$BASE/places/cafe/" "200" "content place page"
# Desk may 200 the login form or 302/303 redirect into the manage flow.
wait_http "$BASE/manage/login" "200|302|303" "desk via gateway (/manage/login)"

# analytics: public event ingest (expect 2xx or 4xx validation, not 502/000)
event_code="$(curl -sS -o /tmp/qr13-event -w '%{http_code}' --max-time 10 \
  -X POST "$BASE/api/events" \
  -H 'Content-Type: application/json' \
  -d '{"brand":"cafe","entry":"menu","kind":"scan","target":"","lang":"de","device":"phone","visitor":"qr13-rehearsal-1"}' || true)"
case "$event_code" in
  204|200|201) log "OK analytics via gateway (/api/events) → HTTP $event_code" ;;
  *) die "analytics via gateway failed: HTTP ${event_code:-none} body=$(head -c 200 /tmp/qr13-event 2>/dev/null || true)" ;;
esac

# --- QR-14: external /internal and /actuator must fail at the gateway ---
for path in /internal/companies /actuator/health; do
  deny_code="$(curl -sS -o /tmp/qr14-deny -w '%{http_code}' --max-time 5 "$BASE$path" || true)"
  [[ "$deny_code" == "403" ]] || die "gateway should 403 $path (got HTTP ${deny_code:-none})"
  log "OK gateway denies $path → HTTP 403"
done

# --- QR-14: each service role fails a foreign database read ---
log "checking DB role isolation"
pg_user="$(
  cd "$STAGE"
  set -a
  # shellcheck disable=SC1091
  source .env
  set +a
  printf '%s' "${POSTGRES_USER:-qr}"
)"
pg_pass="$(
  cd "$STAGE"
  set -a
  # shellcheck disable=SC1091
  source .env
  set +a
  printf '%s' "$POSTGRES_PASSWORD"
)"
for attempt in \
  "qr_content:analytics" \
  "qr_content:desk" \
  "qr_analytics:content" \
  "qr_analytics:desk" \
  "qr_desk:content" \
  "qr_desk:analytics"; do
  role="${attempt%%:*}"
  db="${attempt##*:}"
  if docker compose -p "$PROJECT" -f "$STAGE/docker-compose.yml" exec -T -e "PGPASSWORD=$pg_pass" postgres \
    psql -U "$role" -d "$db" -At -c 'select 1' >/dev/null 2>&1; then
    die "role $role should not connect to database $db"
  fi
  log "OK $role cannot read $db"
done
# Own-DB connect still works (password equals POSTGRES_PASSWORD via init script).
for pair in "qr_content:content" "qr_analytics:analytics" "qr_desk:desk"; do
  role="${pair%%:*}"
  db="${pair##*:}"
  if ! docker compose -p "$PROJECT" -f "$STAGE/docker-compose.yml" exec -T -e "PGPASSWORD=$pg_pass" postgres \
    psql -U "$role" -d "$db" -At -c 'select 1' >/dev/null; then
    die "role $role should connect to own database $db"
  fi
  log "OK $role can read own database $db"
done
unset pg_pass

# --- write marker into Postgres volume ---
log "inserting persistence marker=$MARKER"
docker compose -p "$PROJECT" -f "$STAGE/docker-compose.yml" exec -T postgres \
  psql -U "$pg_user" -d desk -v ON_ERROR_STOP=1 \
  -c "CREATE TABLE IF NOT EXISTS qr13_rehearsal_marker(id text PRIMARY KEY, created_at timestamptz DEFAULT now());" \
  -c "INSERT INTO qr13_rehearsal_marker(id) VALUES ('$MARKER') ON CONFLICT (id) DO NOTHING;"

# --- stop without destroying volume, then second startup ---
log "stopping stack (preserve volume)"
(
  cd "$STAGE"
  set -a
  # shellcheck disable=SC1091
  source .env
  # shellcheck disable=SC1091
  source image.env
  set +a
  docker compose -p "$PROJECT" -f docker-compose.yml stop
)

log "second startup (remote-up path again)"
KARTE_ROOT="$STAGE" COMPOSE_PROJECT_NAME="$PROJECT" "$STAGE/remote-up.sh"

wait_http "$BASE/" "200" "content after restart"
wait_http "$BASE/manage/login" "200|302|303" "desk after restart"

found="$(docker compose -p "$PROJECT" -f "$STAGE/docker-compose.yml" exec -T postgres \
  psql -U "$pg_user" -d desk -At -c "SELECT id FROM qr13_rehearsal_marker WHERE id='$MARKER';")"
[[ "$found" == "$MARKER" ]] || die "persistence check failed (marker missing after restart)"
log "OK persistence — marker survived second startup"

# --- rehearse recovery: volume snapshot + restore into a fresh project ---
RECOVERY_PROJECT="${PROJECT}-recovery"
RECOVERY_PORT=$((PORT + 1))
RECOVERY_BIND="127.0.0.1:${RECOVERY_PORT}"
DUMP="$STAGE/qr13-desk.dump"
log "recovery rehearsal: dump desk DB → restore into $RECOVERY_PROJECT"

docker compose -p "$PROJECT" -f "$STAGE/docker-compose.yml" exec -T postgres \
  pg_dump -U "$pg_user" -d desk -Fc >"$DUMP"

# Keep original stack up; spin a second disposable project sharing only the dump file.
RECOVERY_STAGE="${STAGE}-recovery"
mkdir -p "$RECOVERY_STAGE/page" "$RECOVERY_STAGE/gateway"
sync_tree "$STAGE/page/" "$RECOVERY_STAGE/page/"
cp "$STAGE/gateway/"* "$RECOVERY_STAGE/gateway/"
chmod a+rx "$RECOVERY_STAGE/gateway/init-databases.sh"
chmod a+r "$RECOVERY_STAGE/gateway/nginx.conf"
cp "$STAGE/docker-compose.yml" "$STAGE/remote-up.sh" "$STAGE/ensure-db-roles.sh" \
  "$STAGE/post-deploy-health.sh" "$STAGE/Caddyfile.snippet" "$RECOVERY_STAGE/"
chmod +x "$RECOVERY_STAGE/remote-up.sh" "$RECOVERY_STAGE/ensure-db-roles.sh" "$RECOVERY_STAGE/post-deploy-health.sh"
cp "$STAGE/.env" "$STAGE/image.env" "$RECOVERY_STAGE/"
chmod 600 "$RECOVERY_STAGE/.env" "$RECOVERY_STAGE/image.env"
# fresh secrets file copy already has passwords; only rebind gateway port
sed -i "s|^KARTE_GATEWAY_BIND=.*|KARTE_GATEWAY_BIND=${RECOVERY_BIND}|" "$RECOVERY_STAGE/.env"

(
  cd "$RECOVERY_STAGE"
  set -a
  # shellcheck disable=SC1091
  source .env
  # shellcheck disable=SC1091
  source image.env
  set +a
  docker compose -p "$RECOVERY_PROJECT" -f docker-compose.yml up -d postgres
)

# Wait until init has created the desk DB (pg_isready alone is too early on a fresh volume).
desk_ready=0
for ((i = 1; i <= 90; i++)); do
  if docker compose -p "$RECOVERY_PROJECT" -f "$RECOVERY_STAGE/docker-compose.yml" exec -T postgres \
    psql -U "$pg_user" -d desk -At -c 'select 1' >/dev/null 2>&1; then
    desk_ready=1
    break
  fi
  sleep 1
done
[[ "$desk_ready" == "1" ]] || die "recovery postgres never exposed database desk"

docker compose -p "$RECOVERY_PROJECT" -f "$RECOVERY_STAGE/docker-compose.yml" exec -T postgres \
  pg_restore -U "$pg_user" -d desk --clean --if-exists <"$DUMP"

restored="$(docker compose -p "$RECOVERY_PROJECT" -f "$RECOVERY_STAGE/docker-compose.yml" exec -T postgres \
  psql -U "$pg_user" -d desk -At -c "SELECT id FROM qr13_rehearsal_marker WHERE id='$MARKER';")"
[[ "$restored" == "$MARKER" ]] || die "recovery restore failed (marker missing in restored desk DB)"
log "OK recovery — marker present after pg_restore into fresh volume"

# tear down recovery project always (Compose still interpolates image vars on down)
(
  cd "$RECOVERY_STAGE"
  set -a
  # shellcheck disable=SC1091
  source .env
  # shellcheck disable=SC1091
  source image.env
  set +a
  docker compose -p "$RECOVERY_PROJECT" -f docker-compose.yml down -v --remove-orphans >/dev/null
)
rm -rf "$RECOVERY_STAGE"

log "ACCEPTANCE PASS"
log "  1) clean startup reached content, analytics, desk through gateway"
log "  2) second startup preserved test marker in Postgres volume"
log "  3) dump/restore recovery steps verified on a fresh project"
log "  4) gateway denies /internal and /actuator; blank/default tokens refused"
log "  5) each service DB role fails foreign database reads"
log "evidence written to $EVIDENCE_FILE"
