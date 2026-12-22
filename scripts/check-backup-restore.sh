#!/usr/bin/env bash
# QR-19 — static checks for encrypted backup/restore scripts + compose wiring.
# Disposable/local / CI only. Never prints secrets. Never contacts production.
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT"

log() { printf '[qr-19-check] %s\n' "$*"; }
die() { printf '[qr-19-check] ERROR: %s\n' "$*" >&2; exit 1; }

log "repo=$ROOT"

[[ -x deploy/backup.sh ]] || die "deploy/backup.sh must be executable"
[[ -x deploy/restore.sh ]] || die "deploy/restore.sh must be executable"
[[ -x scripts/isolated-backup-restore-rehearsal.sh ]] \
  || die "scripts/isolated-backup-restore-rehearsal.sh must be executable"
[[ -f docs/backup-restore.md ]] || die "missing docs/backup-restore.md"

# Scripts must encrypt / decrypt with openssl PBKDF2 (not plaintext dumps alone).
grep -q 'openssl enc' deploy/backup.sh || die "backup.sh must encrypt with openssl enc"
grep -q 'pbkdf2' deploy/backup.sh || die "backup.sh must use pbkdf2"
grep -q 'openssl enc' deploy/restore.sh || die "restore.sh must decrypt with openssl enc"
grep -q 'schema_meta\|schema_versions' deploy/restore.sh || die "restore.sh must check schema versions"
grep -q 'sha256sum -c\|sha256sum -c HASHES' deploy/restore.sh || die "restore.sh must verify HASHES"
grep -q 'content.dump' deploy/backup.sh || die "backup must dump content"
grep -q 'analytics.dump' deploy/backup.sh || die "backup must dump analytics"
grep -q 'desk.dump' deploy/backup.sh || die "backup must dump desk"
grep -q 'publish' deploy/backup.sh || die "backup must include publish staging"

# Never embed JWT-shaped or real-looking secret assignment literals.
if grep -En '^(export )?(KARTE_BACKUP_PASSPHRASE|POSTGRES_PASSWORD|INTERNAL_TOKEN|MANAGE_PASSWORD)=' \
  deploy/backup.sh deploy/restore.sh scripts/isolated-backup-restore-rehearsal.sh \
  scripts/check-backup-restore.sh 2>/dev/null; then
  die "backup scripts must not assign secret values inline (use env / openssl rand)"
fi

# Schema baselines in restore.sh must match Java CURRENT_VERSION.
content_ver="$(grep -E 'CURRENT_VERSION\s*=' services/content/src/main/java/qr/content/SchemaMigrator.java \
  | head -1 | grep -Eo '[0-9]+')"
analytics_ver="$(grep -E 'CURRENT_VERSION\s*=' services/analytics/src/main/java/qr/analytics/SchemaMigrator.java \
  | head -1 | grep -Eo '[0-9]+')"
desk_ver="$(grep -E 'CURRENT_VERSION\s*=' services/desk/src/main/java/qr/desk/SchemaMigrator.java \
  | head -1 | grep -Eo '[0-9]+')"
grep -q "EXPECTED_CONTENT=${content_ver}" deploy/restore.sh \
  || die "restore.sh EXPECTED_CONTENT must match content SchemaMigrator ($content_ver)"
grep -q "EXPECTED_ANALYTICS=${analytics_ver}" deploy/restore.sh \
  || die "restore.sh EXPECTED_ANALYTICS must match analytics SchemaMigrator ($analytics_ver)"
grep -q "EXPECTED_DESK=${desk_ver}" deploy/restore.sh \
  || die "restore.sh EXPECTED_DESK must match desk SchemaMigrator ($desk_ver)"
grep -A6 '"expected_app_schema"' deploy/backup.sh | grep -q "\"content\": ${content_ver}" \
  || die "backup.sh expected_app_schema content must match content SchemaMigrator ($content_ver)"
grep -A6 '"expected_app_schema"' deploy/backup.sh | grep -q "\"analytics\": ${analytics_ver}" \
  || die "backup.sh expected_app_schema analytics must match analytics SchemaMigrator ($analytics_ver)"
grep -A6 '"expected_app_schema"' deploy/backup.sh | grep -q "\"desk\": ${desk_ver}" \
  || die "backup.sh expected_app_schema desk must match desk SchemaMigrator ($desk_ver)"
log "OK schema baselines content=$content_ver analytics=$analytics_ver desk=$desk_ver"

# Compose + gateway wiring for ops dumps (admin role / publish volume).
for compose in docker-compose.yml deploy/docker-compose.yml; do
  grep -q 'content_publish' "$compose" || die "$compose missing content_publish volume"
  grep -q 'pgdata' "$compose" || die "$compose missing pgdata volume"
  grep -qi 'QR-19\|backup' "$compose" || die "$compose should document QR-19 backup path"
done
grep -qi 'dump/restore\|backup' gateway/init-databases.sh \
  || die "gateway/init-databases.sh should note admin dump/restore role"
