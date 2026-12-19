# QR-28 — Phone-friendly price edits

**Ticket:** [QR-28](https://github.com/blackwhissh/qr-startup/issues/43) · Cycle 04

Owners can open `/manage/prices`, change one amount, check the live preview, save a draft, or publish. The full editor still edits categories and dishes, with the same draft and publish actions. Drafts live in `brand_drafts` and do not rebuild the guest card or place page. A draft keeps the published revision, so a restart does not treat unpublished work as a new live save.

Invalid amounts fail on the desk server. The short price form is meant for a one-price change in well under 30 seconds on a phone.

Assumption: content schema **v5** stores drafts even though the ticket scope names the desk. Without that store, a restart would lose unpublished work or publish SQL as if it were live.
