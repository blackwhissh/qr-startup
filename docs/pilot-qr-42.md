# QR-42 — Safe photos

**Ticket:** [QR-42](https://github.com/blackwhissh/qr-startup/issues/57) · Cycle 07  
**Depends on:** QR-27 and QR-21.

## Rules

- The upload limit is 2 MB. A larger file is rejected.
- The real bytes must be JPEG or PNG. SVG, HTML, and script are active files and are rejected even when the name ends in `.jpg`.
- The declared type and the filename extension must match the real bytes.
- The photo is decoded and rewritten as JPEG, then stored under `PUBLISH_DIR/images/{slug}/`. That directory is outside the release tree, so a redeploy keeps the photo.
- Alternative text is required and stored beside the photo.
- `GET /media/{slug}/{id}` serves the photo only for the business that owns it. Another slug gets 404.

`POST /internal/images/{slug}` needs the internal token. There is no desk upload screen in this ticket. The named scope is content, brands, and the public-page builder. The builder now allows a `/media/{slug}/{id}` path and keeps the alternative text on the page.

## Checks

```bash
mvn -pl services/content -Dtest=ImageStoreTest test
```
