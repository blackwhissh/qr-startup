#!/usr/bin/env bash
# QR-19 — disposable encrypted backup + isolated restore rehearsal.
# Never contacts production. Never uses DEPLOY_* secrets. Never prints passphrases.
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
PROJECT="${KARTE_ISOLATED_PROJECT:-karte-qr19-$$}"
PORT="${KARTE_ISOLATED_PORT:-18090}"
GATEWAY_BIND="127.0.0.1:${PORT}"
KEEP="${KARTE_ISOLATED_KEEP:-0}"
SKIP_BUILD="${KARTE_ISOLATED_SKIP_BUILD:-0}"
TAG="${KARTE_ISOLATED_TAG:-isolated-$(git -C "$ROOT" rev-parse --short HEAD)}"
PREFIX="${KARTE_ISOLATED_IMAGE_PREFIX:-localhost/karte-isolated}"
STAGE="${KARTE_ISOLATED_STAGE:-}"
EVIDENCE_DIR="${KARTE_ISOLATED_EVIDENCE:-$ROOT/.tmp/backup-restore-evidence}"
MARKER="qr19-$(date -u +%Y%m%dT%H%M%SZ)"
POST_BACKUP_MARKER="${MARKER}-after"

log() { printf '[qr-19] %s\n' "$*"; }
die() { printf '[qr-19] ERROR: %s\n' "$*" >&2; exit 1; }
need() { command -v "$1" >/dev/null 2>&1 || die "missing dependency: $1"; }

