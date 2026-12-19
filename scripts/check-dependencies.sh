#!/usr/bin/env bash
# QR-20 — lightweight Maven dependency scan for CI / isolated rehearsal.
# Fails on SNAPSHOT runtime/compile deps. Never prints credentials (Maven uses
# settings.xml / env only; this script does not echo passwords).
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT"

log() { printf '[qr-20-deps] %s\n' "$*"; }
die() { printf '[qr-20-deps] ERROR: %s\n' "$*" >&2; exit 1; }

need() { command -v "$1" >/dev/null 2>&1 || die "missing dependency: $1"; }
need mvn

# Cap wall time so a stuck resolver cannot hold CI/CD for 15+ minutes.
TIMEOUT_SEC="${KARTE_DEPS_TIMEOUT_SEC:-180}"
run_mvn() {
  local logf="$1"
  shift
  if command -v timeout >/dev/null 2>&1; then
    timeout --signal=KILL "${TIMEOUT_SEC}" mvn "$@" >"$logf" 2>&1
  else
    mvn "$@" >"$logf" 2>&1
  fi
}

log "repo=$ROOT"
OUT="$(mktemp "${TMPDIR:-/tmp}/karte-deps-XXXXXX.txt")"
MVNLOG="$(mktemp "${TMPDIR:-/tmp}/karte-deps-mvn-XXXXXX.log")"
cleanup() { rm -f "$OUT" "$MVNLOG"; }
trap cleanup EXIT

log "mvn dependency:list (content, analytics, desk); timeout=${TIMEOUT_SEC}s"
# Prefer offline after a prior verify/package warmed ~/.m2; fall back online.
# Maven Central 429s can stall the resolver until the wall-clock timeout; retry those.
ONLINE_RETRIES="${KARTE_DEPS_ONLINE_RETRIES:-3}"
set +e
run_mvn "$MVNLOG" -B -o -pl services/content,services/analytics,services/desk -am \
  dependency:list \
  -DoutputFile="$OUT" \
  -DappendOutput=true \
  -DexcludeTransitive=false
rc=$?
attempt=0
while [[ $rc -ne 0 && $attempt -lt $ONLINE_RETRIES ]]; do
  attempt=$((attempt + 1))
  log "dependency:list failed (rc=$rc); online retry ${attempt}/${ONLINE_RETRIES}"
  if [[ $attempt -gt 1 ]]; then
    sleep $((attempt * 8))
  fi
  : >"$OUT"
  run_mvn "$MVNLOG" -B -pl services/content,services/analytics,services/desk -am \
    dependency:list \
    -DoutputFile="$OUT" \
    -DappendOutput=true \
    -DexcludeTransitive=false
  rc=$?
done
set -e

if [[ $rc -ne 0 ]]; then
  # No secrets expected in dependency plugin logs; still truncate for noise.
  tail -n 40 "$MVNLOG" >&2 || true
  if [[ $rc -eq 137 || $rc -eq 124 ]]; then
    die "mvn dependency:list timed out after ${TIMEOUT_SEC}s"
  fi
  die "mvn dependency:list failed"
fi

[[ -s "$OUT" ]] || die "dependency list empty"

# Fail closed on SNAPSHOT artifacts in the resolved list.
if grep -E ':[0-9][^:]*-SNAPSHOT(:|,|$)' "$OUT" >/dev/null; then
  printf '[qr-20-deps] ERROR: SNAPSHOT dependencies present:\n' >&2
  grep -E ':[0-9][^:]*-SNAPSHOT(:|,|$)' "$OUT" | sed 's/^/[qr-20-deps]   /' >&2
  die "remove or pin SNAPSHOT dependencies before release"
fi

count="$(grep -cE '.*:.*:.*:.*:.*' "$OUT" || true)"
log "OK dependency list ($count coords); no SNAPSHOT coords"
log "ACCEPTANCE PASS (dependency scan)"
