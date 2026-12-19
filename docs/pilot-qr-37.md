# QR-37 printable placement cards

The desk builds table and bill cards from the placement registry. Each download is an SVG or a PNG. The QR has a quiet zone of 4 modules, and the card also prints the `/q/{id}` link in text.

## Assumptions

- The printed link uses `KARTE_PUBLIC_ORIGIN` when it is set. Otherwise it uses the host of the desk request. Behind the gateway that is the same host guests scan. A direct desk port prints that port, so a local jar run should set the origin to the host that serves `/q/{id}`.
- Printing needs edit access. Staff can view analytics and cannot download another location's cards.
- A print request may name placement ids. Any id that is not in the signed-in location's registry is rejected. The sheet never includes another business's cards.
- Paused codes can still be downloaded. Scanning a paused code still shows the paused page from QR-35.

## Checks

- The table PNG and the bill SVG decode to `http://localhost/q/{id}` for those placements.
- Asking for another location's id on this location returns not found.
- Asking to print another location's slug returns 403.
- The print sheet lists only this location's links.