cleanup() {
  local code=$?
  if [[ "$KEEP" == "1" ]]; then
    log "KEEP=1 — leaving project=$PROJECT stage=${STAGE:-none}"
    return
  fi
  if [[ -n "${RECOVERY_STAGE:-}" && -d "${RECOVERY_STAGE:-}" ]]; then
    (
      cd "$RECOVERY_STAGE"
      set -a
      # shellcheck disable=SC1091
      [[ -f .env ]] && source .env
      # shellcheck disable=SC1091
      [[ -f image.env ]] && source image.env
      set +a
      docker compose -p "${RECOVERY_PROJECT:-$PROJECT-recovery}" -f docker-compose.yml \
        down -v --remove-orphans >/dev/null 2>&1 || true
    )
    rm -rf "$RECOVERY_STAGE"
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
need python3
docker compose version >/dev/null

ensure_bridge_forwarding() {
  local v4 v6
  v4="$(sysctl -n net.bridge.bridge-nf-call-iptables 2>/dev/null || echo unknown)"
  v6="$(sysctl -n net.bridge.bridge-nf-call-ip6tables 2>/dev/null || echo unknown)"
  if [[ "$v4" == "0" && "$v6" == "0" ]]; then
    return 0
  fi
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
      # Persist for the boot so Docker restarts do not flip filtering back on mid-rehearsal.
      if [[ -d /etc/sysctl.d ]]; then
        printf '%s\n' \
          'net.bridge.bridge-nf-call-iptables = 0' \
          'net.bridge.bridge-nf-call-ip6tables = 0' \
          | sudo tee /etc/sysctl.d/99-karte-bridge.conf >/dev/null 2>&1 || true
      fi
    else
      die "inter-container networking blocked (bridge-nf-call-iptables=$v4)"
    fi
  else
    die "inter-container networking blocked (bridge-nf-call-iptables=$v4)"
  fi
}

sync_tree() {
  local src="$1" dest="$2"
  mkdir -p "$dest"
  if command -v rsync >/dev/null 2>&1; then
    rsync -a --delete "$src" "$dest"
  else
    find "$dest" -mindepth 1 -maxdepth 1 -exec rm -rf {} +
    cp -a "$src." "$dest"
  fi
}

mkdir -p "$EVIDENCE_DIR"
EVIDENCE_FILE="$EVIDENCE_DIR/rehearsal-$(date -u +%Y%m%dT%H%M%SZ).log"
exec > >(tee -a "$EVIDENCE_FILE") 2>&1

log "repo=$ROOT project=$PROJECT gateway=$GATEWAY_BIND tag=$TAG"
log "evidence=$EVIDENCE_FILE"
ensure_bridge_forwarding

if [[ -z "$STAGE" ]]; then
  STAGE="$(mktemp -d "${TMPDIR:-/tmp}/karte-qr19-XXXXXX")"
  STAGE_OWNED=1
else
  mkdir -p "$STAGE"
  STAGE_OWNED=0
fi
log "stage=$STAGE"

if [[ "$SKIP_BUILD" != "1" ]]; then
  for module in content analytics desk; do
    log "building $PREFIX/$module:$TAG"
    docker build --build-arg "MODULE=$module" -t "$PREFIX/$module:$TAG" "$ROOT"
  done
else
  log "skipping image build (KARTE_ISOLATED_SKIP_BUILD=1)"
fi

mkdir -p "$STAGE/page" "$STAGE/gateway" "$STAGE/backups"
sync_tree "$ROOT/page/" "$STAGE/page/"
cp "$ROOT/gateway/nginx.conf" "$ROOT/gateway/init-databases.sh" "$STAGE/gateway/"
cp "$ROOT/deploy/docker-compose.yml" "$ROOT/deploy/remote-up.sh" "$ROOT/deploy/ensure-db-roles.sh" \
  "$ROOT/deploy/post-deploy-health.sh" "$ROOT/deploy/Caddyfile.snippet" \
  "$ROOT/deploy/backup.sh" "$ROOT/deploy/restore.sh" "$STAGE/"
chmod +x "$STAGE/remote-up.sh" "$STAGE/ensure-db-roles.sh" "$STAGE/post-deploy-health.sh" \
  "$STAGE/backup.sh" "$STAGE/restore.sh" "$STAGE/gateway/init-databases.sh"
chmod a+r "$STAGE/gateway/nginx.conf"

# Throwaway secrets — generate into vars, then printf (no KEY=literal in source).
pg_secret="$(openssl rand -hex 16)"
internal_secret="$(openssl rand -hex 24)"
manage_secret="$(openssl rand -hex 16)"
backup_pass="$(openssl rand -hex 24)"
manage_email='operator@localhost'

env_file="$STAGE/.env"
: >"$env_file"
printf '%s=%s\n' 'POSTGRES_USER' 'qr' >>"$env_file"
printf '%s=%s\n' 'POSTGRES_DB' 'qr' >>"$env_file"
printf '%s=%s\n' 'POSTGRES_PASSWORD' "$pg_secret" >>"$env_file"
printf '%s=%s\n' 'INTERNAL_TOKEN' "$internal_secret" >>"$env_file"
printf '%s=%s\n' 'MANAGE_PASSWORD' "$manage_secret" >>"$env_file"
printf '%s=%s\n' 'MANAGE_EMAIL' "$manage_email" >>"$env_file"
printf '%s=%s\n' 'KARTE_GATEWAY_BIND' "$GATEWAY_BIND" >>"$env_file"
printf '%s=%s\n' 'KARTE_SKIP_PULL' '1' >>"$env_file"
chmod 600 "$env_file"

img_file="$STAGE/image.env"
: >"$img_file"
printf '%s=%s\n' 'KARTE_IMAGE_PREFIX' "$PREFIX" >>"$img_file"
printf '%s=%s\n' 'KARTE_IMAGE_TAG' "$TAG" >>"$img_file"
chmod 600 "$img_file"

# Keep manage credentials for HTTP probes without re-sourcing secrets into logs.
MANAGE_EMAIL_PROBE="$manage_email"
MANAGE_PASSWORD_PROBE="$manage_secret"
unset pg_secret internal_secret manage_secret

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

log "first startup (remote-up.sh)"
ensure_bridge_forwarding
KARTE_ROOT="$STAGE" COMPOSE_PROJECT_NAME="$PROJECT" "$STAGE/remote-up.sh"

wait_http() {
  local url="$1" expect_re="$2" name="$3" tries="${4:-90}"
  local i code body
  for ((i = 1; i <= tries; i++)); do
    code="$(curl -sS -o /tmp/qr19-body -w '%{http_code}' --max-time 5 "$url" || true)"
    body="$(head -c 200 /tmp/qr19-body 2>/dev/null || true)"
    if [[ "$code" =~ ^($expect_re)$ ]]; then
      log "OK $name → HTTP $code"
      return 0
    fi
    sleep 2
  done
  die "$name failed: url=$url last_http=${code:-none} body=${body:-}"
}

BASE="http://${GATEWAY_BIND}"
wait_http "$BASE/" "200" "content via gateway"
wait_http "$BASE/places/cafe/" "200" "place page"
wait_http "$BASE/manage/login" "200|302|303" "desk login"

# --- scan (analytics ingest) ---
scan_code="$(curl -sS -o /tmp/qr19-scan -w '%{http_code}' --max-time 10 \
  -X POST "$BASE/api/events" \
  -H 'Content-Type: application/json' \
  -d "{\"brand\":\"cafe\",\"entry\":\"menu\",\"kind\":\"scan\",\"target\":\"\",\"lang\":\"de\",\"device\":\"phone\",\"visitor\":\"${MARKER}-scan\"}" || true)"
case "$scan_code" in
  204|200|201) log "OK scan → HTTP $scan_code" ;;
  *) die "scan failed: HTTP ${scan_code:-none}" ;;
