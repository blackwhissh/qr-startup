# QR-77 — Test Profit Leak Detector

**Ticket:** [QR-77](https://github.com/blackwhissh/qr-startup/issues/92) · Cycle 14 Optional  
**Depends on:** QR-75, QR-74

## Assumptions

- The overnight request to continue the remaining agent tickets is treated as selection of this optional work.
- A refund is an exception linked to its receipt.
- A discount is unexplained when the charge does not equal the published price minus that discount.
- A discount that matches the published price is left out.
- A missing published price suppresses the discount alert.
- A negative known margin is linked to the dish on the margins page. An unknown cost suppresses that alert.
- The page does not score staff.

## Behavior

- `/manage/leaks` lists each exception with a link to the receipt or the margin record.
