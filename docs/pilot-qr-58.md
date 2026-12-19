# First publication (QR-58)

A fresh owner finishes `/manage/setup` without operator rights.

## Acceptance

- The owner can preview the saved page, publish, open the public page, and download QR cards.
- The first dashboard says there is no guest activity yet and does not show sample numbers.
- A failed publish keeps the form and can be retried.
- Contact and booking links must start with `https://`.

## Assumptions

- QR-57, QR-37, QR-29, and QR-42 are already on this stack, even though those pull requests are unmerged.
- Preview reads the saved profile and does not publish.
- Branding on this step is the saved name, description, address, and menu.
- QR download uses the existing printable cards and location print page.
- Currency on this setup form stays Euro, matching QR-29. Market currency from QR-40 remains on the published page when content already stores it.
