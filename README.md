# Karte (`qr-startup`)

Mobile-first **QR guest card** for local businesses: a printable table/bill card, a public place page, and a signed-in desk for profile edits plus scan/click/review analytics.

Product name in the UI: **Karte**. Repo name: `qr-startup`. Version: `0.2.0` (see root `pom.xml`).

## Who it is for

- **Guests** scanning a printed QR (menu or review entry) on a phone.
- **Business owners** editing their place profile and viewing analytics after sign-in.
- **Operators** creating businesses and resetting owner passwords from `/manage`.

Demo tenant shipped in-repo: **Linden Café** (`slug=cafe`), DE/EN sample content.

## What “done” means at this stage

This stage is a **working vertical slice**, not the full roadmap in the PDF plans:

| Working today | Not “done” yet |
| --- | --- |
| Guest card + printable A6/table & bill layouts | Automated tests / CI in this repo |
| Public place pages under `/places/{slug}/` (canonical origin `https://karte.ge`) | Live Google review sync without a token (reconnect; fixtures opt-in via `ANALYTICS_DEMO_FIXTURES`) |
| Operator marketing site `/business/` (DE/EN) | Multi-tenant SaaS billing, SEO/GEO modules from the MVP PDF |
| Management desk + session auth | Georgian locale / geo defaults (pilot policy in [`docs/pilot-qr-9.md`](docs/pilot-qr-9.md); not shipped yet) |
| Analytics ingest, dashboards, export (PDF/XLSX) | Next.js (or other) SPA frontend from the plans |
| Three Spring Boot services behind nginx | Broader PDF roadmap items not listed here |

Planning PDFs at the repo root describe a broader product. **Treat code as source of truth**; do not implement PDF-only modules unless a ticket asks for them.

**Pilot:** city **Gori** ([QR-9](docs/pilot-qr-9.md)); owner interview kit ([QR-10](docs/pilot-qr-10.md)); privacy / tracking review kit ([QR-25](docs/pilot-qr-25.md)). Privacy limits ([QR-26](docs/pilot-qr-26.md)). Menu ledger ([QR-27](docs/pilot-qr-27.md)).

**Publication store (QR-16):** PostgreSQL is the system of record for profiles/menus; caching later ([decision](docs/pilot-qr-16.md)).

**Backlog draft:** mobile `/business` scroll-reveal animations feel too short ([ticket draft](docs/ticket-mobile-reveal.md) — add as Relay QR-92).

---

## Architecture

```
Browser
  ├─ Guest card, places, /business  → gateway :8080 → content :8081  (static page/)
  │                                    └─ POST /api/events ──────────→ analytics :8082
  └─ /manage, /analytics, /api/*    → gateway :8080 → desk :8083
                                         ├─ X-Internal-Token → content /internal/*
                                         └─ X-Internal-Token → analytics /api|internal/*
```

### Modules / packages

| Path | Role | Port (default) | Entrypoint |
| --- | --- | --- | --- |
| `services/content` | Guest/static pages, brand publish, internal catalog/profile API | `8081` | `qr.content.ContentApplication` |
| `services/analytics` | Event ingest, metrics, reviews, export, company admin | `8082` | `qr.analytics.AnalyticsApplication` |
| `services/desk` | Sign-in, manage UI, analytics proxy, create/edit orchestration | `8083` | `qr.desk.DeskApplication` |
| `page/` | Static guest assets, brands, generated places (mounted into content) | — | served by content |
| `gateway/` | nginx reverse proxy + Postgres DB bootstrap SQL | host `8080` → `80` | `gateway/nginx.conf` |
| `preview/` | Offline analytics HTML mock with sample figures | — | open file locally; **not** wired to APIs |
| Root `pom.xml` | Maven parent, Spring Boot `4.2.0`, Java `21` | — | modules listed above |
| `Dockerfile` | Full source build via `MODULE=` arg (local Compose); content image installs Node | — | `java -jar app.jar` |
| `Dockerfile.runtime` | CD thin image: copies staged `cd-jars/$MODULE.jar` | — | `java -jar app.jar` |

Java packages are flat: `qr.content`, `qr.analytics`, `qr.desk` (no deep layered packages). Persistence is **Spring JDBC** + SQL schemas, not JPA.

### Data stores

| Store | Default local | Docker Compose |
| --- | --- | --- |
| Content DB | H2 file `./data/content` (`MODE=PostgreSQL`) | Postgres DB `content` |
| Analytics DB | H2 file `./data/analytics` | Postgres DB `analytics` |
| Desk DB | H2 file `./data/desk` | Postgres DB `desk` |

Schemas load with `spring.sql.init.mode=always` from each service’s `src/main/resources/schema.sql`. Each service also runs a versioned `SchemaMigrator` that records `schema_meta.version` (content **7**, desk **35**, analytics **6**). Analytics seeds the Linden company row for the guest demo brand and upgrades legacy brand-scoped events when every row maps to a known company. Sample visit history and Google fixture IDs / reviews stay off unless `ANALYTICS_DEMO_FIXTURES=true` (QR-23).

**Tables (summary):**

- **content:** `companies` (slug, name, category, timezone, locale, optional `request_key` for idempotent create)
- **analytics:** `companies` (+ Google review fields), `events` (scan/click), `reviews`, `demo_events` (walkthrough observation — separate from restaurant metrics)
- **desk:** `accounts` (email, bcrypt hash, role `operator`|`owner`, company slug/name); `create_requests` (stable request key → owner create resume / password reveal)

**Publication store (QR-16/17):** PostgreSQL (content DB) is the **system of record** for company profile, menu, and publishable brand JSON (`brand_documents`). Seed files under `page/brands/*.js` are import sources for existing tenants (e.g. Linden). Derived guest/place HTML is staged and published under `PUBLISH_DIR` (default `./data/publish`, Compose volume `content_publish`) — **outside** the release tree — then served ahead of `page/places/`. Desk edits go content API → SQL → staged render → atomic switch of both language routes. See [`docs/pilot-qr-16.md`](docs/pilot-qr-16.md).

