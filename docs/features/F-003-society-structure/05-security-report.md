# F-003 Society structure & residents: Security report (slices 0 and A, T-1 to T-18; slice B from section 8; slice C and End from section 9)
**Author:** security-tester · **Date:** 2026-12-13 · **Build/commit:** `e197be0` (CI run 49011863667 green) plus my test file `SecurityStructureIT` · **Round:** 1 (slices 0 and A)

## Verdict: PASS WITH RISKS
- **0 Critical, 0 High, 0 Medium, 2 Low** (`F-003/SEC-1`, `F-003/SEC-2`). Under ADR-008 nothing blocks. Both are a few lines; I recommend them **with slice B** (first developer task of slice B, together with BUG-1 to BUG-4).
- **Numbering:** new findings are numbered per feature, `F-003/SEC-n`, like the tester's `F-003/BUG-n`. The project-wide numbers SEC-1 to SEC-31 stay F-002's.
- **B-012 items closed (Ran, Test, Read):** SEC-26, SEC-27, SEC-30 closed; SEC-28 closed for the application (no value in any log line), with one residual weakness (`F-003/SEC-2`); O-S1 holds on every name field. SEC-29 and SEC-31 stay as planned (F-025, B-004); SEC-31 is not made worse.
- **Society isolation holds (Ran, Test):** a second society never reads or changes the first one's profile, wings or flats; unique codes and numbers are per society (no "already used" oracle across societies); ids, `societyId`, `label`, `occupancy` and `hasHistory` in a body are ignored; the database itself refuses a flat that points to a wing of another society (composite foreign key). Slice A fits F-024 (society id on every new table, `UNIQUE (id, society_id)`, composite keys).
- **PAN and GSTIN:** only Society Admin and Treasurer get them; Committee, Owner, Tenant, Family member and a Committee+Owner get null; a Treasurer who loses the role gets null on the very next request with the same token. They are in no audit row, no log line, no list, no OpenAPI example, no error answer.
- **Not passed, not touched:** DC-1 to DC-7, F-002 AC-8.9 (no phone check). Slices B, C and End are not built and not tested.

**How to read the results.** **Ran** = I ran it against the jar of `e197be0` on my own database `hsp_f003_sec` (`local` profile, Mailpit codes, invented data; created and dropped) or in CI logs. **Test** = an automated test, which I ran. **Read** = only read in the code.

