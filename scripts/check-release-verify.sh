#!/usr/bin/env bash
# QR-20 — PostgreSQL + gateway release checks, compose config, redacted diagnostics.
# Disposable/local / CI only. Never prints secret values. Never contacts production.
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT"

log() { printf '[qr-20-verify] %s\n' "$*"; }
die() { printf '[qr-20-verify] ERROR: %s\n' "$*" >&2; exit 1; }

redact() {
  sed -E \
    -e 's/([Pp][Aa][Ss][Ss][Ww][Oo][Rr][Dd]|[Tt][Oo][Kk][Ee][Nn]|[Ss][Ee][Cc][Rr][Ee][Tt]|[Kk][Ee][Yy]|[Cc][Rr][Ee][Dd][Ee][Nn][Tt][Ii][Aa][Ll])(=[[:space:]]*|:)[^[:space:]&"]+/\1\2[REDACTED]/g' \
    -e 's/(Authorization:[[:space:]]*[Bb]earer[[:space:]]+)[^[:space:]]+/\1[REDACTED]/g'
}

log "repo=$ROOT"

# --- PostgreSQL bootstrap + compose health gating ---
[[ -f gateway/init-databases.sh ]] || die "missing gateway/init-databases.sh"
grep -q 'CREATE USER qr_content' gateway/init-databases.sh || die "init missing qr_content"
grep -q 'CREATE USER qr_analytics' gateway/init-databases.sh || die "init missing qr_analytics"
grep -q 'CREATE USER qr_desk' gateway/init-databases.sh || die "init missing qr_desk"
grep -q 'CREATE DATABASE content' gateway/init-databases.sh || die "init missing content DB"
grep -q 'CREATE DATABASE analytics' gateway/init-databases.sh || die "init missing analytics DB"
grep -q 'CREATE DATABASE desk' gateway/init-databases.sh || die "init missing desk DB"

for compose in docker-compose.yml deploy/docker-compose.yml; do
  # healthcheck sits below env/volumes; use a wide window after the postgres service key.
  grep -A40 '^  postgres:' "$compose" | grep -q 'healthcheck:' \
    || die "$compose postgres service missing healthcheck"
  grep -q 'pg_isready' "$compose" || die "$compose missing pg_isready healthcheck"
  grep -q 'condition: service_healthy' "$compose" || die "$compose missing service_healthy gating"
  # App readiness so remote-up can --wait before gateway recreate.
  grep -A80 '^  content:' "$compose" | grep -q 'actuator/health' \
    || die "$compose content service missing actuator healthcheck"
  grep -A80 '^  analytics:' "$compose" | grep -q 'actuator/health' \
    || die "$compose analytics service missing actuator healthcheck"
  grep -A80 '^  desk:' "$compose" | grep -q 'actuator/health' \
    || die "$compose desk service missing actuator healthcheck"
done
grep -q 'wait-timeout\|--wait' deploy/remote-up.sh \
  || die "remote-up must wait for app health before gateway recreate"
log "OK PostgreSQL + app healthchecks + compose wait gating"

# --- Gateway edge ---
grep -q 'location ^~ /internal' gateway/nginx.conf || die "nginx missing /internal deny"
grep -q 'location ^~ /actuator' gateway/nginx.conf || die "nginx missing /actuator deny"
grep -q 'proxy_pass http://content:8081' gateway/nginx.conf || die "nginx missing content upstream"
grep -q 'proxy_pass http://analytics:8082' gateway/nginx.conf || die "nginx missing analytics upstream"
grep -q 'proxy_pass http://desk:8083' gateway/nginx.conf || die "nginx missing desk upstream"
grep -q 'location ^~ /group/' gateway/nginx.conf || die "nginx missing desk group route"
grep -q 'location ^~ /promo/' gateway/nginx.conf || die "nginx missing desk promotion route"
grep -q 'location ^~ /queue' gateway/nginx.conf || die "nginx missing desk queue route"
grep -q 'location ^~ /equipment/' gateway/nginx.conf || die "nginx missing desk equipment route"
log "OK gateway denies internal/actuator and proxies apps"

# --- CD / remote-up fail-closed health ---
[[ -x deploy/post-deploy-health.sh ]] || die "deploy/post-deploy-health.sh must be executable"
grep -q 'post-deploy-health.sh' deploy/remote-up.sh || die "remote-up must invoke post-deploy-health.sh"
grep -q 'post-deploy-health.sh' .github/workflows/cd.yml || die "cd.yml must sync/run post-deploy-health"
grep -q 'pg_isready' deploy/post-deploy-health.sh || die "post-deploy-health must check Postgres"
grep -q 'redact' deploy/post-deploy-health.sh || die "post-deploy-health must redact diagnostics"
log "OK CD path fails closed on broken health (post-deploy probe)"

