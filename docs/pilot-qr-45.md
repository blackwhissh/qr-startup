# QR-45 staff inbox

`/manage/assist` is the inbox for the signed-in location. Staff can claim a request and acknowledge it. A notice that did not go out can be retried.

## Assumptions

- Requests still arrive from analytics. The desk stores the inbox row, the assignee, and the acknowledgement.
- A simulated outage is the inbox query `outage=1`. The saved rows stay, and the next successful load does not add the same request again.
- There is no separate push channel. The notice is the inbox state `pending`, `failed`, or `delivered`.
- Desk schema version 6 stores the inbox. The restore script and README name that version so a restore still matches the app.

Other locations cannot open this inbox.
