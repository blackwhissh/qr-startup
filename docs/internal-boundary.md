# Internal boundary (QR-14)

Protect the service-to-service edge: public clients must not reach `/internal` or actuator, production must refuse blank/default tokens, and each Postgres role may only use its own database.

Related: GitHub [#29](https://github.com/blackwhissh/qr-startup/issues/29) · Relay **QR-14** · depends on QR-13. Broader backlog item: **S6 / F6**.

## What changed

| Layer | Protection |
| --- | --- |
| `gateway/nginx.conf` | `location ^~ /internal` and `/actuator` → **403** (before the content catch-all) |
| `gateway/init-databases.sh` | Roles `qr_content` / `qr_analytics` / `qr_desk`; each owns its DB; `REVOKE CONNECT … FROM PUBLIC` |
| `deploy/docker-compose.yml` | Per-service DB users; `INTERNAL_TOKEN: ${INTERNAL_TOKEN:?missing}` on all three apps |
| `deploy/remote-up.sh` | Refuses blank `POSTGRES_PASSWORD` / `INTERNAL_TOKEN` / `MANAGE_PASSWORD` and the `dev-internal-token` default |
| Java | Content/analytics `InternalTokenFilter` and desk `InternalTokenStartup` refuse a blank token at startup |
| CI | `scripts/check-internal-boundary.sh` on every verify job |

Local `docker-compose.yml` still defaults `INTERNAL_TOKEN` to `dev-internal-token` for Maven/Compose DX; production Compose and `remote-up.sh` do not.

## Quick checks (no production)

```bash
# Static + compose-config rehearsal (throwaway env values)
bash scripts/check-internal-boundary.sh

# Full disposable stack (builds images; includes QR-13 recovery + QR-14 probes)
./scripts/isolated-release-rehearsal.sh
```

## Acceptance mapping

1. **External internal-route requests fail** — through the gateway, `GET /internal/companies` and `GET /actuator/health` return **403** (nginx), not an app 401/200.
2. **Blank credentials prevent startup** — empty `INTERNAL_TOKEN` fails Compose interpolation; blank token fails Java startup; `remote-up.sh` refuses blank secrets and `dev-internal-token`.
3. **Each service role fails a foreign database read** — with the service password, `qr_content` cannot `CONNECT` to `analytics` or `desk` (and likewise for the other roles).

## Recovery / upgrade notes

### Fresh volume (preferred for rehearsals)

`init-databases.sh` runs **only** on first Postgres init. Disposable rehearsals already use `down -v`. For a clean local reset:

```bash
docker compose down -v --remove-orphans   # destroys the named volume
MANAGE_PASSWORD='…' docker compose up --build
```

### Existing production volume (shared `qr` user → confined roles)

Init scripts will **not** re-run. Before switching app users to `qr_content` / `qr_analytics` / `qr_desk`:

1. Snapshot (QR-13 recovery steps): `pg_dump` each of `content`, `analytics`, `desk` as the admin user; keep dumps off-volume.
2. Schedule a short maintenance window.
3. Either:
   - **A.** Create roles + `REVOKE`/`GRANT`/`ALTER DATABASE … OWNER` by hand to match `gateway/init-databases.sh`, then restart apps; or
   - **B.** Stand up a **new** Compose project/volume, restore dumps with the admin user, verify gateway + role isolation on the disposable project, then cut over (see [`isolated-release-rehearsal.md`](isolated-release-rehearsal.md)).
4. Confirm: gateway 403 on `/internal`; each service role fails foreign `psql`; manage login and `POST /api/events` still work.

Do **not** run `down -v` against live project `karte` as a routine step.

### Rotating `INTERNAL_TOKEN`

1. Write the new value into `/opt/karte/.env` (never git).
2. `bash /opt/karte/remote-up.sh` so all three apps restart with the same token.
3. Desk→content/analytics calls fail until every replica has the new value — restart together.

### Rotating `POSTGRES_PASSWORD` / role passwords

Service role passwords are bootstrapped to match `POSTGRES_PASSWORD` on first init. Changing only `.env` does **not** update existing role passwords. Use `ALTER USER qr_content PASSWORD …` (and the other two) as admin, then update `.env` and restart; or restore into a fresh volume with the new secret (rehearse first).
