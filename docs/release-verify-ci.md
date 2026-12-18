# Release verify in CI (QR-20)

PostgreSQL and gateway checks, secret and dependency scans, and redacted post-deploy health diagnostics. A broken health probe **fails the deploy** (fail-closed). Logs must not contain credentials.

Related: GitHub [#35](https://github.com/blackwhissh/qr-startup/issues/35) · Relay **QR-20** · depends on QR-14 / QR-15. Complements [isolated release rehearsal](isolated-release-rehearsal.md) and [internal boundary](internal-boundary.md).

## What CI runs

| Step | Script | Purpose |
| --- | --- | --- |
| Internal boundary | `scripts/check-internal-boundary.sh` | QR-14 edge / DB role static checks + compose config when Docker exists |
| Release verify | `scripts/check-release-verify.sh` | Postgres health gating, gateway proxies/denies, redaction unit check, dead-probe fail-closed, compose config with test values |
| Secret scan | `scripts/check-secrets.sh` | Must detect the deliberate fixture; fail on high-confidence secrets elsewhere (complements org GitGuardian) |
| Dependency scan | `scripts/check-dependencies.sh` | `mvn dependency:list`; fail on SNAPSHOT coords |

CI is the gate for those scripts. CD starts after CI succeeds on `master` (or via `workflow_dispatch`), packages jars once with `-DskipTests`, and pushes thin images — it does not re-run Maven tests or the QR-20 scans. After SSH sync, `remote-up.sh` always invokes `deploy/post-deploy-health.sh`.

## Acceptance mapping

| Criterion | How it is enforced |
| --- | --- |
| Broken health check stops rollout | `post-deploy-health.sh` probes Postgres + gateway routes; non-zero exit aborts `remote-up` / the CD deploy step. CI rehearses a dead `KARTE_HEALTH_BASE`. |
| Test secret is detected | Fixture `scripts/fixtures/qr20-test-secret.fixture` must contain the `QR20_TEST_SECRET_FIXTURE` assignment; CI fails if the marker is missing or leaked outside the fixture. |
| Logs contain no credentials | Probe diagnostics pipe through `redact`; CI asserts sample passwords/tokens become `[REDACTED]`. Compose config uses `--quiet` and is scanned for test secret literals. |

## Isolated rehearsal (no production)

```bash
chmod +x scripts/isolated-release-verify-rehearsal.sh
./scripts/isolated-release-verify-rehearsal.sh
```

Evidence under `.tmp/release-verify-evidence/` (gitignored). Never uses `DEPLOY_*` or production SSH.

Config-only compose check (same pattern as QR-14):

```bash
bash scripts/check-release-verify.sh
# When Docker is available: stages deploy compose + test env and runs
# docker compose … config --quiet (secrets not printed).
```

## Post-deploy probe knobs

| Variable | Default | Purpose |
| --- | --- | --- |
| `KARTE_ROOT` | `/opt/karte` | Compose bundle root |
| `KARTE_GATEWAY_BIND` | `127.0.0.1:8080` | Host bind used to build the probe URL |
| `KARTE_HEALTH_BASE` | `http://$KARTE_GATEWAY_BIND` | Override base URL (tests / dead probe) |
| `KARTE_HEALTH_TRIES` | `90` | Attempts per edge check (~2s apart; ~3 min) after Compose `--wait` |
| `KARTE_COMPOSE_WAIT_TIMEOUT` | `180` | Seconds `remote-up` waits for content/analytics/desk healthchecks |
| `KARTE_HEALTH_SKIP_COMPOSE` | `0` | Set `1` for HTTP-only checks (CI dead-probe) |

## Recovery steps

When a deploy fails the health probe (or you need to roll back after a red probe):

### 1. Read redacted diagnostics

The probe prints compose `ps`, `pg_isready`, and a short gateway log tail with passwords/tokens replaced by `[REDACTED]`. Use that to see which service is unhealthy without copying secrets into tickets or chat.

### 2. Keep the previous serving set when possible

CD has already pushed new image tags, but Caddy still points at `127.0.0.1:8080`. If apps crash-loop:

```bash
# On the VM, as the deploy user (paths under /opt/karte)
cd /opt/karte
set -a && source .env && source image.env && set +a
# Point image.env at the last known-good tag (SHA), then:
bash ./remote-up.sh   # pulls that tag and re-runs the health probe
```

Do **not** paste `.env` contents into CI logs or issues.

### 3. Postgres / volume recovery

If Postgres never becomes ready, follow the encrypted backup/restore runbook in [backup-restore.md](backup-restore.md) (QR-19) or the dump/restore notes in [isolated-release-rehearsal.md](isolated-release-rehearsal.md). Practice on a disposable project first. Prefer restoring into a **fresh** volume over hand-editing `schema_meta`.

### 4. Boundary / role issues

502s after a role cutover: see [internal-boundary.md](internal-boundary.md) (`ensure-db-roles.sh`). Re-run `remote-up` only after roles exist; the health probe will keep failing until gateway routes return expected status codes.

### 5. Secret-scan false positives

If CI fails `check-secrets.sh` on a new file, remove the credential from git history if it was real. Do **not** weaken the fixture marker. For documentation, name env vars without assigning long values on the same line.

## Out of scope (QR-20)

- QR-16 / QR-17 publication store redesign
- Production SSH from developer laptops or agent VMs for live deploy
- Replacing org-level GitGuardian (this repo adds a controllable fixture check beside it)