The public place template follows `profile.schemaType`. Café uses `CafeOrCoffeeShop`, restaurant uses `Restaurant`, bar uses `BarOrPub`, barbershop uses `HairSalon` and Other uses `LocalBusiness`. Barbershop and Other present menu groups as services. Café emphasizes the menu, while restaurants prioritize the reservation or call action.

Set `hero.src` and `highlights[].src` to photos under `img/` or HTTPS URLs. Provide translated `heroAlt` and highlight text in each locale. Matching group IDs and dish titles reuse highlight photos. An item can also supply its own `src`. Without photos the template uses a color background. Optional `profile.pageColors` lets the place page use a separate palette from the QR card. After SQL-backed edits, content republishes into `PUBLISH_DIR`; for local seed HTML in git, `node page/build-places.mjs` still regenerates `page/places/` for the demo tree.

### Auth

| Mechanism | Where | Notes |
| --- | --- | --- |
| Session cookie `manage_session` | desk | 8h, httpOnly, SameSite=lax; **Secure** when `MANAGE_COOKIE_SECURE=true` (production Compose default) |
| Operator seed | desk `ManageAuth` | From `MANAGE_EMAIL` / `MANAGE_PASSWORD` (**password required** or desk refuses to start) |
| CSRF + origin | manage HTML forms / desk mutations | Session CSRF token; login rotates the session id; `Origin`/`Referer` must match the desk host on POST/PUT/PATCH/DELETE |
| Login lockout | desk | 8 failures / 15 minutes per client |
| Roles | `accounts.role` | Operator: all businesses, create, password reset, review sync. Owner: own company only |
| `X-Internal-Token` | content `/internal/**`; analytics everything except `POST /api/events`, `POST /api/assist`, and `/actuator/**` | Shared `INTERNAL_TOKEN` |
| Public | guest pages, places, `/business`, `POST /api/events` | Events rate-limited per visitor |

### APIs (via gateway on `:8080`)

**Public**

- `POST /api/events` → analytics (guest scan/click ingest)
- `POST /api/assist` → analytics (table bill, help, and private issue)
- `GET /`, `/places/...`, `/business/...`, static under `page/` → content

**Signed-in browser (desk session)**

- `/manage`, `/manage/login`, `/manage/logout`, `/manage/businesses`, `/manage/password`, `/manage/edit`, `/manage/created`
- `GET /analytics` → desk SPA (`services/desk/.../static/desk/`)
- `/api/companies`, `/api/analytics/**`, `/api/reviews`, `/api/reviews/sync` → desk proxies to analytics with internal token

**Internal (token header; not for browsers)**

- content: `/internal/companies`, `/internal/profiles/{slug}`
- analytics: `/internal/companies`, plus the analytics/review APIs when called service-to-service

Actuator health is exposed on each service.

### UI surfaces

| Surface | Paths |
| --- | --- |
| Guest QR card | `page/index.html`, `page/js/app.js`, `page/css/*` — query `?brand=&entry=menu\|review&lang=&print=cards&at=` |
| Print cards | `page/css/print.css`, `page/js/qrcode.js` |
| Place pages | `page/places/{slug}/` (+ optional `/en/`) — **generated** |
| Marketing | `page/business/`, `page/business/en/` |
| Manage desk | Server HTML from `ManagePages.java`; `static/manage.css`, `manage-edit.js` |
| Analytics desk | `services/desk/.../static/desk/{index.html,desk.js,desk.css}` |
| Palette helper | `page/palette-chooser.html` (standalone; not part of publish) |
| Preview mock | `preview/analytics.html` |

### Brand publish flow

1. Operator creates a business in desk → desk sends a stable `requestKey` (hidden form field) to content `/internal/companies` and tracks the attempt in desk `create_requests`.
2. Content inserts the company row (with `request_key`) and a `brand_documents` row (full brand JSON + revision), then stages and publishes place HTML under `PUBLISH_DIR/live/places/{slug}/` (both locales switched together). A retry with the same `requestKey` returns the existing company instead of inserting a second one.
3. Desk then registers analytics (slug upsert) and inserts the owner account. Interrupted creates resume from `create_requests` without compensation-deleting content; the same request key yields **one** company and **one** usable owner password reveal.
4. Profile edits: desk PUT `/internal/profiles/{slug}` with the current `revision` → content applies the patch to SQL (optimistic concurrency) → staged `build-places.mjs` → atomic live switch. Stale `revision` → **409 Conflict**. Failed render leaves the previous live routes untouched. Menu group and dish IDs stay stable across rename and reorder. Each save records prices, editor, and time in the revision ledger. Restore (`POST /internal/profiles/{slug}/revert`) writes a new revision.
5. On startup, missing SQL documents are imported from `page/brands/{slug}.js` when present (never overwrites an existing SQL document — redeploy preserves price changes).
6. Seed/demo HTML under `page/places/` remains for git/offline; runtime prefers `PUBLISH_DIR/live/`.

Linden (`cafe`) is seeded in DBs; its brand seed JS stays in `page/brands/cafe.js` for import.

---

## How to run locally

### Prerequisites

- **Java 21**
- **Maven 3.9+** (Docker image uses `maven:3.9-eclipse-temurin-21`)
- **Node.js** on PATH for content (brand publish / `build-places.mjs`; Docker content image installs Node)
- **Docker + Docker Compose** for the full stack (Postgres 16, nginx, three apps)
- For Maven-only: no Docker required; each service defaults to H2

### Environment variable names (no secrets)

Set values in your shell or a local env file that is **not** committed. Names only:

| Variable | Used by | Purpose |
| --- | --- | --- |
| `MANAGE_PASSWORD` | desk / compose | **Required.** Operator password seed |
| `MANAGE_EMAIL` | desk / compose | Operator email (compose default exists in `docker-compose.yml`) |
| `MANAGE_COOKIE_SECURE` | desk / production compose | Session cookie `Secure` flag (`true` by default in `deploy/docker-compose.yml`) |
| `INTERNAL_TOKEN` | content, analytics, desk | Shared service-to-service token |
| `ANALYTICS_GOOGLE_ACCESS_TOKEN` | analytics | Optional Google reviews; empty → reconnect (no fabricated reviews) |
| `ANALYTICS_DEMO_FIXTURES` | analytics | Optional. `true` enables Linden sample visits + fixture review sync for local demos (default off) |
| `ANALYTICS_EVENT_RETENTION_DAYS` | analytics | Guest event retention (default **90**, QR-26 draft) |
| `ANALYTICS_DEMO_RETENTION_DAYS` | analytics | Demo observation retention (default **30**, QR-26 draft) |
| `KARTE_PUBLIC_CONTACT` | content | Public operator contact on `/contact` (falls back to `hello@karte.local`) |
| `KARTE_PUBLIC_ORIGIN` | desk | Optional public origin printed on placement cards. Empty uses the desk request host |
| `SPRING_DATASOURCE_URL` | each service | JDBC URL (H2 default if unset) |
| `SPRING_DATASOURCE_USERNAME` | each service | DB user |
| `SPRING_DATASOURCE_PASSWORD` | each service | DB password |
| `PAGE_DIR` | content | Path to `page/` assets (release/seed tree) |
| `PUBLISH_DIR` | content | Writable staging + live derived places (outside release tree) |
| `CONTENT_BASE_URL` | desk | Content service base URL |
| `ANALYTICS_BASE_URL` | desk | Analytics service base URL |

Compose also sets per-service Postgres URLs and users (`qr_content` / `qr_analytics` / `qr_desk`) created by `gateway/init-databases.sh`. Local compose Postgres credentials are defined in `docker-compose.yml` (not repeated here).

### Demo sign-in

| Role | How you get it |
| --- | --- |
| **Operator** | Seeded on desk startup from `MANAGE_EMAIL` + `MANAGE_PASSWORD` (required). Can manage all businesses, including Linden (`cafe`). Only the operator may open demo activity logs or trigger review sync. |
| **Linden owner** | **Not seeded.** Linden is the demo brand in content/analytics only. There is no `cafe` owner row in desk unless you create one outside this repo’s seed path. |
| **Owner (any new business)** | Operator creates a business under `/manage` → one-time owner email/password is shown on the created page. Do **not** create slug `cafe` (reserved for Linden). |

**Email recovery (QR-34):** `/manage/recover` always answers the same way. Reset and verify links are single-use, and a successful reset ends existing sessions. Mail stays in the test adapter. See [`docs/pilot-qr-34.md`](docs/pilot-qr-34.md).

**Placement codes (QR-35):** `/manage/placements` creates one opaque `/q/{id}` per table or bill. A paused code shows a paused page. Older `/?brand=…&entry=menu|review` links still open the guest card. See [`docs/pilot-qr-35.md`](docs/pilot-qr-35.md).

**Historical attribution (QR-36):** a scan stores the placement label, campaign, destination, and revision from that moment. Reassigning the code later leaves earlier events unchanged. A repeated request id counts once. A missing or foreign placement id is stored as unknown. See [`docs/pilot-qr-36.md`](docs/pilot-qr-36.md).

**Printable placement cards (QR-37):** `/manage/placements/print` renders this location's table and bill cards. SVG and PNG downloads decode to `/q/{id}`, and the link is also printed as text. See [`docs/pilot-qr-37.md`](docs/pilot-qr-37.md).

**Placement activity (QR-38):** `/manage/placements/report` compares opens, actions, and the action rate by location, campaign, placement, and period. Zero opens shows no rate. A click is not a purchase or a posted review. See [`docs/pilot-qr-38.md`](docs/pilot-qr-38.md).

**Sold out (QR-39):** `/manage/availability` lets staff mark one item sold out. The guest card and the public page update on publish, and another location stays unchanged. See [`docs/pilot-qr-39.md`](docs/pilot-qr-39.md).

**Market settings (QR-40):** A public page uses the location market for language, currency, address format, and timezone. German pages stay in euro. Georgian fixtures use lari. An unknown market does not assume euro or Berlin time. See [`docs/pilot-qr-40.md`](docs/pilot-qr-40.md).

**Service menus (QR-41):** Breakfast, lunch, dinner, a dated special, and a seasonal group are chosen by local time. The guest card and the public page use the same overlap rules. See [`docs/pilot-qr-41.md`](docs/pilot-qr-41.md).

**Safe photos (QR-42):** Content accepts a JPEG or PNG up to 2 MB, checks the real file type, and stores a rewritten JPEG under the owning business. Oversized, active, mislabeled, and foreign files are rejected. See [`docs/pilot-qr-42.md`](docs/pilot-qr-42.md).

**Dish passport (QR-43):** An unapproved English name stays private. Allergen lines distinguish contains, confirmed absence, and not confirmed. The guest card and the public page show the approved details. See [`docs/pilot-qr-43.md`](docs/pilot-qr-43.md).

**Table requests (QR-44):** A staffed table code can ask for the bill, help, or a private issue. Repeated taps keep one request. Closed service offers a fallback. Every rating keeps the same Google review link. See [`docs/pilot-qr-44.md`](docs/pilot-qr-44.md).

**Staff inbox (QR-45):** `/manage/assist` shows only this location’s requests. Staff can claim, acknowledge, and retry a notice. See [`docs/pilot-qr-45.md`](docs/pilot-qr-45.md).

**Request receipts (QR-46):** A request has a three-minute deadline. Overdue work escalates once. Resolve stops notice retries. The receipt link shows status only for that token. See [`docs/pilot-qr-46.md`](docs/pilot-qr-46.md).

**Shift notes (QR-48):** `/manage/handover` lets staff save a short location note with a category and who is responsible. An open request can be linked. Notes stay inside that location and each save is audited. See [`docs/pilot-qr-48.md`](docs/pilot-qr-48.md).

**Carry-forward notes (QR-49):** An unresolved handover note stays open for the next shift. One tap acknowledges it, and a second tap leaves that acknowledgement. Resolving the note stops the carryover. See [`docs/pilot-qr-49.md`](docs/pilot-qr-49.md).