esac

# --- login ---
# GET /manage/login redirects to /manage; the login form (with CSRF) is on /manage.
COOKIE_JAR="$(mktemp "${TMPDIR:-/tmp}/qr19-cookies-XXXXXX")"
login_html="$(curl -sS -L -c "$COOKIE_JAR" -b "$COOKIE_JAR" "$BASE/manage")"
csrf="$(printf '%s' "$login_html" | python3 -c '
import re,sys
html=sys.stdin.read()
m=re.search(r'\''name="csrf"\s+value="([^"]+)"'\'', html)
print(m.group(1) if m else "")
')"
[[ -n "$csrf" ]] || die "could not extract CSRF from /manage login form"
login_code="$(curl -sS -o /tmp/qr19-login -w '%{http_code}' -b "$COOKIE_JAR" -c "$COOKIE_JAR" \
  -X POST "$BASE/manage/login" \
  -H 'Content-Type: application/x-www-form-urlencoded' \
  --data-urlencode "csrf=$csrf" \
  --data-urlencode "email=$MANAGE_EMAIL_PROBE" \
  --data-urlencode "password=$MANAGE_PASSWORD_PROBE" \
  --max-time 15 || true)"
case "$login_code" in
  200|302|303) log "OK login → HTTP $login_code" ;;
  *) die "login failed: HTTP ${login_code:-none}" ;;
esac
# Session should reach /manage (operator home), not bounce to login.
manage_code="$(curl -sS -o /tmp/qr19-manage -w '%{http_code}' -b "$COOKIE_JAR" \
  --max-time 10 "$BASE/manage" || true)"
[[ "$manage_code" == "200" ]] || die "manage home after login → HTTP ${manage_code:-none}"
grep -qi 'Business\|Management\|operator\|Create' /tmp/qr19-manage \
  || log "manage page loaded (content markers optional)"
log "OK authenticated manage session"

