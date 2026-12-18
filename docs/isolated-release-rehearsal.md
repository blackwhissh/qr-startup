# Isolated release rehearsal (QR-13 + QR-14)

Reproduce the **production Compose** path (`deploy/docker-compose.yml` + `deploy/remote-up.sh`) on a disposable local project with throwaway secrets and an isolated Postgres volume. Does **not** contact production, push images, or use `DEPLOY_*` hosts.

Related: GitHub [#28](https://github.com/blackwhissh/qr-startup/issues/28) · Relay **QR-13**; GitHub [#29](https://github.com/blackwhissh/qr-startup/issues/29) · Relay **QR-14** ([internal boundary runbook](internal-boundary.md)).

## Why a staging directory

CD syncs a bundle into `/opt/karte` so that relative mounts in production Compose resolve next to the compose file:

| Path on host | Source in repo |
| --- | --- |
| `/opt/karte/docker-compose.yml` | `deploy/docker-compose.yml` |
| `/opt/karte/remote-up.sh` | `deploy/remote-up.sh` |
| `/opt/karte/post-deploy-health.sh` | `deploy/post-deploy-health.sh` (QR-20; fail-closed probe) |
| `/opt/karte/page/` | `page/` |
| `/opt/karte/gateway/` | `gateway/` (`nginx.conf`, `init-databases.sh`) |
| `/opt/karte/.env` | **not in git** (secrets) |
| `/opt/karte/image.env` | written by CD (`KARTE_IMAGE_*`) |

Running `docker compose -f deploy/docker-compose.yml` from the repo root is **not** equivalent: Compose resolves `./page` and `./gateway` relative to the compose file’s directory (`deploy/`), which has neither tree. The rehearsal script stages a temporary `/opt/karte`-shaped directory instead.

## Acceptance criteria

1. **Clean startup** — content, analytics, and desk are reachable **through the gateway** (guest `/`, place page, `POST /api/events`, `/manage/login`).
2. **Second startup** — stop without `-v`, start again; a marker row in the desk Postgres DB still exists (volume preserved).
3. **Recovery rehearsal** — `pg_dump` the desk DB, restore into a **fresh** Compose project/volume, confirm the marker.
4. **Internal boundary (QR-14)** — gateway returns **403** for `/internal/*` and `/actuator/*`; blank `INTERNAL_TOKEN` fails `compose config`; `dev-internal-token` is refused; each of `qr_content` / `qr_analytics` / `qr_desk` fails a foreign-database connect.

## Quick run

From the repository root (Docker required; first run builds three images):

```bash
chmod +x scripts/isolated-release-rehearsal.sh
./scripts/isolated-release-rehearsal.sh
```

Useful env knobs (all optional):

| Variable | Default | Purpose |
| --- | --- | --- |
| `KARTE_ISOLATED_PROJECT` | `karte-qr13-<pid>` | Disposable Compose project name (isolates the volume) |
| `KARTE_ISOLATED_PORT` | `18080` | Loopback gateway port (`127.0.0.1:<port>`) |
| `KARTE_ISOLATED_KEEP` | `0` | Set `1` to leave containers/stage for inspection |
| `KARTE_ISOLATED_SKIP_BUILD` | `0` | Set `1` if images for the tag already exist |
| `KARTE_ISOLATED_TAG` | `isolated-<gitsha>` | Image tag |
| `KARTE_ISOLATED_IMAGE_PREFIX` | `localhost/karte-isolated` | Local image prefix (never GHCR production) |
| `KARTE_ISOLATED_EVIDENCE` | `.tmp/isolated-release-evidence/` | Log directory |

Evidence logs land under `.tmp/` (gitignored). Secrets are written only under the temp stage dir with mode `0600` and are never printed. Bind-mounted `gateway/init-databases.sh` (executable) / `nginx.conf` stay readable so the Postgres and nginx containers can open them.

Static-only boundary checks (no image build): `bash scripts/check-internal-boundary.sh`.

### Config-only check

```bash
# After the script has staged once, or manually:
STAGE=/tmp/your-stage   # must contain docker-compose.yml, .env, image.env, page/, gateway/
cd "$STAGE"
set -a && source .env && source image.env && set +a
docker compose -p karte-qr13-config -f docker-compose.yml config --quiet
```

Production CD still uses `KARTE_SKIP_PULL` unset (pull from GHCR). Isolated runs set `KARTE_SKIP_PULL=1` because images are built locally.

## Manual recovery steps

Use these when a rehearsal (or a real host) needs to recover desk data from a dump. Always practice on a disposable project first.

### A. Snapshot (while stack is healthy)

```bash
# From the staged /opt/karte-like directory, with COMPOSE_PROJECT_NAME set if used
docker compose -p "$COMPOSE_PROJECT_NAME" -f docker-compose.yml exec -T postgres \
  pg_dump -U "$POSTGRES_USER" -d desk -Fc > desk.dump
# Repeat for content / analytics if you need a coordinated restore:
#   pg_dump … -d content -Fc > content.dump
#   pg_dump … -d analytics -Fc > analytics.dump
```

Keep dumps **off** the Postgres volume (host path or object storage). Encrypt at rest in real ops (out of scope for this disposable rehearsal).

### B. Restore into a fresh isolated project

1. Stage a new directory (or copy the release bundle).
2. Write a **new** throwaway `.env` / `image.env` (or reuse rehearsal secrets only in local tests).
3. `docker compose -p <new-project> up -d postgres` and wait for `pg_isready`.
4. Restore:

```bash
docker compose -p <new-project> -f docker-compose.yml exec -T postgres \
  pg_restore -U "$POSTGRES_USER" -d desk --clean --if-exists < desk.dump
```

5. Bring up the rest of the stack (`KARTE_ROOT=… COMPOSE_PROJECT_NAME=… KARTE_SKIP_PULL=1 ./remote-up.sh` for local images).
6. Verify gateway routes and that expected rows exist.

### C. Tear down a disposable rehearsal

```bash
docker compose -p <project> -f docker-compose.yml down -v --remove-orphans
rm -rf /tmp/karte-isolated-*   # only dirs you created for the test
```

Do **not** run `down -v` against production project `karte` on the live VM as part of this ticket.

## Production Compose knobs used by the rehearsal

| Knob | Where | Effect |
| --- | --- | --- |
| `KARTE_GATEWAY_BIND` | `deploy/docker-compose.yml` | Host bind for nginx (default `127.0.0.1:8080`) |
| `KARTE_SKIP_PULL` | `deploy/remote-up.sh` | Skip `docker compose pull` for local images |
| `KARTE_ROOT` | `deploy/remote-up.sh` | Override `/opt/karte` for staged rehearsals |
| `COMPOSE_PROJECT_NAME` | Compose / `remote-up.sh` | Disposable project → isolated named volume |

CD (`.github/workflows/cd.yml`) is unchanged: it still syncs to `/opt/karte` and runs `remote-up.sh` without these overrides.

## Host networking note

If app containers crash-loop with Postgres `Connect timed out` while `pg_isready` is healthy **inside** the Postgres container, check:

```bash
sysctl net.bridge.bridge-nf-call-iptables net.bridge.bridge-nf-call-ip6tables
```

When both are `1`, same-bridge traffic may be dropped on some VMs. The rehearsal script tries to set them to `0` for the session (with `sudo` if needed). This is a **local host** workaround for disposable rehearsals, not a change to production Compose or CD.

## Gaps / non-goals

- Does not exercise real GHCR pull, SSH deploy, or Caddy TLS.
- Does not fix the read-only `page/` mount vs owner publish write path (Phase 1A / F1 — separate tickets).
- Coordinated multi-DB + publish-volume encrypted backup/restore is **QR-19** ([backup-restore.md](backup-restore.md)); scheduling/off-site retention remains ops policy.
- Analytics marker is exercised via `POST /api/events`; SQL persistence proof uses a desk-DB marker table created only inside the disposable volume.
