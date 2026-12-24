# QR-89 — Local discovery demonstration

**Ticket:** [QR-89](https://github.com/blackwhissh/qr-startup/issues/104) · Cycle 16 Optional · Research only

## Assumptions

- The ticket asks for merchant demand and a privacy review before a network. This page is a demonstration.
- A venue appears on `/discover` only after that location opts in.
- The listing shows a public name and a link to the public place page.
- No shared visitor id, analytics row, or private desk field is stored for discovery.
- Pooled tracking is rejected. Each location keeps its own records.

## Behavior

- `/manage/network` stores a labeled sample listing in the desk database on first open. The owner can opt out.
- Opting out removes the venue from `/discover`.
- A venue that never opted in stays absent.