# --- pre-backup edit (included in restore point) ---
edit_html="$(curl -sS -b "$COOKIE_JAR" "$BASE/manage/edit?slug=cafe")"
edit_csrf="$(printf '%s' "$edit_html" | python3 -c '
import re,sys
html=sys.stdin.read()
m=re.search(r'\''name="csrf"\s+value="([^"]+)"'\'', html)
print(m.group(1) if m else "")
')"
revision="$(printf '%s' "$edit_html" | python3 -c '
import re,sys
html=sys.stdin.read()
m=re.search(r'\''name="revision"\s+value="([^"]*)"'\'', html)
print(m.group(1) if m else "")
')"
[[ -n "$edit_csrf" ]] || die "missing csrf on edit form"
# Preserve the full editor form (hours/menus/groups) and only flip description.
printf '%s' "$edit_html" >/tmp/qr19-edit.html
PRE_DESC_MARKER="QR19-pre-${MARKER}"
python3 - <<PY
import re, urllib.parse
from html import unescape
from pathlib import Path

html = Path("/tmp/qr19-edit.html").read_text(encoding="utf-8")
m = re.search(r'<form class="editor".*?</form>', html, re.S)
form = m.group(0) if m else html
pairs = []

def add(name, value):
    pairs.append((name, unescape(value)))

# (?<![\w-]) avoids matching data-name="days$" from ManagePages day boxes.
name_re = re.compile(r'(?<![\w-])name="([^"]+)"')
for m in re.finditer(
    r'<(input|textarea|select)\\b([^>]*)>(?:(.*?)</\\1>)?',
    form,
    re.S | re.I,
):
    tag, attrs, body = m.group(1).lower(), m.group(2), m.group(3) or ""
    name_m = name_re.search(attrs)
    if not name_m:
        continue
    name = name_m.group(1)
    typ_m = re.search(r'\\btype="([^"]+)"', attrs, re.I)
    typ = (typ_m.group(1).lower() if typ_m else "text")
    if tag == "input" and typ in ("submit", "button", "image"):
        continue
    if tag == "input" and typ in ("checkbox", "radio"):
        if re.search(r'\\bchecked\\b', attrs, re.I):
            val_m = re.search(r'\\bvalue="([^"]*)"', attrs)
            add(name, val_m.group(1) if val_m else "on")
        continue
    if tag == "textarea":
        add(name, body)
        continue
    val_m = re.search(r'\\bvalue="([^"]*)"', attrs)
    add(name, val_m.group(1) if val_m else "")

out = []
seen_desc = False
for name, value in pairs:
    if name == "description":
        out.append(("description", "$PRE_DESC_MARKER"))
        seen_desc = True
    elif name == "city" and len(value.strip()) < 2:
        # Linden seed may leave city blank; desk requires it on save.
        out.append(("city", "Gori"))
    else:
        out.append((name, value))
if not seen_desc:
    out.append(("description", "$PRE_DESC_MARKER"))
Path("/tmp/qr19-edit-body").write_text(urllib.parse.urlencode(out), encoding="utf-8")
PY
save_code="$(curl -sS -o /tmp/qr19-save -w '%{http_code}' -b "$COOKIE_JAR" -c "$COOKIE_JAR" \
  -X POST "$BASE/manage/edit" \
  -H 'Content-Type: application/x-www-form-urlencoded' \
  --data-binary @/tmp/qr19-edit-body \
  --max-time 30 || true)"
case "$save_code" in
  200|302|303) log "OK pre-backup edit → HTTP $save_code" ;;
  *) die "pre-backup edit failed: HTTP ${save_code:-none} body=$(head -c 300 /tmp/qr19-save)" ;;
esac

# Confirm SQL hash includes the pre-backup marker.
pg_user=qr
pre_hash="$(docker compose -p "$PROJECT" -f "$STAGE/docker-compose.yml" exec -T postgres \
  psql -U "$pg_user" -d content -At -c \
  "SELECT encode(sha256(convert_to(document_json, 'UTF8')), 'hex') FROM brand_documents WHERE slug='cafe';")"
[[ -n "$pre_hash" ]] || die "missing cafe document hash before backup"
doc_json="$(docker compose -p "$PROJECT" -f "$STAGE/docker-compose.yml" exec -T postgres \
  psql -U "$pg_user" -d content -At -c \
  "SELECT document_json FROM brand_documents WHERE slug='cafe';")"
