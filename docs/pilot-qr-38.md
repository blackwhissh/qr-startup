# QR-38 placement activity comparison

`/manage/placements/report` compares opens, actions, and the action rate for one location. Filters are location, campaign, placement, and period.

## Definitions

- **Opens** are page scans.
- **Actions** are clicks. An action is not a purchase and not a posted review.
- **Action rate** is actions divided by opens. Zero opens yields no rate.

## Assumptions

- The ticket scope names the desk. The comparison still reads stored placement snapshots from analytics, because the desk cannot reconcile raw events without that query. `GET /api/analytics/placements` returns the counts.
- A reassigned code keeps separate rows per stored revision, so earlier activity stays on the label and campaign from scan time.
- Unknown codes stay labeled Unknown. Older brand links stay labeled as a legacy table card or legacy receipt.
- Staff can open the comparison for their location. Creating, pausing, and printing codes still needs edit access.
- The placement filter accepts a code id, `unknown`, or `legacy`.

## Checks

- A controlled dataset matches the raw event count.
- A placement with clicks and zero opens shows no rate.
- The page does not label a click as a purchase or a posted review.
- Staff cannot open another location's comparison, and staff still cannot open the edit page.
