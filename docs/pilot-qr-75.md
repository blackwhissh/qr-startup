# QR-75 — Trial a read-only POS connector

**Ticket:** [QR-75](https://github.com/blackwhissh/qr-startup/issues/90) · Cycle 14 Optional  
**Depends on:** QR-51

## Assumptions

- QR-51 was skipped because it is Manual. This ticket still proceeds.
- The overnight request to continue the remaining agent tickets is treated as selection of this optional work. No separate demand study was recorded.
- No live till is contacted. The owner pastes a sandbox sample on `/manage/pos`.
- Each line is `receipt,time,item,quantity,amount,kind,discount,refund`.
- Kind is `sale`, `refund`, or `discount`. A line that cannot be mapped stays visible as unsupported.
- A replay of the same receipt id, or of the same unsupported raw line, stores that row once.
- The connector is read-only. It does not change menu prices or guest pages.
- An owner, admin, manager, or the operator can import. Staff cannot open this page.

## Behavior

- Mapped receipts show item, time, amount, discount, and refund.
- Unsupported rows stay on the page for review.