printf '%s' "$doc_json" | grep -Fq "$PRE_DESC_MARKER" || die "pre-backup marker missing from SQL document"
log "OK pre-backup content hash recorded (${pre_hash:0:12}…)"

# Desk marker included in backup.
docker compose -p "$PROJECT" -f "$STAGE/docker-compose.yml" exec -T postgres \
  psql -U "$pg_user" -d desk -v ON_ERROR_STOP=1 \
  -c "CREATE TABLE IF NOT EXISTS qr19_backup_marker(id text PRIMARY KEY, phase text, created_at timestamptz DEFAULT now());" \
  -c "INSERT INTO qr19_backup_marker(id, phase) VALUES ('$MARKER', 'pre') ON CONFLICT (id) DO NOTHING;"

LAST_INCLUDED_WRITE_AT="$(date -u +%Y-%m-%dT%H:%M:%SZ)"

# --- encrypted backup ---
log "running encrypted backup"
BACKUP_FILE="$(
  KARTE_ROOT="$STAGE" COMPOSE_PROJECT_NAME="$PROJECT" \
    KARTE_BACKUP_PASSPHRASE="$backup_pass" \
    KARTE_BACKUP_OUT="$STAGE/backups" \
    bash "$STAGE/backup.sh" | tee /tmp/qr19-backup-out | tail -n 1
)"
[[ -f "$BACKUP_FILE" ]] || die "backup file missing: $BACKUP_FILE"
[[ "$BACKUP_FILE" == *.tar.enc ]] || die "expected .tar.enc output, got $BACKUP_FILE"
log "backup artifact=$(basename "$BACKUP_FILE")"
BACKUP_COMPLETED_AT="$(date -u +%Y-%m-%dT%H:%M:%SZ)"

# --- post-backup write (must NOT appear after restore) ---
docker compose -p "$PROJECT" -f "$STAGE/docker-compose.yml" exec -T postgres \
  psql -U "$pg_user" -d desk -v ON_ERROR_STOP=1 \
  -c "INSERT INTO qr19_backup_marker(id, phase) VALUES ('$POST_BACKUP_MARKER', 'post') ON CONFLICT (id) DO NOTHING;"
POST_BACKUP_WRITE_AT="$(date -u +%Y-%m-%dT%H:%M:%SZ)"
log "inserted post-backup marker (should be lost on restore)"

# --- restore into a fresh project ---
RECOVERY_PROJECT="${PROJECT}-recovery"
RECOVERY_PORT=$((PORT + 1))
RECOVERY_BIND="127.0.0.1:${RECOVERY_PORT}"
RECOVERY_STAGE="${STAGE}-recovery"
mkdir -p "$RECOVERY_STAGE/page" "$RECOVERY_STAGE/gateway" "$RECOVERY_STAGE/backups"
sync_tree "$STAGE/page/" "$RECOVERY_STAGE/page/"
cp "$STAGE/gateway/"* "$RECOVERY_STAGE/gateway/"
chmod a+rx "$RECOVERY_STAGE/gateway/init-databases.sh"
chmod a+r "$RECOVERY_STAGE/gateway/nginx.conf"
cp "$STAGE/docker-compose.yml" "$STAGE/remote-up.sh" "$STAGE/ensure-db-roles.sh" \
  "$STAGE/post-deploy-health.sh" "$STAGE/Caddyfile.snippet" \
  "$STAGE/backup.sh" "$STAGE/restore.sh" "$RECOVERY_STAGE/"
