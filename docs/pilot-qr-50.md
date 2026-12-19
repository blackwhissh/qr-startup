# QR-50 daily operations

`/manage/radar` is the owner overview for one location. It lists overdue requests first, then other open requests, then open handover notes, then sold-out items. Each row links to the page that can resolve it.

Resolving the request, the note, or the sold-out item removes that alert. A location with none of these shows no alerts. The page does not show sales figures or employee rankings.

## Assumptions

- Overdue means the inbox already marked the request escalated.
- A sold-out item is an availability change. Restoring the item clears the alert.
- If the live menu cannot be read, sold-out alerts are omitted and the other alerts still show.
- Staff who can view the location can open the radar. The page does not rank people.
