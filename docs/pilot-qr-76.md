# QR-76 — Detect menu and bill discrepancies

**Ticket:** [QR-76](https://github.com/blackwhissh/qr-startup/issues/91) · Cycle 14 Optional  
**Depends on:** QR-75, QR-27

## Assumptions

- The overnight request to continue the remaining agent tickets is treated as selection of this optional work.
- Comparison uses mapped sale receipts from the POS sandbox and the published menu price. A private price draft is not used.
- The sandbox amount is the charged line total. Tax is not stored separately.
- A sale whose recorded discount brings the charge to the published total is an authorized discount and is not flagged.
- A missing published price is left unflagged. The page does not accuse staff and does not change a price.

## Behavior

- `/manage/discrepancies` lists known price mismatches with the receipt, the charged amount, and the published amount.
