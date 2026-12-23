#!/usr/bin/env bash
# QR-19 — restore an encrypted coordinated backup into a Compose project.
# Prefer a fresh Postgres volume. Never prints passphrases or secrets.
#
# Usage:
#   KARTE_BACKUP_PASSPHRASE='…' ./restore.sh /path/to/karte-backup-….tar.enc
#
# Env:
#   KARTE_ROOT / COMPOSE_PROJECT_NAME / image.env — same as remote-up
#   KARTE_BACKUP_PASSPHRASE — required to decrypt
#   KARTE_RESTORE_SKIP_APPS=1 — only restore Postgres + publish (no remote-up)
#   KARTE_RESTORE_ALLOW_NEWER=0 — refuse backup schema > expected app schema
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ROOT="${KARTE_ROOT:-$SCRIPT_DIR}"
cd "$ROOT"

log() { printf '[karte-restore] %s\n' "$*"; }
die() { printf '[karte-restore] ERROR: %s\n' "$*" >&2; exit 1; }

need() { command -v "$1" >/dev/null 2>&1 || die "missing dependency: $1"; }

need docker
need openssl
need sha256sum
need python3
docker compose version >/dev/null

ARCHIVE="${1:-}"
[[ -n "$ARCHIVE" ]] || die "usage: $0 /path/to/karte-backup-….tar.enc"
[[ -f "$ARCHIVE" ]] || die "backup not found: $ARCHIVE"
[[ -f "$ROOT/docker-compose.yml" ]] || die "missing $ROOT/docker-compose.yml"
[[ -f "$ROOT/.env" ]] || die "missing $ROOT/.env"
[[ -n "${KARTE_BACKUP_PASSPHRASE:-}" ]] || die "set KARTE_BACKUP_PASSPHRASE"

# App schema baselines (must match SchemaMigrator.CURRENT_VERSION).
EXPECTED_CONTENT=7
EXPECTED_ANALYTICS=6
EXPECTED_DESK=25

set -a
# shellcheck disable=SC1091
source "$ROOT/.env"
if [[ -f "$ROOT/image.env" ]]; then
  # shellcheck disable=SC1091
  source "$ROOT/image.env"
fi
set +a

PG_USER="${POSTGRES_USER:-qr}"

COMPOSE=(docker compose)
if [[ -n "${COMPOSE_PROJECT_NAME:-}" ]]; then
  COMPOSE+=(-p "$COMPOSE_PROJECT_NAME")
fi
COMPOSE+=(-f "$ROOT/docker-compose.yml")

RESTORE_STARTED_AT="$(date -u +%Y-%m-%dT%H:%M:%SZ)"
WORKDIR="$(mktemp -d "${TMPDIR:-/tmp}/karte-restore-XXXXXX")"
cleanup() {
  local code=$?
  rm -rf "$WORKDIR"
  exit "$code"
}
trap cleanup EXIT

log "decrypting archive"
TAR="$WORKDIR/backup.tar"
openssl enc -d -aes-256-cbc -pbkdf2 -iter 100000 \
  -in "$ARCHIVE" -out "$TAR" -pass env:KARTE_BACKUP_PASSPHRASE \
  || die "decrypt failed (wrong passphrase or corrupt archive)"

PAYLOAD="$WORKDIR/payload"
mkdir -p "$PAYLOAD"
tar xf "$TAR" -C "$PAYLOAD"

[[ -f "$PAYLOAD/manifest.json" ]] || die "archive missing manifest.json"
[[ -f "$PAYLOAD/HASHES" ]] || die "archive missing HASHES"

log "verifying artifact hashes"
(
  cd "$PAYLOAD"
  sha256sum -c HASHES
) || die "hash mismatch — refusing restore"

# Version + format checks from manifest.
python3 - <<PY
import json, sys
from pathlib import Path

manifest = json.loads(Path("$PAYLOAD/manifest.json").read_text(encoding="utf-8"))
if manifest.get("format") != "karte-backup-v1":
    print("unsupported backup format: " + str(manifest.get("format")), file=sys.stderr)
    sys.exit(1)
