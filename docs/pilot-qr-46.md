# QR-46 request commitments

Each inbox request gets a three-minute deadline. Overdue unresolved work is escalated once. Resolve marks the request done and stops further notice retries.

The guest receipt is `/manage/receipt?token=…`. A different token does not show that request.

## Assumptions

- The three-minute deadline matches the later staffed-response check in QR-47. The clock starts at the request time when analytics sends it, otherwise when the inbox first stores the request.
- The guest card does not yet print the receipt link, because this ticket’s scope is the desk. The inbox shows the receipt link so the venue can hand it over.
- The receipt token is stored so that link can be shown again. Only the matching token opens the status.
- Desk schema version 7 is also named in the restore script and README so a restore still matches the app.
