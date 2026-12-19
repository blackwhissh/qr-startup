# Subscription events (QR-54)

The desk accepts signed sandbox billing events at `/api/billing/webhook`.

## What is checked

- The signature must match the raw body.
- A repeated event id is ignored.
- An event older than the last applied event is ignored and cannot restore access.
- Monthly and annual checkout, renewal, and plan change can set an active plan.
- A failed renewal or a cancellation keeps access only until the configured grace period ends.

## Assumptions

- QR-52 was skipped, so there is no external billing provider. Events are local sandbox fixtures.
- QR-51 was skipped. This ticket does not measure paid renewals.
- The local webhook secret is `KARTE_BILLING_WEBHOOK_SECRET`, with a development default for local runs.
- Grace lasts `KARTE_BILLING_GRACE_DAYS`, default 3 days, starting at the event time.
- A monthly period is 30 days and an annual period is 365 days from the event time.
- Prices stay out of the desk pages.
