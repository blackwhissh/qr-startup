# Onboarding progress (QR-57)

`/manage/signup` starts a verified account. After sign-in, `/manage/onboarding` saves business type, profile, menu, hours, and trial.

## Acceptance

- An interrupted flow resumes for the same signed-in account.
- Another account cannot open that progress.
- A repeated trial submit uses the same request key and keeps one organization.

## Assumptions

- Verification uses the existing test mail adapter. No external mail provider is required.
- Signup responses do not say whether an address already has an account.
- Menu and hours steps save private notes. They do not publish the guest menu.
- The trial step creates the organization and starts the trial from QR-53.
- The reserved Linden slug `cafe` stays blocked.
- Business type uses the existing catalog kinds: cafe, restaurant, bar, barbershop, and other.
