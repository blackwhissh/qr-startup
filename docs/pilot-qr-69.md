# QR-69 — Trial opening and closing checklists

**Ticket:** [QR-69](https://github.com/blackwhissh/qr-startup/issues/84) · Cycle 13 Optional  
**Depends on:** QR-51

## Assumptions

- QR-51 was skipped because it is Manual. This ticket still proceeds.
- The overnight request to build all cycles is treated as selection of this optional work. No separate demand study was recorded.
- A local shift is opening before 15:00 in the location timezone, and closing from 15:00. An unknown timezone uses Europe/Berlin.
- Each shift starts with a fixed list: opening is unlock, fridge, and cups; closing is lock, tables, and till.
- Staff may open and complete the checklist for their own location, using the same access as handover notes.
- An unfinished task from the previous shift is copied onto the next checklist once. The copy does not carry again.

## Behavior

- `/manage/checklist` creates the current local shift list if it does not exist.
- Opening the page again keeps the same tasks.
