# Karte · Phase 0 implementation backlog

[Technical audit and verification evidence](phase-0-audit.md)

## First decision · Phase 1A

**Deliver one durable menu price change.** A restaurant should be able to keep its printed table cards when prices change. The local editor works on writable storage. The production configuration prevents writes and the release process can delete files. A successful build cannot answer whether yesterday's menu survives today's release.

| Option | Benefit | Cost or risk |
|---|---|---|
| Make the release directory writable | Smallest configuration edit | Release sync can still replace customer files. Reject. |
| Separate customer storage and stage published versions | Retains the generator, editor, guest URLs and service boundaries | Requires explicit paths, consistent backups and single-writer coordination. Recommended first. |
| Move profiles and menus into content SQL now | Transactional editing and easier version queries | Requires translation, import, rendering and rollback work before the first safe edit. Revisit with menu versioning. |

Start with **K1, K2, S1, R1, S2** below, limited to an existing owner and business on a disposable production-like stack. Capture the old page, printed URL and data snapshot. Keep scripts and templates immutable. Import existing customer sources without overwriting them, render in staging and switch only after validation. Run a second release with deletion enabled in its release directory. Restore to a fresh stack and repeat the scan. Simulate a failed publish and a failed release. Roll back by selecting the prior verified image and publication together, retaining newer data for reconciliation. Stop on any unexpected content or access change. No new schema is necessary for this experiment.

**Exit test.** The same QR opens the changed price in both languages after restart, release and recovery. An unrelated owner cannot edit it. A failed render leaves the previous version accessible. Record timings and checksums. This is a staging milestone. Close the other Phase 1 blockers before using real restaurant data or advertising live results.

## Missing-feature matrix

Partial means a usable starting point exists. Absent means the audited snapshot lacks an end-to-end capability. Later items require evidence of demand.

| Module | Baseline | Gap and backlog references |
|---|---|---|
| 1 QR | Partial, entry-specific cards | Persistent IDs, assignments, history, lifecycle and assets · N1–N3 |
| 2 Analytics | Partial, dashboards and exports | Trustworthy measures, event attribution, filters, comparisons and menu engagement · R2–R4, C1–C2, N2 |
| 3 Reputation | Partial, read client and filters | Authorized access, reliable sync, approved replies and alerts · R2–R3, C3–C4 |
| 4 Locations | Absent, one company per owner | Memberships, scoped management and combined reports · N4–N5 |
| 5 Public presence | Partial, generated pages | Owner branding, media, booking and indexing controls · C5, S8 |
| 6 Menus | Partial, grouped editor | Stable item IDs, labels, availability, scheduling, preview and history · C6–C7 |
| 7 Subscriptions | Absent | Market validation, plan rules, checkout, renewals, tax and invoices · B1–B4 |
| 8 Onboarding | Partial, operator creation | Resumable owner setup through first publication · R5, B5–B6 |
| 9 Accounts | Partial, login and operator reset | Lifecycle, roles, invitations, audit and data rights · S4–S5, N4, B5 |
| 10 Languages | Partial, DE/EN guest surfaces | Shared resources, Georgian, localized outputs and owner approval · C8 |
| 11 Markets | Partial, company locale fields | Operational market settings and pilot validation · B1, B7 |
| 12 SEO/GEO | Partial, metadata and generator | Checks and evidence-based advice · C5, L1 |
| 13 AI | Absent | Authorized, evaluated suggestions · L2 |
| 14 Marketing | Absent | Scheduled promotions with measurable outcomes · L3 |
| 15 Ecosystem | Partial, Google client | Demand-led integrations with verified API rights · L4 |

## Sequence and sizing

Use IDs in the dependency column as prerequisites. A dash means no implementation prerequisite. P0 blocks its stated pilot or commercial milestone, P1 improves owner workflows, P2 waits for validated demand and completed P0 work. Estimates cover implementation, tests and documentation by one engineer. S = 1–2 days, M = 3–5, L = 6–10, XL = more than 10 and must be split before scheduling. External approvals and recruiting time are excluded. These estimates are planning assumptions.

