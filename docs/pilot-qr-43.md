# QR-43 — Dish passport

**Ticket:** [QR-43](https://github.com/blackwhissh/qr-startup/issues/58) · Cycle 07  
**Depends on:** QR-28 and QR-40.

## Rules

- An English name stays in the stored document until the owner marks it approved. The published guest brand and both public routes omit an unapproved translation.
- Allergen states are `contains`, `absent`, and `unknown`. Unknown or missing information says not confirmed. It never says the dish is safe or free from that allergen.
- Confirmed absence says confirmed absent.
- `/manage/passport` lets an owner save the English name, the approval, and the gluten state.

Existing Linden English copy in `locales.en` stays public. That copy was already published. New passport translations use the approval flag.

Analytics is in the named scope and is unchanged, because the passport is menu data.

## Checks

```bash
mvn -pl services/content -Dtest=DishPassportPublishTest test
```