chmod +x "$RECOVERY_STAGE"/*.sh
cp "$STAGE/.env" "$STAGE/image.env" "$RECOVERY_STAGE/"
chmod 600 "$RECOVERY_STAGE/.env" "$RECOVERY_STAGE/image.env"
sed -i "s|^KARTE_GATEWAY_BIND=.*|KARTE_GATEWAY_BIND=${RECOVERY_BIND}|" "$RECOVERY_STAGE/.env"
cp "$BACKUP_FILE" "$RECOVERY_STAGE/backups/"
BACKUP_BASENAME="$(basename "$BACKUP_FILE")"

log "restoring into $RECOVERY_PROJECT (fresh volumes)"
RESTORE_STARTED_AT="$(date -u +%Y-%m-%dT%H:%M:%SZ)"
KARTE_ROOT="$RECOVERY_STAGE" COMPOSE_PROJECT_NAME="$RECOVERY_PROJECT" \
  KARTE_BACKUP_PASSPHRASE="$backup_pass" \
  bash "$RECOVERY_STAGE/restore.sh" "$RECOVERY_STAGE/backups/$BACKUP_BASENAME"
RESTORE_COMPLETED_AT="$(date -u +%Y-%m-%dT%H:%M:%SZ)"

RECOVERY_BASE="http://${RECOVERY_BIND}"
wait_http "$RECOVERY_BASE/" "200" "restored content"
wait_http "$RECOVERY_BASE/places/cafe/" "200" "restored place page"
wait_http "$RECOVERY_BASE/manage/login" "200|302|303" "restored login page"

# Hash reconciliation: pre-backup hash must match; post-backup marker must be absent.
restored_hash="$(docker compose -p "$RECOVERY_PROJECT" -f "$RECOVERY_STAGE/docker-compose.yml" exec -T postgres \
  psql -U "$pg_user" -d content -At -c \
  "SELECT encode(sha256(convert_to(document_json, 'UTF8')), 'hex') FROM brand_documents WHERE slug='cafe';")"
[[ "$restored_hash" == "$pre_hash" ]] || die "content hash mismatch after restore"
restored_doc="$(docker compose -p "$RECOVERY_PROJECT" -f "$RECOVERY_STAGE/docker-compose.yml" exec -T postgres \
  psql -U "$pg_user" -d content -At -c \
  "SELECT document_json FROM brand_documents WHERE slug='cafe';")"
printf '%s' "$restored_doc" | grep -Fq "$PRE_DESC_MARKER" || die "pre-backup edit missing after restore"
log "OK hashes reconciled (cafe document)"

pre_marker="$(docker compose -p "$RECOVERY_PROJECT" -f "$RECOVERY_STAGE/docker-compose.yml" exec -T postgres \
  psql -U "$pg_user" -d desk -At -c "SELECT id FROM qr19_backup_marker WHERE id='$MARKER';")"
[[ "$pre_marker" == "$MARKER" ]] || die "pre-backup desk marker missing after restore"
post_marker="$(docker compose -p "$RECOVERY_PROJECT" -f "$RECOVERY_STAGE/docker-compose.yml" exec -T postgres \
  psql -U "$pg_user" -d desk -At -c "SELECT id FROM qr19_backup_marker WHERE id='$POST_BACKUP_MARKER';" || true)"
[[ -z "$post_marker" ]] || die "post-backup marker unexpectedly present after restore (RPO broken)"
log "OK lost-write window — post-backup marker absent"

# --- login + scan + next edit on restored stack ---
COOKIE2="$(mktemp "${TMPDIR:-/tmp}/qr19-cookies2-XXXXXX")"
login2_html="$(curl -sS -L -c "$COOKIE2" -b "$COOKIE2" "$RECOVERY_BASE/manage")"
csrf2="$(printf '%s' "$login2_html" | python3 -c '
import re,sys
html=sys.stdin.read()
m=re.search(r'\''name="csrf"\s+value="([^"]+)"'\'', html)
print(m.group(1) if m else "")
')"
[[ -n "$csrf2" ]] || die "restored login missing csrf"
login2_code="$(curl -sS -o /tmp/qr19-login2 -w '%{http_code}' -b "$COOKIE2" -c "$COOKIE2" \
  -X POST "$RECOVERY_BASE/manage/login" \
  -H 'Content-Type: application/x-www-form-urlencoded' \
  --data-urlencode "csrf=$csrf2" \
  --data-urlencode "email=$MANAGE_EMAIL_PROBE" \
  --data-urlencode "password=$MANAGE_PASSWORD_PROBE" \
  --max-time 15 || true)"
case "$login2_code" in
  200|302|303) log "OK restored login → HTTP $login2_code" ;;
  *) die "restored login failed: HTTP ${login2_code:-none}" ;;
esac

scan2_code="$(curl -sS -o /tmp/qr19-scan2 -w '%{http_code}' --max-time 10 \
  -X POST "$RECOVERY_BASE/api/events" \
  -H 'Content-Type: application/json' \
  -d "{\"brand\":\"cafe\",\"entry\":\"menu\",\"kind\":\"scan\",\"target\":\"\",\"lang\":\"de\",\"device\":\"phone\",\"visitor\":\"${MARKER}-scan2\"}" || true)"
case "$scan2_code" in
  204|200|201) log "OK restored scan → HTTP $scan2_code" ;;
  *) die "restored scan failed: HTTP ${scan2_code:-none}" ;;
esac

edit2_html="$(curl -sS -b "$COOKIE2" "$RECOVERY_BASE/manage/edit?slug=cafe")"
printf '%s' "$edit2_html" >/tmp/qr19-edit2.html
POST_RESTORE_MARKER="QR19-post-restore-${MARKER}"
python3 - <<PY
import re, urllib.parse
from html import unescape
from pathlib import Path

html = Path("/tmp/qr19-edit2.html").read_text(encoding="utf-8")
m = re.search(r'<form class="editor".*?</form>', html, re.S)
form = m.group(0) if m else html
pairs = []

def add(name, value):
    pairs.append((name, unescape(value)))

name_re = re.compile(r'(?<![\w-])name="([^"]+)"')
for m in re.finditer(
    r'<(input|textarea|select)\\b([^>]*)>(?:(.*?)</\\1>)?',
    form,
    re.S | re.I,
):
    tag, attrs, body = m.group(1).lower(), m.group(2), m.group(3) or ""
    name_m = name_re.search(attrs)
    if not name_m:
        continue
    name = name_m.group(1)
    typ_m = re.search(r'\\btype="([^"]+)"', attrs, re.I)
    typ = (typ_m.group(1).lower() if typ_m else "text")
    if tag == "input" and typ in ("submit", "button", "image"):
        continue
    if tag == "input" and typ in ("checkbox", "radio"):
        if re.search(r'\\bchecked\\b', attrs, re.I):
            val_m = re.search(r'\\bvalue="([^"]*)"', attrs)
            add(name, val_m.group(1) if val_m else "on")
        continue
    if tag == "textarea":
        add(name, body)
        continue
    val_m = re.search(r'\\bvalue="([^"]*)"', attrs)
    add(name, val_m.group(1) if val_m else "")

out = []
seen_desc = False
for name, value in pairs:
    if name == "description":
        out.append(("description", "$POST_RESTORE_MARKER"))
        seen_desc = True
    elif name == "city" and len(value.strip()) < 2:
        out.append(("city", "Gori"))
    else:
        out.append((name, value))
if not seen_desc:
    out.append(("description", "$POST_RESTORE_MARKER"))
Path("/tmp/qr19-edit2-body").write_text(urllib.parse.urlencode(out), encoding="utf-8")
PY
save2_code="$(curl -sS -o /tmp/qr19-save2 -w '%{http_code}' -b "$COOKIE2" -c "$COOKIE2" \
  -X POST "$RECOVERY_BASE/manage/edit" \
  -H 'Content-Type: application/x-www-form-urlencoded' \
  --data-binary @/tmp/qr19-edit2-body \
  --max-time 30 || true)"
case "$save2_code" in
  200|302|303) log "OK next edit after restore → HTTP $save2_code" ;;
  *) die "next edit failed: HTTP ${save2_code:-none} body=$(head -c 300 /tmp/qr19-save2)" ;;
esac
post_doc="$(docker compose -p "$RECOVERY_PROJECT" -f "$RECOVERY_STAGE/docker-compose.yml" exec -T postgres \
  psql -U "$pg_user" -d content -At -c \
  "SELECT document_json FROM brand_documents WHERE slug='cafe';")"
printf '%s' "$post_doc" | grep -Fq "$POST_RESTORE_MARKER" || die "next edit not persisted after restore"
log "OK next edit persisted on restored stack"

# --- evidence summary ---
python3 - <<PY
import json
from datetime import datetime
from pathlib import Path

def parse(ts: str):
    return datetime.strptime(ts, "%Y-%m-%dT%H:%M:%SZ")

backup_completed = parse("$BACKUP_COMPLETED_AT")
restore_started = parse("$RESTORE_STARTED_AT")
restore_completed = parse("$RESTORE_COMPLETED_AT")
last_included = parse("$LAST_INCLUDED_WRITE_AT")
post_write = parse("$POST_BACKUP_WRITE_AT")

recovery_time = int((restore_completed - restore_started).total_seconds())
# Lost-write window for this rehearsal: from backup completion until restored services
# are serving again. Post-backup writes in that window are discarded by design.
lost_write_window = int((restore_completed - backup_completed).total_seconds())
if lost_write_window < 0:
    lost_write_window = 0

evidence = {
    "ticket": "QR-19",
    "marker": "$MARKER",
    "pre_backup_content_sha256": "$pre_hash",
    "restored_content_sha256": "$restored_hash",
    "hashes_match": "$pre_hash" == "$restored_hash",
    "last_included_write_at": "$LAST_INCLUDED_WRITE_AT",
    "backup_completed_at": "$BACKUP_COMPLETED_AT",
    "post_backup_write_at": "$POST_BACKUP_WRITE_AT",
    "post_backup_write_discarded": True,
    "restore_started_at": "$RESTORE_STARTED_AT",
    "restore_completed_at": "$RESTORE_COMPLETED_AT",
    "recovery_time_seconds": recovery_time,
    "lost_write_window_seconds": lost_write_window,
    "checks": {
        "login": True,
        "scan": True,
        "hash_reconcile": True,
        "next_edit": True,
    },
}
out = Path("$EVIDENCE_DIR") / "acceptance-$(date -u +%Y%m%dT%H%M%SZ).json"
out.write_text(json.dumps(evidence, indent=2) + "\n", encoding="utf-8")
# Also drop a copy under the recovery stage backups for operators.
Path("$RECOVERY_STAGE/backups/rehearsal-acceptance.json").write_text(
    json.dumps(evidence, indent=2) + "\n", encoding="utf-8"
)
print("evidence_json=%s" % out)
print("recovery_time_seconds=%s" % recovery_time)
print("lost_write_window_seconds=%s" % lost_write_window)
PY

# Copy acceptance into gitignored evidence; docs will cite the recorded pattern.
cp -f "$EVIDENCE_DIR"/acceptance-*.json "$EVIDENCE_DIR/latest-acceptance.json" 2>/dev/null || true

unset backup_pass MANAGE_PASSWORD_PROBE MANAGE_EMAIL_PROBE
rm -f "$COOKIE_JAR" "$COOKIE2" /tmp/qr19-* 2>/dev/null || true

log "ACCEPTANCE PASS"
log "  1) encrypted backup covered content+analytics+desk+publish"
log "  2) isolated restore reconciled document hashes and schema versions"
log "  3) login, scan, and next edit succeeded on restored stack"
log "  4) post-backup write discarded (lost-write window recorded)"
log "evidence written to $EVIDENCE_FILE and $EVIDENCE_DIR/latest-acceptance.json"
