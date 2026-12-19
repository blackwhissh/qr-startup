# QR-33 — Invite and revoke staff

**Ticket:** [QR-33](https://github.com/blackwhissh/qr-startup/issues/48) · Cycle 05

`/manage/team` creates a single-use invitation link for admin, manager, or staff. Only the token hash is stored. The link expires after 48 hours. Accepting it sets a password and adds the membership. A second use, or a use after expiry, fails with the same message.

Removing a member deletes the membership and bumps `session_version`, so the open session stops working on the next request. Removing the last owner is rejected.

Each invite, acceptance, removal, and rejected last-owner removal is written to `audit_events`.

Assumptions: only an owner can invite or remove an owner or admin. Invitations are shown once on the team page; this ticket does not send email. That arrives with QR-34.
