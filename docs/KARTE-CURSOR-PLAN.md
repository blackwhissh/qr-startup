# Karte | Cursor implementation plan

**Product**  karte.ge · Repository `qr-startup` · Pilot goal — a restaurant can publish a menu change, keep its printed QR codes and trust the resulting activity report.

Copy this file to `docs/KARTE-CURSOR-PLAN.md` in the repository. Open the repository root in Cursor. Attach the file to Agent with @ and paste the kickoff below. The file includes the Phase 0 evidence, all 15 modules and 43 tickets. It works without the original chat or separate audit documents.

## 1. Start here

### First Cursor Agent prompt

```text
@KARTE-CURSOR-PLAN.md
Work on Karte in the current repository. Read AGENTS.md, README.md, this plan
and any applicable Cursor rules. My first task is Phase 1A, ticket S1 only.
I authorize local test and documentation changes for S1. Recheck the audited
revision against the current tree. Preserve unrelated work, including untracked
demo files. If the storage issue has already been resolved, verify that with
a regression test instead of reproducing an obsolete failure.

Trace the owner edit through Desk, Content, the generator, Docker mounts and
release sync. Build an isolated reproduction with synthetic data. Compare
writable storage with the production mount rules. Do not contact production,
push, deploy, modify customer data or run the real release script.
Keep the production fix for R1. Run relevant checks. Report using section 6.
Stop after S1. If blocked, record exact missing evidence and continue any
independent S1 checks. Do not mark untested acceptance criteria as passed.
```

### Subsequent Cursor Agent prompt

```text
@KARTE-CURSOR-PLAN.md
Implement ticket <ID> only. I authorize the local source, test and documentation
changes needed for this ticket. Read the current code and previous handoff.
Verify prerequisites and name the observable outcome before editing. Follow
the acceptance tests and safety rules here. For XL work, propose independently
testable slices and implement only the agreed slice. Run relevant checks,
review the diff and return the section 6 handoff. Leave external actions and
unrelated tickets untouched. State which ticket is ready next and why.
```

Replace `<ID>` with one ID from the sequence. Use a fresh chat for each ticket when context grows. Attach this file and the last handoff. Treat earlier results as historical evidence. If a repository rule limits work to documentation and the current task does not explicitly authorize implementation, surface that conflict before editing application code.

## 2. Instructions for every ticket

- Read the current branch, working tree and relevant source before editing. Preserve existing tracked and untracked changes. Never use a reset, clean or blanket restore to prepare a task. Keep commits and deployment separate from local implementation.
- Keep Java 21, Spring Boot, Maven, JDBC, static generation and vanilla JavaScript. Retain the three services. For a disruptive change, document the problem, options, trade-offs, proposed choice, migration and reversal first. Use one reviewable change per ticket or slice.
- Keep `karte.ge/` as the business landing page. Preserve Linden under its guest links, `/places/cafe/` and localized routes. Edit brand source and generator inputs. Never hand-edit `page/places/**`. Keep printable cards and old QR destinations usable. Do not recreate the reserved `cafe` slug.
- Server-side authorization must cover every read, mutation, export and download. Resolve tenant and location from authorized membership. Never trust a client-supplied scope alone. Keep internal tokens server-side. Do not log secrets, raw review drafts, passwords or sensitive URLs.
- Make database changes additive first. Test clean initialization, upgrades on a representative copy, failed migrations and rollback. Validate counts and referential integrity before removing anything. No destructive operation on shared data.
- Use isolated fixtures explicitly labeled as sample data. Keep simulated reviews and demo interactions outside restaurant metrics, billing and conversion totals. Do not fabricate customers, reviews, testimonials or results. Never gate review links by sentiment.
- Update README when shipped behavior, setup or routes change. Document database and environment changes with variable names only. Include automated tests for business rules, authorization and failure paths. A visible control alone does not establish a working feature.
- No production access, paid services, live email, Google publication, customer outreach or payment operations are authorized by this file. Use approved test environments. Record missing external approvals as dependencies.

