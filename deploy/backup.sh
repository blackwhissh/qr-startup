#!/usr/bin/env bash
# QR-19 — encrypted coordinated backup of content/analytics/desk Postgres DBs
# plus the content publish staging volume. Never prints passphrases or secrets.
#
# Usage (from /opt/karte or a staged rehearsal root):
#   KARTE_BACKUP_PASSPHRASE='…' ./backup.sh
#   KARTE_BACKUP_PASSPHRASE='…' KARTE_BACKUP_OUT=/path/to/dir ./backup.sh
#
# Env:
#   KARTE_ROOT              Compose bundle root (default: script dir or /opt/karte)
#   COMPOSE_PROJECT_NAME    Compose project (isolates named volumes)
#   KARTE_BACKUP_PASSPHRASE Required. openssl passphrase (never commit)
#   KARTE_BACKUP_OUT        Directory for .tar.enc output (default: $KARTE_ROOT/backups)
#   POSTGRES_USER           Admin role for pg_dump (default from .env / qr)
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ROOT="${KARTE_ROOT:-$SCRIPT_DIR}"
cd "$ROOT"

log() { printf '[karte-backup] %s\n' "$*"; }
die() { printf '[karte-backup] ERROR: %s\n' "$*" >&2; exit 1; }

need() { command -v "$1" >/dev/null 2>&1 || die "missing dependency: $1"; }

need docker
need openssl
need sha256sum
need python3
docker compose version >/dev/null

[[ -f "$ROOT/docker-compose.yml" ]] || die "missing $ROOT/docker-compose.yml"
[[ -f "$ROOT/.env" ]] || die "missing $ROOT/.env"

if [[ -z "${KARTE_BACKUP_PASSPHRASE:-}" ]]; then
  die "set KARTE_BACKUP_PASSPHRASE (do not commit the value)"
fi

set -a
# shellcheck disable=SC1091
source "$ROOT/.env"
if [[ -f "$ROOT/image.env" ]]; then
  # shellcheck disable=SC1091
  source "$ROOT/image.env"
fi
set +a

PG_USER="${POSTGRES_USER:-qr}"
OUT_DIR="${KARTE_BACKUP_OUT:-$ROOT/backups}"
mkdir -p "$OUT_DIR"
chmod 700 "$OUT_DIR" 2>/dev/null || true

COMPOSE=(docker compose)
if [[ -n "${COMPOSE_PROJECT_NAME:-}" ]]; then
  COMPOSE+=(-p "$COMPOSE_PROJECT_NAME")
fi
COMPOSE+=(-f "$ROOT/docker-compose.yml")

# Confirm Postgres is reachable before dumping.
if ! "${COMPOSE[@]}" exec -T postgres pg_isready -U "$PG_USER" >/dev/null 2>&1; then
  die "postgres is not ready (pg_isready failed)"
fi

STAMP="$(date -u +%Y%m%dT%H%M%SZ)"
WORKDIR="$(mktemp -d "${TMPDIR:-/tmp}/karte-backup-XXXXXX")"
cleanup() {
  local code=$?
  rm -rf "$WORKDIR"
  exit "$code"
}
trap cleanup EXIT

PAYLOAD="$WORKDIR/payload"
mkdir -p "$PAYLOAD"

log "dumping databases (content, analytics, desk)"
BACKUP_STARTED_AT="$(date -u +%Y-%m-%dT%H:%M:%SZ)"

for db in content analytics desk; do
  "${COMPOSE[@]}" exec -T postgres \
    pg_dump -U "$PG_USER" -d "$db" -Fc >"$PAYLOAD/${db}.dump"
  [[ -s "$PAYLOAD/${db}.dump" ]] || die "empty dump for $db"
done

# Schema versions (system of record for migrators).
read_schema_version() {
  local db="$1"
  "${COMPOSE[@]}" exec -T postgres \
    psql -U "$PG_USER" -d "$db" -At -c \
    "SELECT version FROM schema_meta WHERE singleton = 1;" 2>/dev/null || true
}

CONTENT_VER="$(read_schema_version content)"
ANALYTICS_VER="$(read_schema_version analytics)"
DESK_VER="$(read_schema_version desk)"
CONTENT_VER="${CONTENT_VER:-0}"
ANALYTICS_VER="${ANALYTICS_VER:-0}"
DESK_VER="${DESK_VER:-0}"

# Content document digests (QR-16/17 system of record).
CONTENT_HASH_TSV="$PAYLOAD/content-document-hashes.tsv"
"${COMPOSE[@]}" exec -T postgres \
  psql -U "$PG_USER" -d content -At -F $'\t' -c \
  "SELECT slug, encode(sha256(convert_to(document_json, 'UTF8')), 'hex'), revision, live_revision
   FROM brand_documents ORDER BY slug;" >"$CONTENT_HASH_TSV" || : >"$CONTENT_HASH_TSV"

# Row counts for restore reconciliation.
row_count() {
  local db="$1" sql="$2"
  "${COMPOSE[@]}" exec -T postgres \
    psql -U "$PG_USER" -d "$db" -At -c "$sql" 2>/dev/null || printf '0'
}

