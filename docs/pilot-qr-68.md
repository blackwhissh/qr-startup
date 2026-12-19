# QR-68 — Publish staff knowledge cards

**Ticket:** [QR-68](https://github.com/blackwhissh/qr-startup/issues/83) · Cycle 13 Optional  
**Depends on:** QR-51

## Assumptions

- QR-51 was skipped because it is Manual. This ticket still proceeds.
- The overnight request to build all cycles is treated as selection of this optional work. No separate demand study was recorded.
- An owner, admin, or manager with edit access can save a draft and approve it.
- Staff can read approved answers for their own location only.
- Expiry is required. An approved answer whose expiry has passed is hidden from staff.

## Behavior

- `/manage/knowledge` lists visible cards for the signed-in location.
- Approving a draft raises its version.
