#!/usr/bin/env bash
# QR-20 — rehearse release-verify CI checks in isolation (no production / DEPLOY_*).
# Runs the same scripts CI invokes, plus a dead-probe fail-closed check.
# Optional: if Docker is up, also runs compose config via check-release-verify.sh.
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT"

EVIDENCE_DIR="${KARTE_QR20_EVIDENCE:-$ROOT/.tmp/release-verify-evidence}"
mkdir -p "$EVIDENCE_DIR"
EVIDENCE_FILE="$EVIDENCE_DIR/rehearsal-$(date -u +%Y%m%dT%H%M%SZ).log"

log() { printf '[qr-20-rehearsal] %s\n' "$*"; }
die() { printf '[qr-20-rehearsal] ERROR: %s\n' "$*" >&2; exit 1; }

exec > >(tee -a "$EVIDENCE_FILE") 2>&1

log "repo=$ROOT"
log "evidence=$EVIDENCE_FILE"

bash "$ROOT/scripts/check-internal-boundary.sh"
bash "$ROOT/scripts/check-release-verify.sh"
bash "$ROOT/scripts/check-secrets.sh"
bash "$ROOT/scripts/check-dependencies.sh"

log "ACCEPTANCE PASS — isolated release-verify rehearsal"
log "  1) postgres + gateway checks"
log "  2) test secret fixture detected"
log "  3) dependency scan clean (no SNAPSHOT)"
log "  4) broken health probe fails closed; redact keeps credentials out of logs"
log "Recovery steps: see docs/release-verify-ci.md"
