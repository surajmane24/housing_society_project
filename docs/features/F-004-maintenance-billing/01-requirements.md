# F-004 Maintenance billing: Requirements
**Author:** business-analyst · **Date:** 2026-12-18 · **Version:** 1

**Inputs:** `docs/PROJECT_PLAN.md` (Phase 1 table, F-004 row, backlog B-020, B-026, B-027, B-029, B-032, B-033, B-034, B-035 "Phase 1, first batch"), `docs/phases/P0-foundation/phase-end-checks.md` section 8 (Phase 0 sign-off, accepted gaps), F-003 `01-requirements.md` (flats, area basis, use, occupancy BR-9, permission table 4a), ADR-005 (money), ADR-008, ADR-011, ADR-012 (row-level security, jobs per society), `docs/FEATURE_REGISTRY.md`.

**Standing decisions of the product owner that apply here:**
- Web and mobile are built together. Web is verified with screenshots; mobile with automated tests only. Device checks wait until the web app is complete and are never reported as passed (2026-12-11).
- HSP is a full-scale demo on this PC for now; no real SMS before F-025 (2026-12-11).
- ADR-008: only Critical and High security findings and Critical or Major defects block a sign-off.
- Phase 0 is signed off (M0 Done, pull request #18 merged, `ed14234`). Accepted gaps PE-5 and PE-6 are not F-004 scope (PE-6 = B-036, Phase 1 phase-end checks, after B-034 and B-035).
- New English texts need Hindi and Marathi texts in the same commit (F-003 T-34 rule, registry).

## 0. First-batch carry-over (for the architect)
F-004 is the first feature of the first Phase 1 batch, so it carries the backlog items the Manager planned for "Phase 1, first batch". They are **slice 0**, built before any billing code, as F-003 did with B-012.

| Backlog | Source | Severity | What (short) | Story |
|---|---|---|---|---|
| B-035 | Phase 0 P0/BUG-1 | Medium | Root `pnpm test` times out locally (packages in parallel); test settings only | US-1 |
| B-033 | F-024 M-1 | Minor | Registry rows for `login_session.seal`, `refresh_token.seal` (V13) and `HmacHasher` | US-1 |
| B-034 | Phase 0 O-P0-1, O-P0-2, PE-7 note | Minor | README "CI" text (three jobs, Playwright runs in CI), Git in "Prerequisites", `web/README.md` browser test time | US-1 |
| B-020 | F-003/SEC-5 | Medium | A small `.xlsx` can exhaust the API heap: scan the zip directory before POI opens the file | US-2 |
| B-026 | F-024/SEC-3 | Low | `hsp_rls.record_login`: no time parameter, only ACTIVE/INVITED members | US-3 |
| B-027 | F-024/SEC-4 | Low | `hsp_rls.mobiles_in_use`: at most 1000 numbers per call; ADR-012 "Limits" | US-3 |
| B-029 | F-024/SEC-6 | Low | App role with persistent settings (`rolconfig`) refused at start or reset | US-3 |
| B-032 | F-024/INFO-4 | Info | Session seals also cover `expires_at`, `last_used_at`, `ended_at` | US-3 |

Not in this batch (planned elsewhere, do not pull in): B-028 (SEC-5, with B-004), B-004, B-013 (with B-006), B-015, B-025, B-021 (audit viewer), B-022 and B-024 (Phase 1 screenshot checks), B-036 (Phase 1 phase-end checks), B-007 (device checks).

Suggested order inside slice 0 (architect confirms): US-1 (cheap, makes the local test runs reliable for everyone after), then US-2, then US-3 (one migration).

## 1. Goal & business value
The Treasurer sets up what the society charges every month (maintenance, sinking fund, parking, water and other heads), at a rate per flat, per sq.ft or per unit, and HSP makes every flat's bill each month on its own, with a due date. Residents see their flat's bills on web and phone.
Business value: maintenance is the society's main income. Today most committees build bills in Excel each month; errors in area or rate cause disputes. One correct, repeatable bill run is the base for payments and dues (F-005), one-time charges (F-006) and reports (F-012). It is also the first money data in HSP, which is why it depends on row-level security (F-024).

## 2. Roles affected
| Role | In F-004 |
|---|---|
| Society Admin | Everything the Treasurer can do (secretary / chairman often does the billing in small societies) |
| Treasurer | Billing settings, charge heads and rates, preview and generate bills, cancel bills, view all bills and bill runs |
| Committee member | No access to bills in F-004 (Q4); collection numbers come with F-012 |
| Resident – Owner | Sees the bills of the flats he currently owns (Q4) |
| Resident – Tenant | Sees the bills of the flat he rents, from his move-in date (Q4) |
| Family member | No access to bills (Q4) |
| System (job) | Generates the monthly bills on the bill day when automatic billing is on |
| Super Admin, Security guard | Not used |

**Words used in this document**
- **Charge head:** one kind of charge on a bill, e.g. "Maintenance", "Sinking fund", "Parking (four-wheeler)", "Water charges", "Non-occupancy charges". The society names its own heads.
- **Method:** how a head's amount is worked out for a flat: **Fixed per flat**, **Per sq.ft** (rate × flat area) or **Per unit** (rate × units recorded for the flat, e.g. parking slots).
- **Applies to:** which flats a head charges: **All flats**, **Rented flats only** or **Selected flats**.
- **Billing month:** the calendar month a bill is for, e.g. "Dec 2026".
- **Bill run:** one generation of bills for one billing month, by a person or by the system.
- **Bill:** one flat's bill for one billing month: number, dates, lines (one per charge head) and total. A bill is **Issued** or **Cancelled**. Payment status (paid, partly paid, overdue) comes with F-005.
- **Live bill:** an Issued (not Cancelled) bill.

## 3. User stories & acceptance criteria
Every AC applies to **web and mobile** unless it says "(web)" or "(mobile)" or the screen list (section 6) puts the screen on one platform only (Q12). On mobile, "Then" is proven by automated tests; what needs a phone is in section 3a. "Not found" means the same answer as for an id that does not exist (F-002 AC-3.4). Amounts are in INR with 2 decimals, shown with `formatInr` (₹1,23,456.50); months as "Dec 2026"; dates as dd-MMM-yyyy in Asia/Kolkata.

### Slice 0: first-batch carry-over (technical)

### US-1 Reliable local tests and correct docs (B-035, B-033, B-034)
As the product owner I want the local test run and the setup documents to be right so that every later stage and the Phase 1 timed setup (B-036) start from a reliable base.
- **AC-1.1** (B-035) Given a local Windows computer (the one of the Phase 0 run), When the Tester runs `pnpm test` from the repository root 3 times in a row, Then all 3 runs pass with no timeout in web, mobile or shared tests. The fix changes test settings or scripts only (for example packages one after the other and/or a larger mobile test timeout), no product code.
- **AC-1.2** (B-035) Given the change of AC-1.1, When CI runs, Then the `frontend` job is green and its duration is reported (no budget; information for the Manager).
- **AC-1.3** (B-033) Given `docs/FEATURE_REGISTRY.md`, When it is read, Then it has rows for `login_session.seal` and `refresh_token.seal` (V13) in "Database tables" and for `HmacHasher` in "Backend", each with location and how to reuse it.
- **AC-1.4** (B-034) Given `README.md`, When it is read, Then the "CI" section names the three jobs (`backend`, `frontend`, `e2e`) and says Playwright runs in CI, and the "Prerequisites" table lists Git with a minimum version.
- **AC-1.5** (B-034) Given `web/README.md` "Browser tests", When it is read, Then the stated run time matches the Phase 0 measurement (about 6 to 8 minutes on a small local computer), not "about 1.5 minutes".

### US-2 Spreadsheet files cannot exhaust the server memory (B-020)
As the product owner I want a harmful spreadsheet to be refused before it is opened so that one admin's upload cannot stop the API for every society.
- **AC-2.1** Given an `.xlsx` file under 5 MB whose zip directory has more parts, or a larger unpacked part, or a larger unpacked total than the limits of BR-21, When a Society Admin uploads it to any endpoint that reads a spreadsheet (check, import), Then the answer is the existing 400 (`IMPORT_FILE_INVALID`) before the workbook is opened, and the API keeps running.
- **AC-2.2** Given the largest valid import file of F-003 (2,000 rows on "Flats", 5,000 rows on "Residents", F-003 BR-14), When it is checked and imported, Then it works as before (the limits do not refuse valid files).
- **AC-2.3** Given `SpreadsheetManySheetsSecTest` and `SpreadsheetManyRowsSecTest`, When the normal backend build runs (without `-Dhsp.secLoad=true`), Then both run and assert the 400.
- **AC-2.4** Given the check lives in one place (`SpreadsheetReader`, guard rail G-F3-4), When a later feature reads a spreadsheet, Then it gets the same limits without extra code.
- **AC-2.5** Given security report F-003 section 9.1 row 17, When the architect designs US-2, Then `02-design.md` records the decision on a rate limit for the three admin file endpoints (build now, or a dated backlog line).

### US-3 Database hardening after F-024 (B-026, B-027, B-029, B-032)
As the product owner I want the four small F-024 findings closed in one migration so that the money data of F-004 sits on a tighter database.
- **AC-3.1** (B-026) Given `hsp_rls.record_login`, When it is called, Then it takes no time parameter (the database's own time is used) and changes only members whose status is Active or Invited. `RlsSecurityTesterIT.knownGap_sec3_recordLoginWritesAnotherSocietysMemberWithAnyTime` is turned round (asserts the refusal) and renamed without `knownGap_`.
- **AC-3.2** (B-027) Given `hsp_rls.mobiles_in_use`, When it is called with more than 1000 numbers, Then the database refuses the call. `knownGap_sec4_mobilesInUseHasNoCapInTheDatabase` is turned round. ADR-012 "Limits" states that the login path stays an oracle the database cannot close and that application rate limits come with B-004.
- **AC-3.3** (B-029) Given the application role has any persistent setting of its own (for example `ALTER ROLE hsp_app SET statement_timeout …`), When the backend starts, Then it refuses to start with a message that names the reason and the fix (no password), or the owner resets the setting at start (architect chooses one and records it). `knownGap_sec6_theAppRoleCanChangeItsOwnRoleSettings` is turned round.
- **AC-3.4** (B-032) Given a session, When `expires_at`, `last_used_at` or `ended_at` of its row is changed by SQL outside the application, Then the next request or renewal with that session is refused as for a forged row (ADR-006 amendment of F-024). Sessions sealed before the migration are refused (one forced re-login); README or release notes say so, as for OBS-6.
- **AC-3.5** Given US-3, Then it is one new Flyway migration (no applied migration edited), the full backend suite is green, and Playwright is green twice on a new database with the backend as `hsp_app`.
- **AC-3.6** `knownGap_sec5_` (B-028) stays as it is: it is planned with B-004, not here.

### Slice A: billing set-up

### US-4 Billing settings
As a Treasurer I want to set from which month the society bills, on which day bills are made and how many days residents have to pay so that bills come out the same way every month.
- **AC-4.1** Given no billing settings were saved, When I open "Billing settings", Then I see: automatic billing Off, first billing month empty, bill day 1, due after 15 days, note on every bill empty (Q11).
- **AC-4.2** Given valid values (section 5.1), When I save, Then they are kept and an audit row records who, when and old and new values.
- **AC-4.3** Given a bill day outside 1 to 28, a due period outside 0 to 60 days, a first billing month more than 12 months before or after the current month, or a note over 500 characters or with control or format characters, When I save, Then I see an error on that field and nothing is saved.
- **AC-4.4** Given at least one bill exists, When I change the first billing month, Then it is refused with the message that it cannot change once bills exist. Bill day, due period and note can still change; they apply to bills generated after the change.
- **AC-4.5** Given automatic billing is Off, When I switch it On while the first billing month is empty or no charge head is active, Then it is refused with a message that names what is missing.
- **AC-4.6** Given someone else saved the settings after I opened them, When I save, Then it is refused as in F-002 AC-6.7 and I see the current values.
- **AC-4.7** Given a Committee member, Owner, Tenant or Family member, When they open the settings screen or call its endpoint, Then they get "You do not have access" (403) and the menu does not show it.

### US-5 Charge heads
As a Treasurer I want to define the charge heads of the society with their method and rate so that each bill shows every charge separately.
- **AC-5.1** Given the charge head list, When I open it, Then I see for each head: name, method, current rate(s), applies to, next scheduled rate (if any), active or inactive, in display order. It reuses `ListPage` (web).
- **AC-5.2** Given valid data (section 5.2), When I add a head, Then it appears in the list, its first rate is effective from the first month that has no bills yet (or the first billing month), and an audit row is written.
- **AC-5.3** Given a name that another head of the society already has (active or inactive, ignoring upper/lower case), When I save, Then I see an error on the name.
- **AC-5.4** Given method Fixed per flat or Per sq.ft, When I save without a Residential rate and without a Commercial rate, Then I see an error ("enter at least one rate"). An empty rate for a use means flats of that use are not charged by this head (Q6).
- **AC-5.5** Given method Per unit, When I save, Then one rate is required and "Applies to" must be "Selected flats" (units are entered per flat, US-7).
- **AC-5.6** Given an active head, When I deactivate it, Then later bill runs do not use it, bills already made keep their line, and an audit row is written. When I activate it again, Then later runs use it again.
- **AC-5.7** Given a head that is on no bill (live or cancelled), When I delete it, Then it is gone (audit row kept). Given a head that is on at least one bill, When I try to delete it, Then it is refused with the message "Used on bills: deactivate it instead".
- **AC-5.8** Given a head that is on at least one bill, When I try to change its method, Then it is refused ("create a new head and deactivate this one"). Name, description and display order can change; bills already made keep the name they were issued with.
- **AC-5.9** Given heads with display order 1, 2, 3, When bills are generated, Then the lines appear in that order on every bill.
- **AC-5.10** Given 30 active heads, When I add or activate another one, Then it is refused (BR-8).

### US-6 Rate changes from a chosen month
As a Treasurer I want to enter a new rate that starts from a chosen month so that a rate decided at the general body meeting applies exactly from the agreed month.
- **AC-6.1** Given a head, When I enter a new rate (Residential and/or Commercial, or the unit rate) with an "effective from" month, Then the head shows its rate history (each rate with its month) and every bill run for a month uses the rate valid in that month.
- **AC-6.2** Given an "effective from" month for which the society already has at least one bill (live or cancelled), When I save the new rate, Then it is refused with the message "Bills already exist for <month>; choose <first month without bills> or later". Bills already made never change.
- **AC-6.3** Given a scheduled rate whose month has no bills yet, When I remove it, Then the earlier rate applies again; an audit row is written.
- **AC-6.4** Given a preview (US-8) for a month after a scheduled rate's month, Then the preview uses the scheduled rate.

### US-7 Selected flats and units (e.g. parking)
As a Treasurer I want to choose which flats pay a head and how many units each has so that charges such as parking are billed only to the flats that use them.
- **AC-7.1** Given a head with "Applies to: Selected flats", When I add flats (search by label, filter by wing), Then they are listed on the head with their count; for method Per unit I enter the units per flat (whole number 1 to 99).
- **AC-7.2** Given selected flats, When I remove a flat or change its units and save, Then later bill runs use the new list; bills already made do not change; an audit row records the flat, old and new units.
- **AC-7.3** Given a head with "Applies to: Rented flats only", When a bill run happens, Then only flats whose occupancy is "Rented" on the day of the run (F-003 BR-9) get that line (Q8).
- **AC-7.4** Given a selected flat that is later deleted, When a bill run happens, Then it is not billed and the head's list no longer shows it.

### Slice B: bill generation

### US-8 Preview the bills of a month
As a Treasurer I want to see what the bills of a month will be before they are made so that I can correct rates, areas or selected flats first.
- **AC-8.1** Given settings with a first billing month and at least one active head, When I choose a month from the first billing month up to next month and click "Preview", Then I see a summary (flats to bill, flats skipped with the reason, total per head, grand total) and a list per flat (label, billed to, each line with its basis, total). Nothing is saved and no bill number is used.
- **AC-8.2** Given a month that already has live bills, When I preview it, Then the preview covers only flats without a live bill for that month, and says how many flats already have one.
- **AC-8.3** Given a flat with no line (no head applies, or every applying rate is empty for its use), When I preview, Then it is listed under "Skipped: nothing to charge", not as a ₹0.00 bill.
- **AC-8.4** Given a society with 2,000 flats and 5 active heads, When I preview a month, Then the preview appears within 30 seconds on the CI machine.

### US-9 Generate the bills of a month
As a Treasurer I want to generate the bills of a month with one action so that every flat gets its bill without manual work.
- **AC-9.1** Given a month from the first billing month up to the current month (Asia/Kolkata), When I click "Generate" and confirm the summary, Then every flat with at least one line gets one Issued bill for that month with a bill number (BR-12), bill date = today, due date = bill date + due period, the billed-to names (BR-15), the lines and the total; I see the run result (bills made, flats skipped, total), and an audit row records the run.
- **AC-9.2** Given each bill line, When it is made, Then it keeps a copy of what it was based on: head name, method, rate, flat use, and the area with its basis (carpet, built-up, super built-up) or the number of units. Later changes of the head, the rate, the flat's area or use, or the owners do not change the bill.
- **AC-9.3** Given a month that already has live bills, When I generate again, Then only flats without a live bill for that month get one; when there are none, the result says "0 new bills" and no run error is shown.
- **AC-9.4** Given a future month, or a month before the first billing month, When I try to generate it, Then it is refused with a message.
- **AC-9.5** Given two runs for the same society and month start at the same moment (two users, or a user and the automatic run), When both finish, Then no flat has two live bills for that month, and every bill number is used once.
- **AC-9.6** Given any error during a run, When the run stops, Then no bill of that run is saved and no bill number is used (all or nothing per society and month), the run is shown as "Failed" with a reason, and it can be run again.
- **AC-9.7** Given amounts, When a line is worked out, Then BR-10 rounding applies; Per sq.ft: `850.00 × ₹2.75 = ₹2,337.50`; Per unit: `2 × ₹500.00 = ₹1,000.00`; the total is the sum of the lines.
- **AC-9.8** Given a society with 2,000 flats and 5 active heads, When I generate a month, Then the run finishes within 60 seconds on the CI machine.

### US-10 Automatic monthly bills
As a Treasurer I want HSP to make the bills every month on the bill day so that bills go out on time even when nobody remembers.
- **AC-10.1** Given automatic billing On, a first billing month on or before the current month and bill day D, When the date in Asia/Kolkata reaches day D of the current month and that month has no bill run yet, Then the system generates the month's bills as in US-9; the run shows "System" as the one who ran it.
- **AC-10.2** Given the server was not running on day D, When it runs again later in the same month, Then the month's bills are generated at the next check (at the latest on the next day), with the actual date as bill date (Q2).
- **AC-10.3** Given the month already has a run (for example the Treasurer generated it before day D), When day D comes, Then the automatic run does nothing for that month (flats added later are billed by a manual run, US-9 AC-9.3).
- **AC-10.4** Given automatic billing Off, When day D comes, Then no bills are made.
- **AC-10.5** Given months before the current month without bills, When the automatic run happens, Then it does not make bills for those months (only the current month); earlier months are generated by hand (US-9).
- **AC-10.6** Given two societies, When the automatic run fails for one, Then the other's bills are still made, and the failed society's admins see the "Failed" run with its reason on the bill runs screen; the next check tries again.

### US-11 Cancel bills
As a Treasurer I want to cancel a wrong bill, or all bills of a month, with a reason so that I can correct a mistake and generate the bill again.
- **AC-11.1** Given an Issued bill, When I cancel it with a reason (5 to 200 characters), Then its status is Cancelled, it keeps its number, it shows the reason, who and when, and an audit row is written.
- **AC-11.2** Given a cancelled bill, When I generate the month again (US-9), Then the flat gets a new bill with a new number, using the current rates, area and owners.
- **AC-11.3** Given a month with live bills, When I choose "Cancel all bills of <month>", give a reason and confirm by typing the month shown (e.g. `Dec 2026`), Then all its live bills are cancelled in one action, with one audit row per bill.
- **AC-11.4** Given a cancelled bill, When anyone tries to cancel it again or change it, Then it is refused.
- **AC-11.5** (rule for F-005) Given a bill with a recorded payment, When someone tries to cancel it, Then it is refused. F-004 records no payments; the rule is written here so that F-005 keeps it.

### Slice C: viewing bills

### US-12 Bills and bill runs for the committee
As a Treasurer I want to see all bills and all bill runs so that I can check a month and answer residents' questions.
- **AC-12.1** Given the bills list, When I open it, Then I see bill number, flat label, billed to, billing month, total, due date and status, 20 per page, newest month first, with filters by month, wing and status, search by flat label or bill number, and a summary of the filtered list (number of bills, total of live bills). It reuses `ListPage` (web) and `ListScreen` (mobile).
- **AC-12.2** Given a bill, When I open it, Then I see the society name, address and registration number, bill number, billing month, bill date, due date, flat label, billed to, area and basis, each line with its basis and amount, total, the note on every bill as it was on the bill date, status, and for a cancelled bill the reason, who and when.
- **AC-12.3** (web) Given a bill's details, When I use the browser's print, Then one bill fits one A4 page without the menu and buttons.
- **AC-12.4** Given the bill runs list, When I open it, Then I see for each run: month, who ran it (person or System), start time, result (Done, Failed with the reason), bills made, flats skipped, total.
- **AC-12.5** Given flat details (F-003 S-13), When a Treasurer or Society Admin opens a flat, Then a "Bills" link opens the bills list filtered by that flat.

### US-13 My bills for residents
As an Owner or Tenant I want to see my flat's bills so that I know what to pay and by when.
- **AC-13.1** Given I have a current Owner link to one or more flats, When I open "My bills", Then I see the bills of those flats (all months, Q4): billing month, flat, bill number, total, due date, status; newest first; with a flat filter when I have more than one flat.
- **AC-13.2** Given I have a current Tenant link, When I open "My bills", Then I see the bills of that flat whose bill date is on or after my tenancy move-in date (Q4).
- **AC-13.3** Given a bill, When I open it from "My bills", Then I see the same details as AC-12.2.
- **AC-13.4** Given a bill of a flat I am not currently allowed to see (other flat, ended link, before my tenancy, Family member only), When I open its address or call its endpoint, Then I get "not found".
- **AC-13.5** Given I am only a Family member, or I have no current Owner or Tenant link, Then the "My bills" menu item is not shown.
- **AC-13.6** Given a cancelled bill of my flat, Then it is shown with the status "Cancelled" and is not counted in any total.

### Cross-cutting

### US-14 Money data stays in its society and is traceable
As the product owner I want billing data protected like every other society record so that no society or resident ever sees another's money data.
- **AC-14.1** Given every new table of F-004, Then it has row-level security with its policy and grants in the same migration and an entry in `RlsInventoryIT` (F-024 registry rule).
- **AC-14.2** Given a user of society A, When he asks for a bill, run or charge head id of society B, Then he gets "not found"; the same with a direct database query as `hsp_app` bound to society A (no rows).
- **AC-14.3** Given the automatic run, Then it works one society at a time with that society bound (ADR-012), never with a platform-wide read of billing data.
- **AC-14.4** Given any amount in the API, Then it is a decimal string (ADR-005) and every amount, rate and total is exact to the paisa.
- **AC-14.5** Given every action of BR-17, Then an audit row records who, when, what and old and new value where there is one.
- **AC-14.6** Given every new screen text, Then it exists in English, Hindi and Marathi (Q16).
- **AC-14.7** Given the permission matrix test (`AbstractPermissionMatrixIT`), Then the F-004 actions of section 4a are in it for all six roles.

## 3a. Deferred device checks (mobile)
| ID | What | Stories |
|---|---|---|
| DC-8 (new) | "My bills" list and bill details, and the committee bills list and bill details, are readable on an Android phone and the iPhone 13 (amounts in ₹ with Indian grouping, long head names wrap) | US-12, US-13 |
Not passed until run (after the web app is complete, B-007). The Manager adds DC-8 to B-007.

## 4. Business rules
| ID | Rule |
|---|---|
| BR-1 | Everything of this feature belongs to one society (F-002 BR-1, ADR-012). Residents see only bills they are allowed to see (BR-16). |
| BR-2 | Billing is **monthly** (Q1). A bill is for one calendar month and is made in that month, in advance (bill for December made in December, Q2). |
| BR-3 | One flat has at most one **live** bill per billing month for regular billing. Cancelled bills stay and do not count. |
| BR-4 | Methods: **Fixed per flat** = rate for the flat's use. **Per sq.ft** = rate for the flat's use × the flat's area (sq.ft, basis from the society profile, F-003 BR-3). **Per unit** = unit rate × the flat's units on that head. |
| BR-5 | Rates for Fixed per flat and Per sq.ft are kept separately for Residential and Commercial use (F-003 flat "Use"). An empty rate for a use = flats of that use are not charged by the head (Q6). No rate per flat type (Q7). |
| BR-6 | Applies to: **All flats** (not deleted), **Rented flats only** (occupancy "Rented" on the day of the run, F-003 BR-9; Q8), or **Selected flats** (the list on the head, US-7). Vacant flats are billed like any other flat (no vacancy concession). |
| BR-7 | Limits: Fixed rate ₹0.01 to ₹10,00,000.00; Per sq.ft rate ₹0.01 to ₹1,000.00; unit rate ₹0.01 to ₹1,00,000.00; units 1 to 99 (whole); all rates at most 2 decimals. A bill total is at most ₹99,99,999.99 (a larger total is a run error for that flat, not a cut amount). |
| BR-8 | At most 30 active charge heads per society. Head names 2 to 60 characters, unique in the society ignoring case, F-003 BR-15 text rules. |
| BR-9 | A rate change has an "effective from" month that has no bills yet (US-6). Bills already made never change: they keep a copy of their basis (AC-9.2). The method of a head cannot change once it is on a bill. A head on a bill cannot be deleted, only deactivated. |
| BR-10 | Rounding: each line is worked out exactly and rounded to the paisa, half up (₹0.005 → ₹0.01). The total is the sum of the rounded lines; no round-off to whole rupees (Q9). Money is never a floating-point number (CLAUDE.md). |
| BR-11 | Flats are billed for the whole month; no part-month amounts for flats created, sold or rented during the month (Q15). A flat created after the month's run is billed by running the month again (AC-9.3). |
| BR-12 | Bill numbers are unique per society, in the form `<financial year>/<6-digit number>`, e.g. `2026-27/000123`; the number starts at 000001 on 1 April each year (Indian financial year April to March, by bill date). Numbers have no gaps: a failed run uses none; a cancelled bill keeps its number (Q10). |
| BR-13 | Bill date = the day the bill is made (Asia/Kolkata). Due date = bill date + due period (0 to 60 days; 0 = due on the bill date). |
| BR-14 | A month can be previewed from the first billing month up to next month, and generated from the first billing month up to the current month. The automatic run makes only the current month, once, when that month has no run yet (US-10). |
| BR-15 | "Billed to" = the names of the current owners of the flat on the bill date, primary owner first (F-003 BR-4); "Owner not recorded" when the flat has no owner. The bill is for the flat, not for a person: dues stay with the flat when it is sold. |
| BR-16 | Who sees bills: Society Admin and Treasurer all bills; current Owners all bills of their flats; current Tenants the bills of their flat dated on or after their move-in; Family members and Committee members (without another role) none; a person whose link ended loses access to that flat's bills (Q4). |
| BR-17 | Audit rows (F-002 BR-13, F-003 BR-16): billing settings change; head created, changed, activated, deactivated, deleted; rate added or removed; selected flat added, removed or units changed; every bill run (manual or System, result, counts); every bill cancelled (reason). Audit rows hold no full mobile numbers. |
| BR-18 | Edits of the settings or of a head are refused when someone else changed the same record after it was opened (F-002 AC-6.7). |
| BR-19 | Only one bill run per society and month at a time; a second one waits or is refused with "A bill run is in progress", never makes duplicates (AC-9.5). |
| BR-20 | No payment, penalty, interest, arrears or opening balance is shown or worked out in F-004 (F-005). The due date is shown, but no bill is marked "Overdue" before F-005. |
| BR-21 | (US-2) Spreadsheet limits before opening a file: about 30 parts, about 3 MB unpacked per part, about 8 MB unpacked in total (exact numbers by the architect, see AC-2.2). |

## 4a. Permission table additions
Extends F-002 section 4a and F-003 section 4a. "Own flat" means a flat the person is currently linked to (BR-16 for the details).

| Action | Society Admin | Treasurer | Committee member | Owner | Tenant | Family member |
|---|---|---|---|---|---|---|
| Billing settings: view, change | Yes | Yes | No | No | No | No |
| Charge heads, rates, selected flats: view, change | Yes | Yes | No | No | No | No |
| Preview, generate, cancel bills | Yes | Yes | No | No | No | No |
| All bills and bill runs: view | Yes | Yes | No (Q4) | No | No | No |
| My bills: own flats | if linked as Owner or Tenant | if linked as Owner or Tenant | if linked as Owner or Tenant | Yes, all bills of own flats | Yes, from move-in | No (Q4) |

## 5. Data (business view)
### 5.1 Billing settings (one per society)
| Field | Required | Validation / format | Notes |
|---|---|---|---|
| Automatic billing | Yes | On / Off | Default Off; On needs a first billing month and one active head (AC-4.5) |
| First billing month | For On and for any run | Month and year, within 12 months before or after the current month | Cannot change once bills exist |
| Bill day | Yes | 1 to 28 | Default 1 (Q11) |
| Due period | Yes | 0 to 60 days | Default 15 (Q11) |
| Note on every bill | No | Up to 500 characters, several lines, no control or format characters (BR-15 of F-003 except line breaks) | E.g. "Pay by cheque in favour of …, bank account …". Copied onto each bill |

### 5.2 Charge head
| Field | Required | Validation / format | Notes |
|---|---|---|---|
| Name | Yes | BR-8 | E.g. "Maintenance", "Sinking fund", "Parking (four-wheeler)", "Water charges", "Non-occupancy charges" |
| Description | No | Up to 200 characters | Shown to the Treasurer only |
| Method | Yes | Fixed per flat, Per sq.ft, Per unit | Cannot change once on a bill |
| Residential rate, Commercial rate | One of them for Fixed and Per sq.ft | BR-7 | Kept with an "effective from" month (rate history) |
| Unit rate | For Per unit | BR-7 | Kept with an "effective from" month |
| Applies to | Yes | All flats, Rented flats only, Selected flats | Per unit needs Selected flats |
| Selected flats (and units) | For Selected flats | Existing flats; units 1 to 99 for Per unit | US-7 |
| Display order | Yes | Whole number 1 to 99 | Order of the lines on a bill |
| Active | Yes | Yes / No | Default Yes |

### 5.3 Bill (made by the system, never typed)
| Field | Notes |
|---|---|
| Bill number | BR-12 |
| Flat, flat label | Label copied at the bill date |
| Billing month | BR-2 |
| Bill date, due date | BR-13 |
| Billed to | BR-15, names copied at the bill date |
| Area, area basis, use | Copied at the bill date |
| Lines | Per head: head name, method, rate, area or units, amount (AC-9.2) |
| Total | BR-10 |
| Note | Copied from the settings |
| Status | Issued, Cancelled (with reason, who, when) |
| Made by | Person or System, and the bill run |

### 5.4 Bill run (made by the system)
Month, who started it (person or System), start and end time, result (Done, Failed + reason), bills made, flats skipped (with reasons), total.

## 6. Screens & flows
New screens continue the numbering of F-003 (S-10 to S-18). Q12: set-up and generation on **web only**; viewing on **web and mobile**.

| ID | Screen | Who | Platform | Content |
|---|---|---|---|---|
| S-19 | Billing settings | Admin, Treasurer | Web | Section 5.1 fields, Save |
| S-20 | Charge heads | Admin, Treasurer | Web | `ListPage`: name, method, rates, applies to, next rate, status; "Add head" |
| S-21 | Charge head form / details | Admin, Treasurer | Web | Section 5.2 fields; rate history with "New rate from month"; selected flats with units; Activate / Deactivate / Delete |
| S-22 | Bill runs | Admin, Treasurer | Web | Month picker, "Preview", "Generate"; list of runs (AC-12.4) |
| S-23 | Preview / run result | Admin, Treasurer | Web | Summary, skipped flats, per-flat list; "Generate" with confirm |
| S-24 | Bills | Admin, Treasurer | Web, mobile | `ListPage` / `ListScreen` (AC-12.1); "Cancel all bills of <month>" (web) |
| S-25 | Bill details | Admin, Treasurer; Owner, Tenant (own) | Web, mobile | AC-12.2; print (web); "Cancel bill" (Admin, Treasurer, web) |
| S-26 | My bills | Owner, Tenant | Web, mobile | AC-13.1; opens S-25 |

Menu: "Billing" (S-19 to S-24, web; S-24 also on mobile) for Admin and Treasurer; "My bills" (S-26) for current Owners and Tenants on web and mobile. Flat details (S-13) gets a "Bills" link (AC-12.5).

Wireframes (text):
```
S-22 Bill runs (web)                                   S-25 Bill details
Month [Dec 2026 v]  [Preview]  [Generate]              Green Park CHS Ltd · Reg. No. MUM/123
Automatic billing: On · bill day 1 · due 15 days       Bill 2026-27/000123        Status: Issued
---------------------------------------------------    Month: Dec 2026   Bill date: 01-Dec-2026
Month     Run by     Started            Result  Bills  Due date: 16-Dec-2026
Dec 2026  System     01-Dec-2026 06:00  Done    248    Flat A-302 · 850.00 sq.ft carpet · Residential
Nov 2026  R. Shah    01-Nov-2026 10:12  Done    248    Billed to: Asha Patil, Ravi Patil
Oct 2026  System     01-Oct-2026 06:00  Failed  0      ------------------------------------------
          reason: no active charge head                Maintenance   850.00 sq.ft × ₹2.75  ₹2,337.50
                                                       Sinking fund  fixed                 ₹500.00
S-23 Preview Dec 2026                                  Parking 4W    2 × ₹500.00           ₹1,000.00
Flats to bill 248 · skipped 2 · total ₹9,12,340.00     ------------------------------------------
Maintenance ₹6,10,200.00 · Sinking fund ₹1,24,000.00   Total                               ₹3,837.50
Skipped: B-G01 (nothing to charge), ...                Note: Pay by cheque in favour of ...
A-101  Asha Patil  ₹2,837.50  [details v]              [Print]  [Cancel bill]
[Generate 248 bills]
```

## 7. Notifications
| Event | Channel | To whom | Message idea |
|---|---|---|---|
| — | — | — | **None in F-004** (Q17): the notification service F-010 is not built. F-010 should add "New bill for <flat>, <month>, ₹<total>, due <date>" (push, e-mail, in-app) to current Owners and Tenants, and "Automatic bill run failed" to Admins and Treasurers. Recorded for the F-010 business analyst. |

## 8. Edge cases & errors
| ID | Case | Expected |
|---|---|---|
| E-1 | Flat with no owner (builder unsold, F-003 E-2) | Billed; "Owner not recorded" (BR-15) |
| E-2 | Vacant flat | Billed like any flat (BR-6) |
| E-3 | Flat area changed after the month's bills | Existing bills keep the old area; next month uses the new area (AC-9.2) |
| E-4 | Flat sold mid-month | The bill stays with the flat; the new owner sees it, the old owner loses access (BR-15, BR-16) |
| E-5 | Tenant moves in mid-month | A "Rented flats only" line appears only if the flat was Rented on the day of the run; the tenant sees bills dated from move-in |
| E-6 | Flat created after the run | No bill until the month is run again (AC-9.3) |
| E-7 | Flat deleted | Not billed from the next run; its existing bills stay visible to the Treasurer |
| E-8 | No active head, or no first billing month | Preview and generate refused with the reason; the automatic run is recorded as Failed (AC-10.6) |
| E-9 | All rates for a flat's use empty | Flat skipped "nothing to charge" (AC-8.3) |
| E-10 | Server down on the bill day | Catch-up at the next check in the same month (AC-10.2) |
| E-11 | Bill day 1 and the run happens on 1 April | First bill of the new financial year is `2027-28/000001` (BR-12) |
| E-12 | Two Treasurers press Generate at the same time | No duplicates (AC-9.5, BR-19) |
| E-13 | Rate changed for a month that has bills | Refused (AC-6.2) |
| E-14 | Very large total (> ₹99,99,999.99) | Run Failed with the flat and the reason; nothing saved (BR-7, AC-9.6) |
| E-15 | Person is Owner of one flat and Tenant of another | Sees all bills of the owned flat and the bills of the rented flat from move-in |
| E-16 | Bill of another society by id | Not found (AC-14.2) |
| E-17 | Due period 0 | Due date = bill date |
| E-18 | Head deactivated after a preview, before Generate | Generate uses the state at the moment of generating; the result differs from the preview, and the result summary shows the real numbers |

## 9. Out of scope
- Payments, receipts, dues, partial payments, late fee, interest on arrears, reminders, "Overdue" status (F-005).
- Opening balances / arrears from before HSP (F-005, Q14).
- One-time and extra charges to chosen flats, penalties (F-006; it reuses the billing engine of this feature).
- Online payment (F-013), accounting ledger and fund accounts (sinking fund as a separate fund), Tally export (F-022).
- GST on maintenance (Q5), TDS.
- Metered water or electricity (meter readings).
- Quarterly, half-yearly or yearly billing (Q1).
- Rates by flat type, per-flat amount overrides, discounts, vacancy concessions (Q7).
- Sinking fund worked out as a percentage of construction cost: the committee enters the resulting per-flat or per-sq.ft rate.
- PDF of a bill (Q13), amount in words, e-mailing bills, export of bills to Excel (Q18).
- Notifications (Q17, F-010).
- Parking slot registry (F-020); until then parking units are entered on the head (US-7).
- Configurable permissions (B-006).
- B-028, B-004, B-036 and every backlog item not listed in section 0.

## 10. Open questions (for product owner)
"Blocks design" = the architect needs the answer (or "defaults OK") before designing. Answer "defaults OK" to accept every recommended default.

**Product owner, 2026-12-18: "Defaults OK"**: every recommended default below is accepted (Q1 to Q18). The design is unblocked.

| # | Question | Recommended default | Blocks design | Answer |
|---|---|---|---|---|
| Q1 | How often does the society bill? | Monthly only. Quarterly or other periods later as a change request | Yes | **Default accepted** (product owner, "Defaults OK", 2026-12-18) |
| Q2 | Is a bill for the month it is made in (December bill made in December, in advance), or for the month before? | In advance: the bill for a month is made in that month on the bill day; bill date = the actual day of the run | Yes | **Default accepted** (product owner, "Defaults OK", 2026-12-18) |
| Q3 | Should the automatic run issue bills directly, or make drafts the Treasurer must approve? | Issue directly. The Treasurer can preview any month before, and cancel and re-run after (US-8, US-11) | Yes | **Default accepted** (product owner, "Defaults OK", 2026-12-18) |
| Q4 | Who sees bills? | Admin and Treasurer all; Owners all bills of their current flats; Tenants their flat's bills from their move-in date; Family members and Committee members (without another role) none | Yes | **Default accepted** (product owner, "Defaults OK", 2026-12-18) |
| Q5 | Do you need GST on bills (18 %, required for some large societies above ₹7,500 per member per month and ₹20 lakh turnover)? | Not in F-004; a backlog item for later. Bills show no tax | No | **Default accepted** (product owner, "Defaults OK", 2026-12-18) |
| Q6 | Can a head have a different rate for Residential and Commercial flats (e.g. shops pay more)? | Yes: two rates per head, either may be empty | Yes | **Default accepted** (product owner, "Defaults OK", 2026-12-18) |
| Q7 | Do you need fixed amounts per flat type (1BHK, 2BHK …) or per-flat special amounts? | No: per sq.ft covers size differences; Selected flats covers special cases | Yes | **Default accepted** (product owner, "Defaults OK", 2026-12-18) |
| Q8 | Should a head be able to charge only rented flats (non-occupancy charges)? | Yes ("Rented flats only"). HSP does not enforce the legal cap (10 % of service charges in Maharashtra); the form shows a hint | Yes | **Default accepted** (product owner, "Defaults OK", 2026-12-18) |
| Q9 | Rounding? | Each line to the paisa, half up; no round-off of the total to whole rupees | No | **Default accepted** (product owner, "Defaults OK", 2026-12-18) |
| Q10 | Bill number format? | `2026-27/000123`: financial year and a 6-digit number starting at 1 every April; cancelled bills keep their number | No | **Default accepted** (product owner, "Defaults OK", 2026-12-18) |
| Q11 | Default bill day and due period? | Bill day 1, due after 15 days; automatic billing Off until the Treasurer switches it On | No | **Default accepted** (product owner, "Defaults OK", 2026-12-18) |
| Q12 | Which screens on mobile? | Set-up, preview, generate and cancel on web only (like import, F-003); bills list, bill details and My bills on web and mobile | Yes | **Default accepted** (product owner, "Defaults OK", 2026-12-18) |
| Q13 | Do you need a PDF of each bill in F-004? | No: a print-friendly web page now; the PDF comes with the receipt PDF of F-005 (one PDF component) | No | **Default accepted** (product owner, "Defaults OK", 2026-12-18) |
| Q14 | Where do opening balances (dues from before HSP) go? | F-005 (dues). The Manager adds it to the F-005 scope | No | **Default accepted** (product owner, "Defaults OK", 2026-12-18) |
| Q15 | Part-month amounts for a flat created, sold or rented during a month? | No: whole month, one bill per flat per month | No | **Default accepted** (product owner, "Defaults OK", 2026-12-18) |
| Q16 | Hindi and Marathi texts of the new screens? | The developer drafts them as in F-003; they are loaded; native wording review with B-024 | No | **Default accepted** (product owner, "Defaults OK", 2026-12-18) |
| Q17 | Notifications for new bills? | None in F-004; F-010 adds them (section 7) | No | **Default accepted** (product owner, "Defaults OK", 2026-12-18) |
| Q18 | Export of a month's bills to Excel? | Not in F-004; with reports (F-012) | No | **Default accepted** (product owner, "Defaults OK", 2026-12-18) |

## 11. Reuse notes
Reuse check run on `docs/FEATURE_REGISTRY.md` and `backend/src/main` (no billing code exists; `ChargeService` is registered as planned for F-004).

| Need | Existing candidate | Decision | Reason |
|---|---|---|---|
| Charge an amount to a flat (now monthly, later one-time F-006, penalty F-005, amenity F-015) | _(planned)_ `ChargeService` in `com.hsp.billing` | Create new (generic) | Registry plans one engine for every charge; design the line model so F-005 and F-006 add a charge kind, not a copy |
| Flats, area, area basis, use, occupancy, owners, tenants with move-in dates | `FlatQueryService`, `FlatUsage`, `LinkQueryService`, `MyFlatService`, `ResidenceLookup`, society profile (area basis) | Reuse as-is (read through these services, not the flat repositories) | F-003 owns them; occupancy rule BR-9 must not be copied |
| Society isolation of new tables | F-024 RLS, `RlsInventoryIT`, `SocietyBindingJpaDialect` | Reuse; add each table to the inventory | Registry rule |
| Monthly job per society | `AuthCleanupJob` (`@Scheduled`, IST), `SocietyContext.runAs`, ADR-012 item 2 | Reuse the pattern | A job lists societies only through a named narrow function (ADR-007 list) |
| Lock against parallel runs | `AdvisoryLock`, `SocietyService.lock` | Reuse | BR-19 |
| Money | `BigDecimal`, `MoneyJacksonConfig`, `formatInr` | Reuse | ADR-005 |
| Dates and months in IST | `BusinessTime`, `MutableClock`, `formatDateOnly` | Reuse | BR-13 |
| Audit | `AuditLog.record`, `AuditAction` | Extend (new actions) | BR-17 |
| Permissions | `Permission`, `RolePermissions`, `AbstractPermissionMatrixIT`, `visibleMenu` | Extend | Section 4a |
| Lists | `ListPage`, `DataTable`, `FilterBar`, `ListScreen`, `useListState`, `PageQuery` | Reuse | AC-12.1, AC-13.1 |
| Details, forms | `DetailsList`, `FormField`, `TextField`, `NativeSelect`, `ConfirmDialog`, `@SafeText` | Reuse | S-19 to S-25 |
| Flat chooser for selected flats | `PersonPicker` pattern, flat list hooks `useFlats` | Extend or create a generic `FlatPicker` | F-006 (charge selected flats) needs the same chooser: make it generic |
| Text rules, error codes, version checks | `TextRules`, `ConstraintErrors`, `requireVersion` | Reuse | BR-8, BR-18 |
| Spreadsheet limits (US-2) | `SpreadsheetReader` | Extend | One place (AC-2.4) |

## 12. Traceability (request → stories)
| Request point | Covered by |
|---|---|
| Charge heads (maintenance, sinking fund, parking, water …) | US-5, US-7, BR-8, section 5.2 |
| Rate per flat / per sq.ft | US-5, US-6, BR-4, BR-5, BR-7, Q6, Q7 |
| Parking (per vehicle / slot) | US-7 (Per unit), BR-4 |
| Monthly auto-generation of bills | US-8, US-9, US-10, BR-2, BR-14, BR-19 |
| Due date | US-4, BR-13 |
| Residents see their bills (web and mobile, plan role "Resident – Owner: bills") | US-13, Q4, Q12 |
| Depends on F-024 (RLS before money data) | US-14 |
| Correcting mistakes | US-11 |
| First-batch carry-over B-035, B-033, B-034 | US-1 |
| B-020 | US-2 |
| B-026, B-027, B-029, B-032 | US-3 |
| Indian society practice: non-occupancy charges, financial-year bill numbers, residential / commercial rates | US-7 AC-7.3, BR-12, BR-5 |

## 13. Notes for the architect
**Size:** 14 stories, 82 ACs. Suggested slices: **0** carry-over (US-1 to US-3), **A** set-up (US-4 to US-7), **B** generation (US-8 to US-11), **C** viewing (US-12, US-13); US-14 runs through all. Please give an honest estimate per slice (rule from the F-024 risk: infrastructure and security items get their estimate from the architect).

**Design questions:**
| ID | Question |
|---|---|
| D-1 | How the automatic run finds the societies with billing On under RLS (a named narrow function, ADR-007 list) and checks daily with catch-up (AC-10.2) |
| D-2 | How "one live bill per flat and month" (BR-3) and gapless numbers per society and financial year (BR-12) are guaranteed under parallel runs (AC-9.5, BR-19) |
| D-3 | The generic charge and line model (`ChargeService`) so that F-005 penalties and F-006 one-time charges are a new kind, not a copy; the copy of the basis on each line (AC-9.2) |
| D-4 | How the run reads flats, occupancy and owners through F-003 services, and what it locks (flat changes during a run) |
| D-5 | New permissions (e.g. `BILLING_MANAGE`, `BILLS_VIEW`, `MY_BILLS`) and the tenant "from move-in" rule (BR-16) |
| D-6 | Performance for 2,000 flats (AC-8.4, AC-9.8) |
| D-7 | US-3: refuse or reset for B-029 (AC-3.3); the forced re-login of B-032 (AC-3.4) |
| D-8 | US-2: the exact limits (BR-21) and the rate-limit decision (AC-2.5) |

**Riskiest parts:** first money data (US-14); the parallel-run and numbering rules (AC-9.5, BR-12); the automatic job under RLS (D-1); B-032 forces every user to log in again (tell the product owner).

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | **You, the product owner** (answer Q1 to Q18 in section 10, or "defaults OK"); then `architect` |
| **Feature** | F-004 Maintenance billing, folder `docs/features/F-004-maintenance-billing/` |
| **Branch** | `feature/F-004-maintenance-billing` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes for the product owner: `01-requirements.md` done, status Requirements done. Architect: ❌ until Q1 to Q4, Q6 to Q8 and Q12 are answered or the defaults accepted |
| **Command** | After the answers: `/next-step F-004` (→ architect) |
| **Waiting on you** | Q1 to Q18 (blocking: Q1, Q2, Q3, Q4, Q6, Q7, Q8, Q12). "defaults OK" accepts every recommended default |

After that, run: `/next-step F-004` (→ architect)

**Copy-paste prompt (after the answers):**
> Use the **architect** agent for **F-004 Maintenance billing** (`docs/features/F-004-maintenance-billing/`).
> 1. Read first: `CLAUDE.md` → `docs/features/F-004-maintenance-billing/01-requirements.md` (sections 0, 3, 4, 4a, 10 with the product owner's answers, 13) → `docs/PROJECT_PLAN.md` (F-004 row, backlog B-020, B-026, B-027, B-029, B-032 to B-035) → ADR-005, ADR-007, ADR-012 → `docs/FEATURE_REGISTRY.md` → the latest note in `HANDOFF.md` (business-analyst → product owner / architect, 2026-12-18).
> 2. Work on branch `feature/F-004-maintenance-billing` (`git switch feature/F-004-maintenance-billing`). Never commit to `housing_society_1`.
> 3. Check before starting: `01-requirements.md` exists, status is Requirements done, and section 10 has answers (or "defaults OK") for Q1 to Q4, Q6 to Q8, Q12. If any is false, stop and report BLOCKED.
> 4. Your task: design F-004 with slice 0 (first-batch carry-over US-1 to US-3) as the first developer tasks, then billing slices A to C → deliver `02-design.md` (and ADRs if needed), committed and pushed on the feature branch.
> 5. Focus on: D-1 to D-8 of section 13; US-14 (RLS on every new table). Reuse: `ChargeService` as the generic engine (planned in the registry), F-003 flat and link services, `ListPage`/`ListScreen`, `AdvisoryLock`, `AuditLog`. Watch out: gapless bill numbers and one live bill per flat and month under parallel runs; the automatic job under RLS; B-032 forces a re-login.
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block.
