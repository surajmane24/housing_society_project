# F-003 Society structure & residents: Security report (slices 0 and A, T-1 to T-18)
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

## ▶ START NEXT AGENT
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
