# QR-90 — Guest bill check demonstration

**Ticket:** [QR-90](https://github.com/blackwhissh/qr-startup/issues/105) · Cycle 16 Optional · Research only

## Assumptions

- The ticket asks owners to review receipt access before guests see comparisons. This page is a demonstration.
- Sample receipts are labeled. They are not live till data.
- Guest comparison stays off until the owner enables it for that location.
- A guest can open a correction request. The owner can mark a flagged receipt corrected.
- A corrected flag counts as a false positive. The demonstration limit is 10 percent. Above that, the page says to stop exposing comparisons.
- A receipt code from another location is not found.

## Behavior

- `/manage/bill-check` stores the sample receipts in the desk database on first open, enables or hides comparison, and records corrections.
- `/bill/{slug}` accepts a receipt code and shows the charged and published amounts only while comparison is enabled.
