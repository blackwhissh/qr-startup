# QR-72 — Pilot a waiting queue

**Ticket:** [QR-72](https://github.com/blackwhissh/qr-startup/issues/87) · Cycle 13 Optional  
**Depends on:** QR-51

## Assumptions

- QR-51 was skipped because it is Manual. This ticket still proceeds.
- The overnight request to build all cycles is treated as selection of this optional work. No separate demand study was recorded.
- The ticket scope names the desk, so the guest queue page is served by the desk at `/queue/{slug}`.
- A token is anonymous. The guest page shows that guest’s position and an estimated window only.
- The estimated window is five minutes for each place in line, including the guest’s own place.
- Cancelling removes that token from the waiting line. Later guests move up.
- Serving a token marks it served. That token no longer has a position.
- Staff may serve the next waiting token for their own location.

## Behavior

- Joining is opt-in from `/queue/{slug}`.
- `/manage/queue` lists waiting tokens for staff and can serve one.