1. **Production readiness.** Phase 1A above, then finish K3–K4, R2–R6 and S3–S7. Require a reproducible clean install, upgrade, recovery, isolation, privacy and source-integrity checks. Complete B1 market and provider feasibility early.
2. **QR and analytics.** N1–N3 and C1–C2. Prove two placements can be compared after an edit. Begin with one location per existing company.
3. **Guest and menu.** B7, S8 and C5–C8. Validate independent owner updates on a phone.
4. **Reputation.** C3–C4 only with provider access. Keep disconnected states honest while approval is pending.
5. **Organizations and commerce.** B5, N4–N5 and B2–B4. Specify entitlement boundaries before commercial commitments. Require server enforcement before selling.
6. **Self-service and markets.** B6 and B8. Prove one city's funnel before expanding. Start assisted onboarding and baseline measurement during the pilot where permitted.
7. **Later.** L1–L4 only after a measured customer need. Recheck acceptance at each phase boundary.

### Existing functionality to preserve

| ID and outcome | Priority | Size | Depends on | Acceptance test |
|---|---|---|---|---|
| K1 Guest and print contracts | P0 | M | — | Root and English serve business pages. Both existing entry URLs select the correct first action. DE/EN pages regenerate consistently. Decode a table and receipt print from the four- and nine-card layouts on two phones. |
| K2 Owner workflow | P0 | M | — | PostgreSQL integration test creates two businesses, signs in both owners, saves a valid price and rejects invalid input and cross-owner edits without changing either public page. |
| K3 Analytics and reports | P0 | M | — | On a controlled event set, dashboard, parsed PDF and workbook agree on opens and clicks for two time windows. An empty tenant returns zero. |
| K4 Demo and observation | P0 | M | — | Include local controllers, resource, gateway and tests in one reviewed change. Complete eight steps, skip ahead, replay and resend an event. Verify deduplication, separate full and skipped paths, operator-only logs and zero writes to guest metrics or Google. |

### Existing functionality to fix

| ID and outcome | Priority | Size | Depends on | Acceptance test |
|---|---|---|---|---|
| R1 Durable publishing · F1 | P0 | L | K1, K2, S1 | Run the Phase 1A exit test. Verify the release process cannot modify the customer volume and two concurrent saves cannot silently overwrite one another. |
| R2 Fixture isolation · F2 | P0 | M | S3, K3 | Fresh production mode and repeated startup produce zero sample visits or reviews. Missing credentials and empty sync never create rows. Reconcile legacy counts, quarantine uncertain data and prove rollback without losing verified events. |
| R3 Review truth · F3 | P0 | M | K3, R2 | With clicks at two placements and one verified location review, API, UI, PDF and XLSX show one location review and no estimated published counts by placement. Test zero clicks and rounding cases. |
| R4 Consistent activity windows | P0 | M | K3 | Apply scope and dates before row limits. An older matching event survives 200 newer unrelated events. Label independent live windows and verify local midnight and DST boundaries. |
| R5 Recoverable owner creation · F8 | P0 | L | R1, S3, S4 | Interrupt each downstream operation, retry twice and race duplicate slugs. End with one complete business or a recoverable pending record and zero removals of pre-existing resources. |
| R6 Release documentation and routing | P0 | S | K1, K4 | Define behavior for language-only links, reserved slugs and unknown places. Test each through nginx. Correct README test, route, storage and setup guidance and follow it from a clean checkout. |

### Features to complete

