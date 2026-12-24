# QR-47 — Staffed response demonstration

**Ticket:** [QR-47](https://github.com/blackwhissh/qr-startup/issues/62) · Cycle 08 · Manual

## Assumptions

- Live staffed shifts are not available. This page uses a labeled demonstration sample.
- The sample rows are stored in `sample_response_events`. They are not pilot evidence.
- Missed requests stay in the denominator.
- Zero traffic is inconclusive.

## Behavior

- `/manage/response` saves the sample on first open and reads the counts back from the database.
- The demonstration sample has 20 requests, 16 acknowledged within three minutes, and 4 missed.
