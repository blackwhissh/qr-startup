# QR-91 — Loyalty wallet demonstration

**Ticket:** [QR-91](https://github.com/blackwhissh/qr-startup/issues/106) · Cycle 16 Optional · Research only

## Assumptions

- The ticket asks for evidence from at least three owners before implementation. This page is a demonstration.
- The break-even table uses three labeled demonstration venues. Those rows are not owner interviews.
- A guest must opt in before a visit is stored.
- A second visit on the same UTC day does not count.
- The reward unlocks after 5 counted visits and can be redeemed once.
- A wallet token from another location is rejected.

## Behavior

- `/wallet/{slug}` lets a guest opt in, record a visit, and redeem the reward.
- `/manage/loyalty` stores the demonstration break-even rows in the desk database on first open.
