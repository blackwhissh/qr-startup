# QR-29 — Assisted first publication

**Ticket:** [QR-29](https://github.com/blackwhissh/qr-startup/issues/44) · Cycle 04

After the operator creates a business, `/manage/setup` walks through business type, contacts, hours, currency, the menu, and a printable test scan. **Publish first menu** writes the public page. No brand file is edited by hand.

Contact and menu links must start with `https://`. A new café or restaurant guest card uses the dining layout. Publish writes `brands/{slug}.js` under the publish directory so the guest card and printable cards can load without a release-tree file. Linden seed files and `page/places/cafe/` stay unchanged.

Assumption: this pilot uses Euro only. The setup form shows EUR and does not add a separate currency column.