## 1. Checklist
| # | Area | Result | Notes |
|---|---|---|---|
| 1 | Access control / IDOR | Pass | Ran, Test (section 3.1). Every new endpoint has `@PreAuthorize` with the permission of design 7.1; writes re-check the caller after the society lock (`CallerCheck`); `/society` takes the society from the session only |
| 2 | Authentication | Pass | No change to login or sessions in this round. All 12 new paths give 401 without a login (tester's test, re-run). A role change works on the next request of the same token (my test) |
| 3 | Injection | Pass | Ran: search with `' or 1=1 --`, `%`, `_`, `\` finds nothing; sort only by the listed names (`wing.society.id`, `societyId`, `number;select`, `shareCertificateNo`: 400). All queries are JPQL with parameters (Read `FlatRepository`, `MemberRepository`); LIKE escaping on flat search; `MobileSearch` puts only digits into a pattern |
| 4 | Input validation / mass assignment | Pass, with `F-003/SEC-1` | Records as DTOs, unknown fields ignored (Test). Name fields: O-S1 holds (tester's 17 characters on every field, my re-run). **The two e-mail fields** have no `@SafeText` (`F-003/SEC-1`). Area with exponent `1e999999999`, `1e-999999999`, 900 digits: 400 at once (Test) |
| 5 | Sensitive data / PII / secrets | Pass, with `F-003/SEC-2` | PAN/GSTIN as above. Numbers in logs: 0 in my live run (32 duplicate races), 0 in the CI backend log of the red e2e run. gitleaks in CI green; no secret in the new code (Read) |
| 6 | Payments | N/A | No money in slices 0 and A |
| 7 | File uploads | N/A | Import is slice C |
| 8 | Rate limiting | Pass (unchanged) | No new public endpoint. 20 MB JSON body on `POST /wings`: 400 after 0.4 s (Ran); SEC-31 stays in B-004, not worse |
| 9 | Headers, CORS, mobile token storage | Pass | API answers of `/society`: `Cache-Control: no-cache, no-store, …`, `X-Content-Type-Options: nosniff` (Ran). Web headers apply to `/(.*)`, so to `/society`, `/wings`, `/flats` (Read `next.config`). No new HTML sink (`dangerouslySetInnerHTML`: 0, Read). No new local storage on web or mobile (Read) |
| 10 | Dependencies | Pass | `pnpm audit` (all levels): no known vulnerabilities (Ran 2026-12-13). CI on `e197be0`: osv-scanner on the Maven SBOM (122 packages) "No issues found"; `pnpm audit --audit-level moderate` clean. Images pinned (`postgres:16.16-alpine`, B-008) |
| 11 | Audit trail | Pass | Wing and flat create, change, delete: one row each with actor (person id), society id, target; wing code and name with from and to; flat with label, old label, old and new area (Test). Profile: field names only (Test). SEC-27 closed (Test `SecuritySliceBIT`) |

## 2. Findings
| ID | Severity | Title | Proof | Recommended fix | When |
|---|---|---|---|---|---|
| **F-003/SEC-1** | Low | The two e-mail fields accept hidden, direction and control characters | `PUT /society` with `email` `off‮ice@lotus.example` (right-to-left override), `off​ice@…` (zero-width space), `office@lo​tus.example`, `off⁦ice@…` (isolate), `off­ice@…` (soft hyphen), `‮office@…`, `off\u0085ice@…` (**NEL, a control character, group Cc**): all **200**, stored as sent, and every member (Tenant tested) reads it in `GET /society`. `PUT /me` `email` (F-002) passes the field checks the same way (`off‮ice@…` reaches the version check, 409). Line breaks and NUL are refused (400). Cause: `@Email` allows any character from U+0080 in the local part; `SocietyProfileUpdate.email` and `UpdateMeRequest.email` are the only free-text fields without `@SafeText` (Read). Effect: the society e-mail that every resident sees can be shown reversed or carry hidden text (a resident may write to an address that is not the one he reads); F-010 will send mail to these addresses. **Test:** `SecurityStructureIT.knownGap_theSocietyEmailAcceptsHiddenAndDirectionCharacters` | Add `@SafeText` to `SocietyProfileUpdate.email` and `UpdateMeRequest.email` (and the TypeScript twin in `packages/shared/validation`), one line each; then turn the `knownGap_` test round (expect 400 with a field error on `email`) | **With slice B** (first task, with BUG-1 to BUG-4). At the latest before F-010 sends any e-mail |
| **F-003/SEC-2** | Low | The SEC-28 log setting names a logger Hibernate 7 no longer uses, so one of the two protections is not in effect | `application.yml` switches off `org.hibernate.engine.jdbc.spi.SqlExceptionHelper`, but Hibernate 7 writes the database error under `org.hibernate.orm.jdbc.error`. **Ran:** 16 parallel creates of one wing code and of one flat number: 1×201 and 15×409 `DUPLICATE_VALUE` each (never 500), and **60 WARN lines** of `org.hibernate.orm.jdbc.error` (`HHH000247 … SQLState: 23505` and `ERROR: duplicate key value violates unique constraint "ux_wing_code"`). No value is in them **only** because the driver setting `logServerErrorDetail=false` drops PostgreSQL's `Detail` (0 lines with `Detail:` or `Key (`). If that one setting is lost (a profile that sets its own `data-source-properties`, a URL parameter), full mobile numbers of an invite race are back in the log (SEC-28). **Test:** `SecurityStructureIT.knownGap_theDatabaseErrorTextOfADuplicateStillReachesTheLogUnderTheHibernate7Category` | Set `logging.level.org.hibernate.orm.jdbc.error: "OFF"` in `application.yml` (keep the old line or remove it); `GlobalExceptionHandler` already logs the constraint name, unhandled errors keep their stack trace. Then turn the test round (no line of that logger, still no `Detail:`). The database part (PostgreSQL `log_error_verbosity = terse`) stays in B-004 | **With slice B** (one line). No personal data leaks today, so later is acceptable; B-004 at the latest |

### Observations (no finding)
- **O-F3-1 (for slice C, export):** `shareCertificateNo`, `registrationNo`, `addressLine2`, `locality` and the e-mail have `@SafeText` without the first-character rule, so they may start with `=`, `+`, `-`, `@` (Read; the tester's names-start test covers only the name fields). Wing codes and flat numbers cannot (their patterns start with a letter or digit), so labels are safe. The slice C export must write every cell as a text cell (never `setCellFormula`, G-F3-4) and neutralise a leading `=`, `+`, `-`, `@`, tab or CR in **every** text column, as the O-S2 note in the plan asks; the slice C security test should export a flat with share certificate `=1+1`.
- **O-F3-2 (CI, B-009):** the workflow uses no secret (`permissions: contents: read`, actions pinned by hash, the `local` profile's marked local key). The `e2e-failure` artifact of the red run 48980863521 (Ran: downloaded, searched, deleted) holds Playwright traces with bearer tokens, the renewal cookie and login codes **of the throw-away CI stack** and invented names and numbers; the backend log in it has 0 full numbers and 0 `Detail` lines. The repository is private and the tokens die with the runner, so no real exposure. It is kept 90 days (expires 2027-03-12). Recommendation: `retention-days: 7` on the two `upload-artifact` steps of the `e2e` job, and never run this job against a shared or real environment with artifacts on. Backlog, any time (or with B-004).
- **O-F3-3 (slice B):** `CallerCheck.requireStillAllowed` returns the `Member` entity to other modules (the flat module ignores it today). G-F3-2 (slice B) must also cover `Member` setters called through this return value; simpler: return nothing.
- **O-F3-4 (slice B, SEC-26 on flats):** in slice A the flat search matches labels only, so a full number finds nothing (tester's test). Slice B adds the number of linked people: it must call `MobileSearch.pattern(text, caller.can(PEOPLE_VIEW_MOBILE))`, and the slice B security round must repeat the SEC-26 guess test on `/flats?search=` as a Committee member.
- **O-F3-5 (design note):** `PUT /society` without `pan`/`gstin` clears them. Correct today, because only the Society Admin writes and he sees them. If `SOCIETY_EDIT` is ever given without `SOCIETY_VIEW_TAX`, the form would wipe them; keep the two permissions together.
- **BUG-2 from the security side: no effect.** `@SafeText` checks the first character on the stripped text and the stored text is stripped, so `"  =x"` is refused and `"  A  "` only breaks the 2-character length rule (data quality). The same holds for wing names and flat numbers (`\s*` in the patterns, stripped before storing).
- The `GSTIN` and e-mail accept values without checksum or real domain (tester's observation): data quality, not security.
- **O-F3-6 (test, not security):** the CI `e2e` job of my commit `f5b1c21` (run 49014229682, attempt 1) failed once in the developer's `web/e2e/structure.spec.ts:28`: `getByTestId('society-name')` matched two elements, the header's society name (`AppShell.tsx:25`) and the profile's (`SocietyScreen.tsx:96`). It passes only when the header renders later than the profile, so it depends on timing. My commit changed no web code. Fix in the test (`page.getByRole('main').getByTestId('society-name')`) or give one of the two its own test id; for the developer with BUG-1 to BUG-4.

## 3. What I tried
### 3.1 Access control and society isolation
| Check | Result | How |
|---|---|---|
| Society B admin on A's wing and flat: GET, PUT, DELETE, create a flat in A's wing, move B's flat into it, `wingId` and search filters of A, `PUT /society` | 404 with the same body as a missing id; lists show only own data; A unchanged | Test (tester's `StructureTesterIT`, re-run) |
| Wing code `a` and flat `101` in B while A has `A` and `101` | 201 in B: unique values are per society, no cross-society "already used" answer | Test (mine) |
| Body with `societyId` of A, `id` of A's wing, `label`, `occupancy: RENTED`, `hasHistory: true` | Ignored: new id, B's society, label `a-101`, `VACANT`, `false`; A still has 1 wing and 1 flat | Test (mine) |
| Database: a flat row of society B pointing to a wing of society A (insert by SQL, as a bug would) | Refused by `fk_flat_wing (wing_id, society_id)` | Test (mine) |
| Deleted wing and flat: GET, PUT, a new flat in the deleted wing, the list | 404 everywhere, list empty | Test (mine) |
| Role × endpoint matrix (6 roles, own and other society) | As design 7.1 | Test (`FlatPermissionMatrixIT`, re-run), Read `RolePermissions` |
| Treasurer, Committee, Owner writing `PUT /society` | 403, version unchanged | Test (mine) |
| `SocietyService.nameOf(id)`, `areaBasisOf(id)` take an id | Called only with `caller.societyId()` (Read); name and area basis only, no PII | Read |

### 3.2 PAN and GSTIN (AC-2.3, design 7.4)
Ran and Test: Admin and Treasurer see both; Committee, Owner, Tenant, Family member, Committee+Owner get `null`. Demoting the Treasurer in the database hides them on the next request with the same token. A bad PAN gives a field error that does not repeat the value sent. Audit row `SOCIETY_PROFILE_CHANGED` holds field names only (no PAN, GSTIN, address). The whole log of the test run (MockMvc's own printout of bodies left aside) has no PAN or GSTIN. `packages/shared/api/openapi.json` has no example value for them (Read). The web and mobile screens show them only with `SOCIETY_VIEW_TAX` (Read `SocietyScreen.tsx`, both).

### 3.3 B-012 items
| Item | Status | Evidence |
|---|---|---|
| SEC-26 (people search) | Closed | Read `MobileSearch`: without `PEOPLE_VIEW_MOBILE` only 4 digits or fewer, matched at the end; `SecuritySliceBIT.aCommitteeMemberCannotConfirmAGuessedFullNumber` (re-run); tester's live probe of all forms. Flats: O-F3-4 |
| SEC-27 | Closed (F-002 part) | `SecuritySliceBIT.aChangeOfTheFlatLabelAloneWritesAnAuditRowWithFromAndTo` (re-run). Link part: slice B |
| SEC-28 | Closed for the application; `F-003/SEC-2` residual | `ConstraintErrorsIT` (re-run); my live races; CI backend log |
| SEC-30 | Closed | `AuditedEntity` `Style.RANDOM`; every other id `UUID.randomUUID()` (Read, the only generator); `SecuritySliceBIT.entityIdsAreRandom…` (re-run) |
| O-S1 | Holds on every name field | `TextRules` refuses Cc, Cf, Zl, Zp, lone surrogates; joiners only between Devanagari letters (Read); `NameTextRulesIT`, `TextRulesTest` (48), tester's 17 characters on every field (re-run). E-mail: `F-003/SEC-1` |

### 3.4 Guard rails (G-F3-1) and slice A's new code
- **G-F3-1** catches what the design says: `SocietyRepository` outside `com.hsp.society.service` fails (`GuardRailBadExamplesTest.theSocietyRepositoryOutsideTheSocietyServiceIsRefused`, re-run). It does not block real code: production users are `SocietyService` and `SocietyProfileService` only; `FirstSetupService` uses `SocietyStore` (already on the direct-SQL list). Test helpers are not production classes. The bad example in `society.badexamples` instead of `flat.badexamples` (developer deviation 2) proves the same rule; accepted. No new hunting round (SEC-24 option A).
- **New code, no cross-society path (Read):** `WingRepository`, `FlatRepository` extend `HspRepository` on `BaseEntity` entities (`@TenantId`); `FlatRepository.search` and `countPerWing` are JPQL on `Flat` and get the tenant filter; `SocietyProfileService` loads only `caller.societyId()`; `CallerCheck` reads the caller's own member (tenant filtered); `FlatUsage` returns constants today; `MobileSearch` is pure. No new direct SQL, entity-manager use, `runAsPlatform` or query function.
- **V9, V10 and F-024:** `wing` and `flat` have `society_id NOT NULL` with the zero-id check, `UNIQUE (id, society_id)`, `fk_flat_wing (wing_id, society_id)`; unique indexes are per society (`ux_wing_code` on `(society_id, lower(code))`, `ux_flat_number` on the wing). V9 only adds columns with CHECKs to `society` (a platform table, so outside RLS, as F-024 must decide). Fits F-024.
- **Wing code change and flat delete:** a code change writes `WING_CHANGED` with from and to, and labels are computed when read, so nothing else changes (Read, tester's test). Flat delete is a soft delete with a `FLAT_DELETED` row keeping the label; "delete with history" cannot be triggered until slice B (`FlatUsage.hasHistory` is false), so its check belongs to the slice B round.

### 3.5 Requests and logs (Ran, own database `hsp_f003_sec`)
16 parallel identical wing creates and 16 flat creates: one 201, fifteen 409 `DUPLICATE_VALUE`, never 500. 20 MB JSON on `POST /wings`: 400 in 0.4 s. 8,000-character search: 400 (header too large). 303-line backend log: 0 full numbers, 0 `Detail:`, 0 `Key (`, 0 search texts (the request log has no query string).

## 4. Security tests added
`backend/src/test/java/com/hsp/flat/SecurityStructureIT.java` (9 tests, all pass; no developer or tester test changed):
- `knownGap_theSocietyEmailAcceptsHiddenAndDirectionCharacters` (`F-003/SEC-1`) and `knownGap_theDatabaseErrorTextOfADuplicateStillReachesTheLogUnderTheHibernate7Category` (`F-003/SEC-2`): pass while the gap is open, turn red when it is fixed; then turn them round and drop the prefix.
- `panAndGstinReachOnlyAdminAndTreasurerAndNeverTheAuditLogOrTheServerLog`, `aTreasurerOrCommitteeMemberCannotWriteTheProfileAndAFieldErrorNeverEchoesTheValue`, `theSocietyEmailRefusesLineBreaksAndControlCharacters`, `aWingCodeOrFlatNumberOfAnotherSocietyIsNoOracleAndIdsInTheBodyAreIgnored`, `theDatabaseRefusesAFlatThatPointsToAWingOfAnotherSociety`, `aDeletedWingOrFlatIsGoneForEveryPathAndEveryWriteIsAuditedWithActorAndSociety`, `anAreaWithAHugeExponentIsRefusedAtOnce`: protect what holds today.
- The probe script (Node, codes from Mailpit) stayed in my scratch folder, outside the repository.

## 5. Runs
| Run | Result |
|---|---|
| `SecurityStructureIT` alone | 9 of 9 pass |
| Targeted: `SecuritySliceBIT`, `ConstraintErrorsIT`, `FlatPermissionMatrixIT`, `NameTextRulesIT`, `SecurityStructureIT`; guard rail and architecture tests, `TextRulesTest` | 24 integration and 135 unit tests, 0 failed, `BUILD SUCCESS` |
| Live probes against the jar of `e197be0` on `hsp_f003_sec` | about 80 requests (3.5), no 500; database dropped, server stopped |
| `pnpm audit` (all levels) | no known vulnerabilities |
| CI run 49011863667 on `e197be0` | backend (osv-scanner: no issues; `pnpm audit` clean), frontend, e2e: success |
| CI run 49014229682 on my commit `f5b1c21` | attempt 1: backend (with my 9 tests) and frontend success, e2e 55 passed, 1 failed (O-F3-6, timing); attempt 2 (failed job re-run): **all three jobs success** |

No browser run was needed (the tester's 56 Playwright tests cover the screens; I read the code for HTML sinks and storage), so no screenshot changed. Database `hsp` untouched; `hsp_f002_dev` and `hsp_f002_web` untouched.

## 6. Not tested
A real phone (DC-1 to DC-7), F-002 AC-8.9; slices B, C, End (not built); OWASP ZAP; the PostgreSQL server log (B-004); timing differences.

## 7. Self-verification
| Instruction | Status | Evidence |
|---|---|---|
| Read CLAUDE.md, 04-test-report, 02-design section 7 and ADR-007 amended (7.3), 03-dev-notes, F-002 SEC-26 to 30 and O-S1 | ✅ | sections 3.3, 3.4 |
| Branch `feature/F-003-society-structure`, own database, never `hsp`; screenshots | ✅ | 3.5, 5 (no browser run, no screenshot changed) |
| SEC-26 on people and flats search | ✅ people closed; flats: nothing to find in slice A, O-F3-4 for slice B | 3.3 |
| SEC-27, SEC-28 log, SEC-30 ids | ✅ (SEC-28 residual `F-003/SEC-2`) | 3.3, 2 |
| O-S1 in every name field | ✅ names; e-mail `F-003/SEC-1` | 3.3, 2 |
| PAN and GSTIN exposure (roles, logs, audit, lists, OpenAPI, errors) | ✅ | 3.2 |
| Society isolation, profile written by society B's admin | ✅ | 3.1 |
| G-F3-1 catches the design case, does not block real code; new code fits F-024 | ✅ | 3.4 |
| Wing code change, flat delete with history, request size, BUG-2, B-009 CI job and artifact | ✅ (history check: slice B) | 3.4, 3.5, O-F3-2, observations |
| Dependency audit | ✅ | checklist 10 |
| Per finding: when and where | ✅ | section 2, column "When" |

## (Slices 0 and A, past) START NEXT AGENT
| | |
|---|---|
| **Next agent** | `manager` |
| **Feature** | F-003 Society structure & residents, slices 0 and A, folder `docs/features/F-003-society-structure/` |
| **Branch** | `feature/F-003-society-structure` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: `04-test-report.md` (PASS WITH MINOR ISSUES) and `05-security-report.md` (PASS WITH RISKS, 0 Critical or High) exist, pushed |
| **Command** | `/next-step F-003` |
| **Waiting on you** | The slice decision (design 9.2) and D-1, D-2, so that the developer can start slice B; whether `F-003/SEC-1`, `F-003/SEC-2` and BUG-1 to BUG-4 go into the first slice B task (my recommendation) |

**Copy-paste prompt:**
> Use the **manager** agent for **F-003 Society structure & residents**, review of **slices 0 and A** after the security stage (`docs/features/F-003-society-structure/`).
> 1. Read first: `CLAUDE.md` → `05-security-report.md` (verdict, section 2 with "When", observations) → `04-test-report.md` (BUG-1 to BUG-4) → `03-dev-notes.md` → `02-design.md` section 9.2 (slices) → `docs/decisions/ADR-008-phase-delivery-and-blocking-rule.md` → the latest note in `HANDOFF.md` (security-tester → manager, 2026-12-13).
> 2. Work on branch `feature/F-003-society-structure` (`git switch feature/F-003-society-structure`, working tree clean). Never commit to `housing_society_1`.
> 3. Check before starting: `05-security-report.md` exists with no Critical or High; plan status of F-003 starts with "Security done" for slices 0 and A; CI green on the last commit. If any is false, stop and report BLOCKED.
> 4. Your task: review slices 0 and A, record the slice decision and D-1, D-2 (with the product owner), and place every open item: `F-003/SEC-1` and `F-003/SEC-2` (Low, recommended with the first slice B task), BUG-1 to BUG-4 (Minor), observations O-F3-1 (slice C export), O-F3-2 (CI artifact retention, backlog), O-F3-3 and O-F3-4 (slice B) → deliver `06-manager-review.md` (slices 0 and A) and the updated `PROJECT_PLAN.md`, committed and pushed.
> 5. Focus on: the slice decision so the developer can continue with T-19; B-012 is closed except the residual `F-003/SEC-2`. Watch out: DC-1 to DC-7 and F-002 AC-8.9 are not passed; slices B, C, End are not built or tested; F-003 is not Done.
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block (next: `developer` for slice B once the decision is recorded).


---

# 8. Slice B (T-B0 to T-25 plus rework of BUG-6, 7, 9, 10): households, transfer, end-preview, My flat, link proposals

**Author:** security-tester · **Date:** 2026-12-13 · **Build:** branch tip `ac9e5d8` plus my test file `SecuritySliceBIT` · **Round:** 2 (slice B)

## 8.0 Verdict (slice B): PASS WITH RISKS
- **0 Critical, 0 High, 1 Medium, 1 Low** (`F-003/SEC-3`, `F-003/SEC-4`). Under ADR-008 **nothing blocks slice B**. Medium goes to the backlog (phase in the table), Low can ride with the next developer task.
- The five focus items hold. Own household only, session end (BR-11), neutral not-found across societies and the new fields (`addedByName`, `addedOn`, `memberStatus`) are clean. The two findings are about the **D-1 neutral answer itself** (what the answer still tells).
- `F-003/SEC-1` and `F-003/SEC-2` (slice A) are fixed in T-B0 (`a40d5f0`): the two former `knownGap_` tests in `SecurityStructureIT` now assert the fix and pass (Test, 11 of 11).
- **How to read:** **Test** = automated test I ran, on a Testcontainers PostgreSQL (a fresh, throw-away database per run; the `hsp` database was not touched, and I started no server). **Read** = code only. I did not run a live jar this round: the integration tests call the real controllers, filters, Spring Security, services and a real PostgreSQL through MockMvc, so they exercise the same code path. Timing differences were **not measured** (see 8.4).

## 8.1 The five focus items
| # | Focus | Result | Evidence |
|---|---|---|---|
| 1 | Authentication and role on every endpoint; own flat and household only; admin limited to own society | ✅ | **Read:** all 14 endpoints of `HouseholdController`, both of `LinkProposalController` have `@PreAuthorize("hasAuthority('RESIDENTS_MANAGE')")` (Society Admin only, `RolePermissions.java:38`); `MyFlatController` uses `MY_FLAT` (read) and `HOUSEHOLD_FAMILY` (Owner, Tenant) for the two writes. Every write calls `begin` (society lock, `CallerCheck.requireStillAllowed` re-reads status and roles, flat by id) or `beginResident` (own current link to the flat, family member gets 403). The member id is always `caller.memberId()` from the session; no request carries a member or society id of the caller. **Test:** `HouseholdPermissionMatrixIT` (all roles x all endpoints, 4 rows run, 0 failed) and `SecuritySliceBIT.aHouseholdSeesOnlyItselfAndTheNewFieldsCarryNothingOfOthers`: a tenant gets 403 on `end-preview` and on `GET /flats/{id}`; a tenant ending the owner household's family link: 404; a family member adding or ending: 403; the neighbour's owner ending a link of flat 1 through his own flat path or through flat 1: 404; links of flat 1 unchanged afterwards (count 4). Without a token: 401 (tester's matrix, re-run) |
| 2 | BR-11: the sessions of a person whose link ends | ✅ | **Read:** `ResidentAccessService.applyResidentRoles` sets `DEACTIVATED` when the last role goes and publishes `AccessEnded`; `AccessEndedListener` calls `endAllSessions` in the same transaction (`update login_session set ended_at ... where person_id` for every device). `SessionAuthenticator` reads session and access from the database on every request (no cache), so the access token dies with the next request; `SessionService.renew` also refuses (`ACCESS_ENDED`, and a session with `ended_at` is refused first). **Test:** `SecuritySliceBIT.aTransferEndsTheSessionsOfTheOldOwnerHouseholdAndKeepsThoseOfAPersonWhoStays`: after a transfer the old owner's web and mobile tokens and his family member's token get 401, `end_reason = LAST_LINK_ENDED`, 0 open sessions, member `DEACTIVATED`; an owner who still has another flat keeps his session and sees one flat. `aResidentEndingAFamilyMemberEndsThatPersonsSessionsAndNobodyElses`: the family member's session ends, the head's does not |
| 3 | D-1 neutral answers, no account enumeration | ⚠️ | **Test:** `aResidentGetsTheSameAnswerForEveryNumberThatIsAlreadyInHsp`: five numbers (neighbour's flat in own society, a person of another society, a Deactivated person, an Invited person, a committee person with no flat) give the same 409, the same JSON (`MOBILE_NOT_AVAILABLE`, apart from request id), and no name or number in the body. `anIdOfAnotherSocietyAnswersLikeAnIdThatDoesNotExist`: a member id or flat id of another society gives a 404 with the same body as a random id. **But** the answer still separates "registered somewhere in HSP" (409) from "not registered" (201 and a new Invited person), without limit: `F-003/SEC-3`; and the flat's other household can be told apart: `F-003/SEC-4` |
| 4 | Society isolation | ✅ | **Read:** `FlatLinkRepository`, `FlatRepository`, `TenancyRepository`, `MemberRepository` are `HspRepository` on `BaseEntity` (`@TenantId`), so every JPQL and `findById` carries the society; `ResidentAccessService.summaries` and `findMemberIdByMobile` go through the same filter (a person of another society is simply absent). The only global lookup is `PersonRepository.findByMobile` (platform table by design, ADR-007) and its result is used only to decide the neutral answer. **Test:** the tester's `societyBCannotReachOrChangeAnythingOfSocietyAThroughAnyNewEndpoint` (re-run, all 16 paths 404), `SecuritySliceBIT.anIdOfAnotherSocietyAnswersLikeAnIdThatDoesNotExist`, DB constraints `fk_link_added_by (added_by_member_id, society_id)` and the composite keys of V11 (Read) |
| 5 | `addedByName`, `addedOn`, `memberStatus` expose only the caller's own household | ✅ | **Read:** `LinkQueryService.views` fills them from the links it is given; `MyFlatService.build` passes only `own` (links of the caller's household, `l.getHousehold() == mine.getHousehold()`). `addedByName` is the name of the member who added the link, looked up in the same society; `memberStatus` is `PeopleMapper.status` (Active / Invited / Deactivated word). The other household appears only as `primaryOwnerName` / `primaryTenantName` and masked number, as design 3.5 allows. **Test:** `aHouseholdSeesOnlyItselfAndTheNewFieldsCarryNothingOfOthers`: the tenant's whole answer contains his household and the owner's name, but not the owner's family member, the neighbour, or any full number of anybody else; a family member sees no full number at all; `household[*].addedByName` is only the admin's name (the person who added); `memberStatus` only `ACTIVE`/`INVITED`. **Read, web and mobile:** `HouseholdsSection.tsx`, `MyFlatScreen.tsx` show the values as React text (0 `dangerouslySetInnerHTML` in `web/src` and `mobile/src`), no new storage |

## 8.2 Findings
| ID | Severity | Title | Proof | Recommended fix | When |
|---|---|---|---|---|---|
| **F-003/SEC-3** | Medium | A resident can probe unlimited mobile numbers for "is in HSP" and can create invited people at will | `POST /my-flats/{flatId}/family` (Owner or Tenant, `HOUSEHOLD_FAMILY`): a number that exists anywhere in HSP (own society, other society, Deactivated, Invited) gives **409 `MOBILE_NOT_AVAILABLE`**, every other number gives **201** and a new Invited person is created in the caller's society with a link (`LinkCommandService.addFamilyAsResident:437-461`, `PeopleCommandService.refuseNumberInUse:305-318`). So D-1 hides *who* the person is, but not *whether* the number is registered, and the probe has no rate limit (SEC-31 / B-004 is still open) and is repeatable: end the family link (`/family/{id}/end`) and the slot is free again (`hsp.flat.max-family-per-household` = 20 limits only successes, not the 409 probes). Side effect for a number that is free: a person record is created for it, which blocks the real owner of that number from being invited elsewhere (the number is unique across HSP) until an admin removes it. **Test:** `aResidentGetsTheSameAnswerForEveryNumberThatIsAlreadyInHsp` (409 for all five existing kinds, 201 for the fresh number, identical 409 bodies) | (a) Rate limit this endpoint per caller (for example 10 new family members and 20 refused tries per day per resident and per society, with an audit row when the limit is hit); (b) audit the refused tries (`FAMILY_ADD_REFUSED`, actor, no number) so an abuse can be seen; (c) optional, later: let the new family member confirm by his own code before his number is reserved (F-010 notification work). Do not remove D-1 | **Backlog: Phase 1 end, together with B-004 / SEC-31** (rate limiting). Nothing sends a message to the number yet (BR-17), so the harm today is enumeration and number blocking only |
| **F-003/SEC-4** | Low | The "already in this flat" answer tells a tenant (or owner) who is in the other household | The check in `addFamilyAsResident` compares the number with **all** current links of the flat, not only the caller's household: `current.stream().anyMatch(l -> l.getMemberId().equals(existing))` (`LinkCommandService.java:443-447`). A tenant who sends the number of a family member of the owner household gets **409 `ALREADY_LINKED`**; a stranger's number gets `MOBILE_NOT_AVAILABLE`. The tenant therefore learns which numbers live in the owner household (only the primary owner's masked number is meant to be visible to him, design 3.5). **Test:** `SecuritySliceBIT.knownGap_aTenantLearnsWhoIsInTheOwnerHouseholdByTryingNumbers` (passes while the gap is open) | Limit the "already linked" answer to the caller's own household (`l.getHousehold() == mine.getHousehold()` and the same tenancy); everything else gets the neutral answer. Then turn the test round (expect `MOBILE_NOT_AVAILABLE`) | **Next developer task of F-003 slice B or C** (a one-line change plus the test); at the latest before phase end |

### Observations (no finding)
- **O-F3-7 (accepted risk, B-014):** the **admin's** answers `MOBILE_IN_USE` (with name and member id of a person of his own society) and `MOBILE_NOT_AVAILABLE` (other society) differ, so an admin can tell "in my society" from "elsewhere in HSP". Design 7 lists this as an accepted risk (same bit as F-002). Residents do not get it.
- **O-F3-8:** `endPreview` takes no society lock and no `CallerCheck`: it only reads, behind `RESIDENTS_MANAGE`, and returns names (no number) of people who would lose access; the full number of the ending links is shown only with `PEOPLE_VIEW_MOBILE`. Fine.
- **O-F3-9:** `LinkProposalService.confirm` reads the person (`requireUnlinked`) before `begin` takes the society lock. The member version in the request makes a changed person fail with 409, and the link is written under the lock, so I found no way to abuse it; for tidiness take the lock first.
- **O-F3-10:** a link to an existing member can be made with `reactivate: true` for a person an admin deactivated by hand (F-002). It needs `RESIDENTS_MANAGE`, which only the Society Admin has, the same person who may reactivate in F-002. No privilege gain.
- **O-F3-11 (BR-11 coverage):** the sessions end on the three paths that remove the last role: `transfer`, `endLink`/`moveOut`, `endFamilyAsResident`, and on `removeByMistake` through `syncRoles` (Read). `correctDates` and `makePrimary` change no role and end nothing, correctly.
- **O-F3-4 (flat search, from slice A): closed.** `FlatQueryService:78` uses `MobileSearch.pattern(text, caller.can(PEOPLE_VIEW_MOBILE))`. **Test:** `aCommitteeMemberCannotFindAFlatByAFullNumberButTheAdminCan` (full number and 10-digit national number find nothing for the Committee member, find the flat for the Admin; the Committee member's flat details contain no number).
- **O-F3-3 (`CallerCheck` returns nothing): closed** (Read: `requireStillAllowed` is `void`).

## 8.3 Checklist (slice B scope: items 1, 3, 4, 5, 11; 10 only if dependencies changed)
| # | Area | Result | Notes |
|---|---|---|---|
| 1 | Access control / IDOR / BOLA | Pass | 8.1 items 1 and 4. Path ids (`flatId`, `linkId`, `tenancyId`) are always checked against each other (`currentLink`, `anyLink`, `currentTenancy`, `endFamilyAsResident` check flat, household and tenancy) |
| 2 | Authentication | Pass (not changed) | 8.1 item 2: ending a link ends sessions and renewals; no change to login |
| 3 | Injection | Pass | All new queries are JPQL with bound parameters (Read `FlatLinkRepository`); no native SQL in the flat module; the person's name is plain text in the answer (React text, no HTML). Audit detail has ids and the flat label only (no number, no free text of the user) |
| 4 | Input validation / mass assignment | Pass | DTOs are records; `MyFamilyRequest`, `PersonChoice` have `@SafeText`, `@ValidMobile`, sizes; the list of new owners is capped at 10, family at 20 per household. **Test:** `extraFieldsOnTheResidentFamilyRequestChangeNothing`: a body with `roles: [SOCIETY_ADMIN, OWNER]`, `role`, `status: ACTIVE`, `memberStatus`, `societyId` of another society, `household: TENANT`, `relation: OWNER`, `primary: true`, `addedByMemberId`, `addedByName`, `memberId` of another society's member, `reactivate: true` gives a normal 201: roles `{FAMILY_MEMBER}`, status `INVITED`, own society, household `OWNER`, relation `FAMILY`, not primary, `added_by_member_id` = the caller; the other society gained nobody |
| 5 | Sensitive data | Pass, with `F-003/SEC-3`, `F-003/SEC-4` | 8.1 item 5; masked numbers outside the head's own household; no number in audit rows (`LinkCommandService.auditLink`: member id, flat label, dates) (Read, tester's tests re-run); no new secret in the code (Read of the slice B commits; gitleaks runs in CI) |
| 6 | Payments | N/A | No money in slice B |
| 7 | File uploads | N/A | Import is slice C |
| 8 | Rate limiting | See `F-003/SEC-3` | No new public endpoint; the resident family add is the one to limit |
| 9 | Headers, CORS, mobile token storage | Pass (not changed) | No new HTML sink, no new storage on web or mobile (Read) |
| 10 | Dependencies | Pass | No change to `pom.xml`, `package.json` or the lockfile since `e197be0` (git diff empty); `pnpm audit` (all levels) today: "No known vulnerabilities found". CI osv-scanner of the last pipeline run is the tester's/manager's gate |
| 11 | Audit trail | Pass | Every link and tenancy change writes one `audit_log` row with the actor (`AuditLog.currentActor`), society, target and the state before and after (`auditLink`, `auditTenancy`); role changes and `DEACTIVATED` with reason `LAST_LINK_ENDED` are audited in `ResidentAccessService` (Read; tester's `ResidentsTesterIT` audit test re-run in the full run) |

## 8.4 Not tested
Timing differences of the neutral answer (the 409 and the 201 differ in status code anyway, which is the bigger signal in `F-003/SEC-3`); a live jar and a real browser or phone (the integration tests and the tester's 65 Playwright tests cover the screens); OWASP ZAP; slices C and End (not built).

## 8.5 Security tests added (slice B)
`backend/src/test/java/com/hsp/flat/SecuritySliceBIT.java` (8 tests, all pass; no developer or tester test changed):
`aHouseholdSeesOnlyItselfAndTheNewFieldsCarryNothingOfOthers`, `aResidentGetsTheSameAnswerForEveryNumberThatIsAlreadyInHsp`, `knownGap_aTenantLearnsWhoIsInTheOwnerHouseholdByTryingNumbers` (`F-003/SEC-4`; turns red when fixed, then turn it round), `anIdOfAnotherSocietyAnswersLikeAnIdThatDoesNotExist`, `aTransferEndsTheSessionsOfTheOldOwnerHouseholdAndKeepsThoseOfAPersonWhoStays`, `aResidentEndingAFamilyMemberEndsThatPersonsSessionsAndNobodyElses`, `extraFieldsOnTheResidentFamilyRequestChangeNothing`, `aCommitteeMemberCannotFindAFlatByAFullNumberButTheAdminCan`. (There is an older `com.hsp.people.SecuritySliceBIT` from F-002 with the same simple name; Maven `-Dtest=SecuritySliceBIT` runs both, use the full class name.)

## 8.6 Runs
| Run | Result |
|---|---|
| `com.hsp.flat.SecuritySliceBIT` | 8 of 8 pass (fresh Testcontainers PostgreSQL) |
| `SecuritySliceBIT`, `SecurityStructureIT`, `FamilyLinkIT` together | 23 tests, 0 failed, `BUILD SUCCESS` |
| `HouseholdPermissionMatrixIT` with the F-002 `people.SecuritySliceBIT` | 16 tests, 0 failed |
| `pnpm audit` | no known vulnerabilities |
Database `hsp` and every other named database untouched; no server was started; no secret or personal data in the code or report (invented names only).

## 8.7 Self-verification (slice B)
| Instruction | Status | Evidence |
|---|---|---|
| Read CLAUDE.md, 04-test-report round 2, 03-dev-notes 10 and 11, 02-design, last HANDOFF note | ✅ | sections 8.1 to 8.3 |
| Branch `feature/F-003-society-structure`, clean tree at the start, separate database, never `hsp` | ✅ | Testcontainers only |
| Focus 1 to 5 each marked with evidence | ✅ (3 with ⚠️) | 8.1 |
| OWASP API Top 10: mass assignment, validation, injection, excessive data exposure, secrets | ✅ | 8.3 rows 3, 4, 5 |
| Blocking rule applied | ✅ | 0 Critical, 0 High; Medium and Low go to backlog with a phase (8.2) |
| Automated tests written | ✅ | 8.5 |

---

# 9. Slice C and End (T-C0, T-29 to T-35): import, export, drafts
**Author:** security-tester · **Date:** 2026-12-16 · **Build:** `f8fedcc` plus my test files · **Round:** 1 (slice C and End). Scope per ADR-011: the code the slice changes and every rule it touches (checklist 1, 3, 4, 5, 11; 7 and 8 for the file upload; 9 for the CORS header; 10 because Apache POI was added).

## 9.0 Verdict (slice C and End): PASS WITH RISKS
- **0 Critical, 0 High, 1 Medium (`F-003/SEC-5`), 1 Low (`F-003/SEC-6`).** Under ADR-008 nothing blocks the sign-off. Both go to the backlog (9.2).
- **XML attacks inside the `.xlsx` fail closed (Test).** A `DOCTYPE` in any part (sheet, workbook, shared strings, content types, styles) is refused by POI's parser ("DOCTYPE is disallowed"): no external entity read, **0 outgoing requests** to my local listener, a billion-laughs file refused in 10 to 14 ms, an external-link relationship (`TargetMode="External"`, http and file) never followed. Every case answers 400 `UNREADABLE`, never 500.
- **Formula injection holds both ways (Test).** Import: every column is checked (tester), and my relation column with `Society Admin`, `Treasurer`, `SOCIETY_ADMIN` and an SQL text is an error; a good import creates people with the role `OWNER` only. Export and error file: no `FORMULA` cell anywhere, all 6 dangerous strings (`=cmd|...`, `+91...`, `-2+3`, `@SUM`, `=A`, `=1+1`) are string cells with the quote prefix.
- **Access and isolation hold (Test).** All 5 new endpoints: no token 401; Treasurer (for import), Committee, Owner, Tenant, Family 403; Treasurer may export, the others not. A number of another society gives the neutral `mobileNotAvailable` in the preview and in the error file, with no name or society in the body. Imports of two societies at the same time both succeed; the lock is per society.
- **T-C0:** SEC-4 closed (both directions, Test + Read). O-F3-9 closed (Read). BUG-5 leaks nothing (Read).
- **Open and not mine:** DC-1 to DC-7 and F-002 AC-8.9 (no phone), Q16 (drafts approval).

**How to read.** **Test** = automated test I ran against a throw-away Testcontainers PostgreSQL (never `hsp`; I started no server). **Read** = code only. **Measured** = a run of my own on this PC.

## 9.1 Focus items
| # | Focus | Result | Evidence |
|---|---|---|---|
| 1 | Zip bomb and size limits | ⚠️ Medium | Ratio bomb (60 MB of one repeated character in 63 KB): refused `UNREADABLE` (tester, re-run). **But the limits do not bound the work for a file that stays under the ratio:** see `F-003/SEC-5` |
| 2 | XXE, entity expansion, external links | ✅ | **Test** `SpreadsheetHostileXmlSecTest` (4 tests): DOCTYPE with an external entity (`http://127.0.0.1:<port>` and `file:///C:/Windows/win.ini`) and a parameter entity with a remote DTD, put into 5 different parts and into a cell value: all `REFUSED UNREADABLE`, listener hits = 0. Billion laughs (10 levels of 10) in sheet, workbook and shared strings: refused in 10 to 14 ms. Relationships of type `externalLink` and `hyperlink` with an `http` and a `file` target: file read as normal, listener hits = 0 |
| 3 | Formula injection | ✅ | **Test** `SecurityImportExportIT.theErrorFileHoldsNoFormulaCellAndEveryDangerousTextIsQuotePrefixed` (error file: 0 formula cells, 6 dangerous strings all `quotePrefixed`); tester's 21-column test and `FlatExportIT` (export). Export writer: `SpreadsheetWriter.write` always `setCellValue(String)`, quote prefix on `= + - @ TAB CR` (Read). The cell type `FORMULA` and `ERROR` is only flagged, never evaluated (`SpreadsheetReader.text`, Read). BUG-11 (tab or CR alone is cut off, not refused) confirmed **no security effect**: `\t=1+1` is refused after the trim |
| 4 | File name: response header, audit, log | ✅ (one note, SEC-6) | **Test** `downloadHeadersAreFixed…`: template, export and error file answer fixed names (`hsp-flats-import-template.xlsx`, `flats-<date>.xlsx`, `import-errors.xlsx`), `no-store`, `nosniff`, content type xlsx; an upload name with a quote, `filename*=`, CR LF and `Set-Cookie:` text does not appear in any header. The preview answers the cleaned name (`pass??wd=1.xlsx`: no CR, LF, `..` or `\`). **Test** `theAuditRowKeepsACleanFileName…`: the audit row has `fileName` with control characters replaced by `?`, the counts, the hash, `durationMs`, and no number, no name; the actor and time columns are set; no full number in any audit row of that society. The only log line of the import (`log.info`) holds counts only; the refusal log holds the reason only (Read) |
| 5 | CORS `Content-Disposition` | ✅ | **Read** `CorsConfig`: exposed headers `X-Request-Id`, `Content-Disposition`; origins from the allow-list; credentials only on `/api/v1/auth/**`. **Test** `SecurityBaselineIT` 7 of 7 (the header check is in it). Exposing the header to the allowed origin shows the file name only; the names are fixed by the server. Web `fileNameFrom` takes the name from the header and `a.download` (browser) sanitises path characters |
| 6 | Roles on the five new endpoints | ✅ | **Test** `everyEndpointRefusesNoLoginAndEveryRoleButTheAllowedOnes` (all roles x template, preview, error-file, import, export, no token, deactivated admin's token) and `FlatPermissionMatrixIT` 4 of 4. `@PreAuthorize` on all four import methods (`FLATS_IMPORT`) and on export (`FLATS_EXPORT`) (Read). The import re-checks the caller after the lock (`requireStillAllowed`) |
| 7 | Society isolation | ✅ | **Test** `aNumberOfAnotherSocietyAnd…` (no name or society id of A in B's preview or error file); tester's `societyB…` tests; the export reads only through `@TenantId` repositories (`FlatQueryService.all`, `FlatLinkRepository`), and `summaries` finds only members of the society (Read). A wing id of another society as a filter gives an empty file (`FlatExportIT`) |
| 8 | Parallel imports | ✅ | Tester: three imports of one society at once give `[200, 409, 409]`. **Test** `importsOfTwoSocietiesRunAtTheSameTime…`: two societies, both 200. `AdvisoryLock.tryLock("flat-import:" + societyId)` is per society, then `SocietyService.lock` (Read). A hash with `' or 1=1 --`, `%00`, 5,000 characters and an empty one: 4xx, no 500 |
| 9 | No privilege or society through the file | ✅ | **Test** `aFileCannotGiveAnyoneAnAdminRoleOrAnotherSociety`: 6 relation texts are errors; the people of a good import have roles `OWNER` only; society B gains no member. Societies and ids are never read from the file (the sheets have no such column) |
| 10 | T-C0 (a) SEC-4 | ✅ | **Read** `LinkCommandService.addFamilyAsResident:445-449` + `sameHousehold` (same household and same tenancy id); every other existing number goes to `resolve(…, neutral=true)` which answers `MOBILE_NOT_AVAILABLE` (`PeopleCommandService.refuseNumberInUse`). **Test** `SecuritySliceBIT` (8 of 8, the `knownGap_` test is turned round) and the tester's `TesterSec4IT` (the other direction, the own household): green. The answer still separates "in HSP" from "free": that is `F-003/SEC-3` (B-017), unchanged and not in this slice |
| 11 | T-C0 (c) O-F3-9 | ✅ (Read) | `LinkProposalService.confirm` takes the society lock first (`commands.lockSociety(caller)`, line 91) and `requireUnlinked` runs after it (line 106). I agree with the tester that a race cannot be forced reliably. With the lock first, a second confirm waits and then sees the person linked; the member version check remains as the second guard |
| 12 | T-C0 (b) BUG-5 | ✅ (Read) | `endPreview` uses `newOwnerIds` only as a set to test membership of members already on the flat's links (`LinkCommandService:277-285`); an id is never looked up, so an id of another society or a stranger changes nothing and returns nothing. Still behind `RESIDENTS_MANAGE` |
| 13 | Drafts not loaded | ✅ | **Read, Measured:** `backend/src/main/i18n-drafts/` is not a resource folder (the pom has no resource entry for it); `target/classes/messages_hi.properties` has 9 lines (F-001) while the draft has 143. `I18nDraftsTest` 5 of 5. In the front-end only `drafts.test.ts` names the drafts (grep over `web/src`, `mobile/src`, `mobile/app`, `packages/shared`); `createI18n` reads `locales/` only. A client that sends `Accept-Language: hi` still gets English for every key that is not in the F-001 file. No code path serves a draft |
| 14 | Dependencies (checklist 10) | ✅ | Added in this slice: Apache POI 5.5.1 with xmlbeans 5.3.0, commons-compress 1.28.0, commons-io 2.21.0, commons-collections4 4.5.0, commons-math3 3.6.1, commons-lang3 3.21.0, log4j-api 2.26.1, SparseBitSet, curvesapi (`mvn dependency:tree`). **`mvn dependency-check:check` could not run:** the local NVD data base is empty ("NoDataException: No documents exist") and the plugin needs a download with an API key, which this environment does not have. Instead I asked the public OSV data base for all nine Maven coordinates (only package name and version were sent): **no known vulnerability for any**. `pnpm audit --audit-level=high`: "No known vulnerabilities found". The CI osv-scanner stays the gate |
| 15 | Audit trail (checklist 11) | ✅ | `IMPORT` (one row: file name, hash, counts, duration; actor and time) plus `WING_CREATED`, `FLAT_CREATED` per object with `via: import` and the link audit rows of `LinkCommandService`; `EXPORT` (one row: counts, `fullNumbers`; no number). Both are written in the same transaction as the work, so a refused or rolled-back import leaves no row (Read, tester's all-or-nothing tests) |
| 16 | Sensitive data (checklist 5) | ✅ with a note | Export: full numbers only with `PEOPLE_VIEW_MOBILE`, masked otherwise (Read, `FlatExportIT`). Response of an import: counts and messages with row, column, key (no cell values except a shortened bad value for the row's own mobile or date, `shorten`). `Cache-Control: no-store` on files. **Note:** the Treasurer may export every resident's full number (design AC-12.5, `PEOPLE_VIEW_MOBILE`); it is audited. See O-F3-13 |
| 17 | Rate limiting (checklist 8) | ⚠️ | There is no limit on preview, error file or export, only the role (Society Admin or Treasurer) and the 5 MB, 2,000 / 5,000 row limits. Combined with `F-003/SEC-5` this is the cost of one upload. Backlog with B-004 |

## 9.2 Findings
| ID | Severity | Title | Proof | Recommended fix | When |
|---|---|---|---|---|---|
| **F-003/SEC-5** | **Medium** | One valid-looking `.xlsx` under 5 MB can use up the heap of the API (availability) | `SpreadsheetReader` opens the whole file with `new XSSFWorkbook(...)`, which parses every sheet part into memory. The limits are a ratio of 100:1, 20 MB per part and 5 MB for the upload, but there is **no limit on the number of parts or the total size**, and 20 MB per part is far above what a template needs (7,000 rows is about 1 MB of XML). **Measured** (my `SpreadsheetMany*SecTest`, run with `-Dhsp.secLoad=true`): (a) one sheet of 19 MB XML in a 1.8 MB file: read in **2.2 s**; (b) two sheets, 39 MB XML in a **3.7 MB** file: with `-Xmx1g` it reads in about 4 s, with `-Xmx512m` it ends in **`OutOfMemoryError` after 8.9 s** (the test JVM itself also held the file, so the true threshold is a little lower than the whole heap; the order of magnitude is what counts); (c) 12 sheets of 19 MB comments (226 MB XML) in a 3.8 MB file: read in 2 s with little heap, so only real cells cost memory. `OutOfMemoryError` is not caught by `catch (IOException \| RuntimeException)` in `read`, so it goes up to the servlet thread. The caller must be a Society Admin (or any caller with `FLATS_IMPORT`) with a valid token, so this is not an anonymous attack, but all societies share the one JVM (multi-society, ADR-007), so one admin, or a stolen admin session, can stop the service for everybody. Preview, error file and import each parse the file again | (1) Before POI opens the file, scan the zip central directory (`java.util.zip.ZipFile` on a temp file, or `ZipInputStream` counting): refuse more than about 30 entries, any single part over **2 to 3 MB** uncompressed, and a total over about **8 MB** (lower `ZipSecureFile.setMaxEntrySize` to the same value; a real template with 2,000 + 5,000 rows is about 1 MB). The error is the existing `UNREADABLE`/`TOO_MANY_ROWS` 400. (2) Optional, bigger: read the two sheets with the POI event (SAX) API, which does not hold the sheet in memory. (3) Add a test with the 2-sheet file above (kept in `SpreadsheetManySheetsSecTest`/`SpreadsheetManyRowsSecTest`, now run only with `-Dhsp.secLoad=true`) that expects a 400 | **Backlog: Phase 1, before the first deployment to any server** (with B-004; item (1) is about 20 lines and may ride with the next developer task of F-003 if there is one) |
| **F-003/SEC-6** | Low | The upload file name is kept as free text in the audit row and in the preview answer, and may start with `=` | `FlatImportService.cleanName` removes path parts and control characters (replaced by `?`) and cuts at 100 characters, but it keeps `=`, `+`, `-`, `@` at the start: a file called `=HYPERLINK("http://x","y").xlsx` is stored as is (Test: `SEC audit … "fileName": "a??FAKE LOG LINE? =HYPERLINK(\"x\").xlsx"`; with a leading `=` the first character is kept). **Today nothing shows or exports the audit log**, and the web shows the name as React text, so there is no effect now. A later audit viewer, or a CSV or Excel export of the audit log, would carry a formula | When the audit viewer or an audit export is built (F-025 or the reports feature), neutralise every text cell with `SpreadsheetWriter` (quote prefix) and escape in the screen; or, simpler and now, store only the extension and a hash of the name. Put the line into the design of that feature | **Backlog: with the audit viewer / reports feature.** No code change needed for sign-off |

### Observations (no finding)
- **O-F3-12 (import is a number probe for the admin, accepted):** the check says `mobileNotAvailable` for a number of another society and a name warning or a link for a number of this society. This is the same bit the admin already gets on `POST /people` (O-F3-7, F-002 E-4, accepted). The text for the other society is neutral (Test).
- **O-F3-13 (Treasurer sees every number):** the Treasurer may export all residents with full numbers (AC-12.5). It is by design and audited (`EXPORT` with the actor and counts). If the product owner wants less, take `PEOPLE_VIEW_MOBILE` from the Treasurer, and the export then masks (the code path exists and is tested by the developer).
- **O-F3-14 (file is not stored):** the controller keeps no copy of the upload (`file.getBytes()` only); there is no upload folder, no S3 object and so no path traversal or public file. The error file is created on the fly. Checklist 7 is therefore N/A apart from size and type (done: 5 MB, magic bytes, content read as `.xlsx` or refused).
- **O-F3-15 (`.xlsx` content type is not checked):** the server decides by the magic bytes and the content, not by the `Content-Type` header of the part, which is correct. A wrong header is ignored.
- **O-F3-16 (nested workbook features not used):** macros (`.xlsm`), embedded objects and external links inside an accepted `.xlsx` are never opened or followed (Test, XML case 3). VBA parts would be ignored data.

## 9.3 Checklist (slice C and End scope)
| # | Item | Result |
|---|---|---|
| 1 | Broken access control / IDOR | Pass: 9.1 rows 6, 7, 10 |
| 2 | Authentication | N/A (no change); the deactivated admin's token is refused (Test) |
| 3 | Injection | Pass: formula (rows 3, 9), XML (row 2), hash and name (rows 4, 8); the new JPQL of the export filters is the same as the list's (tester: `%`, `'; --` found nothing) |
| 4 | Input validation, mass assignment | Pass: the file has no role, status, society or id column; relation text must be one of three words (row 9) |
| 5 | Sensitive data | Pass with O-F3-13 (row 16) |
| 6 | Payments | N/A |
| 7 | File uploads | Pass for type, size and path; ⚠️ memory (`F-003/SEC-5`); nothing is stored |
| 8 | Rate limiting | ⚠️ none on the three admin file endpoints (row 17) |
| 9 | Headers, CORS, storage | Pass (row 5); no new mobile storage; no import on mobile (AC-11.12) |
| 10 | Dependencies | Pass by OSV and `pnpm audit`; `dependency-check` not runnable offline (row 14) |
| 11 | Audit trail | Pass (row 15) |

## 9.4 Security tests added (slice C and End)
- `backend/src/test/java/com/hsp/flat/SecurityImportExportIT.java` (7 tests, green): roles and no-token on all five endpoints, download headers and the upload name, audit content, no admin role through the file, other-society number gives no name, error file without formula cells, two societies in parallel and bad hashes.
- `backend/src/test/java/com/hsp/flat/SpreadsheetHostileXmlSecTest.java` (4 tests, green, no database): XXE in 5 parts and in a cell with a listener that counts requests, entity expansion, external links, two big sheets under the ratio.
- `backend/src/test/java/com/hsp/flat/SpreadsheetManySheetsSecTest.java` and `SpreadsheetManyRowsSecTest.java`: measurement tests for `F-003/SEC-5`; skipped unless `-Dhsp.secLoad=true` (they print the time and heap; run with `-DargLine="-Xmx512m -Dsec.extraSheets=2 -Dhsp.secLoad=true"`). After the fix of SEC-5 turn them into asserts that the answer is 400.
- Nothing of the developer's or the tester's was changed.

## 9.5 Runs
| What | Result |
|---|---|
| `SecurityImportExportIT` 7, `SpreadsheetHostileXmlSecTest` 4 | 11 of 11 pass |
| `SecurityBaselineIT` 7, `TesterSec4IT` 1, flat `SecuritySliceBIT` 8, people `SecuritySliceBIT` 5, `FlatPermissionMatrixIT` 4, `SpreadsheetTest` 11, `I18nDraftsTest` 5 | all pass (`mvn -o test`, Testcontainers PostgreSQL) |
| `SpreadsheetMany*SecTest` (measurement) | OOM at 512 MB for a 3.7 MB file (see SEC-5) |
| `mvn dependency-check:check` | could not run (no NVD data base, offline). OSV for 9 coordinates: none; `pnpm audit`: none |
Database `hsp` untouched; no server started; invented data only; the only outside request was the OSV query (package names and versions only). My temp zip files are in the system temp folder of the test JVM and hold only invented data.

## 9.6 Not tested
- A real Excel or LibreOffice opening the error file or the export (quote prefix); the Hindi and Marathi wording; a phone (DC-1 to DC-7, AC-8.9); the real heap size of the production container (no Dockerfile in the repository yet, so the OOM threshold of `F-003/SEC-5` is unknown); a real race for O-F3-9; CI of the branch.

## 9.7 Self-verification (slice C and End)
| Instruction | Status | Evidence |
|---|---|---|
| Read CLAUDE.md, top of `04-test-report.md`, dev notes 12, design 3.7, 3.8, 5.5, ADR-010, last HANDOFF note | ✅ | 9.1 |
| Branch `feature/F-003-society-structure`, new database, never `hsp` | ✅ | Testcontainers only |
| Zip bomb, formula injection, XXE, file name, audit content, society isolation, roles, parallel imports | ✅ | rows 1 to 9 |
| T-C0 (SEC-4, O-F3-9) | ✅ | rows 10 to 12 |
| CORS `Content-Disposition`; drafts not loaded | ✅ | rows 5 and 13 |
| Dependencies (POI added) | ✅ with a note | row 14 |
| Blocking rule applied | ✅ | 0 Critical, 0 High; Medium and Low to backlog |
| Automated tests written | ✅ | 9.4 |
