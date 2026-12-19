# Billing history (QR-55)

`/manage/billing` shows invoices for the signed-in organization.

## What is shown

- Invoice id, subtotal, tax name, tax amount, total, and payment status.
- A failed renewal is stored as Failed. A paid checkout or renewal is stored as Paid.
- Totals are the amounts from the sandbox event. The page does not recalculate them.

## Assumptions

- QR-52 was skipped, so invoice amounts come from local sandbox events rather than an external provider.
- Only an owner or admin can open billing. Staff are denied. Another organization is denied.
- Amounts are stored in minor units and shown with the event currency.
