# Plan limits (QR-53)

The desk keeps plan limits on the server. The desk pages do not contain prices.

## What is enforced

- A new business starts on a trial.
- After the trial ends, that owner's changes are refused. A plan change is still allowed.
- Adding a location is refused when the plan has no room.
- A downgrade is refused when the organization already has more locations than the new plan allows.
- Changing the location limit in desk configuration changes the server check. No desk page has to change.

## Assumptions

- QR-31 and QR-52 were skipped. There is no billing provider and no published price list.
- Organizations that already existed when this schema arrived stay on the pilot plan, so the current demo keeps working.
- A new location copies the memberships of the location that requested it. It does not publish a public page.
- Staff and managers cannot change the plan or add a location.
- The operator account can still act after a trial ends.

## Limits

Defaults are trial 1 location and 14 days, starter 1 location, pro 5 locations, and pilot 20 locations. Override them with `KARTE_PLAN_*` settings.
