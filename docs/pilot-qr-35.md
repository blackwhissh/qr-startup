# QR-35 placement codes

Each printed code gets an opaque id bound to one location, campaign, and placement name. `/q/{id}` opens that placement. Pause stops the code. A code from another business cannot be changed through this location.

## Assumptions

- One legacy location keeps the company slug as its location slug. QR-32 already mapped owners that way.
- A table code opens `entry=menu`. A bill code opens `entry=review`.
- Destination is always the same-origin guest path for that location. Operators do not type an external URL.
- Legacy links `/?brand={slug}&entry=menu` and `entry=review` stay valid. They are not rewritten to a placement id.
- Guest scans may send the placement id with the event. Historical attribution reports stay with QR-36.
- Staff can view the placement list. Creating or pausing a code needs edit access.

## Checks

- Two table codes and one bill code resolve to their own destinations.
- Pausing one table leaves the other table and the bill open.
- A pause request for another business slug is rejected and the original code still opens.
- An unknown id returns not found. A legacy guest link still opens the card.
