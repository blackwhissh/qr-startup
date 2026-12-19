# QR-65 — Show Reputation Radar

**Ticket:** [QR-65](https://github.com/blackwhissh/qr-startup/issues/80) · Cycle 12  
**Depends on:** QR-64

## Assumptions

- QR-64 is already on this stack.
- An alert is stored once per location and provider review id.
- A sample with fewer than five reviews is labeled limited.
- Reply drafts stay on the desk. They are not published to the guest card or the public page.
- The guest card keeps the same public review link for every rating.

## Behavior

- `/manage/reputation` lists new-review alerts and sourced review counts.
- Saving a draft does not change the public review option.