## 3. Execution order and release decisions

The order below accounts for dependencies across modules. Within each row work left to right. Separate work requiring a provider, physical device, restaurant or legal reviewer from local checks. A pending external check remains open. Advance unrelated work when safe. Never release a dependent feature with an unverified prerequisite.

| Stage | Ticket order | Evidence required to exit |
|---|---|---|
| 0 · Audit | Already performed on the snapshot in section 8 | Compare the current checkout with that snapshot. Amend stale findings before relying on them. |
| 1A · Durable publishing | S1 → K1 → K2 → R1 → S2 | The same printed URL serves the edited price after a release and independent restore. A failed edit leaves the previous version intact. |
| 1B · Trustworthy pilot | K3 → K4 → S3 → R2 → R3 → R4 → S4 → S5 → S6 → S7 → R5 → R6 → B1 | Production-mode startup has no fabricated activity. Tenant, recovery, upgrade, contact and privacy checks pass. Choose one pilot market. Start B1 discovery early where practical. |
| 2 · QR attribution | N1 → N2 → N3 → C1 → B2 | Compare two placements, edit one destination, preserve historical attribution and verify backend limits. Define the plan contract here before commercial checkout. |
| 3 · Guest and owner experience | B7 → S8 → C6 → C5 → C7 → C2 | Owners maintain menus and public information independently. Stable item IDs support reporting. Test all configured markets without launching all three. |
| 4 · Reputation | C3 → C4 | Approved provider access, verifiable synchronization and explicit human approval for replies. If unavailable, keep the integration disconnected and do not claim live support. |
| 5 · Organizations and commerce | B5 → N4 → N5 → B3 → B4 | Two organizations remain isolated. Subscription events and invoices reconcile in sandbox. New membership checks cover existing QR, review and billing endpoints. |
| 6 · Self-service and expansion | C8 → B6 → B8 | A new owner completes setup without operator intervention. Review three locales and verify the actual activation funnel. Define metrics before recruiting pilots. |
| 7 · Validated growth | L1, L2, L3, L4 individually | Choose only a documented customer need after P0 work. Agree on a measurable success criterion before each experiment. |

C2 follows C6 because item-level measurement needs stable item IDs. Full C8 covers invoices after B4. B5 precedes organization invitations. Each phase number is a delivery milestone, not permission to implement all of its tickets at once.

## 4. Phase 1A engineering brief

**Deliver one durable menu price change.** A restaurant should be able to keep its printed table cards when prices change. The local editor works on writable storage. The production configuration prevents writes and the release process can delete files. A successful build cannot answer whether yesterday's menu survives today's release.

| Option | Benefit | Cost or risk |
|---|---|---|
| Make the release directory writable | Smallest configuration edit | Release sync can still replace customer files. Reject. |
| Separate customer storage and stage published versions | Retains the generator, editor, guest URLs and service boundaries | Requires explicit paths, consistent backups and single-writer coordination. Recommended first. |
| Move profiles and menus into content SQL now | Transactional editing and easier version queries | Requires translation, import, rendering and rollback work before the first safe edit. Revisit with menu versioning. |

Work through **S1, K1, K2, R1, S2** one ticket at a time, limited to an existing owner and business on a disposable production-like stack. Capture the old page, printed URL and data snapshot. Keep scripts and templates immutable. Import existing customer sources without overwriting them, render in staging and switch only after validation. Run a second release with deletion enabled in its release directory. Restore to a fresh stack and repeat the scan. Simulate a failed publish and a failed release. Roll back by selecting the prior verified image and publication together, retaining newer data for reconciliation. Stop on any unexpected content or access change. No new schema is necessary for this experiment.

**Exit test.** The same QR opens the changed price in both languages after restart, release and recovery. An unrelated owner cannot edit it. A failed render leaves the previous version accessible. Record timings and checksums. This is a staging milestone. Close the other Phase 1 blockers before using real restaurant data or advertising live results.

