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

log "repo=$ROOT"
OUT="$(mktemp "${TMPDIR:-/tmp}/karte-deps-XXXXXX.txt")"
cleanup() { rm -f "$OUT"; }
trap cleanup EXIT

log "mvn dependency:list (content, analytics, desk)"
# -B batch; no secrets on argv. Capture list only (not settings passwords).
if ! mvn -B -pl services/content,services/analytics,services/desk -am \
  dependency:list \
  -DoutputFile="$OUT" \
  -DappendOutput=true \
  -DexcludeTransitive=false \
  >/dev/null; then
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
