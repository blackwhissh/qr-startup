#!/usr/bin/env bash
# QR-20 — controllable secret scan with a deliberate fixture positive control.
# Never prints secret values. Complements org-level GitGuardian; this script is
# repo-local and fails CI when the fixture is not detected or when high-confidence
# credential patterns appear outside the fixture path.
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT"

FIXTURE="scripts/fixtures/qr20-test-secret.fixture"
MARKER_NAME="QR20_TEST_SECRET_FIXTURE"
# Match assignment form only; do not echo the value.
MARKER_RE="${MARKER_NAME}=.+"

log() { printf '[qr-20-secrets] %s\n' "$*"; }
die() { printf '[qr-20-secrets] ERROR: %s\n' "$*" >&2; exit 1; }

log "repo=$ROOT"

[[ -f "$FIXTURE" ]] || die "missing positive-control fixture: $FIXTURE"

# --- Positive control: test secret must be detected in the fixture ---
if ! grep -Eq "$MARKER_RE" "$FIXTURE"; then
  die "fixture does not contain ${MARKER_NAME}=… (scanner positive control broken)"
fi
log "OK test secret detected in $FIXTURE"

# Marker must not leak elsewhere in tracked (or working-tree text) files.
hits=0
while IFS= read -r -d '' f; do
  rel="${f#./}"
  [[ "$rel" == "$FIXTURE" ]] && continue
  [[ "$rel" == .git/* ]] && continue
  [[ "$rel" == .cursor/* ]] && continue
  [[ "$rel" == .tmp/* ]] && continue
  [[ "$rel" == services/*/target/* ]] && continue
  if grep -Eq "$MARKER_RE" "$f" 2>/dev/null; then
    printf '[qr-20-secrets] ERROR: marker leaked outside fixture: %s\n' "$rel" >&2
    hits=$((hits + 1))
  fi
done < <(find . -type f \( \
  -name '*.md' -o -name '*.yml' -o -name '*.yaml' -o -name '*.sh' -o -name '*.js' \
  -o -name '*.mjs' -o -name '*.java' -o -name '*.properties' -o -name '*.xml' \
  -o -name '*.html' -o -name '*.css' -o -name '*.json' -o -name '*.env' \
  -o -name '*.fixture' -o -name 'Dockerfile' -o -name '.gitignore' \
  \) -print0 2>/dev/null)
[[ "$hits" -eq 0 ]] || die "QR20 test marker found outside $FIXTURE ($hits file(s))"
log "OK test marker confined to fixture"

# --- High-confidence patterns in source (exclude fixture; never print matches) ---
# Report path + rule id only. Matched values are never printed.
scan_rule() {
  local rule="$1" pattern="$2"
  local found=0 line
  while IFS= read -r -d '' f; do
    rel="${f#./}"
    [[ "$rel" == "$FIXTURE" ]] && continue
    [[ "$rel" == .git/* || "$rel" == .cursor/* || "$rel" == .tmp/* ]] && continue
    [[ "$rel" == services/*/target/* ]] && continue
    while IFS= read -r line; do
      # Documented forbidden/dev sentinels and typographic placeholders are not secrets.
      case "$line" in
        *dev-internal-token*|*"'…'"*|*\"…\"*|*'…'*|*PASSWORD=\$\{*|*TOKEN=\$\{*|*PASSWORD:-\$*|*TOKEN:-\$*)
          continue
          ;;
      esac
      printf '[qr-20-secrets] ERROR: rule=%s path=%s\n' "$rule" "$rel" >&2
      found=1
      break
    done < <(grep -E "$pattern" "$f" 2>/dev/null || true)
  done < <(find . -type f \( \
    -name '*.md' -o -name '*.yml' -o -name '*.yaml' -o -name '*.sh' -o -name '*.js' \
    -o -name '*.mjs' -o -name '*.java' -o -name '*.properties' -o -name '*.xml' \
    -o -name '*.html' -o -name '*.css' -o -name '*.json' -o -name '*.env' \
    -o -name 'Dockerfile' -o -name '*.pem' -o -name '*.key' \
    \) -print0 2>/dev/null)
  [[ "$found" -eq 0 ]] || return 1
  return 0
}

failed=0
scan_rule "private-key-pem" '-----BEGIN (RSA |OPENSSH |EC )?PRIVATE KEY-----' || failed=1
scan_rule "aws-access-key-id" '\bAKIA[0-9A-Z]{16}\b' || failed=1
scan_rule "github-pat" '\b(ghp|gho|ghu|ghs|ghr)_[A-Za-z0-9_]{36,}\b' || failed=1
# Literal production-looking env assignments committed to the tree (values present).
# Allow docs/scripts that name vars, use ${…}, ellipsis placeholders, or the
# forbidden development sentinel rejected by remote-up.
scan_rule "committed-manage-password-assignment" '^[[:space:]]*MANAGE_PASSWORD=[^[:space:]?$]{8,}' || failed=1
scan_rule "committed-internal-token-assignment" '^[[:space:]]*INTERNAL_TOKEN=[^[:space:]?$]{8,}' || failed=1
scan_rule "committed-postgres-password-assignment" '^[[:space:]]*POSTGRES_PASSWORD=[^[:space:]?$]{8,}' || failed=1

[[ "$failed" -eq 0 ]] || die "secret scan failed (see rule/path lines above; values not printed)"
log "OK no high-confidence secrets outside fixture"
log "ACCEPTANCE PASS (test secret detected; logs redact values by design)"
