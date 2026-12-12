# HSP — Project Plan
**Owner:** Manager agent (only the Manager marks a feature Done or moves phase dates)
**Repo:** https://github.com/surajmane24/housing_society_project · main branch `housing_society_1` · feature branches `feature/F-XXX-<slug>`
**Product owner:** you. Business decisions and scope are yours.

## 1. Vision
One platform where a society's committee runs money, communication and operations, and residents pay, raise issues and stay informed. It works on web, Android and iOS.

## 2. Roles
| Role | Description |
|---|---|
| Super Admin | Platform owner. Onboards societies (Phase 3) |
| Society Admin | Secretary / chairman: full control of one society |
| Treasurer | Admin sub-role: billing, payments, expenses |
| Committee member | Admin sub-role: notices, complaints, approvals (configurable permissions) |
| Resident – Owner | Flat owner: bills, payments, complaints, notices, family members |
| Resident – Tenant | Like owner but limited (configurable per society) |
| Family member | Linked to a flat: view notices, raise complaints, visitors |
| Security guard | Phase 2: visitor entry app screens only |

## 3. Phases & features
**Delivery order (product owner, 2026-12-10):** web app first, then the mobile app ("we now focus on web app first then we do the mobile app"). Mobile stays in scope: see milestones M1 (web) and M2 (Android + iOS).
**Refined by the product owner, 2026-12-11:** "we will work on mobile and web together but for web we will verify with screeen shot but for the mobile this system not support the android studio we will check this after proper web app completion." So web and mobile screens are built together in each feature. Web is verified with screenshots. Mobile is verified by automated tests now; device checks are deferred until the web app is complete and never count as passed.

**Delivery rules (ADR-008, 2026-12-12):** features are delivered by phase. Each phase is built in batches of two to four features, in dependency order, with one phase-end test run and one Manager sign-off. Only Critical and High security findings, and Critical or Major defects, block a sign-off; Medium and Low findings go to the backlog (section 5) with a planned batch.

Status values: `Not started · Requirements done · Design done · Dev done · Testing done · Security done · Rework – <agent> · Blocked · Done`

