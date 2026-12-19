# QR-34 — Email verification and account recovery

**Ticket:** [QR-34](https://github.com/blackwhissh/qr-startup/issues/49) · Cycle 05

`/manage/recover` returns the same sentence whether or not the address can sign in. The test mail adapter keeps the message in memory. Reset and verify tokens are stored as hashes, expire after one hour, and fail after use.

A successful reset sets the new password and bumps `session_version`, so an open session stops working. An unverified account gets the same sign-in error as a wrong password.

Assumptions: accounts that already existed, and owners created by the operator, stay verified so current sign-in keeps working. The invite link already proves a new staff address. No external mail provider is configured in this ticket.
