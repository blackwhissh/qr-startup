# QR-70 — Pilot Equipment Guardian

**Ticket:** [QR-70](https://github.com/blackwhissh/qr-startup/issues/85) · Cycle 13 Optional  
**Depends on:** QR-51, QR-35

## Assumptions

- QR-51 was skipped because it is Manual. This ticket still proceeds.
- The overnight request to build all cycles is treated as selection of this optional work. No separate demand study was recorded.
- A public scan of `/equipment/{token}` shows a sign-in page and no equipment name, fault, or history.
- A signed-in staff member for that location is sent to the equipment page for the scanned label.
- A second report for a label that already has an open incident returns that same incident.
- The due date shown is the date entered on the report.
- Staff may create a label, report a fault, and resolve it for their own location.

## Behavior

- `/manage/equipment` lists labels, open incidents, and resolved history.
- The public scan route stays outside the signed-in desk pages.
