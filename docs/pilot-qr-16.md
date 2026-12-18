# QR-16 — Publication store decision

**Ticket:** [QR-16](https://github.com/blackwhissh/qr-startup/issues/31) · Cycle 02 Durable publishing and recovery  
**Status:** Decision recorded (Manual). Mark **Review** on the Relay board after owner confirms.  
**Recorded:** 2026-12-18 (Europe/Berlin)

## Decision

| Field | Value |
| --- | --- |
| **Approved design** | **PostgreSQL is the system of record** for company profile, menu, and related publishable content (content service DB). Generated static guest/place pages are **derived** from SQL, not the source of truth. |
| **Rejected for now** | Writable release-tree / rsync-resident customer files as the durable store (F1 risk). Separate file volume outside rsync remains a possible staging aid, not the primary store. |
| **Later** | Add **caching** (HTTP/CDN or app-level) after SQL-backed publish is correct — not part of this decision’s first cut. |
| **Data owner** | **Content** service owns schema and writes; desk mutates only via authenticated content APIs; CD may not delete customer SQL. |
| **Migration plan (tested before cutover)** | 1) Additive content schema for brand/menu fields. 2) Import existing `page/brands/*.js` (and generated places) into SQL for each tenant in a disposable stack. 3) Dual-read or generate-from-SQL in staging; compare hashes/routes. 4) Cut desk edits to SQL-only; keep generator as a pure render step. 5) Rollback = restore content DB + prior image; leave derived files regenerable. |

## Go / stop

- **Go** on SQL-first publication. QR-17+ implement recoverable revisions against this design.
- **Stop / revisit** only if a rehearsal cannot import Linden + one disposable tenant without data loss.

## Out of scope here

Implementing the schema/import (QR-17), company-create idempotency (QR-18), and backup restore (QR-19). Caching is deferred.

## Evidence notes

- Owner chose “PostgreSQL for everything, caching later” over file-volume-first staging.
- Aligns with Phase 1A option “Move profiles and menus into content SQL” (plan recommended file staging first; owner overrides toward SQL).
- No credentials recorded.
