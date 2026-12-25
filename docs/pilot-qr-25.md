# QR-25 — Tracking and contact obligations (privacy review kit)

**Ticket:** [QR-25](https://github.com/blackwhissh/qr-startup/issues/40) · Cycle 03 Trusted access and measurement  
**Depends on:** [QR-9](pilot-qr-9.md) (pilot city **Gori**)  
**Mode:** Manual · **Blocker:** Qualified privacy review  
**Status:** Owner accepted the retention window on 2026-12-25 (Europe/Berlin). Contact and qualified review are still open. Mark **Review** on Relay after go/stop.

This ticket does **not** ship engineering. QR-26 applies whatever you approve here.

## Market under review

| Field | Value |
| --- | --- |
| Pilot city | Gori (Georgia) |
| Product surfaces | Guest QR / place pages · manage desk · analytics · marketing `/business` · demo walkthrough |
| Operator contact (to approve) | _fill — public email/phone for notices_ |
| Qualified reviewer | _fill — name/role; no personal extras_ |

## Data inventory (as of this kit)

### Guest visit events (`POST /api/events` → analytics `events`)

| Field | Source | Purpose (claimed) | Identifiers / notes |
| --- | --- | --- | --- |
| `brand` / company | URL / payload | Attribute scan to venue | Slug only |
| `entry` | QR mode (`menu` / `review`) | Funnel | Enum |
| `kind` | Client (`scan` / `click`) | Engagement | Enum |
| `target` | Clicked control id | Menu/action detail | Token |
| `lang` | UI language | Localisation stats | 2-letter |
| `device` | Coarse pointer / override | Phone vs desk | Enum; **not** UA string |
| `visitor` | `localStorage` UUID (`qr-visitor`) or `?visitor=` | Deduplicate / rate-limit | Pseudonymous client id; falls back to `"anonymous"` if storage blocked |
| `occurred_at` | Server clock | Time windows | |

**Not collected on this path today:** IP address, cookies (HTTP), email, name, precise geolocation, full user-agent.

Rate limit: ~40 events / visitor / minute (server-side).

### Demo observation (`POST /api/demo/events` → `demo_events`)

Separate table from restaurant `events`. Fields: `run_id`, `sequence_no`, `observed_at`, `step_no`, `action`, `language`. Operator-only report via desk `/manage/demo-activity`. Must stay out of guest metrics (QR-23).

### Reviews

Google-sourced or fixture rows: reviewer display name, stars, comment, reply text, timestamps, source. Fixture sync must not invent live restaurant reviews in production (QR-23).

### Accounts (desk)

Operator/owner email, bcrypt password hash, role, company slug/name. Session cookie for manage/analytics. Create-recovery keys for interrupted business creation.

### Processors / hosts (fill actuals)

| Processor | Role | Data | Region / notes |
| --- | --- | --- | --- |
| App host (`karte.ge` / VPS) | Controller / processor | All of the above | _fill_ |
| PostgreSQL on host | Storage | Events, reviews, accounts, publish | Same host unless _fill_ |
| Google (optional) | Review source | Reviews + OAuth tokens when connected | Only with owner authorization |
| GitHub / GHCR / CI | Build & deploy | No guest PII in normal flow | Secrets in Actions / host `.env` |
| Caddy / TLS | Edge | Connection metadata at reverse proxy | _confirm logging policy_ |

## Retention (owner decision, 2026-12-25, Europe/Berlin)

The owner accepted this window for identifiable visit data in the Gori pilot.

| Dataset | Retention | Deletion / export (QR-26) |
| --- | --- | --- |
| Guest `events` | **90 days** rolling. Identifiable rows, including the visitor id, are deleted after that | Per-tenant purge + expiry job |
| Browser `qr-visitor` | **90 days**. A decline removes the stored id | Guest page rotates or clears the id |
| `demo_events` | **30 days** | Operator purge / restart-safe |
| Reviews | While Google connection active; drop on disconnect/export | Tenant-scoped |
| Desk accounts | While business active | Export + delete with last-owner rules |
| Publish volume / backups | Align with QR-19 backup policy | Encrypted backups; restore rehearsal |

## Consent and notices (gaps to close)

Current product has **no** published Datenschutz / privacy notice, cookie banner, or operator Impressum-style contact on guest or marketing pages (marketing has a contact CTA only).

| Notice | Required for Gori pilot? | Owner decision |
| --- | --- | --- |
| Public privacy notice (guest + place) | _yes / no / later_ | |
| Operator / controller contact on site | _yes / no_ | |
| Optional tracking decline (menu still usable) | _yes / no_ (QR-26) | |
| Demo walkthrough disclosure | _yes / no_ | |
| Owner contract clause on analytics | _yes / no_ | |

## Unresolved risks (reviewer)

| Risk | Severity | Mitigation / accept |
| --- | --- | --- |
| Pseudonymous `visitor` UUID in `localStorage` may be personal data under GDPR-style rules | | |
| Review text may contain guest PII from Google | | |
| No retention purge job yet (QR-26) | | |
| Fixture/demo contamination of live metrics if QR-23 incomplete | | |
| Host access logs may retain IPs outside app schema | | |
| Cross-border transfer if backups or CI leave GE/EU | | |

## Go / stop

- **Go** — approve the inventory, retention table, contact, and notices checklist (with edits inline). Proceed to **QR-26**.
- **Stop** — block QR-26 until _named gap_ is resolved; keep guest menu usable without new tracking.

## Evidence (no credentials / no personal data)

| Item | Link or note |
| --- | --- |
| Code paths reviewed | `page/js/app.js` (`visitorId`, `recordEvent`); `EventController`; `demo_events` schema; desk sessions |
| Pilot market | [QR-9](pilot-qr-9.md) Gori |
| Date of review | _fill (Europe/Berlin)_ |

## Next

**QR-26** — enforce approved collection/retention, consent where required, tenant export/deletion, publish approved contact and legal links.
