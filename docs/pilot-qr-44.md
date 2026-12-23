# QR-44 discreet help requests

A staffed table code can ask for the bill, ask for help, or report a private issue. A bill code and a legacy menu link without a placement id do not show those actions.

Repeated taps keep one open request for that table and kind. While the guest card says the venue is closed, the card offers a call or a return during opening hours, and the server stores no request.

The review card lets a guest choose any rating from 1 to 5. The Google review link stays the same for every rating.

## Assumptions

- QR-31 was skipped. A staffed table code is a registered, unpaused placement whose destination opens the menu.
- The open check uses the same Europe/Berlin clock as the guest card.
- `/manage/assist` lists open requests for the signed-in location. Staff can open that list. Assignment and acknowledgement stay with QR-45.
- The gateway proxies `POST /api/assist` to analytics, the same way guest events are proxied.

Analytics schema version 4 stores the requests.
