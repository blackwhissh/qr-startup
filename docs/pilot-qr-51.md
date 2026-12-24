# QR-51 — Retention and support demonstration

**Ticket:** [QR-51](https://github.com/blackwhissh/qr-startup/issues/66) · Cycle 09 · Manual

## Assumptions

- No pilot renewal window has been observed. This page uses labeled demonstration venues.
- The sample rows are stored in `sample_retention`. They are not paid-renewal evidence.
- Targets stay 85% handover acknowledgement, three paid renewals, and under 30 minutes of monthly support.

## Behavior

- `/manage/retention` saves the sample on first open and reads the denominators back from the database.
- Demonstration venue A meets the targets. Demonstration venue B misses them.
