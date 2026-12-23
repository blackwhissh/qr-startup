# QR-39 sold out during service

`/manage/availability` marks one menu item sold out or available. The change publishes immediately to the guest card and the public page.

## Assumptions

- Staff can use this switch. They still cannot open the full menu editor, export, or billing.
- The switch writes the published menu only. An unpublished price draft stays private. Publishing that draft later keeps the current sold-out flags.
- Public place pages and guest brand files send `Cache-Control: no-cache`, so a browser revalidates after publish.
- A missing `available` flag means the item is available.
- Analytics is in the ticket scope and is unchanged. Sold out is a menu publish, not an event.

## Checks

- Marking Granola sold out shows Ausverkauft on the Linden public page and sets the guest brand file.
- A second location's document and page stay unchanged.
- A draft saved before the switch is still a draft, and publishing it keeps the item sold out.
- Staff can mark their own item and receive 403 for another location.
