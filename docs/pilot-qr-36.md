# QR-36 historical attribution

A guest event stores the placement snapshot from the moment it arrives: label, campaign, destination, and revision. Reassigning the printed code later changes the live destination. Earlier events keep the snapshot they already stored.

## Assumptions

- Reassignment keeps the same opaque code and raises its revision by one. The operator can change the card kind, campaign, and placement name.
- Analytics reads the current placement from the content service when the event arrives. If that lookup fails, or the code belongs to another business, the event is stored as unknown.
- A legacy scan with no placement id is stored as legacy. It is not guessed into a table or bill.
- A client may resend the same request id. The second copy is accepted and not counted again.
- The request id is a random id for that post. It is not derived from the visitor, device, or address.
- Placement comparison reports stay with QR-38.

## Checks

- After a reassignment, the earlier event still has the original label, destination, and revision.
- Posting the same request id twice leaves one event.
- An unknown placement id is stored with state unknown.
