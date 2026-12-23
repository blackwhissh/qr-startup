# QR-81 — Extend Dish Passport provenance

**Ticket:** [QR-81](https://github.com/blackwhissh/qr-startup/issues/96) · Cycle 15 Optional  
**Depends on:** QR-43, QR-51

## Assumptions

- QR-51 was skipped because it is Manual. This ticket still proceeds.
- The overnight request to continue the remaining agent tickets is treated as selection of this optional work.
- An origin claim is public only when the owner approved it and the expiry date is today or later.
- An unapproved or expired claim is removed from the published guest brand and the public page.
- Existing allergen warnings stay on the dish.

## Behavior

- A current approved supplier and place appear beside the allergen line, with the expiry date.
