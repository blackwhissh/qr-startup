# QR-82 — Evaluate Invisible Menu Consultant

**Ticket:** [QR-82](https://github.com/blackwhissh/qr-startup/issues/97) · Cycle 15 Optional  
**Depends on:** QR-66, QR-51

## Assumptions

- QR-51 was skipped because it is Manual. This ticket still proceeds.
- The overnight request to continue the remaining agent tickets is treated as selection of this optional work.
- The sample is the weekly aggregate: qualified actions and item opens.
- A week is sparse when either count is below 20.

## Behavior

- `/manage/suggestions` shows draft notes for the published menu.
- A sparse sample abstains and shows no suggestion.
- Every shown suggestion cites an item-open metric.
- The page has no publish action. The live menu stays unchanged.
