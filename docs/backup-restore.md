# Encrypted backup and isolated restore (QR-19)

Coordinated backup of the three Postgres databases (content, analytics, desk) plus the `content_publish` staging volume, encrypted at rest, with schema-version and content-hash checks on restore.

Related: GitHub [#34](https://github.com/blackwhissh/qr-startup/issues/34) · Relay **QR-19** · depends on QR-17 / QR-18. Complements [isolated release rehearsal](isolated-release-rehearsal.md) and [release verify](release-verify-ci.md).

## What is backed up

| Artifact | Why |
| --- | --- |
| `content` DB | System of record for profiles/menus (`brand_documents`, QR-16/17) |
| `analytics` DB | Events and reviews |
| `desk` DB | Accounts and create-recovery state (QR-18) |
| `content_publish` volume | Derived place HTML under `PUBLISH_DIR` (regenerable from SQL; included for faster restore) |

Generated files under the release `page/` tree alone are **not** enough. Seed `page/brands/*.js` are import sources only once SQL documents exist.

## Scripts

| Path | Role |
| --- | --- |
| `deploy/backup.sh` | `pg_dump` all three DBs + publish tarball → SHA-256 → encrypt (`openssl enc -aes-256-cbc -pbkdf2`) |
| `deploy/restore.sh` | Decrypt → verify hashes → refuse newer-than-app schema → `pg_restore` + publish volume → reconcile hashes/rows → `remote-up` |
| `scripts/isolated-backup-restore-rehearsal.sh` | Disposable full-stack rehearsal (login, scan, edit, backup, lost write, restore, next edit) |
| `scripts/check-backup-restore.sh` | CI static checks + compose config + openssl round-trip (no production) |

Passphrase: set `KARTE_BACKUP_PASSPHRASE` in the environment (never commit). Rehearsals generate it with `openssl rand`.

## Quick ops (production host)

Practice on a disposable project first (`./scripts/isolated-backup-restore-rehearsal.sh`). Do **not** point these commands at production until you have a fresh-volume restore plan.

### Snapshot

```bash
cd /opt/karte
set -a && source .env && source image.env && set +a
# Passphrase from a secrets manager / root-only file — never paste into tickets.
export KARTE_BACKUP_PASSPHRASE   # already set in the operator shell
./backup.sh
# → /opt/karte/backups/karte-backup-<UTC>.tar.enc
# → matching .manifest.json (schema versions + hashes, no passphrase)
```

### Restore into a fresh Compose project (recommended)

1. Stage a new `/opt/karte`-shaped directory (or new `COMPOSE_PROJECT_NAME`) with the same release bundle and a **new** Postgres volume.
2. Copy the `.tar.enc` into that tree’s `backups/`.
3. Run:

```bash
export KARTE_ROOT=/path/to/stage
export COMPOSE_PROJECT_NAME=karte-recovery   # fresh name → fresh volumes
export KARTE_BACKUP_PASSPHRASE               # same passphrase used at backup
export KARTE_SKIP_PULL=1                     # only for local images / rehearsals
./restore.sh /path/to/karte-backup-….tar.enc
```

4. Confirm `backups/last-restore-evidence.json` (recovery time) and probe gateway routes.
5. Sign in, post a guest scan, and save one desk edit before cutting traffic over.

Prefer restoring into a **fresh** volume over hand-editing `schema_meta` downward.

### Version checks

Restore refuses a backup whose `schema_meta.version` is **newer** than the app baselines (content **7**, analytics **6**, desk **34**) unless `KARTE_RESTORE_ALLOW_NEWER=1`. Older backups are allowed; migrators upgrade on app start. Artifact `HASHES` must match or restore aborts before `pg_restore`.

## Isolated rehearsal (no production)

```bash
chmod +x scripts/isolated-backup-restore-rehearsal.sh deploy/backup.sh deploy/restore.sh
./scripts/isolated-backup-restore-rehearsal.sh
```

Optional knobs mirror QR-13 (`KARTE_ISOLATED_PORT`, `KARTE_ISOLATED_SKIP_BUILD`, `KARTE_ISOLATED_KEEP`, …). Evidence lands under `.tmp/backup-restore-evidence/` (gitignored). Never uses `DEPLOY_*`.

### Acceptance mapping

| Criterion | How the rehearsal proves it |
| --- | --- |
| Hashes reconcile | `brand_documents` SHA-256 for Linden (`cafe`) matches pre-backup; row counts + `schema_meta` match the manifest |
| Login | Operator session works on the restored gateway |
| Scan | `POST /api/events` returns 2xx on the restored gateway |
| Next edit | Desk save after restore updates SQL (new description marker) |
| Lost-write window | A desk marker written **after** backup is absent after restore |
| Recovery time | `restore_completed_at − restore_started_at` recorded in evidence JSON |

### Recorded rehearsal metrics

From disposable run `qr19-20261218T103824Z` (Europe/Berlin **18 Dec 2026, 11:38–11:39**), evidence under `.tmp/backup-restore-evidence/latest-acceptance.json` (gitignored):

| Metric | Meaning | Recorded value |
| --- | --- | --- |
| `recovery_time_seconds` | Wall time for decrypt → restore DBs/publish → stack healthy | **18** |
| `lost_write_window_seconds` | From `backup_completed_at` until restored stack is serving (writes in this window are discarded) | **18** |
| Content hash | `brand_documents` SHA-256 for `cafe` before backup vs after restore | **matched** |
| Post-backup desk marker | Written after backup; absent after restore | **discarded (RPO OK)** |
| Login / scan / next edit | On restored gateway | **passed** |

Timestamps (UTC in evidence JSON): backup completed `10:38:44Z`, restore completed `10:39:02Z`. Re-run `./scripts/isolated-backup-restore-rehearsal.sh` to refresh numbers on another host.

CI runs `scripts/check-backup-restore.sh` on every verify job (static wiring + compose config when Docker exists). Full Docker rebuild rehearsal is intentional for staging agents, not every PR minute.

## Out of scope

- Scheduled cron on the live VM / off-site object storage (ops policy; scripts are the in-repo contract)
- Contacting production from developer laptops or cloud agents
- Replacing QR-20 release-verify or secret-fixture scans
