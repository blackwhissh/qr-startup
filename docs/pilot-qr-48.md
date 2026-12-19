# QR-48 shift notes

`/manage/handover` lets a person at the location save a short note with a category and who is responsible. An open request from the same location can be linked.

Each save writes an audit row. Another location cannot open these notes.

## Assumptions

- QR-31 was an owner-led pilot install and was skipped. This ticket still records notes for the signed-in location.
- Staff can save a handover note. Menu editing stays closed to staff.
- Categories are service, stock, equipment, and other.
- A note is at most 280 characters so the entry stays short.
- Desk schema version 8 is also named in the restore script and README so a restore still matches the app.
