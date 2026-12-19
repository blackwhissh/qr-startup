# QR-49 carry open notes forward

An unresolved handover note stays on `/manage/handover` for the next shift. One tap acknowledges it. Resolving the note removes it from the open list.

## Assumptions

- A shift change is a new sign-in. There is no separate shift clock.
- The first acknowledgement is kept. A later tap does not replace it.
- Resolved notes stay visible under Closed notes and are not shown as open work.
- Staff can acknowledge and resolve notes for their own location.
- Desk schema version 9 is also named in the restore script and README so a restore still matches the app.
