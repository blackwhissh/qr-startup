# QR-66 — Report menu engagement weekly

**Ticket:** [QR-66](https://github.com/blackwhissh/qr-startup/issues/81) · Cycle 12  
**Depends on:** QR-38, QR-27

## Assumptions

- QR-38 and QR-27 are already on this stack.
- The week is the seven local days ending today in the company timezone.
- An item open is a click whose target is `item:` plus a stable item id. Analytics accepts that target. The current guest card does not send item opens, so a live guest visit does not add item rows until the card records them.
- A qualified action is a click event.
- A registered code with no scan or click in the week is marked `inspect`. The report never calls a quiet code broken.
- A paused code is marked `paused`.

## Behavior

- `/manage/weekly` shows the report for the signed-in location.
- PDF and spreadsheet exports use the same counts.
