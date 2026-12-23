# QR-40 — Market settings

**Ticket:** [QR-40](https://github.com/blackwhissh/qr-startup/issues/55) · Cycle 07  
**Depends on:** QR-27 (merged earlier) and QR-9.  
**Assumption:** QR-9 is Manual and was skipped overnight. This work follows the recorded Gori decision already in `docs/pilot-qr-9.md`: Georgia uses Georgian and GEL, Germany uses German and EUR, and an unknown market falls back without assuming euro. The owner has not reconfirmed that decision in this overnight run.

## What changed

Each public page reads a location market:

| Market | Language | Currency | Address | Timezone |
| --- | --- | --- | --- | --- |
| DE | de | EUR | street, postal code, city | Europe/Berlin |
| GE | ka | GEL | street, city | Asia/Tbilisi |
| unknown | stored language or English | none | the stored address line | stored zone, otherwise UTC |

Linden (`cafe`) is marked `DE`, so its menu offers stay in euro. Structured data omits `priceCurrency` when the market has no currency.

Fixtures live in `page/brands/fixtures/` and are not published as live places.

## Checks

```bash
node page/market-check.mjs
mvn -pl services/content -Dtest=MarketSettingsTest test
```

The daylight check uses 29 March 2026. Berlin is 01:30 at 00:30 UTC and 03:30 at 01:30 UTC. Tbilisi stays UTC+4, so 01:30 UTC is 05:30.

## Left for later

The guest card clock in `page/js/app.js` still uses Europe/Berlin. That file is outside this ticket's named scope. Public pages carry `data-timezone` from the location market.
