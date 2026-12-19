# QR-74 — Estimate recipe margins

**Ticket:** [QR-74](https://github.com/blackwhissh/qr-startup/issues/89) · Cycle 14 Optional  
**Depends on:** QR-73, QR-27

## Assumptions

- The overnight request to build all cycles is treated as selection of this optional work. No separate demand study was recorded.
- A recipe line is saved as a draft. Only an approved recipe is used for a margin.
- Ingredient cost comes from the latest confirmed supplier line with the same ingredient name.
- The menu price is the published price for that dish. An unpublished draft price is not used.
- Grams convert to kilograms, and millilitres convert to litres. A unit that does not match the supplier base hides the margin.
- If any ingredient has no confirmed cost, the margin is hidden and the page says the cost is unknown.
- Each shown margin is labeled Estimate and dated with the approval date.

## Behavior

- `/manage/margins` saves recipe lines, approves them, and shows the estimate beside the published price.