### S1 reproducible test plan

1. Inspect `deploy/docker-compose.yml`, `docker-compose.yml`, `.github/workflows/cd.yml`, `deploy/remote-up.sh`, `Dockerfile`, `gateway/nginx.conf` and `gateway/init.sql`. Trace `ManageController`, `ProfileService`, `ProfileStore`, `BrandPublisher`, `page/brand-edit.mjs` and `page/build-places.mjs`. Establish the exact paths read, written and replaced.
2. Build the three images from this checkout. Use a unique local Compose project, temporary source copy, new databases, loopback ports and throwaway credentials. Inspect bind mounts first. A unique Compose project alone does not isolate a host directory. Keep CI and real release scripts untouched.
3. On the writable copy create a disposable tenant with an owner and a second unrelated tenant. Record the original price, guest URL, generated copies, status and content hashes. Save an edit through Desk. Check the persisted source, rendered guest page and generated pages. Never edit the generated file to make the check pass.
4. Repeat with the same initial state and production mount permissions. Record the failing operation, sanitized response, logs and resulting content. Distinguish a read-only mount from missing Node, authentication or startup failure. Test release deletion behavior only with disposable source and destination trees, using a dry run.
5. Supply a repeatable local test and short runbook. Keep the desired persistence assertion as the regression target. An expected failure belongs in the reproduction record. Avoid baking a broken production behavior into CI. R1 must turn the reproduction into a passing regression test.
6. Stop the isolated services and release only resources created for this test. Preserve the sanitized evidence. Record exact commands, versions, exit status, failures and remaining limits.

### R1 and S2 verification matrix

| Scenario | Check from a guest or operator perspective |
|---|---|
| Existing owner publishes price A → B | Same URL and QR, correct B in both locales, persisted source and generated pages agree. |
| Unrelated owner attempts the edit | Access denied, original tenant unchanged, event logged without sensitive payload. |
| Two editors save from the same version | One clean conflict or serialized version-aware update. No silent loss. |
| Render fails or disk is unavailable | The last valid version remains accessible. Owner sees an actionable error and can retry. |
| Restart and simulated release | Template updates apply. Customer data survives and the release process cannot delete it. |
| Release health check fails | Previous compatible application and content version recover. Changes remain available for reconciliation. |
| Fresh restore | Restore the three databases and customer files from a coordinated snapshot. Check row counts, content hashes, login, QR scan and another edit. Measure elapsed time and recovery point. |

## 5. Product contracts across phases

**Interactive demonstration.** Preserve the eight steps on the business site. A guest arrives, scans a table stand, opens the Linden menu, receives the bill, scans the insert to see the review action first, submits a clearly simulated review, sees simulated owner login and explores sample analytics. Match the actual printable QR layouts, keep the thin translucent scrollbar usable by keyboard and touch, and support reduced motion. Label sample graphs throughout. No Google account, real review submission or real password is needed for the simulation.

**Observation.** Recheck the local-only routes `POST /api/demo/events`, `/manage/demo-activity` and `/manage/demo-activity/data`. Use a run ID and sequence for deduplication. Separate starts, direct entries, distinct step reach, full ordered completion, final-step reach, replays and inactivity. Show time window, denominator, last refresh and a redacted chronological log. Treat inactivity as an estimate. A run is not a unique person. Verify anonymous and owner denial and operator access. Extend to the wider business site only after S5 and a separate event-purpose review. Keep marketing and customer event streams distinct.

**Measurement.** Distinguish QR redirect requests, guest opens, menu views, CTA clicks, Google review-link clicks, provider-verified reviews and orders. A reload is not proof of a physical scan. A click is not a review or a purchase. Define engagement as eligible visits with at least one qualifying action divided by eligible visits in the same scope. Document session rules before using this definition. Report unavailable measures when valid identifiers or permissions are missing. Show repeat and unique browser estimates only where justified. Avoid geographic reporting without sufficient accuracy and privacy controls.

