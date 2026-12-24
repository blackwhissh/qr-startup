# QR-67 — Review read demonstration

**Ticket:** [QR-67](https://github.com/blackwhissh/qr-startup/issues/82) · Cycle 12 · Manual

## Assumptions

- No authorized live listing is connected. This page uses a labeled demonstration provider id.
- The sample row is stored in `sample_review_reads`. It stores provider ids and freshness only.
- Reviewer names and review text are not stored.

## Behavior

- `/manage/review-check` saves the sample on first open and reads the provider ids back from the database.
- The demonstration listing id matches the sync id. A revoked sync stays stopped.
