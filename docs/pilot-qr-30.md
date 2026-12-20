# QR-30 — Responsive guest and management paths

**Ticket:** [QR-30](https://github.com/blackwhissh/qr-startup/issues/45) · Cycle 04

Checked guest card, place page, printable cards, price editor, full editor, first-publication setup, and analytics at 360, 390, 768, and 1440 px. After a short scroll, the guest primary actions are fully on screen and the tracking banner does not cover them. On a phone-height first view the table-card button can sit partly below the fold; that is page length, not a clipped control.

The optional tracking banner now sits in normal page flow after the guest card actions, so it does not cover the menu or review buttons and it does not push those buttons off the first screen. Analytics tabs wrap on a narrow screen instead of clipping a label. Demo reviews stay inside `/business/demo/` and are not posted as live reviews.

Assumption: a sticky banner that covers a primary action counts as an overlap, even when scrolling reveals the button. A control that continues below the fold of a scrolling page is reachable, as long as the button itself is not cut or covered.
