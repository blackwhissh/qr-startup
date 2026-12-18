# QR-9 — First pilot city decision

**Ticket:** [QR-9](https://github.com/blackwhissh/qr-startup/issues/24) · Cycle 01 Safe release and pilot discovery  
**Status:** Decision recorded (Manual). Mark **Review** on the Relay board after owner confirms.  
**Recorded:** 2026-12-18 (Europe/Berlin)

## Decision

| Field | Value |
| --- | --- |
| **City** | **Gori** (Georgia). Working selection among Siegen / Tbilisi / Gori; revisit only if recruitment fails the stop condition below. |
| **Segment** | Cafés with **1–3 locations** |
| **Recruitment channels** | Online advertisements, walk-ins, owner intros |
| **Languages (product policy)** | Detect visitor region: **Georgia → Georgian (ka)**, **Germany → German (de)**, **otherwise English (en)**. Pilot operations and owner conversations prioritize Georgian; English is the fallback where ka copy is missing until localization ships. |
| **Stop condition** | Stop recruiting after **3 cafés**, **or** if fewer than **2 owners** complete a **price edit + print** within **2 weeks** of first outreach. |

## Go / stop

- **Go** on Gori with the channels and stop condition above.
- **Stop / revisit city** if the stop condition trips (insufficient owner completion) or access/provider constraints block a usable pilot.

## Out of scope for this Manual ticket

Shipping Georgian UI strings and geo/region-based default locale is **engineering follow-up** (market settings / localization tickets such as QR-40 / B7). This record fixes the pilot policy only; do not treat ka or geo-default as already implemented in production.

## Evidence notes

- Owner chose Gori to begin while still open to switching if recruitment fails.
- No credentials or personal data recorded here.

## Next Manual ticket

[QR-10 interview kit](pilot-qr-10.md) — recruit via the channels above and stop if fewer than five paid-pilot commitments.
