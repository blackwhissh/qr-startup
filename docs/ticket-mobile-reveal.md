# Draft ticket — Mobile main-page reveal animations too short

**Proposed Relay ID:** QR-92  
**Mode:** Agent · **Priority:** Medium  
**Cycle:** unscheduled (UX polish; not blocking Cycle 02 durable publishing)  
**Status:** Draft for Relay — create on the board so it syncs to GitHub. This repo cannot open Relay tickets from the agent.

## Problem

On the operator marketing main page (`/business/`, DE and EN), section boxes use scroll-triggered `.reveal` → `.is-in` animations. On a phone, scrolling down makes those reveals feel **too short / snappy** — the motion finishes before it reads as intentional presence.

## Likely cause (for implementer)

| File | Detail |
| --- | --- |
| `page/css/business.css` | `.is-in { animation: rise .45s ease-out; }` — **450ms** total |
| `page/js/business.js` | `IntersectionObserver` with `rootMargin: "0px 0px -8% 0px"` and `threshold: 0.12` — can fire late on small viewports so the short duration feels clipped |
| `page/business/index.html`, `page/business/en/index.html` | Many `.reveal` blocks (features, offers, FAQ, CTA) |

Demo tour CSS (`page/business/demo/demo.css` ~0.42s) is separate; keep that out of scope unless the same complaint applies.

## Acceptance criteria

- On a phone-width viewport (≈390px) with motion allowed, scrolling `/business/` (and `/business/en/`) shows section reveals that last long enough to read as a clear enter (target **≥ ~700–900ms**, or equivalent eased travel — tune by feel).
- Prefer longer duration / softer easing over larger travel; do not introduce sticky overlays or layout jump.
- `prefers-reduced-motion: reduce` still skips animation and shows content immediately (existing behavior).
- Desktop remain polished; no need for a separate mobile-only effect unless one duration cannot work for both.
- No change to product copy or section structure.

## Suggested approach

1. Lengthen `rise` (and optionally ease-out / slightly more `translateY`) in `business.css`.
2. Revisit observer `rootMargin` / `threshold` so mobile triggers slightly earlier if reveals still feel clipped mid-scroll.
3. Smoke-check DE + EN business pages on a real or emulated phone; confirm reduced-motion path.

## Out of scope

- Guest place pages / desk UI motion
- Caching or publication-store work (QR-16+)
- Rewriting the marketing page layout

## Evidence

- Owner report (2026-12-18, Europe/Berlin): scrolling the main page on mobile, box animations are very short.
