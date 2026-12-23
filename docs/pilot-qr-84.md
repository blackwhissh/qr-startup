# QR-84 — Measure a scheduled promotion

**Ticket:** [QR-84](https://github.com/blackwhissh/qr-startup/issues/99) · Cycle 15 Optional  
**Depends on:** QR-36, QR-51

## Assumptions

- QR-51 was skipped because it is Manual. This ticket still proceeds.
- The overnight request to continue the remaining agent tickets is treated as selection of this optional work.
- One location has at most one campaign.
- The fallback is a same-origin path. The default is the standard guest card.

## Behavior

- `/manage/promotion` saves the title, offer, end time, fallback path, and campaign name.
- `/promo/{slug}` shows the offer while the campaign is active and records an action with the placement id.
- After the end time, `/promo/{slug}` redirects to the fallback, which restores the standard page.
- Staff verify a guest code once. The report shows actions and verified redemptions as separate counts.