**Daily operations (QR-50):** `/manage/radar` ranks overdue requests, open requests, open handover notes, and sold-out items for one location. Each alert links to its source. An empty location shows no alerts. See [`docs/pilot-qr-50.md`](docs/pilot-qr-50.md).

**Plan limits (QR-53):** The desk enforces trial expiry, plan downgrades, and location limits on the server. Limits live in desk configuration. Prices are not shown in the desk. See [`docs/pilot-qr-53.md`](docs/pilot-qr-53.md).

**Subscription events (QR-54):** `/api/billing/webhook` accepts signed sandbox events for checkout, renewal, plan change, failed renewal, and cancellation. Forged, duplicate, and older events do not grant access. Cancellation and a failed renewal keep access only through the configured grace period. See [`docs/pilot-qr-54.md`](docs/pilot-qr-54.md).

**Billing history (QR-55):** `/manage/billing` shows this organization's invoices, tax, and payment status. Failed payments stay marked Failed. Staff and another organization cannot open the page. See [`docs/pilot-qr-55.md`](docs/pilot-qr-55.md).

**Commercial metrics (QR-56):** `/manage/metrics` shows paying accounts, renewals, revenue, MRR, and ARR by currency. Demo businesses are excluded. A missing acquisition cost stays unknown. See [`docs/pilot-qr-56.md`](docs/pilot-qr-56.md).

**Onboarding progress (QR-57):** `/manage/signup` creates a verified account. Business type, profile, menu, hours, and trial steps resume only for that account. A repeated trial submit keeps one organization. See [`docs/pilot-qr-57.md`](docs/pilot-qr-57.md).

**First publication (QR-58):** A signed-in owner can preview the saved page, add an https booking link, download QR cards, publish, and open a dashboard that stays empty until a real scan. A failed publish can be retried. See [`docs/pilot-qr-58.md`](docs/pilot-qr-58.md).

**Account close (QR-59):** `/manage/account` exports only the signed-in location. Ownership can move to another verified member. The last owner cannot close the account, and a legal hold blocks deletion. A repeated close keeps one closure. See [`docs/pilot-qr-59.md`](docs/pilot-qr-59.md).

**Locale journey (QR-60):** Signup and onboarding follow `?lang=de`, `?lang=en`, or `?lang=ka`. Invoice amounts follow the company locale. Owner menu names stay unchanged. See [`docs/pilot-qr-60.md`](docs/pilot-qr-60.md).

**Location compare (QR-61):** `/manage/locations` compares only the locations this sign-in can open. A one-site manager cannot fetch another site. Paid totals stay separate by currency. See [`docs/pilot-qr-61.md`](docs/pilot-qr-61.md).

**Google connection (QR-63):** `/manage/google` stores an encrypted refresh token per location. An expired mock access token refreshes once. Revoking the connection stops sync. See [`docs/pilot-qr-63.md`](docs/pilot-qr-63.md).

**Review sync (QR-64):** Repeated review pages keep one row per provider id. A failed sync keeps the last good reviews and marks the list stale. Fixtures do not fill a gap. See [`docs/pilot-qr-64.md`](docs/pilot-qr-64.md).

**Reputation radar (QR-65):** `/manage/reputation` shows one alert per new review, a limited-sample label when fewer than five reviews are present, and a private reply draft. See [`docs/pilot-qr-65.md`](docs/pilot-qr-65.md).

**Weekly menu report (QR-66):** `/manage/weekly` shows item opens, qualified actions, and placement health for the last seven days, with PDF and spreadsheet export. A quiet code is marked inspect. See [`docs/pilot-qr-66.md`](docs/pilot-qr-66.md).

**Staff knowledge cards (QR-68):** `/manage/knowledge` keeps owner-approved answers with a source and expiry. Drafts and expired answers stay hidden from staff. See [`docs/pilot-qr-68.md`](docs/pilot-qr-68.md).

**Shift checklists (QR-69):** `/manage/checklist` opens one opening or closing list for the local shift. A retry keeps the same tasks. An unfinished task carries to the next shift once. See [`docs/pilot-qr-69.md`](docs/pilot-qr-69.md).

**Equipment guardian (QR-70):** A public scan of `/equipment/{token}` shows no records. A signed-in staff report creates one incident with a due date for that location. See [`docs/pilot-qr-70.md`](docs/pilot-qr-70.md).

**Continuity procedures (QR-71):** `/manage/continuity` shows the approved procedure for the signed-in role, a fallback contact, and an acknowledgement. A simulated outage still shows that approved version. See [`docs/pilot-qr-71.md`](docs/pilot-qr-71.md).

**Waiting queue (QR-72):** `/queue/{slug}` issues an anonymous token. A guest sees only their position and estimated window. Cancelling advances the queue. Serving a token expires it. See [`docs/pilot-qr-72.md`](docs/pilot-qr-72.md).

**Supplier prices (QR-73):** `/manage/suppliers` imports a reviewed invoice sample. Equivalent units compare on the same base. Ambiguous lines stay out until confirmed. A duplicate import has no effect. See [`docs/pilot-qr-73.md`](docs/pilot-qr-73.md).

**Recipe margins (QR-74):** `/manage/margins` links approved ingredient quantities to confirmed supplier costs and the published menu price. A missing cost hides the margin. Each estimate is labeled and dated. See [`docs/pilot-qr-74.md`](docs/pilot-qr-74.md).

**POS sandbox (QR-75):** `/manage/pos` imports a read-only till sample. A replay stores each receipt once. Unsupported rows stay visible for review. See [`docs/pilot-qr-75.md`](docs/pilot-qr-75.md).

**Bill discrepancies (QR-76):** `/manage/discrepancies` flags a sale whose charge differs from the published menu price. An authorized discount is left out. The page does not change a price. See [`docs/pilot-qr-76.md`](docs/pilot-qr-76.md).

**Profit exceptions (QR-77):** `/manage/leaks` lists refunds, unexplained discounts, and negative margins. Each row links to the receipt or the margin record. Missing data hides the alert. See [`docs/pilot-qr-77.md`](docs/pilot-qr-77.md).

