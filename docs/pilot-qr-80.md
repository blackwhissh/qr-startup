# QR-80 — Test group dining decisions

**Ticket:** [QR-80](https://github.com/blackwhissh/qr-startup/issues/95) · Cycle 15 Optional  
**Depends on:** QR-51

## Assumptions

- QR-51 was skipped because it is Manual. This ticket still proceeds.
- The overnight request to continue the remaining agent tickets is treated as selection of this optional work.
- An owner opens a shortlist from `/manage/group`. The link expires after 4 hours.
- A guest joins by opening `/group/{token}` and voting for one dish.
- A second vote from the same guest replaces the first.
- The voter key stays on the device. Dietary notes are not sent or stored.
- A revoked or expired link does not accept a vote.

## Behavior

- The shared page shows the current vote counts only.
