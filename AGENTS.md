# AGENTS.md

Short handoff for a fresh Cursor agent in this repo. Details live in `README.md`.

## Product

**Karte** (`qr-startup`): QR guest card + public place page + manage/analytics desk for local businesses. Demo brand: Linden (`page/brands/cafe.js`, slug `cafe`). Stage = working vertical slice behind nginx; not the full PDF roadmap.

## Layout

| Path | Owns |
| --- | --- |
| `services/content` | Guest/static `page/`, brand publish, `/internal/*` (port 8081) |
| `services/analytics` | Events, metrics, reviews, export (port 8082) |
| `services/desk` | Session auth, `/manage`, analytics UI + API proxy (port 8083) |
| `page/` | Brands, guest UI, generated `places/` |
| `gateway/` | nginx + Postgres DB init (`init-databases.sh`, per-service roles) |
| `deploy/` | Production Compose, Caddy snippet, remote-up (CD) |
| `.github/workflows/` | CI (`ci.yml`) + CD to `/opt/karte` (`cd.yml`) |
| `preview/` | Offline analytics mock — not production |

Java 21 · Spring Boot 4 · Maven modules · JDBC + `schema.sql` · vanilla JS brands (`window.BRAND`).

## Run

Prefer Compose from repo root (requires `MANAGE_PASSWORD`):

```bash
MANAGE_PASSWORD='…' docker compose up --build
# http://localhost:8080
```

Env **names** only: `MANAGE_PASSWORD`, `MANAGE_EMAIL`, `MANAGE_COOKIE_SECURE`, `INTERNAL_TOKEN`, `ANALYTICS_GOOGLE_ACCESS_TOKEN`, `ANALYTICS_DEMO_FIXTURES`, `ANALYTICS_EVENT_RETENTION_DAYS`, `ANALYTICS_DEMO_RETENTION_DAYS`, `KARTE_PUBLIC_CONTACT`, `SPRING_DATASOURCE_*`, `PAGE_DIR`, `CONTENT_BASE_URL`, `ANALYTICS_BASE_URL`. No secrets in git.

Maven-only uses H2 under `./data/`. Guest events POST same-origin `/api/events` — need gateway **:8080** (or equivalent), not content alone.

Focused smoke tests: `mvn -pl services/analytics,services/desk test` (events + manage auth gate).

## Ticket workflow

1. Read `README.md` for APIs, auth, and current reality.
2. Content SQL (`brand_documents`) is the system of record for menus/profiles (QR-16/17). Seed brands in `page/brands/*.js` are import sources; derived places publish under `PUBLISH_DIR`. Do not hand-edit `page/places/**` as the durable store.
3. Keep services split: browser → desk for manage/analytics; desk → content/analytics with `X-Internal-Token`.
4. Commits: imperative subject + short product-effect body. Branch pattern for cloud agents: `cursor/<name>-…`.
5. Docs-only unless a fix is required for true run instructions.

## Do not

- Invent features from the root PDFs unless the ticket asks.
- Commit secrets, tokens, or credentialed URLs.
- Treat `preview/` or `palette-chooser.html` as the live product.
- Recreate slug `cafe` via manage create (collides with Linden seed; reserved).

## Demo accounts

- Operator: `MANAGE_EMAIL` / `MANAGE_PASSWORD` (required to start desk).
- Linden has **no** seeded owner — operator can still manage `cafe`; for owner UX create another business (not `cafe`).

## Unknowns

Confirm before assuming: Postgres vs H2 migrator edge cases. Production `page/site.json` origin is `https://karte.ge`. CD needs Actions secrets `DEPLOY_*` (+ optional `GHCR_TOKEN`) and host `/opt/karte/.env`.