**Waste log (QR-78):** `/manage/waste` records surplus, disposal, and recovery. Recovery cannot exceed surplus. Estimated savings stay separate from paid revenue. See [`docs/pilot-qr-78.md`](docs/pilot-qr-78.md).

**Local favorites (QR-79):** The guest card can save dishes on the device after an opt-in. Declining leaves the menu usable. Clearing removes the saved dishes. See [`docs/pilot-qr-79.md`](docs/pilot-qr-79.md).

**Group shortlist (QR-80):** `/manage/group` opens an expiring link. Guests vote at `/group/{token}`. A revoked link fails, and a second vote replaces the first. Dietary notes stay on the device. See [`docs/pilot-qr-80.md`](docs/pilot-qr-80.md).

**Dish origin (QR-81):** `/manage/passport` can store a dated supplier and place. Guests see that origin only while it is approved and unexpired. Unverified and expired claims stay hidden, and allergen warnings stay on the dish. See [`docs/pilot-qr-81.md`](docs/pilot-qr-81.md).

**Menu suggestions (QR-82):** `/manage/suggestions` drafts notes from the weekly sample. A sample below 20 qualified actions or 20 item opens abstains. Each suggestion cites an item-open metric. The page does not publish the menu. See [`docs/pilot-qr-82.md`](docs/pilot-qr-82.md).

**Local search checks (QR-83):** `node page/search-check.mjs` checks localized canonicals, robots flags, sitemap membership, and structured data. A failed fixture names the route. The check does not promise a ranking or an AI placement. See [`docs/pilot-qr-83.md`](docs/pilot-qr-83.md).

**Scheduled promotion (QR-84):** `/manage/promotion` saves one time-limited offer. `/promo/{slug}` shows it while active and redirects to the fallback after expiry. Actions and verified redemptions are counted separately. See [`docs/pilot-qr-84.md`](docs/pilot-qr-84.md).

**Review reply approval (QR-85):** An owner approves the exact private draft before the mocked provider write. Editing the draft cancels that approval. A duplicate send writes once. Staff cannot post. See [`docs/pilot-qr-85.md`](docs/pilot-qr-85.md).

**Staff roster demonstration (QR-86):** `/manage/roster` stores a labeled sample week in the desk database. An approved swap changes only that shift. Payroll and HR stay outside. The sample is not pilot evidence. See [`docs/pilot-qr-86.md`](docs/pilot-qr-86.md).

**Rush holdout demonstration (QR-87):** `/manage/rush` stores a labeled sample in the desk database and backtests it against a weekday baseline. If the baseline wins, the page abstains and shows no forecast. See [`docs/pilot-qr-87.md`](docs/pilot-qr-87.md).

**Surplus offer demonstration (QR-88):** `/manage/offer` stores one location's sample offer in the desk database and keeps it hidden until a food-safety review. `/offer/{slug}` shows that offer only while it stays open. Margin is an estimate. This is not a marketplace. See [`docs/pilot-qr-88.md`](docs/pilot-qr-88.md).

**Local discovery demonstration (QR-89):** `/manage/network` stores a labeled sample listing in the desk database. `/discover` lists only venues that opted in, with a public name and place link. Opting out removes the venue. No shared visitor id is stored. See [`docs/pilot-qr-89.md`](docs/pilot-qr-89.md).

**Bill check demonstration (QR-90):** `/manage/bill-check` stores sample receipts in the desk database and keeps guest comparison hidden until the owner enables it. A corrected flag counts as a false positive. Sample receipts are not live till data. See [`docs/pilot-qr-90.md`](docs/pilot-qr-90.md).

**Loyalty demonstration (QR-91):** `/wallet/{slug}` counts an opted-in visit once per day. The reward unlocks after 5 visits and redeems once. `/manage/loyalty` stores break-even visits for three demonstration venues in the desk database. Those rows are not owner interviews. See [`docs/pilot-qr-91.md`](docs/pilot-qr-91.md).

**Sample measurements (QR-47, QR-51, QR-67):** Opening `/manage/response`, `/manage/retention`, or `/manage/review-check` stores a labeled demonstration sample in the desk database and reads the counts back from those rows. The samples are not pilot evidence. See [`docs/pilot-qr-47.md`](docs/pilot-qr-47.md), [`docs/pilot-qr-51.md`](docs/pilot-qr-51.md), and [`docs/pilot-qr-67.md`](docs/pilot-qr-67.md).

**Staff invitations (QR-33):** Owners and admins create a single-use invitation link from `/manage/team`. The link expires after 48 hours. Removing someone ends their current session. The last owner cannot be removed. See [`docs/pilot-qr-33.md`](docs/pilot-qr-33.md).

**Location memberships (QR-32):** Legacy owners keep their business. Owner and admin may view, edit, export, and open billing for assigned locations. Managers may view and edit. Staff may view analytics only. Review sync stays with the operator. See [`docs/pilot-qr-32.md`](docs/pilot-qr-32.md).

**Management scope (QR-21):** Owners may edit/export only their own `company`/`slug`. Missing, blank, duplicated, or foreign scope on `/api/analytics/**` and `/api/reviews` fails closed (HTTP 403). Anonymous callers get 401 on those APIs and a redirect to `/manage` for HTML routes. `/api/companies` returns only the signed-in owner’s row.

**Privacy limits (QR-26, draft defaults):** Guest tracking is optional — declining leaves the menu usable. `/privacy` and `/contact` are public. Signed-in export/purge: `GET /api/privacy/export?company=` and `POST /api/privacy/purge?company=` (CSRF). See [`docs/pilot-qr-26.md`](docs/pilot-qr-26.md).

**Menu ledger (QR-27):** Linden dishes have stable IDs. Content schema **v4** stores `brand_revisions` and `brand_price_ledger`. See [`docs/pilot-qr-27.md`](docs/pilot-qr-27.md).

**Price drafts (QR-28):** `/manage/prices` changes one amount with a preview. **Save draft** stays private. **Publish** updates the guest card and place page. Invalid amounts fail on the server. See [`docs/pilot-qr-28.md`](docs/pilot-qr-28.md).

