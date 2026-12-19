# QR-27 — Menu revision ledger

**Ticket:** [QR-27](https://github.com/blackwhissh/qr-startup/issues/42) · Cycle 04

Menu groups and dishes keep stable IDs in `page/brands/*.js`, the guest card, and the generated place page. Renaming or reordering does not mint a new ID.

Each successful save or restore appends a `brand_revisions` snapshot and a `brand_price_ledger` row per item (price, editor, time). Restoring an earlier save writes a **new** revision; it does not rewind `brand_documents.revision`.

Assumption: Cycle 03 privacy work (QR-26) is already on `master`. QR-25 owner go/stop is still unsigned; that does not block this menu ledger.
