# QR-88 — Single-venue surplus offer demonstration

**Ticket:** [QR-88](https://github.com/blackwhissh/qr-startup/issues/103) · Cycle 16 Optional · Research only

## Assumptions

- The ticket asks for a real single-venue trial before any marketplace. This page is a demonstration.
- The sample offer belongs to one location. Other locations do not see it.
- The guest page stays hidden until the owner records a food-safety review.
- Margin is an estimate from the sample price and cost. It is not paid revenue.
- A cancelled claim stays in the cancellation count.

## Behavior

- `/manage/offer` stores the sample in the desk database on first open, then records the safety review or cancels the offer.
- `/offer/{slug}` shows the offer only while it is reviewed and not cancelled.
- The page does not list offers from other venues.
