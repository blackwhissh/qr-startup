# QR-64 — Synchronize verified reviews

**Ticket:** [QR-64](https://github.com/blackwhissh/qr-startup/issues/79) · Cycle 12  
**Depends on:** QR-63, QR-24

## Assumptions

- QR-63 stores a mock Google connection because QR-62 was skipped.
- Local sync reads mock review pages while `KARTE_GOOGLE_MOCK` is true.
- A review is identified by the provider review id.
- Each page is retried at most three times.
- Fresh means a successful sync in the last 24 hours. A failed sync marks the list stale and keeps the previous reviews.
- Demo fixtures stay off unless `ANALYTICS_DEMO_FIXTURES=true`.

## Behavior

- The same review id on a later page updates one row.
- A failed sync does not delete the last good reviews.
- The reviews page shows Stale when the last attempt failed.