sv = manifest.get("schema_versions") or {}
content = int(sv.get("content") or 0)
analytics = int(sv.get("analytics") or 0)
desk = int(sv.get("desk") or 0)
allow_newer = "${KARTE_RESTORE_ALLOW_NEWER:-0}" == "1"
expected = {
    "content": $EXPECTED_CONTENT,
    "analytics": $EXPECTED_ANALYTICS,
    "desk": $EXPECTED_DESK,
}
for name, got, exp in (
    ("content", content, expected["content"]),
    ("analytics", analytics, expected["analytics"]),
    ("desk", desk, expected["desk"]),
):
    if got > exp and not allow_newer:
        print(
            f"backup {name} schema_meta.version={got} is newer than app baseline {exp}; "
            "deploy a matching app build or set KARTE_RESTORE_ALLOW_NEWER=1",
            file=sys.stderr,
        )
        sys.exit(2)
    if got < 1:
        print(f"backup {name} schema version missing or zero", file=sys.stderr)
        sys.exit(2)
print(f"OK version check content={content} analytics={analytics} desk={desk}")
PY

# Bring Postgres up on a (preferably fresh) volume.
log "starting postgres"
"${COMPOSE[@]}" up -d postgres
if ! "${COMPOSE[@]}" up -d --wait postgres 2>/dev/null; then
  for ((i = 1; i <= 90; i++)); do
    if "${COMPOSE[@]}" exec -T postgres pg_isready -U "$PG_USER" >/dev/null 2>&1; then
      break
    fi
    sleep 1
  done
fi

# Wait until init-databases has created all three DBs.
for db in content analytics desk; do
  ready=0
  for ((i = 1; i <= 90; i++)); do
    if "${COMPOSE[@]}" exec -T postgres \
      psql -U "$PG_USER" -d "$db" -At -c 'select 1' >/dev/null 2>&1; then
      ready=1
      break
    fi
    sleep 1
  done
  [[ "$ready" == "1" ]] || die "database $db never became available"
done

# Stop apps so restores are not racing writers (ignore if not running).
log "stopping app services for restore"
"${COMPOSE[@]}" stop content analytics desk gateway 2>/dev/null || true

log "restoring databases"
for db in content analytics desk; do
  "${COMPOSE[@]}" exec -T postgres \
    pg_restore -U "$PG_USER" -d "$db" --clean --if-exists --no-owner --no-acl \
    <"$PAYLOAD/${db}.dump" \
    || die "pg_restore failed for $db"
done

# Publish volume restore.
PROJECT_NAME="${COMPOSE_PROJECT_NAME:-}"
if [[ -z "$PROJECT_NAME" ]]; then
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

log "restoring publish volume=$PUBLISH_VOL"
# Ensure the named volume exists (create via a short compose run if needed).
"${COMPOSE[@]}" up -d --no-start content >/dev/null 2>&1 || true
docker volume inspect "$PUBLISH_VOL" >/dev/null 2>&1 \
  || die "publish volume $PUBLISH_VOL missing after compose up --no-start content"

PUBLISH_SRC="$WORKDIR/publish-src"
mkdir -p "$PUBLISH_SRC"
tar xzf "$PAYLOAD/publish.tar.gz" -C "$PUBLISH_SRC"
docker run --rm \
  -v "$PUBLISH_VOL:/dest" \
  -v "$PUBLISH_SRC:/src:ro" \
  alpine:3.20 \
  sh -c 'rm -rf /dest/..?* /dest/.[!.]* /dest/* 2>/dev/null; cp -a /src/. /dest/ || true'

# Reconcile schema versions + content document hashes against manifest.
log "reconciling hashes and schema versions"
python3 - <<'PY' "$PAYLOAD/manifest.json" "$ROOT" "${COMPOSE[*]}" "$PG_USER"
import json, subprocess, sys
from pathlib import Path

manifest_path, root, compose_joined, pg_user = sys.argv[1:5]
compose = compose_joined.split()
manifest = json.loads(Path(manifest_path).read_text(encoding="utf-8"))

def psql(db: str, sql: str) -> str:
    cmd = compose + ["exec", "-T", "postgres", "psql", "-U", pg_user, "-d", db, "-At", "-c", sql]
    out = subprocess.check_output(cmd, cwd=root, text=True)
    return out.strip()

for db, key in (("content", "content"), ("analytics", "analytics"), ("desk", "desk")):
    got = int(psql(db, "SELECT version FROM schema_meta WHERE singleton = 1;") or "0")
    expected = int((manifest.get("schema_versions") or {}).get(key) or 0)
    if got != expected:
        print(f"schema version mismatch for {db}: restored={got} backup={expected}", file=sys.stderr)
        sys.exit(3)

