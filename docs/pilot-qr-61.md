# QR-61 — Compare authorized locations

**Ticket:** [QR-61](https://github.com/blackwhissh/qr-startup/issues/76) · Cycle 11  
**Depends on:** QR-32, QR-38, QR-53

## Assumptions

- QR-32, QR-38, and QR-53 are already on this stack, even though those pull requests are unmerged.
- A sign-in can compare only locations it has a membership for.
- Opens and actions come from the existing placement report for the last 28 days.
- Paid invoice totals stay in separate currency buckets. They are not added across currencies.
- A manager with one location cannot request another location's totals.

## Behavior

- `/manage/locations` lists the signed-in account's locations and links to each one.
- `GET /api/locations/compare` returns those locations only. A foreign `slug` returns 403.
