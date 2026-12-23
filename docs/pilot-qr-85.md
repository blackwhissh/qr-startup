# QR-85 — Approve review replies explicitly

**Ticket:** [QR-85](https://github.com/blackwhissh/qr-startup/issues/100) · Cycle 15 Optional  
**Depends on:** QR-65, QR-67

## Assumptions

- QR-67 is Manual and stays unsigned. This ticket uses a mocked provider only.
- The overnight request to continue the remaining agent tickets is treated as selection of this optional work.
- The provider write is `MockReviewReplyWriter`. No live review network is called.
- Owner and admin may approve and send. Staff and managers cannot post.

## Behavior

- Saving a changed draft clears the approval.
- Send writes only when the current draft equals the approved text.
- A second send of the same approved draft does not write again.