| ID and outcome | Priority | Size | Depends on | Acceptance test |
|---|---|---|---|---|
| C1 Placement dashboard | P0 | L | N2, R3, R4 | Filter two campaigns by date, location and placement. Verify totals against source events and show numerator, denominator and empty states for engagement, repeat activity and estimated browsers. |
| C2 Menu and reporting detail | P1 | L | C1, C6 | Capture category and item views separately from clicks. Daily, weekly, monthly and custom reports reconcile with exports. Compare equal periods and suppress unsupported conclusions. Benchmark a documented dataset and query budget. |
| C3 Authorized Google reads | P0 | XL | R2, S4, S5, provider eligibility | With approved accounts, connect two locations, paginate, refresh, revoke and reconnect. Repeated sync adds no duplicates. Encrypt tokens, redact logs and retain the last good data with a visible failure time. |
| C4 Owner review workflow | P1 | L | C3, provider write access | One alert per new review. Draft edits stay private until an authorized owner approves. Verify failed and successful reply states and report response times. All ratings have the same review path. |
| C5 Public profile controls | P1 | L | R1, S8 | Owner previews branding, photos, hours, contacts, map, social and booking links. Toggle indexing and verify canonical, hreflang, structured data and sitemap for two locales. |
| C6 Daily menu editing | P1 | L | R1, S3, S8 | Owner adds, reorders and removes categories and items with stable IDs, edits price, photo, allergens, dietary labels and availability. Preview stays private. Publish and restore a version without losing translations. |
| C7 Multiple timed menus | P1 | L | C6, B7 | Verify breakfast, dinner, seasonal and special-offer start/end boundaries in business time, including overlap and DST. Expired offers disappear. |
| C8 Shared localization | P1 | XL | B7, C6 | Exercise DE, EN and KA on guest, desk, emails, reports and available invoices. Verify locale URLs, metadata, fallback, dates, currency, numbers and Georgian text. Reordering items retains owner-approved translations. |

### New capabilities to develop

| ID and outcome | Priority | Size | Depends on | Acceptance test |
|---|---|---|---|---|
| N1 QR registry | P0 | L | R5, S3, S4 | Map each existing company to a stable location ID. Create named codes in two campaigns, assign placements, edit approved destinations, disable and archive. Other owners cannot list, change or download them. Old links still work. |
| N2 Historical attribution | P0 | L | N1, R2, S5 | Resolve a stable code before and after a destination and placement edit. Store immutable assignment versions on accepted events. Old counts remain unchanged. Deduplicate retries, reject invalid scope and separate unattributed legacy traffic. |
| N3 Print and downloads | P0 | M | N1, K1 | Decode SVG, PNG and printed PDF for table menu and receipt review links. Verify a destination change works without reprinting and a disabled code shows a safe message. |
| N4 Organizations and roles | P1 | XL | N1, S4, B5 | Migrate one owner without loss. Invite and revoke users. Exercise owner, admin, location manager, staff and support grants across two organizations and three locations. Denied API requests expose zero foreign records. |
| N5 Location operations | P1 | L | N4, C1 | Edit independent hours, menus, codes and eligible Google connections. Combined counts match the sum of authorized locations. A manager cannot export or compare an unassigned location. |

### Security and infrastructure work

| ID and outcome | Priority | Size | Depends on | Acceptance test |
|---|---|---|---|---|
| S1 Reproducible staging · F1 | P0 | M | — | Build all images and initialize an empty PostgreSQL stack with production mount rules and ephemeral credentials. Record the current publishing failure in staging and confirm the test detects it. |
| S2 Recovery and release health · F10 | P0 | L | R1 | Schedule encrypted coordinated SQL and content backups. Restore independently and verify hashes, login, scan and edit. Record actual data loss window and recovery time against agreed targets. Failed readiness or route checks trigger rollback and alert. |
| S3 Upgrade safeguards · F9 | P0 | L | S1 | Version migrations for each database. Run fresh, current and legacy upgrades twice. Reconcile counts, stop on unmapped records, preserve originals and rehearse rollback. |
| S4 Access and session security · F4–F5 | P0 | L | K2 | Test each management, export, sync and demo route for anonymous, operator and two owners. Reject missing or ambiguous scope and invalid mutation CSRF. Verify HTTPS cookie flags, bounded login retries, reset revocation and visible sync errors. |
| S5 Privacy lifecycle · F7 | P0 | L | K4 | Inventory identifiers, providers, lawful purposes and retention. Replace placeholder contacts. Obtain qualified review of notices and consent controls. Test refusal, export, expiry, deletion and restore suppression with zero review text or credentials in demo logs. |
| S6 Service isolation · F6 | P0 | M | S1 | Public gateway denies internal routes. Production refuses defaults. Each database role is confined to its database. Rotate service credentials and verify absent or invalid credentials are denied. |
| S7 Operational evidence · F10–F11 | P0 | M | S1 | CI runs PostgreSQL and gateway checks plus dependency, image and secret scans. Resolve or document every high finding. Correlate a simulated publish error across logs, verify alert delivery, rate-limit excess events and check logs for sensitive fields. |
| S8 Media safety · F11 | P1 | M | S4, R1 | Reject oversized, mismatched and active uploads. Enforce tenant ownership, store outside executable directories and serve only validated derivatives. Verify deletion and backup behavior. |