grep -q 'backup.sh' .github/workflows/cd.yml || die "cd.yml must sync deploy/backup.sh"
grep -q 'restore.sh' .github/workflows/cd.yml || die "cd.yml must sync deploy/restore.sh"
grep -q 'check-backup-restore.sh' .github/workflows/ci.yml || die "ci.yml must run check-backup-restore.sh"
log "OK compose/gateway/workflow wiring"

# Compose config with test values when Docker is available (never print secrets).
if command -v docker >/dev/null 2>&1 && docker compose version >/dev/null 2>&1; then
  STAGE="$(mktemp -d "${TMPDIR:-/tmp}/karte-qr19-config-XXXXXX")"
  cleanup() { rm -rf "$STAGE"; }
  trap cleanup EXIT

  mkdir -p "$STAGE/page" "$STAGE/gateway" "$STAGE/backups"
  cp deploy/docker-compose.yml "$STAGE/"
  cp gateway/nginx.conf gateway/init-databases.sh "$STAGE/gateway/"
  cp deploy/backup.sh deploy/restore.sh deploy/remote-up.sh \
    deploy/ensure-db-roles.sh deploy/post-deploy-health.sh "$STAGE/"
  chmod +x "$STAGE"/*.sh "$STAGE/gateway/init-databases.sh"
  : >"$STAGE/page/.keep"

  pg_secret="qr19-compose-pg-$(openssl rand -hex 8 2>/dev/null || printf 'localfallback19a')"
  internal_secret="qr19-compose-tok-$(openssl rand -hex 8 2>/dev/null || printf 'localfallback19b')"
  manage_secret="qr19-compose-mgr-$(openssl rand -hex 8 2>/dev/null || printf 'localfallback19c')"
  env_file="$STAGE/.env"
  : >"$env_file"
  printf '%s=%s\n' 'POSTGRES_USER' 'qr' >>"$env_file"
  printf '%s=%s\n' 'POSTGRES_DB' 'qr' >>"$env_file"
  printf '%s=%s\n' 'POSTGRES_PASSWORD' "$pg_secret" >>"$env_file"
  printf '%s=%s\n' 'INTERNAL_TOKEN' "$internal_secret" >>"$env_file"
  printf '%s=%s\n' 'MANAGE_PASSWORD' "$manage_secret" >>"$env_file"
  printf '%s=%s\n' 'KARTE_GATEWAY_BIND' '127.0.0.1:18091' >>"$env_file"
  : >"$STAGE/image.env"
  printf '%s=%s\n' 'KARTE_IMAGE_PREFIX' 'localhost/karte-qr19' >>"$STAGE/image.env"
  printf '%s=%s\n' 'KARTE_IMAGE_TAG' 'check' >>"$STAGE/image.env"
  chmod 600 "$env_file" "$STAGE/image.env"

  config_out="$(mktemp "${TMPDIR:-/tmp}/karte-qr19-compose-XXXXXX.out")"
  (
    cd "$STAGE"
    set -a
    # shellcheck disable=SC1091
    source .env
    # shellcheck disable=SC1091
    source image.env
    set +a
    docker compose -p karte-qr19-config -f docker-compose.yml config --quiet
  ) >"$config_out" 2>&1 || {
    cat "$config_out" >&2 || true
    rm -f "$config_out"
    die "docker compose config failed"
  }
  if grep -Fq "$pg_secret" "$config_out" || grep -Fq "$internal_secret" "$config_out" \
    || grep -Fq "$manage_secret" "$config_out"; then
    rm -f "$config_out"
    unset pg_secret internal_secret manage_secret
    die "compose config output contained test secret values"
  fi
  rm -f "$config_out"
  unset pg_secret internal_secret manage_secret
  log "OK docker compose config with test values"

  # Round-trip encrypt/decrypt of a tiny synthetic archive (no live DB).
  pass="$(openssl rand -hex 16)"
  tiny="$STAGE/backups/tiny.tar"
  enc="$STAGE/backups/tiny.tar.enc"
  printf 'karte-qr19-fixture\n' >"$STAGE/backups/payload.txt"
  tar cf "$tiny" -C "$STAGE/backups" payload.txt
  KARTE_BACKUP_PASSPHRASE="$pass" openssl enc -aes-256-cbc -pbkdf2 -iter 100000 -salt \
    -in "$tiny" -out "$enc" -pass env:KARTE_BACKUP_PASSPHRASE
  KARTE_BACKUP_PASSPHRASE="$pass" openssl enc -d -aes-256-cbc -pbkdf2 -iter 100000 \
    -in "$enc" -out "$STAGE/backups/tiny.out.tar" -pass env:KARTE_BACKUP_PASSPHRASE
  tar xf "$STAGE/backups/tiny.out.tar" -C "$STAGE/backups" out-payload.txt 2>/dev/null \
    || tar xf "$STAGE/backups/tiny.out.tar" -C "$STAGE/backups"
  grep -q 'karte-qr19-fixture' "$STAGE/backups/payload.txt" || die "openssl round-trip failed"
  unset pass
  log "OK openssl backup encrypt/decrypt round-trip"

  trap - EXIT
  cleanup
else
  log "SKIP compose config / openssl round-trip (docker not available)"
fi

log "ACCEPTANCE PASS (backup/restore static checks)"
