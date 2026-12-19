# QR-73 — Validate supplier price comparison

**Ticket:** [QR-73](https://github.com/blackwhissh/qr-startup/issues/88) · Cycle 14 Optional  
**Depends on:** QR-51

## Assumptions

- QR-51 was skipped because it is Manual. This ticket still proceeds.
- The overnight request to build all cycles is treated as selection of this optional work. No separate demand study was recorded.
- A reviewed sample is pasted on `/manage/suppliers`. Each line is `item,quantity,unit,amount,source`.
- Equivalent units are kilograms with grams, and litres with millilitres. Comparison uses price per kilogram or per litre.
- A line with a missing or unknown unit stays pending and is left out of the comparison until someone confirms a known unit.
- A second import of the same location, source, and line text has no effect.
- An owner, admin, manager, or the operator can import and confirm. Staff cannot open this page.

## Behavior

- Confirmed lines show the normalized unit price and the source.
- Pending lines ask for a unit before they join the comparison.
