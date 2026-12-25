# QR-59 — Close and export accounts

**Ticket:** [QR-59](https://github.com/blackwhissh/qr-startup/issues/74) · Cycle 11  
**Depends on:** QR-34, QR-26

## Assumptions

- QR-25 go/stop is still unsigned. The owner accepted 90-day identifiable event retention on 2026-12-25.
- Legal hold is an operator flag on one location slug.
- Closure removes the requesting owner's membership and sign-in. Desk rows stay until the retention window ends. A later close after that window marks the closure purged.
- Transfer needs a verified member of the same location. The previous owner becomes an admin.

## Behavior

- `GET /api/account/export?slug=` returns members, invoices, hold, and closure for that location only.
- The last owner cannot close the account. A legal hold rejects closure.
- A second close returns the existing closure.
- Desk schema is version 15.