**QR ownership.** Begin with one location per existing business. Store stable references to business, location, campaign, code and placement version on accepted events. Preserve the original assignment when codes move. Validate every destination against permitted schemes and ownership. Support table, menu and receipt first. Extend to booking, website, feedback and promotion destinations when justified. Keep archived history. Make restricted downloads and exports obey the same scope as the management API.

**Commerce.** Treat these as research hypotheses only. Starter at €19/month explores one location, guest card, public page, basic QR, analytics and editing. Professional at €49 explores campaigns, reviews, reports, multiple menus, branding and integrations. Business at €99 explores locations, team accounts and comparisons. Enterprise is custom. Validate annual terms, trial length, local pricing, limits and provider eligibility. Keep versioned plan data outside UI components, enforce it on the backend and test currencies independently. Do not assume Stripe availability.

**Owner experience.** Group navigation around Overview, Business profile, Menus, QR codes, Campaigns, Analytics, Reviews, Locations, Team, Billing and Settings. Show only authorized and entitled sections. Provide useful empty, loading, error and recovery states. Use consistent typography, spacing, focus states and contrast. Test narrow phones and desktop, keyboard access, long localized labels and reduced motion. Owners review translated menu content before publication.

**Pilot.** Choose one of Siegen, Tbilisi and Gori based on access to real restaurants and provider feasibility. Observe a real owner editing a price, printing a code and reading placement results. Record consented feedback, task completion, elapsed time, operator assistance and willingness to pay. Define success thresholds before the pilot. Expand after reviewing results. Keep privacy and legal decisions with qualified reviewers.

## 6. Verification and handoff

Run commands from the repository root. Start with read-only checks. Run builds and generation in a disposable copy if the checkout contains work that could be overwritten. These commands are a starting point. Add ticket-specific tests and record any skipped checks.

```bash
git status --short --branch
git rev-parse HEAD
git log -3 --oneline
git diff --stat
git diff --cached --stat
java -version
mvn -version
node --version
docker compose version
```

```bash
mvn -B -pl services/content,services/analytics,services/desk -am clean verify
find page -type f \( -name '*.js' -o -name '*.mjs' \) -print0 | xargs -0 -n 1 node --check
node page/build-places.mjs
docker compose config --quiet
docker compose -f deploy/docker-compose.yml config --quiet
bash -n deploy/remote-up.sh
git diff --check
git status --short
```

Supply required Compose variables from an isolated local environment. Never print expanded configuration containing secrets. Inspect generated diffs against the baseline. Check untracked files separately. Use the gateway for end-to-end checks, since Content alone does not ingest guest events. Verify HTTP behavior and stored state. A passing H2 test does not prove PostgreSQL upgrades or container persistence.

### Return this after each ticket

```text
Ticket / revision / status (verified, partial, blocked or already satisfied)
1. Objective and customer outcome
2. Existing implementation and evidence
3. Proposed solution and decisions
4. Affected paths and service boundaries
5. Actual changes, migration and rollback
6. Commands, actual results and evidence for each acceptance criterion
7. Authorization, security and privacy implications
8. Limitations, external dependencies and unverified checks
9. Documentation changed
Next eligible ticket and why
```

Save the handoff in the project’s existing tracking system or a local note. Keep the plan stable and track progress separately. Never mark a ticket verified until all its acceptance tests pass.

## 7. Module coverage and ticket register

### Missing-feature matrix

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

### Sizing and priority

Use IDs in the dependency column as prerequisites. A dash means no implementation prerequisite. P0 blocks its stated pilot or commercial milestone, P1 improves owner workflows, P2 waits for validated demand and completed P0 work. Estimates cover implementation, tests and documentation by one engineer. Phase order in section 3 also includes practical prerequisites beyond the minimum IDs in each row. S = 1–2 days, M = 3–5, L = 6–10, XL = more than 10 and must be split before scheduling. External approvals and recruiting time are excluded. These estimates are planning assumptions.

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

