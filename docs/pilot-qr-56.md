# Commercial metrics (QR-56)

`/manage/metrics` is for the operator.

## Definitions

- Paying accounts are organizations with at least one paid invoice, excluding demo businesses.
- Revenue is the sum of paid invoice totals, grouped by currency.
- MRR uses the paid invoice total for a monthly invoice and the total divided by 12 for an annual invoice.
- ARR is MRR times 12.
- A renewal is counted once because a repeated event id does not create a second invoice.
- Acquisition cost is unknown unless the operator supplies `cost`.
- Demo businesses are `cafe` and any slug that starts with `demo`.

## Assumptions

- QR-52 was skipped, so amounts come from local sandbox invoices.
- Usage analytics are not mixed into these figures.
- Failed invoices do not count as revenue.