### Commercially important improvements

| ID and outcome | Priority | Size | Depends on | Acceptance test |
|---|---|---|---|---|
| B1 Pilot and provider validation | P0 | M | — | Select one city based on restaurant access. Record observed onboarding problems and willingness to pay. Verify merchant eligibility, settlement, currency, recurring payments and tax requirements for Germany and Georgia before provider selection. |
| B2 Plan and entitlement contract | P0 | L | B1, N1 | Centralize versioned plans, currencies, trials, intervals and limits. Change a price without changing UI code. Backend rejects over-limit creations including concurrent requests and preserves existing access according to documented downgrade rules. |
| B3 Subscription lifecycle | P0 | XL | B2, N4, approved provider | In sandbox verify monthly and annual checkout, trial expiry, upgrades, downgrades, renewal, cancellation, failure and recovery. Duplicate or out-of-order signed events yield one correct entitlement state. |
| B4 Billing records | P0 | L | B3, B7 | Reconcile payment status, tax details, billing history and invoices to provider records in supported currencies. Verify tenant isolation and denied invoice access. |
| B5 Account lifecycle | P1 | L | S4, S5, mail delivery | Verify signup, expiring single-use email confirmation and password reset, profile, notification settings, session revocation, account export and deletion with last-owner protection. |
| B6 Resumable onboarding | P0 | L | R5, N3, C6, B5, B2 | Save and resume each setup step. A new owner selects a trial, sets business details, hours and menu, downloads a code, publishes and opens an empty dashboard without operator help. Paid checkout also requires B3. |
| B7 Market settings | P1 | M | B1 | Load Siegen, Tbilisi and Gori configurations. Verify local time, address, language, category, currency, tax and payment availability without component-level market constants. |
| B8 Founder reporting | P1 | L | S5, R5, N2 | Reconcile a known cohort across activation and usage. Exclude samples, staff and tests. Add financial measures after B3–B4 and show unavailable when sources are missing. |

**Measurement contract for B8.** Count distinct registered businesses and define pilot activation as first publication plus first qualifying non-test QR visit. Measure elapsed time from registration, report incomplete cohorts separately and count QR opens, active owner accounts and feature use over labeled periods. A visit alone cannot identify a paying customer. Count paying accounts once per organization with an active paid subscription. Normalize recurring charges monthly by currency excluding tax, trials and one-off fees. ARR equals 12 × MRR and ARPA equals MRR divided by paying accounts. Track cancellation requests separately from effective churn. Divide lost opening accounts by opening accounts and measure retention on the same cohort. Define trial conversion over completed trials with a documented follow-up window. Divide attributable acquisition spend by newly acquired paying accounts for the matching cohort. Suppress undefined ratios and keep currencies separate unless a conversion policy is recorded.

### Longer-term opportunities

| ID and outcome | Priority | Size | Depends on | Acceptance test |
|---|---|---|---|---|
| L1 SEO and discovery checks | P2 | M | C5, reviewed project scope | Detect seeded canonical, schema and sitemap errors. Each suggestion links to evidence and makes no ranking promise. |
| L2 Assisted insights | P2 | L | C3, C4, privacy review | Evaluate topics, summaries and drafts against a reviewed sample. Link facts to authorized sources, label suggestions and prove zero automatic publishing. |
| L3 Promotions | P2 | L | N2, C7, pilot demand | Schedule and expire a campaign page, compare two placements and preserve historical totals after expiry. |
| L4 Requested integrations | P2 | L per connector | Documented demand and API approval | Demonstrate one scoped workflow, idempotent retry, disconnect and data deletion in a provider sandbox before expansion. |

Defer custom domains, a general site builder, spreadsheet imports and automated report delivery until observed restaurant workflows justify a separate estimate.
