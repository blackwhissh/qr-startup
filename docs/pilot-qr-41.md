# QR-41 — Service menus

**Ticket:** [QR-41](https://github.com/blackwhissh/qr-startup/issues/56) · Cycle 07  
**Depends on:** QR-40 and QR-39.

## Rules

Windows are half-open: the end minute belongs to the next menu. An overnight window runs from its start through midnight until its end. When two windows overlap, the later start wins. A special replaces the service menu only while its local start is reached and its end is still ahead. An expired special is ignored. Seasonal groups are added on every date from the start date through the end date. If no service window matches, the stored all-day menu is shown.

Selection uses the location timezone. The fixture `service-menu` uses Europe/Berlin.

## Both surfaces

The guest card and the public page call the same resolver in `page/js/menu-schedule.js`. `page/js/app.js`, `page/js/place.js`, and `page/index.html` sit outside the named scope. They are changed because the acceptance asks both surfaces to select the same menu. Content has the same rules in `ServiceMenu` for the fixture checks.

Add `&at=2026-12-19T12:30` on the fixture links to preview a local time.

## Checks

```bash
node page/menu-schedule-check.mjs
mvn -pl services/content -Dtest=ServiceMenuTest test
```
