# QR-26 — Privacy limits (implementation notes)

**Ticket:** [QR-26](https://github.com/blackwhissh/qr-startup/issues/41) · Cycle 03  
**Depends on:** QR-25 (manual), QR-21, QR-23

## Overnight assumption (owner asleep)

QR-25 go/stop was **not** signed. On 2026-12-25 (Europe/Berlin) the owner accepted the retention window below. Contact and qualified review are still open.

| Choice | Value used |
| --- | --- |
| Guest events | Optional; decline keeps the menu usable; no events until **Allow** |
| Event retention | 90 days, then identifiable rows are deleted |
| Browser visitor id | 90 days; decline removes the stored id |
| Demo retention | 30 days |
| Contact | `KARTE_PUBLIC_CONTACT`, else marketing placeholder `hello@karte.local` |
| Notices | `/privacy`, `/contact` linked from guest, place, and marketing pages |

Revisit after the qualified privacy review. Do not treat this as legal approval.

## Behavior

- Guest card shows Allow / Decline. Menu, print, and navigation work if tracking is declined.
- `/api/privacy/export?company=` and `POST /api/privacy/purge` require sign-in and tenant scope (QR-21).
- Analytics expires old `events` / `demo_events` on startup and nightly.
