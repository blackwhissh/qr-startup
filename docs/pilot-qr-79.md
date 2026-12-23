# QR-79 — Test Restaurant Memory

**Ticket:** [QR-79](https://github.com/blackwhissh/qr-startup/issues/94) · Cycle 15 Optional  
**Depends on:** QR-51

## Assumptions

- QR-51 was skipped because it is Manual. This ticket still proceeds.
- The overnight request to continue the remaining agent tickets is treated as selection of this optional work.
- Favorites stay off until the guest chooses to save dishes on this device.
- Saved dish ids stay in `localStorage` under `qr-favorites` for 14 days.
- Clearing removes that key. No new visitor id is created for favorites.
- Declining leaves the menu usable.

## Behavior

- The guest card offers Save dishes, Save, and Clear saved dishes.