# Document hashes
rows = psql(
    "content",
    "SELECT slug || E'\\t' || encode(sha256(convert_to(document_json, 'UTF8')), 'hex') "
    "|| E'\\t' || revision || E'\\t' || live_revision FROM brand_documents ORDER BY slug;",
)
restored = {}
for line in rows.splitlines():
    if not line.strip():
        continue
    slug, digest, rev, live = line.split("\t")
    restored[slug] = {"sha256": digest, "revision": int(rev), "live_revision": int(live)}

expected_docs = manifest.get("content_document_hashes") or {}
if set(restored) != set(expected_docs):
    print(
        f"brand_documents slug set mismatch restored={sorted(restored)} backup={sorted(expected_docs)}",
        file=sys.stderr,
    )
    sys.exit(3)
for slug, meta in expected_docs.items():
    if restored[slug]["sha256"] != meta["sha256"]:
        print(f"document hash mismatch for slug={slug}", file=sys.stderr)
        sys.exit(3)
    if restored[slug]["revision"] != int(meta["revision"]):
        print(f"revision mismatch for slug={slug}", file=sys.stderr)
        sys.exit(3)

counts = manifest.get("row_counts") or {}
checks = [
    ("content", "SELECT count(*) FROM companies;", "content.companies"),
    ("content", "SELECT count(*) FROM brand_documents;", "content.brand_documents"),
    ("desk", "SELECT count(*) FROM accounts;", "desk.accounts"),
    ("analytics", "SELECT count(*) FROM events;", "analytics.events"),
    ("analytics", "SELECT count(*) FROM reviews;", "analytics.reviews"),
]
for db, sql, key in checks:
    got = int(psql(db, sql) or "0")
    exp = int(counts.get(key) or 0)
    if got != exp:
        print(f"row count mismatch {key}: restored={got} backup={exp}", file=sys.stderr)
        sys.exit(3)

print("OK hash/schema/row reconciliation")
PY

RESTORE_DB_DONE_AT="$(date -u +%Y-%m-%dT%H:%M:%SZ)"

if [[ "${KARTE_RESTORE_SKIP_APPS:-0}" == "1" ]]; then
  log "KARTE_RESTORE_SKIP_APPS=1 — skipping app startup"
else
  if [[ -x "$ROOT/remote-up.sh" ]]; then
    log "starting stack via remote-up.sh"
    KARTE_ROOT="$ROOT" COMPOSE_PROJECT_NAME="${COMPOSE_PROJECT_NAME:-}" \
      bash "$ROOT/remote-up.sh"
  else
    log "starting remaining services"
    "${COMPOSE[@]}" up -d --remove-orphans
  fi
fi

RESTORE_COMPLETED_AT="$(date -u +%Y-%m-%dT%H:%M:%SZ)"

# Emit timing evidence (ISO timestamps only; no secrets).
python3 - <<PY
import json
from pathlib import Path
from datetime import datetime

def parse(ts: str):
    return datetime.strptime(ts, "%Y-%m-%dT%H:%M:%SZ")

started = parse("$RESTORE_STARTED_AT")
db_done = parse("$RESTORE_DB_DONE_AT")
done = parse("$RESTORE_COMPLETED_AT")
manifest = json.loads(Path("$PAYLOAD/manifest.json").read_text(encoding="utf-8"))
backup_completed = manifest.get("backup_completed_at") or manifest.get("created_at")
evidence = {
    "restore_started_at": "$RESTORE_STARTED_AT",
    "restore_db_done_at": "$RESTORE_DB_DONE_AT",
    "restore_completed_at": "$RESTORE_COMPLETED_AT",
    "recovery_time_seconds": int((done - started).total_seconds()),
    "db_restore_seconds": int((db_done - started).total_seconds()),
    "backup_completed_at": backup_completed,
    # RPO upper bound for this rehearsal: writes after backup_completed are lost.
    "lost_write_window_note": (
        "Any write committed after backup_completed_at is outside the restore point "
        "(lost-write window = time from backup_completed_at until service returns)."
    ),
}
out = Path("$ROOT/backups") / "last-restore-evidence.json"
out.parent.mkdir(parents=True, exist_ok=True)
out.write_text(json.dumps(evidence, indent=2) + "\n", encoding="utf-8")
print("RESTORE_OK recovery_time_seconds=%s" % evidence["recovery_time_seconds"])
print("evidence=%s" % out)
PY
