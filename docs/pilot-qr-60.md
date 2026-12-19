# QR-60 — Localize the onboarding journey

**Ticket:** [QR-60](https://github.com/blackwhissh/qr-startup/issues/75) · Cycle 11  
**Depends on:** QR-40, QR-58

## Assumptions

- QR-40 and QR-58 are already on this stack, even though those pull requests are unmerged.
- The shared catalog is `page/i18n/messages.json`. The desk copy must match it.
- Onboarding language is `?lang=de`, `?lang=en`, or `?lang=ka`. A missing or unknown value uses English.
- Invoice amounts use the company locale. German and Georgian use a comma and a trailing currency sign. English uses a leading sign.
- Owner menu item names stay as published unless an approved translation already exists. Linden already publishes English dish names, and this ticket leaves those names as they were. Language switching changes chrome such as “Sold out”, not a newly translated dish name.

## Checks

```bash
node page/locale-check.mjs
mvn -pl services/desk -Dtest=LocaleCatalogTest test
```