### Phase 0: Foundation
| ID | Feature | Key scope | Depends on | Status | Owner/Stage | Last update |
|---|---|---|---|---|---|---|
| F-001 | Project setup | Monorepo (backend / web / mobile / packages/shared), Spring Boot skeleton, `com.hsp.common` (BaseEntity, audit, errors, pagination), Flyway, Postgres via Docker, Next.js + Expo skeletons, OpenAPI → TS client generation, CI (build + tests) | — | Done | Signed off by the Manager and merged by the product owner (pull request #1, `e492647`). 44 of 47 ACs proven. Deferred to F-002, not tested: AC-1.6, 7.3 and the phone part of 7.5 | 2026-12-10 |
| F-002 | Authentication & roles | Mobile-number OTP login, JWT + refresh, roles & permissions, invite resident by admin, profile | F-001 | Dev done, slice B (S24-1 and T-13 to T-19 built 2026-12-12; next: tester for slice B; slice A security round 3 approved by the Manager 2026-12-12; DC-1 to DC-6 and AC-8.9 open, not Done) | Slice A "log in safely" is built and checked. Fix round FR-1 to FR-11 done by the developer (2026-12-12), re-tested by the tester (PASS WITH MINOR ISSUES, F-002/BUG-3 then fixed). Security re-check of review 5.3 on 2026-12-12: PASS WITH RISKS, no Critical or High; SEC-13, 15 to 20 closed; SEC-12 closed except E-10 (F-025); SEC-14 setting closed, proxy part in B-004 (plus: refuse remoteip internal-proxies that match everything). New: **SEC-22 (Medium)**, 19 more ways around the build rules, to fix before slice B as SEC-15 was; SEC-23 (Low), audit rows per renewal not capped. Developer fixed SEC-22 (all 19 caught by the build) and SEC-23 (cap of 20 rows per session and hour) on 2026-12-12. Security round 3 (2026-12-12): PASS WITH RISKS, no Critical or High; **SEC-22 and SEC-23 closed**, the developer's four deviations confirmed (function list to be extended before slice B: 10 of 45 ordinary queries refused). New **SEC-24 (Medium)**: 17 variants and query files outside the classes still pass the build rules; one short fix (about half a day) recommended as the first task of slice B, then no more hunting rounds (F-024 and review). New SEC-25 (Low): audit cap is per session. **Manager decision 2026-12-12 (06-manager-review.md round 2): security round 3 APPROVED; SEC-24 option A (product owner): short fix S24-1 as the first task of slice B (function list proven by good examples, ordinary group, resource check with its own failing example, cheap normalisation, cases moved to bad examples, rest in ADR-007 "Limits" written by the developer), no further hunting round; SEC-25 into B-004 (product owner).** Next: developer, slice B "people" (S24-1, then T-13 to T-19), then tester, security tester, one final sign-off. Open: AC-8.9, DC-1 to DC-6 (not passed; Phase 0 phase-end checks) | 2026-12-12 |
| F-003 | Society structure & residents | Society profile, wings/blocks, flats (area sq.ft, type), owners/tenants, family members, move-in/move-out, bulk import from Excel | F-002 | Not started | — | — |
| F-024 | Row-level security | Second guard for society isolation inside the database (ADR-007 section 5): separate database user for the app, one policy per society table, `knownGap_` tests of `NativeSqlTenancyIT` turned round. About 2 days. Entry condition for money data. **Design must decide (F-002 security report R3.5):** (1) how `Person` and `Society` are protected, since RLS does not cover these platform-level tables; (2) how a statement that changes `hsp.society_id` with `set_config` inside a transaction is prevented or detected (for example a value only a `SECURITY DEFINER` function can set, or a check at the end of each transaction) | F-003 | Not started | Technical item, no screens | 2026-12-12 |

**Carried into F-002** (the BA and the Architect must include these):
| From F-001 | What | Why |
|---|---|---|
| AC-7.3, AC-7.5 (phone part) | Open the app on an Android phone or emulator and on the iPhone 13; check "Connected" and the Hindi and Marathi test lines | Deferred by the product owner (PO-1). Not tested. Deferred again on 2026-12-11 until the web app is complete: DC-1 and DC-2 in the F-002 requirements |
| AC-1.6 | Time the README setup on a clean machine; limit 30 minutes | Deferred by the product owner (PO-2). Not tested |
| SEC-1, SEC-2, SEC-11 | Native SQL rule, no unsafe default profile, soft delete on `AuditedEntity` | Entry conditions for the F-002 design |
| SEC-7 | Web security headers | Ships with the login page |
| B-003 | Hardening task | Proposed as the first developer task |

Question for the product owner at the start of F-002: are the mobile login screens part of F-002, or do they wait for M2? **Answered 2026-12-11:** they are part of F-002 (see the delivery order above). The phone check of the starter screen (AC-7.3, 7.5) moves to the later device check.

**Phase-end checks**
- **Phase 0 (M0), run before the phase sign-off:** AC-7.3 and AC-7.5 (phone part: Android phone and iPhone 13, with the Hindi and Marathi test lines), AC-1.6 (README setup in under 30 minutes on a clean machine), AC-8.9 (clean machine), DC-1 to DC-6 (B-007), the iPhone check (Q7), and the browser end-to-end tests (B-009). Phase 0 is Done when these have run and no Critical or High item is open. Any other check not passed goes to the backlog with a date.
- **Phase 1 (M1, web):** browser end-to-end tests across F-004 to F-012, and the web screenshot checks. Mobile device checks are set when Phase 1 starts.
- **Phases 2 and 3:** checks are set when each phase starts.

### Phase 1: MVP (your core list)
| ID | Feature | Key scope | Depends on | Status | Owner/Stage | Last update |
|---|---|---|---|---|---|---|
| F-004 | Maintenance billing | Charge heads (maintenance, sinking fund, parking, water…), rate per flat / per sq.ft, monthly auto-generation of bills, due date | F-003, F-024 | Not started | — | — |
| F-005 | Payments & dues | Admin marks payment (cash/cheque/UPI/NEFT + reference), partial payments, pending dues list, auto late fee/penalty, PDF receipt, resident payment history, reminders | F-004 | Not started | — | — |
| F-006 | Extra / one-time charges | Charge selected flats or all flats (repairs, events, penalties), reuses billing engine | F-004 | Not started | — | — |
| F-007 | Expense management | Monthly expenses with category, vendor, bill photo upload, approval by second admin (optional), monthly summary | F-003 | Not started | — | — |
| F-008 | Notices & news | Admin posts notices/news (text, images, PDF), categories, pin/expiry, read receipts, resident news feed | F-003, F-010 | Not started | — | — |
| F-009 | Complaints / helpdesk | Resident raises complaint (category, photo, flat/common area), status flow Open → In progress → Resolved → Closed, comments, assign to staff, resident rating, SLA reminders | F-003, F-010 | Not started | — | — |
| F-010 | Notification service | One generic service: push (FCM), email, in-app inbox; templates; user preferences | F-002 | Not started | — | — |
| F-011 | Advertisements | Admin adds ads / announcements by local vendors (image, link, validity period, placement), shown in resident feed/app banner | F-008 | Not started | — | — |
| F-012 | Admin dashboard & reports | Collection vs pending, expense vs income, defaulters list, complaint stats, export to Excel/PDF | F-005, F-007, F-009 | Not started | — | — |
| F-025 | SMS delivery of login codes | Connection to one SMS provider behind `LoginCodeSender`; time limits for the provider call; a log line when the queue is full; a limit for all SMS per day; **review of E-10** (10 requests lock a number for up to 24 hours and would send 10 messages). Must be done before the first real user, staging or production. Needs the DLT registration | F-002 | Not started | Date open. Organisation for DLT: the product owner's own company (answered 2026-12-11); the registration is not started and has no date, because the project is a full-scale demo for now. Still required before the first real user | 2026-12-11 |

### Phase 2: Engagement & convenience (suggested additions)
| ID | Feature | Key scope | Depends on | Status | Owner/Stage | Last update |
|---|---|---|---|---|---|---|
| F-013 | Online payments | Razorpay UPI/cards, webhook verification, auto-reconciliation with bills, auto receipt | F-005 | Not started | — | — |
| F-014 | Visitor management | Pre-approve guests (OTP/QR), guard app entry/exit, delivery/cab entries, resident approve/deny push | F-010 | Not started | — | — |
| F-015 | Amenity booking | Clubhouse/hall/gym slots, booking rules, charges (reuses F-006), calendar | F-006 | Not started | — | — |
| F-016 | Polls & voting | Admin creates polls (one flat = one vote), deadlines, results | F-008 | Not started | — | — |
| F-017 | Document repository | Bye-laws, AGM minutes, audit reports, NOC requests (resident requests a NOC, admin issues it) | F-003 | Not started | — | — |
| F-018 | Events & community calendar | Events, RSVP, photos | F-008 | Not started | — | — |
| F-019 | Resident directory & emergency | Opt-in directory, emergency contacts (police, hospital, plumber), SOS alert to committee/guards | F-010 | Not started | — | — |

### Phase 3: Operations & scale (suggested additions)
| ID | Feature | Key scope | Depends on | Status | Owner/Stage | Last update |
|---|---|---|---|---|---|---|
| F-020 | Parking & vehicles | Vehicle registry, parking slot allocation, sticker numbers | F-003 | Not started | — | — |
| F-021 | Staff & vendors | Society staff, attendance, domestic help registry with entry log, vendor contracts / AMC reminders | F-014 | Not started | — | — |
| F-022 | Accounting & ledger | Flat-wise ledger, income/expense statement, bank reconciliation, yearly closing, export for auditor (Tally-friendly) | F-005, F-007 | Not started | — | — |
| F-023 | Multi-society SaaS | Super-admin onboarding, per-society settings and branding, subscription | all | Not started | — | — |

## 4. Milestones (fill dates with the Manager)
| Milestone | Contents | Target date | Status |
|---|---|---|---|
| M0 Foundation ready | F-001–F-003 | | |
| M1 MVP on web | F-004–F-012 on web | | |
| M2 MVP on mobile | same features on Android + iOS | | |
| M3 Engagement release | Phase 2 | | |
| M4 Operations release | Phase 3 | | |

## 5. Backlog (ideas / change requests not yet scheduled)
| ID | Idea | Raised by | Priority | Decision |
|---|---|---|---|---|
| B-001 | WhatsApp notifications | — | Medium | Later (after F-010) |
| B-002 | Multi-language (English / Hindi / Marathi) | — | Medium | Design i18n in F-001 |
| B-003 | Hardening from F-001: SEC-4 and M-7 (secret scan covers the full history, and all commits of a pull request instead of the first 30), SEC-5 (dependency audit in CI), SEC-6 (validate CORS setting), SEC-8 (local ports on 127.0.0.1), SEC-9 (pin CI actions, images, Maven checksum), F-001/BUG-1 (mobile test worker warning), M-8 (wrong line endings of `backend/mvnw.cmd` on `housing_society_1`: merge it into the F-002 branch, then `git add --renormalize backend/mvnw.cmd`) | Security Tester, Tester, Manager | Medium | Phase 0. **Closed 2026-12-11:** done as T-1 and T-2 of F-002, checked by the security tester and the Manager. Rest of SEC-9 (PostgreSQL image tag) is in B-008 |
| B-004 | Behind a TLS proxy: SEC-10 (HSTS header) and SEC-14: `server.forward-headers-strategy: native`, API port reachable only through the proxy, the proxy appends the real address, limits tested again there. **SEC-25** (from B-011, product owner 2026-12-12): a second cap of 60 `SESSION_RENEWED_AGAIN` audit rows per person and hour over all sessions (a limit of live sessions per person would change login behaviour and needs the product owner) | Security Tester | Medium | **Planned: Phase 1, before the first deployment to any server, at the latest with F-025** (Manager, 2026-12-12, ADR-008). The safe setting (`none`) and the start-up check come earlier, in F-002 FR-6 |
| B-005 | Dependabot pull requests #2 to #8: five GitHub Actions updates, JaCoCo 0.8.16, Maven 3.10.3 | Manager | Low | **Decided:** all seven were merged from the product owner's account on 2026-12-10. CI on `housing_society_1` is green (run 48616716774). Follow-up: M-8 in B-003 |
| B-006 | Configurable permissions for committee members and tenants (section 2). F-002 has a fixed table (F-002 Q5: "Making it configurable comes later") | Product owner | Medium | Schedule at M1 |
| B-007 | Device checks DC-1 to DC-6 of F-002 (Android phone, iPhone 13; DC-6 also needs F-025), plus: does a login survive deleting and installing the app again; a release build must refuse an `http://` API address | Product owner, Security Tester | High | After the web app is complete (product owner, 2026-12-11), before any mobile release. Never count as passed before |
| B-008 | SEC-21: Moderate npm advisories in `glob` and `minimatch` (test and build tools), fixed version for `postgres:16-alpine` | Security Tester | Low | With the next Dependabot round, at the latest with F-003 |
| B-009 | Run the Playwright browser tests in CI | Architect, Developer | Medium | With F-003 |
| B-010 | The invite of the first admin expires after 30 days and the operator cannot renew it | Developer, Manager | Low | With F-025, before the first real society |
| B-011 | SEC-24 (Medium: 17 guard-rule variants and query files outside the classes) and SEC-25 (Low: audit cap per session), from F-002 security round 3. Not a sign-off blocker under ADR-008. Recommended fix before slice B (about half a day) | Security Tester, Developer | Medium | **Planned (Manager, 2026-12-12, option A of the product owner): SEC-24 in Phase 0, F-002 slice B, task S24-1 (first task, before T-13)**; fix list in `06-manager-review.md` round 2 section 5; forms not fixed go to ADR-007 "Limits" (developer), no further hunting round. **SEC-25 moved to B-004** (Phase 1) |

## 6. Risks & issues
| Date | Risk / issue | Impact | Owner | Action |
|---|---|---|---|---|
| 2026-12-10 | Milestone target dates (M0–M4) not set | Can't measure whether we are on track | Product owner + Manager | Set M0 date once the F-001 design gives an estimate |
| 2026-12-10 | Git repo has no commits yet; all files untracked (golden rule 10: commit per stage) | No history or rollback; stage work can't be reviewed by diff | Product owner | **Resolved:** initial commit `5cf8edf` made; feature branch in use |
| 2026-12-10 | CI platform not decided (no ADR covers it) | F-001 CI story can't be designed | Product owner → Architect | ADR-002: GitHub Actions (Q1 default). Product owner to confirm, and to enable branch protection on `housing_society_1` |
| 2026-12-10 | Team works on Windows; no Mac. Q2 answered: product owner has an iPhone 13 | F-001 iOS checks via Expo Go on that iPhone. iOS store builds at M2 need EAS cloud builds | Product owner | Plan EAS builds before M2 |
| 2026-12-10 | Stack lock said Spring Boot 3.x; 3.x has had no free security patches since Jun 2026 | Unpatched framework in a money app | Architect → Manager | ADR-003: move to Spring Boot 4.2.x; CLAUDE.md updated. Add a twice-yearly framework upgrade check |
| 2026-12-10 | MinIO stopped publishing free Docker images (Oct 2025) | Local S3 in compose.yaml can't be pulled | Architect / Developer | ADR-004: pick an S3-compatible image in F-001 T-2; app code uses the S3 API only |
| 2026-12-10 | Expo Go in the stores supports only the latest Expo SDK | Phone testing breaks after each SDK release until we upgrade | Developer + Manager | Upgrade within weeks of each SDK; plan EAS development builds before M2 |
| 2026-12-10 | F-001 design estimate ≈ 14 ideal dev-days (one developer), plus test and security stages | Input for the M0 date | Manager | Use when setting the M0 target |
| 2026-12-10 | Developer sandbox cannot build the backend: Java 11 on the device shell, Maven Central blocked (403) in device shell and cloud container, no Docker, `git push` (SSH) fails | F-001 T-3…T-16 cannot start; 2 of 16 tasks done | Product owner | **Resolved 2026-12-10:** backend work moved to the product owner's PC (T-3…T-9 built there, 80 tests green). The cloud/device sandbox still cannot build (re-checked 15:55): run all further dev tasks on the PC |
| 2026-12-10 | Native SQL / JDBC bypasses the society filter (SEC-1), the jar falls back to the `local` profile (SEC-2), and the soft-delete rule skips platform-level entities (SEC-11) | Cross-society leak, open API docs, or deleted users still visible once F-002 adds real data | Manager → Architect | **Decided:** all three are entry conditions for the F-002 design. SEC-7 (web security headers) is also F-002 scope |
| 2026-12-10 | GitHub does not protect `housing_society_1` (SEC-3): the repository is private on the free plan, and GitHub applies branch rules there only with a paid plan | Nothing stops a merge with a red check, a direct push or a force-push | Product owner | **Accepted by the product owner (PO-3, choice C), not fixed:** merge only when both `(pull_request)` checks are green. The Manager recommends GitHub Pro with required checks before anyone else gets write access |
| 2026-12-10 | CI cannot read pull requests on a private repository (M-6); CI results cannot be checked from here without a GitHub login | The agents cannot confirm green runs. If the fix does not work, CI fails on every pull request | Manager | **Resolved 2026-12-10:** CI is green on pull request #1 (run 48610435727). The GitHub CLI is installed and logged in on the PC, so agents with a shell can read CI results |
| 2026-12-10 | Phone checks deferred (AC-7.3, 7.5) and the web app comes first | Font, network or Expo problems on phones show up later and cost more to fix | Manager | Do the phone check in F-002, do not let it slip to M2. Keep the mobile tests running in CI |
| 2026-12-11 | Pull request #8 committed `backend/mvnw.cmd` with the wrong line endings (M-8) | A fresh checkout of `housing_society_1` shows a changed file, and git then refuses to switch branches. Agents stop when the tree is not clean | Developer | Fix as part of B-003, the first developer task of F-002. Until then, do not switch the project folder to `housing_society_1`. The F-002 branch is clean |
| 2026-12-11 | No feature in the plan covers sending real SMS. F-002 delivers codes only locally (proposed, F-002 Q1). Business SMS in India needs a DLT registration of the sending organisation first | Nobody outside the team can log in until the registration and the SMS connection are done. Allow two to four weeks for the registration | Product owner + Manager | Organisation named 2026-12-11: the product owner's own company; registration not started, no date (full-scale demo for now). Manager: **done**, F-025 |
| 2026-12-11 | Mobile device checks are deferred until the web app is complete. This replaces the action "do the phone check in F-002" of 2026-12-10 | Mobile screens of several features may pile up without ever having run on a phone | Manager | F-002 Q7 asks for the exact moment and whether an early check on the iPhone 13 is allowed. Keep the list DC-1 to DC-6 of F-002 until it is done |
| 2026-12-11 | "Configurable" permissions for committee members and tenants (section 2) are not in F-002 if the default of F-002 Q5 is accepted | The promise in section 2 has no feature | Manager | **Done:** backlog B-006, schedule at M1 |
| 2026-12-11 | F-002 design estimate: 25.5 developer days, plus test and security stages. Almost twice F-001 | M0 moves | Manager + product owner | **Decided:** tester and security tester after each slice, one final sign-off. With the fix round F-002 is about 32.25 developer days (fix round 6.75, architect 2026-12-11). Use this for the M0 date |
| 2026-12-11 | Row-level security in the database is needed before money data (ADR-007, SEC-1 part c). It is not in F-002 | Until then, a mistake in the few classes with direct SQL could show another society's data | Manager | **Done:** F-024, F-004 depends on it |
| 2026-12-11 | Staging and production refuse to start until a real SMS sender exists (F-002 AC-8.3). Q1 is answered, but not which organisation registers for DLT | No test server close to production before the SMS work | Product owner + Manager | Organisation named 2026-12-11: the product owner's own company; registration not started, no date (full-scale demo for now). Manager: **done**, F-025 |
| 2026-12-11 | Login codes (SEC-12, SEC-13): a stranger can make every code of a known number useless, and guessing over many numbers is not limited or traceable | A resident could be kept out; with 300 known numbers and 5 addresses about 36 % chance in 30 days to enter one account (calculated) | Manager → Architect → Developer | F-002 D-1 and D-2 are decided (design 14.2, 14.3); FR-1 and FR-2 build them after the answer to Q14. **They solve SEC-12 only partly:** a stranger can still use up the code requests of a number (E-10), which stays in F-025 |
| 2026-12-11 | The build rules for society isolation miss 18 of 18 new bad examples (SEC-15) | Slice B brings the first lists of people; a mistake there would not stop the build | Developer | F-002 FR-3, entry condition for slice B |
| 2026-12-11 | Behind a proxy all users share one limit of 30 codes an hour, and the setting `framework` would let anyone avoid the limit (SEC-14) | After a deployment nobody could log in, or the limit would not work | Manager | B-004 extended. Safe setting and start-up check in F-002 FR-6 |
| 2026-12-11 | Asking for 10 codes locks a number out for up to 24 hours (E-10, accepted for F-002) | With real SMS one address could block 72 people a day and send each 10 messages | Manager | Planned as part of F-025 |
| 2026-12-11 | How F-002 closes: AC-8.9 (clean machine, 30 minutes) is not tested, and no PC is known that never had the project | F-002 cannot be signed off completely | Product owner + Manager | Before the sign-off: a timed run, or the product owner says that it stays open. DC-1 to DC-6 do not block (B-007) |
| 2026-12-12 | F-002 security round 2: the build rules still miss 19 ordinary ways to write direct SQL, a query over the people of all societies, or an endpoint without a permission rule (SEC-22, Medium). `Person` and `Society` are not covered by row-level security (F-024) either | Slice B lists people; a missed query would show people of other societies | Manager → Developer | **Closed in security round 3 (2026-12-12): all 19 caught by the build; follow-up SEC-24 below.** Fix SEC-22 before slice B (as SEC-15); recorded by `GuardRailKnownGapsTest` (`knownGap_`). Also for B-004: strict start accepts `native` with `internal-proxies=.*` (SEC-14 rest) |
| 2026-12-12 | F-002 security round 3: SEC-22 closed, but 17 variants still pass the build rules (composed `@Query` with `@AliasFor`, `AbstractController`, `@RepositoryDefinition`, `Specification` with `cb.function` or a subquery over `Person`, text tricks) and no rule reads `META-INF/orm.xml` or `jpa-named-queries.properties` (SEC-24, Medium). The text rules cannot be complete; `Person`/`Society` are not covered by F-024, and any SQL that calls `set_config` can switch the RLS society. The function list refuses 10 of 45 ordinary slice-B queries | Slice B lists people; a missed form would show people of other societies; too short a list stops slice B | Manager → Developer | **Decided 2026-12-12 (product owner, option A):** S24-1 is the first task of slice B (fix list in `06-manager-review.md` round 2); the rest goes to ADR-007 "Limits" (developer), no further hunting round; F-024 design question recorded in the F-024 row; SEC-25 in B-004. Was: decide: short fix of report R3.2 (ordinary group, normalisation, longer function list) as the first task of slice B, rest to ADR-007 "Limits"; F-024 architect to decide how a change of `hsp.society_id` inside a transaction is prevented or detected. SEC-25 (Low, cap per session) to B-004 or F-010. Recorded by `GuardRailRound3KnownGapsTest` (`knownGap_`) |
| 2026-12-12 | ADR-008 requires a planned phase or batch for every backlog item; B-001 ("Later (after F-010)") and B-002 ("Design i18n in F-001", out of date since F-002 Q9) have none | Items without a date drift and break ADR-008 | Manager + product owner | Give both a phase at the next status review (mode A). B-004 and B-011 dated on 2026-12-12 |

## 7. Status log (Manager appends one line per review)
| Date | Summary |
|---|---|
| 2026-12-09 | Plan created; agent team set up. Next: F-001 project setup. |
| 2026-12-10 | F-001 Project setup started; folder + handoff created; next: Business Analyst writes 01-requirements.md. |
| 2026-12-10 | Manager status review: Phase 0, F-001 waiting on BA (01-requirements.md not written); F-002–F-023 not started; no rework loops. Raised risks: no git commits yet, CI platform undecided. Next: initial commit → BA on F-001. |
| 2026-12-10 | Manager status review (15:55): F-001 in Dev, T-1…T-9 done (9/16), 80 backend tests green on the PC. T-9 is NOT committed yet (19 changed/untracked files). HANDOFF.md latest note (15:40, BLOCKED) is out of date. Sandbox still cannot build → T-10 onward must run on the PC. Next: commit T-9 → developer T-10 on the PC. |
| 2026-12-10 | Manager review of T-9 (16:05): APPROVED on condition C-1 (commit + push). AC-4.1…4.6 covered by code + tests; 3 minor items (native-query tenancy gap, detached-entity test, stale notes). Tests not re-run by Manager (sandbox can't build). See 06-manager-review.md. |
| 2026-12-10 | Manager final review of F-001, round 1 (20:25): SENT BACK to developer for M-4 (README `mvnw` commands fail in bash, AC-1.4) and M-5. 43 of 47 ACs proven; 116 backend and 62 front-end tests green; SEC-1 to SEC-11 scheduled. AC-1.6, 7.3, 7.5 and SEC-3 wait on the product owner. Next: developer rework → manager sign-off. |
| 2026-12-10 | Manager final review of F-001, round 2 (20:42): M-4 and M-5 verified and closed. 44 of 47 ACs proven; 116 backend and 62 front-end tests green. NOT signed off: PO-1 to PO-4 wait on the product owner, none done, deferred or accepted. Next: product owner → manager sign-off. |
| 2026-12-10 | Manager final review of F-001, round 3 (21:57): M-5 verified and closed. Product owner answers recorded: AC-1.6, 7.3 and the phone part of 7.5 deferred to F-002 (not passed), repository private, web app first and then mobile, PO-3 not answered. 43 of 47 ACs proven, 3 deferred, 1 open; 116 backend and 62 front-end tests green. SENT BACK to developer for M-6 (CI on pull requests in a private repository, AC-8.1). Next: developer rework → manager sign-off round 4. |
| 2026-12-10 | Manager final review of F-001, round 4 (22:32): SIGNED OFF ON CONDITION, not marked Done. M-6 fix checked; secret scan clean locally; front-end CI steps pass on Linux (62 tests). 43 of 47 ACs proven, 3 deferred to F-002, AC-8.1 waits for CI on the pull request. New minor item M-7 added to B-003. Next: product owner opens the pull request, answers PO-3 and merges if green → Manager marks Done → F-002. |
| 2026-12-10 | Manager closed F-001, round 5 (23:52): **DONE**. The product owner merged pull request #1; CI on it is green (run 48610435727), which proves AC-8.1 and closes M-6. 44 of 47 ACs proven, 3 deferred to F-002. PO-3 answered with C: SEC-3 is an accepted risk. New backlog item B-005 (Dependabot). Next: Business Analyst on F-002. |
| 2026-12-11 | Manager update (00:06): Dependabot pull requests #2 to #8 were merged from the product owner's account. `housing_society_1` is at `7273c37` and CI is green. New minor issue M-8 (line endings) added to B-003. F-001 stays Done. Next: Business Analyst on F-002. |
| 2026-12-11 | Manager review of F-002 slice A: SENT BACK for a fix round before slice B. 33 of 42 slice A ACs met; 0 Critical, 0 High. F-002/BUG-2 ruled: fix. Architect decides D-1 to D-5, developer builds FR-1 to FR-11 (6.25 days), then a re-check of only these points. Added F-024 (row-level security), F-025 (SMS), B-006 to B-010; B-003 closed, B-004 extended. Next: architect. |
| 2026-12-12 | Product owner decision (ADR-008): delivery by phase. Features built in dependency-ordered batches of two to four inside a phase; one phase-end test run and one Manager sign-off per phase. Only Critical and High security findings, and Critical or Major defects, block sign-off; Medium and Low go to the backlog. Per-feature unit and integration tests stay. SEC-24 and SEC-25 do not block; logged as B-011. Changes in CLAUDE.md §4 and §5, ADR-008, manager agent section D. |
| 2026-12-12 | Manager decision after F-002 security round 3 (06-manager-review.md round 2): round 3 APPROVED (no Critical or High; SEC-22 and SEC-23 closed; the developer's four deviations confirmed; GuardRail tests re-run green by the Manager; CI run 48938111379 green). SEC-24 option A (product owner): S24-1 is the first task of slice B, no further hunting round, the rest to ADR-007 "Limits" (developer). SEC-25 into B-004 (Phase 1). B-011 planned in Phase 0, F-002 slice B. F-024 design question (Person/Society, set_config) recorded. F-002 not Done; DC-1 to DC-6 and AC-8.9 not passed. Next: developer, slice B. |