**First publication (QR-29):** After create, `/manage/setup` guides contacts, hours, Euro prices, the menu, and a printable test scan. Invalid contact links fail. Linden files stay unchanged. See [`docs/pilot-qr-29.md`](docs/pilot-qr-29.md).

**Responsive paths (QR-30):** Guest, print, edit, and analytics screens are checked at 360, 390, 768, and 1440 px. The tracking banner follows the guest actions in page flow so it does not cover them. See [`docs/pilot-qr-30.md`](docs/pilot-qr-30.md).

To exercise the **owner** UI against Linden specifically, either use the operator account or add an owner row yourself in a private env (never commit passwords). For a normal owner path in demos, create a second business with a different name.

### Full stack (recommended)

```bash
# From repo root — MANAGE_PASSWORD must be set
MANAGE_PASSWORD='…' docker compose up --build
```

Open **http://localhost:8080**

Useful paths:

- Guest demo: `/?brand=cafe&entry=menu`
- Place: `/places/cafe/`
- Marketing: `/business/` and `/business/en/`. The walkthrough at `/business/demo/` (English `?lang=en`) shares the header, fonts and colors in `page/css/karte.css` and the mark in `page/img/logos/karte.svg`. The embedded guest page keeps the venue branding.
- Manage: `/manage`
- Analytics (after sign-in): `/analytics`

### Build

```bash
mvn -pl services/content,services/analytics,services/desk -am -DskipTests package
```

Or build one module the way the Dockerfile does:

```bash
mvn -pl services/content -am -DskipTests package
```

Rebuild place HTML without starting Java:

```bash
node page/build-places.mjs
# optional: node page/build-places.mjs --origin https://example.invalid
```

### Test

Focused smoke tests:

```bash
mvn -pl services/analytics,services/desk,services/content test
# or full reactor:
mvn -B verify
node page/check-guest-contracts.mjs
```

Covers analytics event ingest, desk auth gates, content root/business routing (QR-11), guest/print entry contracts (table=`entry=menu`, bill=`entry=review`, idempotent `build-places`), desk **two-owner edit guards** (`TwoOwnerEditGuardTest`), desk **create recovery** (`CompanyCreateRecoveryTest`: timeout after each write + same request key → one company / one owner login), content **create idempotency** (`CompanyCreateIdempotencyTest`), versioned **schema upgrades** (`SchemaMigratorTest` in content/analytics/desk), content **recoverable menu revision** (`MenuRevisionPublishTest`: failed render keeps last good DE/EN routes, concurrent save → conflict, wipe derived HTML + republish from SQL keeps price), content **menu ledger** (`MenuLedgerTest`: rename/reorder keep IDs, revert creates a new revision, DE/EN pages share the price), content **price drafts** (`MenuDraftPublishTest`: a draft price stays off the public pages until publish), desk **price drafts** (`PriceDraftTest`), and analytics **report reconcile** (`ReportReconcileTest`: same company timezone/date bounds across activity, dashboard, PDF and XLSX; review clicks stay separate from synced reviews with no inferred placement). Prefer Compose for full UI smoke.

### Migrate / schema

No Flyway/Liquibase. On startup each service runs `schema.sql`, then a versioned `SchemaMigrator` (`schema_meta.version`). **Content is at version 7** (`brand_documents`, `companies.request_key`, menu revision ledger, unpublished drafts, placement codes and revisions); **desk is at version 35** (`create_requests`, location memberships, invitations, recovery tokens, staff inbox, request receipts, handover notes, note acknowledgement, organization plans, subscription events, invoices, invoice interval, onboarding progress, account closure, reputation alerts and private review drafts, staff knowledge cards, shift checklists, equipment labels and incidents, continuity procedures, waiting queue, supplier invoice lines, recipe lines, POS sandbox receipts, waste entries, group shortlists, scheduled promotions, review reply approvals, demonstration roster, rush holdout sample, surplus offer, discovery opt-in, bill check, loyalty wallet, demonstration sample measurements); analytics is at **6** (placement snapshot, request id, table requests, encrypted Google connections, and review sync freshness).

| Starting state | Behaviour |
| --- | --- |
| Empty DB | `schema.sql` creates baseline tables; migrator stamps the service’s current version (content **7** includes placements and their revision; desk **35** includes memberships, invitations, recovery, and later desk tables; analytics **6** stores placement snapshots, request ids, and review sync state). |
| Legacy (tables present, no `schema_meta` row) | Migrator adopts the current version (content creates `brand_documents`, `request_key`, the revision ledger, then drafts on the way to **5**; desk adds `create_requests` on the way to **2**). Analytics copies brand-scoped `events` onto `company_id` only when every row maps to a known company slug; unmapped rows abort before rename/drop. |
| Content already at **1** | Upgrade to **2** adds `brand_documents`; upgrade to **3** adds nullable unique `request_key`; upgrade to **4** adds `brand_revisions` and `brand_price_ledger`. |
| Content already at **2** | Upgrade to **3** adds `request_key`; upgrade to **4** adds the menu ledger. |
| Content already at **3** | Upgrade to **4** adds `brand_revisions` and `brand_price_ledger` without rewriting company rows. |
| Content already at **4** | Upgrade to **5** adds `brand_drafts` for unpublished menu edits. |
| Desk already at **1** | Upgrade to **2** adds `create_requests` without touching accounts. |
| Already at current version | No-op (idempotent; re-running preserves row counts and keys). |
| Unknown version (`>` current) | Startup fails **before** schema writes. Fix by restoring a backed-up DB or aligning the deployed app version. |

