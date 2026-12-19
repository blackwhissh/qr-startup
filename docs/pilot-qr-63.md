# QR-63 — Connect authorized Google locations

**Ticket:** [QR-63](https://github.com/blackwhissh/qr-startup/issues/78) · Cycle 12  
**Depends on:** QR-62, QR-21

## Assumptions

- QR-62 is Manual and was skipped. Google approval and a consenting business are not available.
- Local runs use a mock refresh. `KARTE_GOOGLE_MOCK` defaults to true.
- QR-21 is already on this stack. Only an owner, admin, or the operator can save or revoke a connection.
- Tokens are encrypted with `KARTE_GOOGLE_KEY`. The desk never returns them after save.

## Behavior

- `/manage/google` saves a location connection.
- An expired access token refreshes once through the mock.
- Revoke marks the connection revoked and sync returns disconnected.
- Status and exports do not include the refresh or access token.