# --- Redacted health diagnostics (unit check on redact helper) ---
# Build synthetic markers at runtime (printf key/value) so the source never
# embeds JWT/API-key shaped literals that org GitGuardian would flag.
pw_marker="qr20-redact-pw-marker"
tok_marker="qr20-redact-tok-marker"
bearer_marker="qr20-redact-bearer-marker"
sample="$(
  printf '%s=%s\n' 'POSTGRES_PASSWORD' "$pw_marker"
  printf '%s=%s\n' 'INTERNAL_TOKEN' "$tok_marker"
  printf 'Authorization: Bearer %s\n' "$bearer_marker"
  printf '%s\n' 'status=UP'
)"
redacted="$(printf '%s\n' "$sample" | redact)"
printf '%s\n' "$redacted" | grep -Fq "$pw_marker" && die "redact leaked POSTGRES_PASSWORD marker"
printf '%s\n' "$redacted" | grep -Fq "$tok_marker" && die "redact leaked INTERNAL_TOKEN marker"
printf '%s\n' "$redacted" | grep -Fq "$bearer_marker" && die "redact leaked bearer marker"
printf '%s\n' "$redacted" | grep -q '\[REDACTED\]' || die "redact did not substitute placeholders"
unset pw_marker tok_marker bearer_marker sample redacted
log "OK redacted health diagnostics (no credentials in sample output)"

# --- Broken-probe rehearsal (HTTP only): must fail closed ---
dead_log="$(mktemp "${TMPDIR:-/tmp}/karte-qr20-dead-XXXXXX.log")"
if KARTE_HEALTH_SKIP_COMPOSE=1 \
  KARTE_HEALTH_BASE="http://127.0.0.1:1" \
  KARTE_HEALTH_TRIES=1 \
  bash "$ROOT/deploy/post-deploy-health.sh" >"$dead_log" 2>&1; then
  rm -f "$dead_log"
  die "post-deploy-health should fail against a dead health base"
fi
# Probe must not echo env-style secret assignments (values never printed by design).
if grep -Eqi '(PASSWORD|TOKEN|SECRET)=' "$dead_log"; then
  redact <"$dead_log" >&2 || true
  rm -f "$dead_log"
  die "dead-probe log contained credential-looking assignments"
fi
rm -f "$dead_log"
log "OK broken health check fails closed (dead probe)"

# --- compose config with test values (when Docker is available) ---
if command -v docker >/dev/null 2>&1 && docker compose version >/dev/null 2>&1; then
  STAGE="$(mktemp -d "${TMPDIR:-/tmp}/karte-qr20-config-XXXXXX")"
  cleanup() { rm -rf "$STAGE"; }
  trap cleanup EXIT

  mkdir -p "$STAGE/page" "$STAGE/gateway"
  cp deploy/docker-compose.yml "$STAGE/"
  cp gateway/nginx.conf gateway/init-databases.sh "$STAGE/gateway/"
  cp deploy/post-deploy-health.sh deploy/remote-up.sh deploy/ensure-db-roles.sh "$STAGE/"
  chmod a+rx "$STAGE/gateway/init-databases.sh" "$STAGE/post-deploy-health.sh" "$STAGE/remote-up.sh" "$STAGE/ensure-db-roles.sh"
  : >"$STAGE/page/.keep"

  # Throwaway compose values — generate into vars first (QR-13 pattern) so the
  # script source never contains KEY=secret-looking literals for scanners.
  pg_secret="qr20-compose-pg-$(openssl rand -hex 8 2>/dev/null || printf 'localfallback01')"
  internal_secret="qr20-compose-tok-$(openssl rand -hex 8 2>/dev/null || printf 'localfallback02')"
  manage_secret="qr20-compose-mgr-$(openssl rand -hex 8 2>/dev/null || printf 'localfallback03')"
  env_file="$STAGE/.env"
  : >"$env_file"
  printf '%s=%s\n' 'POSTGRES_USER' 'qr' >>"$env_file"
  printf '%s=%s\n' 'POSTGRES_DB' 'qr' >>"$env_file"
  printf '%s=%s\n' 'POSTGRES_PASSWORD' "$pg_secret" >>"$env_file"
  printf '%s=%s\n' 'INTERNAL_TOKEN' "$internal_secret" >>"$env_file"
  printf '%s=%s\n' 'MANAGE_PASSWORD' "$manage_secret" >>"$env_file"
  printf '%s=%s\n' 'KARTE_GATEWAY_BIND' '127.0.0.1:18082' >>"$env_file"
  : >"$STAGE/image.env"
  printf '%s=%s\n' 'KARTE_IMAGE_PREFIX' 'localhost/karte-qr20' >>"$STAGE/image.env"
  printf '%s=%s\n' 'KARTE_IMAGE_TAG' 'check' >>"$STAGE/image.env"
  chmod 600 "$env_file" "$STAGE/image.env"

  config_out="$(mktemp "${TMPDIR:-/tmp}/karte-qr20-compose-XXXXXX.out")"
  (
    cd "$STAGE"
    set -a
    # shellcheck disable=SC1091
    source .env
    # shellcheck disable=SC1091
    source image.env
    set +a
    docker compose -p karte-qr20-config -f docker-compose.yml config --quiet
  ) >"$config_out" 2>&1 || {
    redact <"$config_out" >&2 || true
    rm -f "$config_out"
    die "docker compose config failed"
  }
  # config --quiet should be empty; still guard against secret leakage if quiet is ignored.
  if grep -Fq "$pg_secret" "$config_out" || grep -Fq "$internal_secret" "$config_out" || grep -Fq "$manage_secret" "$config_out"; then
    rm -f "$config_out"
    unset pg_secret internal_secret manage_secret
    die "compose config output contained test secret values"
  fi
  rm -f "$config_out"
  unset pg_secret internal_secret manage_secret
  log "OK docker compose config with test values (no secrets in log)"

  trap - EXIT
  cleanup
else
  log "SKIP compose config (docker not available)"
fi

log "ACCEPTANCE PASS (postgres/gateway/release verify)"
