# QR-83 — Check local search discoverability

**Ticket:** [QR-83](https://github.com/blackwhissh/qr-startup/issues/98) · Cycle 15 Optional  
**Depends on:** QR-51

## Assumptions

- QR-51 was skipped because it is Manual. This ticket still proceeds.
- The overnight request to continue the remaining agent tickets is treated as selection of this optional work.
- Linden stays `noindex`, so the live sitemap can stay empty while each place route is still checked.

## Behavior

- `node page/search-check.mjs` checks each generated place route for its localized canonical, robots flag, sitemap membership, and structured data URL.
- A fixture failure names the affected route, for example `/places/broken/`.
- The check fails if a page promises a ranking or an AI placement.
- The gateway still sends `/` to content, so `/sitemap.xml` and `/places/` stay on the public edge.