**Rollback / recovery:** stop the service, restore from an encrypted coordinated backup (`deploy/restore.sh` — see [`docs/backup-restore.md`](docs/backup-restore.md)), or restore the Postgres database (or Compose volume) from a pre-upgrade dump, then start the matching app build. Do not hand-edit `schema_meta` downward on a partially migrated DB. If an analytics legacy upgrade aborts after renaming to `events_legacy`, restore from backup rather than deleting that table. Fresh Postgres volumes pick up `gateway/init-databases.sh` (creates the three databases and confined roles `qr_content` / `qr_analytics` / `qr_desk`). Destructive reset: remove the Compose volume. Existing volumes that predate QR-14 still have a shared admin user only — see [`docs/internal-boundary.md`](docs/internal-boundary.md) before switching.

Customer menu/profile durability is the content DB (`brand_documents`), not files under the release `page/` mount. Derived HTML under `PUBLISH_DIR` is regenerable from SQL. Seed `page/brands/*.js` are import-only once a SQL document exists.

Regression coverage: `SchemaMigratorTest` in each service (empty + legacy upgrades run twice; unknown version refuses writes; content covers **1→2→3** and **2→3**; desk covers **1→2**). Content `MenuRevisionPublishTest` for QR-17 publish/recovery. Desk `CompanyCreateRecoveryTest` + content `CompanyCreateIdempotencyTest` for QR-18 create recovery. Run with `mvn -B verify`.

---

## CI / CD (GitHub Actions)

| Workflow | When | What |
| --- | --- | --- |
| [`.github/workflows/ci.yml`](.github/workflows/ci.yml) | PR + push to `master` | `mvn verify` (Temurin 21, Maven cache) + internal boundary, release-verify, secret fixture, dependency, and backup/restore scans (QR-20 / QR-19) |
| [`.github/workflows/cd.yml`](.github/workflows/cd.yml) | After **CI succeeds** on `master` (+ manual dispatch) | One `mvn -DskipTests package` → thin GHCR images via `Dockerfile.runtime` → SSH deploy Compose (`backup.sh` / `restore.sh`); `remote-up` waits for app healthchecks then probes the gateway (fail-closed). Does not re-run Maven tests or the QR-19/20 script scans. |

Production layout on the host: **`/opt/karte`** (Compose file, `page/`, `gateway/`, `remote-up.sh`, `post-deploy-health.sh`). Gateway listens on **`127.0.0.1:8080`**; Caddy terminates TLS for `karte.ge` (see [`deploy/Caddyfile.snippet`](deploy/Caddyfile.snippet)).

### Isolated release rehearsal (no production)

To prove a clean production-Compose startup and volume persistence without touching the live VM, see [`docs/isolated-release-rehearsal.md`](docs/isolated-release-rehearsal.md) and run `./scripts/isolated-release-rehearsal.sh` (throwaway project name, loopback port, local images, test secrets). That rehearsal also probes the **internal boundary** (QR-14): gateway denials, blank/default token refusal, and per-service DB role isolation — details in [`docs/internal-boundary.md`](docs/internal-boundary.md). CI runs `scripts/check-internal-boundary.sh` on every verify job.

**Release verify (QR-20):** Postgres/gateway checks, secret-scan fixture, dependency scan, and redacted health diagnostics — [`docs/release-verify-ci.md`](docs/release-verify-ci.md). Rehearse without production: `./scripts/isolated-release-verify-rehearsal.sh`.

**Encrypted backup / restore (QR-19):** Coordinated dump of content + analytics + desk Postgres and the `content_publish` volume, AES-256 encrypted, with schema-version and content-hash checks on isolated restore — [`docs/backup-restore.md`](docs/backup-restore.md). Ops scripts: `deploy/backup.sh`, `deploy/restore.sh`. Disposable rehearsal (login, scan, edit, lost-write proof): `./scripts/isolated-backup-restore-rehearsal.sh`.

### One-time server setup

1. Docker + Compose on the VM (same host as Relay is fine).
2. Create `/opt/karte/.env` (never commit):

```bash
POSTGRES_PASSWORD='…'
INTERNAL_TOKEN='…'
MANAGE_PASSWORD='…'
MANAGE_EMAIL='operator@localhost'
# optional: ANALYTICS_GOOGLE_ACCESS_TOKEN=
```

3. Install the Caddy site block from `deploy/Caddyfile.snippet` and reload Caddy.
4. Ensure the deploy user can run `docker` (group membership) and write `/opt/karte`.

### GitHub configuration

Repository **Actions secrets** (or the `production` environment):

| Secret | Purpose |
| --- | --- |
| `DEPLOY_HOST` | VM hostname or IP |
| `DEPLOY_USER` | SSH user |
| `DEPLOY_SSH_KEY` | Private key for that user |
| `GHCR_TOKEN` | Optional. PAT with `read:packages` if GHCR images are private |

Create a GitHub **Environment** named `production` (referenced by CD). Reuse the same `DEPLOY_*` values as Relay when both apps share the VM.

After secrets exist, merge to `master` (CI must go green, then CD starts automatically) or run **CD → workflow_dispatch**. Images are tagged with the commit SHA and `latest`.

### Start services without Compose (H2)

Run from repo root so relative `page` and `./data` paths resolve:

```bash
mvn -pl services/content -am spring-boot:run
# separate terminals:
mvn -pl services/analytics -am spring-boot:run
MANAGE_PASSWORD='…' mvn -pl services/desk -am spring-boot:run
```

Defaults: content `8081`, analytics `8082`, desk `8083`, desk → `http://127.0.0.1:8081` / `8082`.

**Caveat:** guest `page/js/app.js` posts to same-origin `/api/events` (or `http://127.0.0.1:8080/api/events` for `file://`). Content alone on `:8081` does not expose that route — use Compose (gateway `:8080`) or front the services with `gateway/nginx.conf` for end-to-end scan tracking.

---

## Current reality

### What works

- Linden guest card, print layouts, DE/EN place page.
- Operator marketing pages for Karte.
- Operator/owner manage flows (create business, edit profile, change password for owners).
- Analytics dashboard (real guest events only by default), review list, sync (Google token or reconnect), PDF/XLSX export. Activity, dashboard and exports share the company timezone and selected date bounds; review clicks are not treated as published reviews and synced reviews are not assigned to a placement (QR-24). Operator demo-activity report reads `demo_events` only.
- Service split with internal token and gateway routing.