## 8. Phase 0 evidence and source map

Historical snapshot only. File references are relative to the repository root. Line numbers may have moved.

### Scope and evidence

This is a repository and isolated runtime audit. The release reference is [master 480e576](https://github.com/blackwhissh/qr-startup/commit/480e5764e563aaa6c34ecc3f309b59de2c4e3c62). The test snapshot is [preview f655495](https://github.com/blackwhissh/qr-startup/commit/f6554954c2e87cbe52032e3a02bb03618c21c636) plus the existing working tree. The preview has two extra commits touching three demo files. At audit time nine modified files and three untracked files add the sample week, recording, operator report, gateway, schema and tests. A checkout of the remote branch alone misses these local changes. Preserve DemoObservationController.java, DemoActivityController.java and demo-activity.html with the related code before any release.

The audit covers the Maven reactor, service sources and resources, schema and initialization SQL, static site and generators, desk UI, gateway, Dockerfiles and Compose, Caddy snippet, release helpers, workflows, tests and documentation. The root planning PDFs, standalone palette chooser and offline analytics mock are reference artifacts. They establish no shipped functionality. The deployed VM, provider accounts, customer data, DNS and production backups were outside the test environment.

### Architecture and data boundaries

| Boundary | What runs today | Engineering judgment |
|---|---|---|
| Edge | Caddy terminates TLS and targets loopback port 8080. nginx (`gateway/nginx.conf`) sends guest events directly to analytics, management and other API calls to desk, remaining paths to content. The local demo POST has its own route. | Keep one public origin. Restrict internal and management surfaces explicitly and propagate the trusted client scheme. |
| Content · 8081 | BusinessPageController (`services/content/src/main/java/qr/content/BusinessPageController.java`) selects the business or guest page. Content stores company metadata in SQL. BrandPublisher (`services/content/src/main/java/qr/content/BrandPublisher.java`) writes executable brand files and runs Node to edit profiles and regenerate static pages. | Preserve static delivery, legacy links and print layouts. Separate application assets, customer source and generated output. |
| Desk · 8083 | ManageController (`services/desk/src/main/java/qr/desk/ManageController.java`) authenticates operator and owner workflows. Desk coordinates content creation, analytics registration and owner creation. AnalyticsProxy (`services/desk/src/main/java/qr/desk/AnalyticsProxy.java`) forwards analytics and review requests. | Keep authorization at the authenticated boundary. Bind a validated scope to each downstream operation. Persist onboarding progress and retry state. |
| Analytics · 8082 | EventController (`services/analytics/src/main/java/qr/analytics/EventController.java`) validates events, looks up the business and stores server time. AnalyticsService (`services/analytics/src/main/java/qr/analytics/AnalyticsService.java`) computes windows and aggregates in Java. Review import and export use the same service. | Keep event and attribution ownership together. Measure query cost before precomputing summaries. |
| Persistence | Java 21, Spring Boot 4.2.0, Maven 0.2.0 project, Spring JDBC, H2 locally or one PostgreSQL 16 server with three databases. Bootstrap (`gateway/init.sql`) creates databases. Each service runs its own schema at startup. | Retain separate schemas and services. Use versioned migrations per service and an immutable cross-service business ID before introducing organizations. |
| Delivery | CI (`.github/workflows/ci.yml`) verifies Maven on pushes and PRs to master/main. CD (`.github/workflows/cd.yml`) verifies, builds three GHCR images, syncs files by SSH and restarts Compose. Remote helper (`deploy/remote-up.sh`) recreates nginx to refresh upstream IPs. | Add readiness, public smoke checks and release rollback. Image publication alone cannot demonstrate persistence. |

#### Data model and workflows

- Content (`services/content/src/main/resources/schema.sql`) holds a unique company slug, name, category, timezone and locale. Business descriptions, hours, menu categories, items and localized copies live in the brand file. The editor uses brand-edit.mjs (`page/brand-edit.mjs`) and the generator (`page/build-places.mjs`). Brand replacement uses a temporary file. The complete publication spans many writes.
- Desk (`services/desk/src/main/resources/schema.sql`) stores a unique email, password hash, role and a single company slug/name. A service-local numeric ID identifies an account. There is no membership table. BusinessService (`services/desk/src/main/java/qr/desk/BusinessService.java`) compensates for failures with deletes across services. Numeric company IDs are local to each database.
- Analytics (`services/analytics/src/main/resources/schema.sql`) stores companies with Google connection fields, company-scoped reviews unique by external review ID, and events indexed by company and time. There are no foreign keys from these events and reviews to companies. The local demo table deduplicates by run UUID and sequence. Its seven-day query window does not delete old records.
- Guest card links encode brand, entry and optionally language. The browser reports opens and tracked CTA clicks with an estimated visitor ID. A page refresh can count as another scan. Device and visitor values are client supplied. Distinct identifiers approximate browsers. A click is evidence of interaction, never evidence of a sale, order or published review.

### Existing functionality matrix

| Surface | Verified behavior | Boundary or missing piece |
|---|---|---|
| Business site and demo | Root, English business page and demo served in the rehearsal. Landing pages (`page/business/index.html`) link to a bilingual, eight-step simulation. | Guest parameters including language alone can select the guest renderer. Demo sign-in and review submission are simulated. |
| Guest and print | Guest renderer (`page/js/app.js`) loads Linden in both menu and review modes. Four table cards and nine bill inserts appeared in the DOM. QR, DE/EN, hours, notices, actions, food highlights and grouped menus exist. | Print dimensions, camera readability and physical output need device tests. An entry type identifies intent, not an individual table. |
| Public places | Both Linden locales served, and a fresh generator run reproduced both pages, robots and sitemap byte for byte. Canonical, hreflang, schema metadata and indexing flag exist. | Linden opts out of indexing. Empty sitemap is expected for this snapshot. New businesses default to noindex and lack an owner indexing switch. |
| Accounts and editor | Operator created a temporary business. Owner signed in, edited a description, and the generated public page reflected it. ProfileService (`services/desk/src/main/java/qr/desk/ProfileService.java`) validates hours, groups, links and items. | Requires writable files and Node. Operator resets credentials. No self-service signup, verified email, owner password change route or multi-location membership found. |
| Analytics | Dashboards, periods, placement/device/language breakdowns, funnels, journeys, results, recent activity and live polling exist. Both export formats returned HTTP 200 with correct signatures. | Activity fetches recent rows before filtering. The live view uses its own time window. Browser history and database fixtures can be mixed. |
| Reviews | Listing, text/star/reply filters, date series, reply timing, source fields and paginated Google read code exist. Fixture source was observed. | A single environment token serves the integration. No owner OAuth, refresh, draft approval, verified write or connection wizard. |
| Demo observation | Local working tree records allowlisted actions, step reach and inactivity. The operator report polls every ten seconds and lists 150 events. Owner access was denied. | Reload/replay creates a run. Reaching step 8 counts as completion. QR entry can skip early steps. No public-site-wide tracking or historical customer conclusion follows from test sessions. |

### Security, reliability and technical debt

Severity is a release judgment. Findings from static review describe risks and controls to verify. No offensive testing was performed.

| ID | Priority | Evidence and consequence | Remediation and verification |
|---|---|---|---|
| F1 | P0 blocker | Production mount (`deploy/docker-compose.yml#L35`) is read-only. Create (`services/content/src/main/java/qr/content/BrandPublisher.java#L32`) and edit (`services/content/src/main/java/qr/content/ProfileStore.java`) require writes. CD synchronizes with deletion (`.github/workflows/cd.yml#L117`) into the same tree. A writable mount alone would expose customer content to replacement or deletion. | Separate durable tenant data and publication from release files. Snapshot SQL and files together. Rehearse a redeploy and restore on an existing tenant before enabling edits. |
| F2 | P0 blocker | VisitSeeder (`services/analytics/src/main/java/qr/analytics/VisitSeeder.java`) runs on startup. SchemaMigrator (`services/analytics/src/main/java/qr/analytics/SchemaMigrator.java`) sets a fixture connection on Linden. ReviewSyncService (`services/analytics/src/main/java/qr/analytics/ReviewSyncService.java#L33`) can substitute fixtures for missing credentials. Empty connected companies can also receive fixtures on read. Eight fixture rows and a stored lifetime count of 326 were observed. | Explicit demo mode, independent sample scope, no production seeding or fixture fallback. Classify legacy rows and summaries via reversible migration. Missing credentials return a reconnect state. Preserve the last successful real sync. |
| F3 | P0 blocker | Results (`services/analytics/src/main/java/qr/analytics/AnalyticsService.java#L328`) allocate published reviews in proportion to clicks, rounded by placement. UI (`services/desk/src/main/resources/static/desk/desk.js#L477`) and exports (`services/analytics/src/main/java/qr/analytics/AnalyticsExportService.java#L365`) label this published. Totals can disagree. | Show observed placement clicks and independently sourced location review counts. Remove unsupported attribution across all output formats. Test zero clicks, ties and unmatched days. |
| F4 | P0 | ManageFilter (`services/desk/src/main/java/qr/desk/ManageFilter.java`) uses path, role and optional slug/company checks. Normal owner isolation passed. The proxy forwards the raw request with a shared service token. Review sync lacks the form CSRF check used by management, and its client (`services/desk/src/main/resources/static/desk/desk.js#L924`) ignores failed HTTP statuses. | Require one canonical authorized business per request and explicit action grants. Test each read, export and mutation with two tenants. Require CSRF for state changes and surface sync errors. |
| F5 | P0 | BCrypt, session renewal on login, HttpOnly, SameSite Lax, 8-hour sessions, management CSP and form CSRF exist. ManageAuth (`services/desk/src/main/java/qr/desk/ManageAuth.java`) keeps failures in process. Password reset updates the hash without a session revocation mechanism. Gateway sets forwarded protocol to its local scheme. | Verify Secure cookies and original HTTPS through the full proxy chain. Revoke active sessions on reset. Use a bounded shared throttle before scaling. Log operator changes without credentials. |
| F6 | P0 | Content internal filter (`services/content/src/main/java/qr/content/InternalTokenFilter.java`) checks a shared token. Gateway fallback also reaches internal paths and content health. Development defaults exist. Production Compose requires secrets but shares a database principal across services. | Deny internal routes at the edge, constrain health visibility, require non-development credentials and separate database roles. Validate boundaries on a clean environment. |
| F7 | P0 | Guest tracking (`page/js/app.js#L1147`) persists an identifier in local storage. Demo run identifiers and review text in the reviews database may be personal data. No retention job or complete privacy lifecycle found. Public pages use remote fonts and placeholder contact addresses. | Record purposes, legal basis, recipients and retention for each data category. Obtain qualified review for notices, consent and transfers. Verify deletion and access requests including backups. Keep free text out of demo logs. |
| F8 | P0 | File writes, SQL updates, analytics registration and account creation lack one atomic boundary. Compensation deletes by slug. A failure during cleanup can leave divergent records. Slug checks precede file writes. | Reserve a unique ID before writes, use idempotent creation and version checks, reconcile partial operations and only clean up resources owned by that operation. Exercise retries and concurrent edits. |
| F9 | P0 | Legacy migration (`services/analytics/src/main/java/qr/analytics/SchemaMigrator.java`) renames, copies matching companies and drops the old table. Startup schema creates an index using company_id before that runner, which can fail against legacy layouts. | Introduce versioned upgrades, preflight indexes, count unmapped rows, retain originals through validation and rehearse rollback. Clean PostgreSQL initialization does not validate upgrades. |
| F10 | P0 | Compose checks database health. Java services lack readiness gates in Compose. CD recreates the gateway and finishes without verifying serving routes. Earlier release checks briefly received 502 responses. No scheduled backups or alerting evidence in the repo. | Require readiness and route probes, record deployment version, roll back failed releases and test recovery against agreed recovery targets. Confirm external monitoring separately. |
| F11 | P1 | JDBC uses bound parameters in reviewed stores. Input validation, URL filtering and escaping exist. Event rate limits rely on client IDs and in-memory counters. Public brand files run as code in the browser and are evaluated by Node. No upload pipeline found. | Separate trusted templates from tenant data, enforce size and type limits, log aggregate rejection rates, scan dependencies and images, and review media isolation before accepting uploads. |
| F12 | P1 | Date ranges fetch event lists into memory, dashboard and export calculations repeat work. Guest clocks hardcode Berlin, creation assumes German, slugs use Latin-oriented normalization and translations align by array index. | Benchmark realistic tenant loads. Introduce stable menu IDs and locale settings before adding languages. Test reordered translations, DST and Georgian names. |

### Documentation discrepancies

README lines 21 and 329–331 describe missing tests while its CI section and actual workflow run Maven tests. The known-bugs section describes a café slug collision, while content explicitly reserves it. The startup instructions do not explain the read-only production mount or deployment deletion risk. Marketing is also served at the root and the interactive demo has its own route. Local tracking and extra tests are absent from master. A password reset by the operator is distinct from owner self-service. Reconcile documentation with the selected release branch in Phase 1. This audit makes no product or schema change.

### Verification record

| Check | Result and limit |
|---|---|
| Git inventory and CI | 123 tracked files plus three local additions. [Master CI](https://github.com/blackwhissh/qr-startup/actions/runs/49672682595), [master CD](https://github.com/blackwhissh/qr-startup/actions/runs/49672682696) and [preview PR CI](https://github.com/blackwhissh/qr-startup/actions/runs/49674098395) succeeded. Remote runs exclude local observations work. |
| Java 21, Maven 3.9.11 | Ran the equivalent of `mvn -B -pl services/content,services/analytics,services/desk -am clean verify` in a disposable source copy. Initial offline attempt lacked the clean plugin. Online build passed, four analytics tests, three desk tests, zero content tests. Master has three analytics and two desk tests. Local additions cover observation deduplication and access. |
| Static and deployment checks | `git diff --check`, `node --check` on 11 JS/MJS sources, `node page/build-places.mjs` in a separate copy, `docker compose config --quiet`, production Compose config with ephemeral placeholders and `bash -n deploy/remote-up.sh` passed. |
| Runtime | PostgreSQL 16 disposable container, bootstrap SQL, all three clean jars, loopback nginx using translated local upstream addresses, Chromium with external requests blocked. Three health checks passed. Business, English, demo, DE/EN place routes returned 200. Guest pages rendered. Print counts passed. PDF and XLSX signatures passed. Operator creation, owner login, description publication and own dashboard succeeded. Other tenant dashboard and operator demo report returned 403 for owner. |
| Restore | Ran `pg_dump -Fc` and `pg_restore -e` to separate databases. Counts matched for two content companies, two accounts, two analytics companies, 3,557 events, eight fixture reviews and one demo event. Of the events, 3,555 came from the seeder and two from the scripted guest checks. These figures are test evidence only. Temporary database was stopped. |

**Limits.** No production mutation, customer traffic study, third-party Google authorization, billing, full container build, live TLS verification, vulnerability scan, load test, paper scan, accessibility certification or legal determination. The restore check covers database counts. Customer files, cross-service snapshot consistency, old-schema upgrades and disaster recovery remain open. Recheck these limits against the current checkout.
