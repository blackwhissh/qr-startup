# QR-78 — Measure waste reduction

**Ticket:** [QR-78](https://github.com/blackwhissh/qr-startup/issues/93) · Cycle 14 Optional  
**Depends on:** QR-74

## Assumptions

- The overnight request to continue the remaining agent tickets is treated as selection of this optional work.
- Staff log surplus, disposal, and recovery on `/manage/waste`.
- Grams compare with kilograms, and millilitres compare with litres.
- Disposal and recovery together cannot exceed the logged surplus for that ingredient.
- Estimated savings use the latest confirmed supplier cost for the recovered quantity.
- Savings are labeled as an estimate and are not added to paid revenue.
- A missing cost leaves the savings blank.

## Behavior

- A recovery larger than the remaining surplus is rejected.