COMPANIES="$(row_count content 'SELECT count(*) FROM companies;')"
BRAND_DOCS="$(row_count content 'SELECT count(*) FROM brand_documents;')"
ACCOUNTS="$(row_count desk 'SELECT count(*) FROM accounts;')"
EVENTS="$(row_count analytics 'SELECT count(*) FROM events;')"
REVIEWS="$(row_count analytics 'SELECT count(*) FROM reviews;')"

# Publish staging volume (derived HTML; regenerable but included for fast restore).
PROJECT_NAME="${COMPOSE_PROJECT_NAME:-}"
if [[ -z "$PROJECT_NAME" ]]; then
  # Compose file `name:` key (production) or directory basename.
  PROJECT_NAME="$(
    python3 - <<'PY' "$ROOT/docker-compose.yml"
import sys
path = sys.argv[1]
name = None
with open(path, encoding="utf-8") as fh:
    for line in fh:
        if line.startswith("name:"):
            name = line.split(":", 1)[1].strip().strip("\"'")
            break
print(name or "")
PY
  )"
fi
if [[ -z "$PROJECT_NAME" ]]; then
  PROJECT_NAME="$(basename "$ROOT")"
fi
PUBLISH_VOL="${PROJECT_NAME}_content_publish"
log "archiving publish volume=$PUBLISH_VOL (if present)"
if docker volume inspect "$PUBLISH_VOL" >/dev/null 2>&1; then
  docker run --rm \
    -v "$PUBLISH_VOL:/src:ro" \
    -v "$PAYLOAD:/out" \
    alpine:3.20 \
    sh -c 'cd /src && tar czf /out/publish.tar.gz .'
else
  log "publish volume missing — writing empty publish archive"
  tar czf "$PAYLOAD/publish.tar.gz" -T /dev/null
fi

# Per-artifact hashes.
(
  cd "$PAYLOAD"
  sha256sum content.dump analytics.dump desk.dump publish.tar.gz content-document-hashes.tsv \
    >HASHES
)

BACKUP_COMPLETED_AT="$(date -u +%Y-%m-%dT%H:%M:%SZ)"

python3 - <<PY
import json
from pathlib import Path

payload = Path("$PAYLOAD")
hashes = {}
for line in (payload / "HASHES").read_text(encoding="utf-8").splitlines():
    parts = line.split()
    if len(parts) >= 2:
        hashes[parts[1]] = parts[0]

docs = {}
tsv = payload / "content-document-hashes.tsv"
if tsv.exists():
    for line in tsv.read_text(encoding="utf-8").splitlines():
        if not line.strip():
            continue
        cols = line.split("\t")
        if len(cols) >= 4:
            docs[cols[0]] = {
                "sha256": cols[1],
                "revision": int(cols[2]),
                "live_revision": int(cols[3]),
            }

manifest = {
    "format": "karte-backup-v1",
    "created_at": "$BACKUP_COMPLETED_AT",
    "backup_started_at": "$BACKUP_STARTED_AT",
    "backup_completed_at": "$BACKUP_COMPLETED_AT",
    "schema_versions": {
        "content": int("$CONTENT_VER" or 0),
        "analytics": int("$ANALYTICS_VER" or 0),
        "desk": int("$DESK_VER" or 0),
    },
    "expected_app_schema": {
        "content": 7,
        "analytics": 6,
        "desk": 27,
    },
    "row_counts": {
        "content.companies": int("$COMPANIES" or 0),
        "content.brand_documents": int("$BRAND_DOCS" or 0),
        "desk.accounts": int("$ACCOUNTS" or 0),
        "analytics.events": int("$EVENTS" or 0),
        "analytics.reviews": int("$REVIEWS" or 0),
    },
    "content_document_hashes": docs,
    "hashes": hashes,
    "compose_project": "$PROJECT_NAME",
}
(payload / "manifest.json").write_text(json.dumps(manifest, indent=2, sort_keys=True) + "\n", encoding="utf-8")
PY

TAR="$WORKDIR/karte-backup-${STAMP}.tar"
(
  cd "$PAYLOAD"
  tar cf "$TAR" manifest.json HASHES content.dump analytics.dump desk.dump \
    publish.tar.gz content-document-hashes.tsv
)

OUT_FILE="$OUT_DIR/karte-backup-${STAMP}.tar.enc"
# Encrypt with PBKDF2; passphrase from env only (never argv).
openssl enc -aes-256-cbc -pbkdf2 -iter 100000 -salt \
  -in "$TAR" -out "$OUT_FILE" -pass env:KARTE_BACKUP_PASSPHRASE
chmod 600 "$OUT_FILE"

# Sidecar manifest copy (no secrets) for operators without decrypting first.
cp "$PAYLOAD/manifest.json" "${OUT_FILE%.tar.enc}.manifest.json"
chmod 600 "${OUT_FILE%.tar.enc}.manifest.json" 2>/dev/null || true

log "wrote encrypted backup: $OUT_FILE"
log "schema versions content=$CONTENT_VER analytics=$ANALYTICS_VER desk=$DESK_VER"
log "row counts companies=$COMPANIES brand_documents=$BRAND_DOCS accounts=$ACCOUNTS events=$EVENTS reviews=$REVIEWS"
log "BACKUP_OK"
printf '%s\n' "$OUT_FILE"