### Incomplete / fragile

- Focused smoke tests only (analytics ingest, desk auth gate, two-owner edit guards); CI/CD via GitHub Actions (deploy needs host secrets + `/opt/karte/.env`).
- `page/site.json` origin is `https://karte.ge` — place canonicals/hreflang rebuild via `node page/build-places.mjs`. Sitemap URLs only include brands with `profile.index === true` (Linden demo stays out).
- Google reviews need `ANALYTICS_GOOGLE_ACCESS_TOKEN`; without it sync asks to reconnect. Set `ANALYTICS_DEMO_FIXTURES=true` only for local sample Linden visits/reviews.
- Guest events need a front that serves `POST /api/events` (Compose gateway); content alone on `:8081` does not.
- `preview/analytics.html` is a design mock, easy to confuse with the live desk.
- `palette-chooser.html` is a design helper, not integrated into publish.
- Desk does not seed a Linden **owner** account—only the operator from env (plus any accounts created at runtime). See [Demo sign-in](#demo-sign-in).

### Known bugs / quirks

- Hitting content alone on `8081` breaks relative event posting expectations (see above).
- Schema migrators use `information_schema` with `PUBLIC` (H2 `MODE=PostgreSQL` and default Postgres search_path); verify when introducing non-public schemas.
- Creating a new business with slug `cafe` is rejected in desk (and content) — reserved for the seeded Linden brand.

### Tech debt

- Server-rendered manage HTML strings in `ManagePages` (large Java string templates).
- Seed brand JS remains in git for Linden import/demo; runtime edits are SQL-backed (QR-17). Caching of derived pages is deferred.
- Duplicate concepts across services (`Company`, profile shapes) instead of a shared library module.
- Removed sample brands (`extrablatt`, `probe-barbers`) left only Linden published—intentional for now.

### Deliberate non-goals (for this stage)

- Full MVP PDF scope (SEO audits, AI visibility, billing, multi-campaign QR DB, Next.js rewrite).
- Shipping secrets or production URLs in the repo.
- Treating `preview/` as a production UI.

---

## Conventions

### Branches / PRs

- Feature work on branches; Cloud Agent convention: `cursor/<descriptive-name>-…`.
- Commit style in history: imperative subject, short body explaining product effect (e.g. “Split guest pages, analytics, and the desk into separate services.”).
- Prefer docs-only or focused PRs; do not mix unrelated refactors.

### Tests

- Place tests under each module’s `src/test/java` and keep them runnable with plain Maven (H2-friendly, preferably `MODE=PostgreSQL`).
- Desk: `ManageAuthGateTest` (auth gate), `ManagementScopeTest` (QR-21 owner scope), `ManageWriteProtectionTest` (QR-22: foreign-origin / logged-out replay / throttle / session rotation / Secure cookie), `TwoOwnerEditGuardTest` (two-owner price save / reject / reserved `cafe`), and `CompanyCreateRecoveryTest` (idempotent create resume).

### Coding patterns already used

- Java 21, Spring Boot 4, records, `JdbcTemplate`.
- Vanilla JS frontends; brands expose `window.BRAND`.
- CSRF + same-origin checks on manage/desk mutations; CSP on manage pages; internal token between services.
- User-facing copy often German for guest/demo; manage/analytics UI English.
- Ignore build/data dirs: see `.gitignore` (`services/**/target/`, `services/**/data/`, `.cursor/backups/`).

---

## Paths & commands for implementing tickets

| Task | Start here |
| --- | --- |
| Guest card UX / tracking | `page/js/app.js`, `page/css/`, `page/index.html` |
| Brand content (Linden) | `page/brands/cafe.js` then `node page/build-places.mjs` |
| New brand template defaults | `page/brands/template.js`, `BrandPublisher.source(...)` |
| Place page generator | `page/build-places.mjs` |
| Profile edit CLI used by content | `page/brand-edit.mjs` |
| Marketing site | `page/business/`, `page/css/business.css`, `page/js/business.js` |
| Content HTTP / seed | `services/content/src/main/java/qr/content/` |
| Analytics metrics / reviews / export | `services/analytics/src/main/java/qr/analytics/` |
| Manage auth / create business | `services/desk/.../Manage*.java`, `BusinessService`, `CatalogClient` |
| Analytics UI | `services/desk/.../static/desk/` |
| Gateway routing | `gateway/nginx.conf` |
| Compose / env wiring | `docker-compose.yml`, `Dockerfile` |
| Production Compose + CD helpers | `deploy/` |
| GitHub Actions | `.github/workflows/ci.yml`, `.github/workflows/cd.yml` |
| Release verify / post-deploy health (QR-20) | `scripts/check-release-verify.sh`, `scripts/check-secrets.sh`, `scripts/check-dependencies.sh`, `deploy/post-deploy-health.sh`, [`docs/release-verify-ci.md`](docs/release-verify-ci.md) |
| Encrypted backup / isolated restore (QR-19) | `deploy/backup.sh`, `deploy/restore.sh`, `scripts/isolated-backup-restore-rehearsal.sh`, `scripts/check-backup-restore.sh`, [`docs/backup-restore.md`](docs/backup-restore.md) |

### Do not touch (unless the ticket says so)

| Path | Why |
| --- | --- |
| `page/places/**` | Generated output — edit `page/brands/*.js` and rebuild |
| Regenerated bits of `page/sitemap.xml` / `robots.txt` | Written by `build-places.mjs` |
| `*.pdf` at repo root | Planning docs only |
| `preview/**` | Mock UI; not the live desk |
| Committed secrets / credentialed URLs | Never add them |
| Production art under `page/img/` | Demo assets; replace deliberately |

---

## Unknowns / verify

- Whether `schema_meta` / `information_schema` checks behave as intended on Postgres with non-default search_path in every deploy.
- Long-term fate of `preview/analytics.html` and `palette-chooser.html` (keep as design refs vs remove).

---

## License / contact

No `LICENSE` file in-repo. Marketing pages use a placeholder enquiry address (`hello@karte.local`) — treat as sample, not a live inbox.
