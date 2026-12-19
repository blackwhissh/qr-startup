# QR-32 — Location memberships

**Ticket:** [QR-32](https://github.com/blackwhissh/qr-startup/issues/47) · Cycle 05

Desk schema version 3 stores organizations, locations, and memberships. Each existing owner is mapped to one organization and one location with the same slug, and keeps owner access.

| Role | View analytics | Edit menu | Export | Billing | Other locations | Review sync |
| --- | --- | --- | --- | --- | --- | --- |
| owner | yes | yes | yes | yes | no | no |
| admin | yes | yes | yes | yes | no | no |
| manager | yes | yes | no | no | no | no |
| staff | yes | no | no | no | no | no |
| operator | yes | yes | yes | yes | yes | yes |

Billing has no product screen yet. `/manage/billing` and `/api/billing` still obey this matrix, so staff and managers are refused.

Assumptions: one legacy owner becomes one organization and one location. Support stays the operator account, outside membership roles. Review sync remains an operator action, matching the current desk.
