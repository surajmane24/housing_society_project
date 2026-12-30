# F-003 Society structure & residents: Requirements
**Author:** business-analyst · **Date:** 2026-12-12 · **Version:** 1

**Inputs:** `docs/PROJECT_PLAN.md` (F-003 row, "Carried into F-003 and F-010", backlog B-002, B-008, B-009, B-012), F-002 `06-manager-review.md` round 3, F-002 `01-requirements.md` (BR, section 4a), `docs/FEATURE_REGISTRY.md`, ADR-007, ADR-008, F-002 `HANDOFF.md` (manager → product owner, then business-analyst, 2026-12-12).

**Standing decisions of the product owner that apply here:**
- Web and mobile screens are built together. Web is verified with screenshots; mobile with automated tests only. Device checks wait until the web app is complete and are never reported as passed (2026-12-11).
- HSP is a full-scale demo on this PC for now; no real SMS before F-025 (2026-12-11).
- ADR-008: delivery by phase. Only Critical and High security findings and Critical or Major defects block a sign-off.
- **B-002 Hindi and Marathi texts:** the Manager's default (the F-003 developer drafts, the product owner or a person he names approves) was not answered, so it applies as the **confirmed default**. The product owner can still change it (Q16).

## 1. Goal & business value
The committee records how the society is built (wings, flats with area and type) and who lives where (owners, tenants, their families), with move-in and move-out dates, and loads an existing society from an Excel sheet in one go instead of typing hundreds of flats.
Business value: every later feature works per flat. Maintenance per flat or per sq.ft (F-004), dues (F-005), complaints by flat (F-009), notices to residents (F-008) and parking (F-020) all need a correct, current list of flats and of who belongs to each flat. It also replaces the free flat text of F-002 with real flats, and closes the F-002 carry-over (B-012) that must be done before the Phase 0 sign-off.

## 2. Roles affected
| Role | In F-003 |
|---|---|
| Society Admin | Keeps the society profile, wings, flats and residents; moves people in and out; imports and exports |
| Treasurer | Views flats and residents; exports the list (needed for billing in F-004) |
| Committee member | Views flats and residents (needed for complaints and notices) |
| Resident – Owner | Sees own flat(s); adds and removes family members of the owner household |
| Resident – Tenant | Sees the flat they rent; adds and removes family members of the tenant household |
| Family member | Sees the flat they belong to |
| Super Admin, Security guard | Not used: F-023 and F-014 |

**Words used in this document**
- **Flat:** any unit in the society, also a shop, an office or a row house.
- **Flat label:** how a flat is shown everywhere, `<wing code>-<flat number>`, e.g. `A-302`.
- **Household:** the people of one flat who belong together. A flat has at most one **owner household** (the owners and their family) and at most one current **tenant household** (the tenants and their family).
- **Link:** a person belongs to a flat as Owner, Tenant or Family member, from a move-in date until a move-out date. A link with no move-out date is **current**.

## 3. User stories & acceptance criteria
Every AC applies to **web and mobile** unless it says "(web)" or "(mobile)". On mobile, "Then" is proven by automated tests; what needs a phone is in section 3a. "Not found" means the same answer as for an id that does not exist (F-002 AC-3.4).

US-1 is the **first developer task** and is done before any other F-003 code (Manager, 2026-12-12).

### US-1 F-002 carry-over B-012 (technical, first task)
As the product owner I want the open F-002 items fixed before new F-003 code so that the people module is safe and stable before flats are linked to it.
- **AC-1.1** (BUG-8) Given the test `PeopleTesterIT.withoutTheRightToSeeNumbersOnlyTheWholeNumberOrItsLastFourDigitsFindAPerson`, When the Tester runs it 30 times in a row, Then it passes every time (no search piece may be the end of the test number by chance, or the number is fixed).
- **AC-1.2** (SEC-26) Given a person without the right to see full numbers (Committee member, section 4a), When they search the people list by number, Then only a search of the **last 4 digits or fewer** finds people; a full number in any format (`9876543210`, `+91 98765 43210`, `09876543210`) and any search of 5 or more digits find nobody. The `knownGap_aCommitteeMemberConfirms…` test of `SecuritySliceBIT` is turned round and passes. The F-003 architect adds a dated note to F-002 `02-design.md` section 0.
- **AC-1.3** (BUG-4) Given a person with the right to see full numbers (Society Admin, Treasurer), When they search by `09000000201`, `+91 90000 00201` or `9000000201`, Then the person with that number is found; When they search `91`, Then only numbers whose 10 digits contain `91` are found, not everybody. The `@Disabled` BUG-4 test of `PeopleTesterIT` is switched on and passes.
- **AC-1.4** (SEC-30) Given any new record, When it is saved, Then its id is random and contains no part of the machine's network address. The known-gap test is turned round. Ids of existing records stay as they are.
- **AC-1.5** (SEC-28, application part) Given two admins save the same mobile number at the same moment, When the database refuses the second, Then the answer is `MOBILE_NOT_AVAILABLE` or `MOBILE_IN_USE` as in F-002 (never a 500), and no log line contains the database `DETAIL` line with the full number.
- **AC-1.6** (SEC-27) Given any change of where a person lives (the F-002 flat label while it exists, and every link start, end, correction or removal of this feature), When it is saved, Then one audit row records who, when, which person, `field`, `from` and `to`. The known-gap test is turned round.
- **AC-1.7** (BUG-6) Given a name of 100 characters without spaces, When it is shown in any list or details screen at 390 px width, Then it wraps or is cut with the full name available, and the page never scrolls sideways. This is fixed once in the shared list components, so it holds for every F-003 list.
- **AC-1.8** (BUG-7) Given the people list at 390 px, When the Tester opens it, Then the masked number and the roles are visible for each person (not hidden). Same fix in the shared list components.
- **AC-1.9** (O-B7) Given `web/README.md`, When it is read, Then it describes `/people` as the real people screen, not a placeholder.
- **AC-1.10** (O-S1) Given a person name, wing name, wing code, flat number or any other name field of F-002 and F-003, When it contains a character of the Unicode groups Cc (control, e.g. NUL, TAB) or Cf (format, e.g. zero-width space, right-to-left mark), Then it is refused with a field error (400), never a 409 or 500. Ordinary Devanagari text, including the joiners it needs (ZWJ/ZWNJ inside Devanagari words), is accepted. *(The architect confirms the exact exception for Devanagari joiners.)*

### US-2 Society profile
As a Society Admin I want to record the society's official details so that residents and later bills and receipts show the right name and address.
- **AC-2.1** Given I am a Society Admin, When I open "Society profile", Then I see and can change the fields of section 5.1 and save them.
- **AC-2.2** Given a required field is empty or a field is invalid (PIN code, PAN, GSTIN, email, phone), When I save, Then I see an error on that field and nothing is saved.
- **AC-2.3** Given any logged-in person of the society, When they open "Society profile", Then they see name, address, registration number, society email and phone, read-only. PAN and GSTIN are shown only to the Society Admin and Treasurer.
- **AC-2.4** Given another admin changed the profile after I opened it, When I save, Then my change is refused with "someone changed this, please reload" (as F-002 AC-6.7).
- **AC-2.5** Given the profile was changed, When the Tester reads the audit log, Then one row holds who, when and the changed field names.

### US-3 Wings / blocks
As a Society Admin I want to create the wings (blocks, buildings) of the society so that flats can be grouped and labelled the way residents know them.
- **AC-3.1** Given I am a Society Admin, When I add a wing with a code (e.g. `A`) and an optional name (e.g. "Orchid Tower"), Then it appears in the wing list with 0 flats.
- **AC-3.2** Given a wing code that already exists in my society (ignoring upper/lower case), When I save, Then it is refused with an error on the code.
- **AC-3.3** Given a wing with flats, When I change its code and confirm the warning "the labels of N flats change", Then all its flat labels show the new code everywhere, and one audit row records the old and new code.
- **AC-3.4** Given a wing, When I delete it, Then it is deleted only if it has no flats; otherwise it is refused with "remove or move its flats first".
- **AC-3.5** Given the wing list, When I open it, Then I see code, name, number of flats and number of occupied flats per wing.

### US-4 Flats
As a Society Admin I want to record every flat with its area and type so that billing per flat or per sq.ft (F-004) has correct data.
- **AC-4.1** Given a wing, When I add a flat with flat number, floor, type, use and area (section 5.3), Then it appears in the flat list with its label (e.g. `A-302`) and occupancy "Vacant".
- **AC-4.2** Given a flat number that already exists in the same wing (ignoring case), When I save, Then it is refused with an error on the flat number. The same number in another wing is allowed.
- **AC-4.3** Given an area of 0, a negative area, more than 2 decimals or more than 99,999.99 sq.ft, When I save, Then I see an error on the area.
- **AC-4.4** Given the flat list, When I open it, Then I see label, floor, type, use, area, occupancy (Owner-occupied, Rented, Vacant), primary owner and current tenant, 20 per page, with search by label or resident name and filters by wing, type, use and occupancy. It reuses `ListPage` (web) and `ListScreen` (mobile).
- **AC-4.5** Given a flat, When I change its details and save, Then the list and details show the new values; a change of the area writes an audit row with old and new area.
- **AC-4.6** Given a flat that never had a resident link, When I delete it and confirm, Then it is gone from all lists. Given a flat that has or had any link, When I try to delete it, Then it is refused with "this flat has residents or history".
- **AC-4.7** Given a flat, When I open its details, Then I see its data, the owner household, the current tenant household, and a "Past residents" section (US-8).
- **AC-4.8** Given another admin changed the flat after I opened it, When I save, Then it is refused with "someone changed this, please reload".

### US-5 Owners of a flat
As a Society Admin I want to record the owner or co-owners of each flat so that the society knows who is responsible for the flat.
- **AC-5.1** Given a flat, When I add an owner by choosing an existing person of my society or by entering name and mobile number of a new person, with an "owner since" date, Then the person is linked as Owner of that flat. A new person is created as "Invited" exactly as in F-002 US-5 (no message is sent; "Copy invitation text" is offered).
- **AC-5.2** Given a flat with owners, When I add a second owner, Then both show as co-owners, and exactly one of them is marked "primary owner" (the first one, until I change it).
- **AC-5.3** Given a person who already owns another flat in my society, When I add them as owner of this flat, Then they own both, and their flat column in the people list shows both labels (e.g. `A-302, B-101`).
- **AC-5.4** Given the mobile number of a person in another society, When I add them as owner, Then it is refused with the neutral message of F-002 E-4.
- **AC-5.5** Given an owner, When I mark whether the owner household lives in the flat, Then the occupancy follows BR-9.
- **AC-5.6** (sale) Given a flat with owners, When I record a transfer with a date and the new owner(s), Then on that date the links of all old owners and of the owner-household family members end, the new owners are linked, the "Past residents" section shows the old owners with both dates, and each change writes an audit row (AC-1.6).
- **AC-5.7** Given a co-owner leaves the ownership (e.g. gift or death), When I end only their link with a date, Then the other owners stay; if they were the primary owner, I must choose a new primary owner first.
- **AC-5.8** Given an owner link ends and the person has no other current link and no committee role, Then BR-11 applies (access ends).

### US-6 Tenants: move-in and move-out
As a Society Admin I want to record when tenants move in and out so that the society knows who actually lives in a rented flat.
- **AC-6.1** Given a flat without a current tenant household, When I record a move-in with one or more tenants (existing or new person), a move-in date, and optionally the agreement start and end dates and the police verification status, Then the tenant household is current, one tenant is the primary tenant, and the occupancy is "Rented".
- **AC-6.2** Given a flat that already has a current tenant household, When I try to record another tenant move-in, Then it is refused with "record the move-out of the current tenants first"; adding a co-tenant to the current household is allowed.
- **AC-6.3** Given a current tenant household, When I record the move-out with a date, Then the links of all its tenants and its family members end on that date, the occupancy changes (BR-9), and BR-11 applies to each person.
- **AC-6.4** Given a move-in or move-out date in the future, before 1 January 1950, or a move-out date before the move-in date, When I save, Then I see an error on the date.
- **AC-6.5** Given an agreement end date that has passed and no move-out was recorded, When I open the flat list or details, Then the tenancy shows "Agreement expired". Nothing else happens automatically (no automatic move-out).
- **AC-6.6** Given a flat owned by a person, When a tenant moves in, Then the owner links are unchanged.

### US-7 Family members
As an Owner or Tenant I want to add the members of my family who live with me so that they can log in and get the flat's notices, without asking the committee every time.
- **AC-7.1** Given I am an Owner or Tenant with a current link to a flat, When I add a family member with name, mobile number and relation, Then the person is linked as Family member of my household, created as "Invited" as in F-002 (no message sent), and I can copy the invitation text.
- **AC-7.2** Given I am a Society Admin, When I add a family member to the owner household or the tenant household of any flat, Then it works as AC-7.1.
- **AC-7.3** Given I am a Family member, a Treasurer or a Committee member without an Owner or Tenant link to the flat, When I try to add or remove a family member of that flat, also by a direct API request, Then it is refused (403 or "not found").
- **AC-7.4** Given I am an Owner, When I try to add or remove a family member of the **tenant** household of my flat (or the other way round), Then it is refused: each household manages only its own family.
- **AC-7.5** Given a family member of my household, When I remove them (they moved away) with a date, Then their link ends and BR-11 applies.
- **AC-7.6** Given the number belongs to a person who already has an Owner or Tenant link to the same flat, When I add them as family member, Then it is refused with "already linked to this flat".
- **AC-7.7** Given a household with the maximum number of family members (BR-12), When another is added, Then it is refused with the limit in the message.
- **AC-7.8** Given a family member was added by a resident, When the Society Admin opens the flat details or the people list, Then the person shows "added by <resident name>" with the date, and the admin can remove them.

### US-8 Resident history of a flat
As a Society Admin I want to see who lived in a flat and when so that I can answer questions about past owners and tenants (dues, NOCs, police enquiries).
- **AC-8.1** Given a flat with ended links, When I open "Past residents", Then I see each person with relation (Owner, Tenant, Family member), household, move-in and move-out dates, newest first.
- **AC-8.2** Given a link date was entered wrongly, When I correct the move-in or move-out date, Then the history shows the new date and one audit row records the old and new value.
- **AC-8.3** Given a link that was created by mistake, When I remove it as "entered by mistake" and confirm, Then it disappears from the flat and from the history, BR-11 applies, and an audit row records it.
- **AC-8.4** Given a person who moved out, When the admin opens that person in "People", Then their past flats with dates are shown.

### US-9 My flat (resident view)
As a resident I want to see my flat and the people linked to it so that I know my details are right and who in my home has access.
- **AC-9.1** Given I have one or more current links, When I open "My flat", Then I see for each flat: label, wing name, floor, type, area, my relation, and the people of my own household (names, relations, status Invited / Active).
- **AC-9.2** Given I am the Owner or Tenant of my household, When I open "My flat", Then I see the full mobile numbers of my own household members; everyone else sees masked numbers.
- **AC-9.3** Given my flat has an owner household and a tenant household, When I open "My flat", Then I see the names of the primary owner and the primary tenant with masked numbers (Q8 may change this), and nothing about past residents.
- **AC-9.4** Given any resident, When they ask for a flat they are not currently linked to, or for its residents, by screen address or direct API request, Then the answer is "not found". The same for a flat of another society.
- **AC-9.5** Given I have no current link (e.g. a committee member who is not a resident), When I open the home screen, Then "My flat" is not in the menu.
- **AC-9.6** Given "My profile" (F-002 US-7), When I open it, Then it shows my flat labels (from my links) instead of the old free flat label, and I still cannot change them.

### US-10 Existing flat labels become real flats
As a Society Admin I want the people invited in F-002 with a free flat label to be linked to the real flats so that nobody loses access and every resident belongs to a flat.
- **AC-10.1** Given people with a resident role and an F-002 flat label that are not linked to a flat, When I open "Link residents to flats", Then I see each of them with the proposed flat whose label matches (ignoring upper/lower case, spaces, `-` and `/`, e.g. `a 302` matches `A-302`) and the proposed relation from their role (Owner → owner household, Tenant → tenant household, Family member → owner household unless I choose the tenant household).
- **AC-10.2** Given proposals, When I confirm one or all of them, Then the links are created with move-in date "unknown" (shown as "before <date of the link>") and each writes an audit row; the person keeps their status and roles.
- **AC-10.3** Given a label that matches no flat, When I look at the list, Then the person shows "Not linked: <old label>" and I can choose the flat by hand.
- **AC-10.4** Given a person not yet linked, When they log in, Then they keep exactly the access they had in F-002 (no one is logged out or loses a role by the upgrade).
- **AC-10.5** Given the people list, When I filter "Not linked to a flat", Then I see exactly the people with a resident role and no current link.
- **AC-10.6** Given the new version is installed, When an admin invites a resident (F-002 S-6) or edits a person, Then the free flat label field is gone: a resident is invited by choosing a flat and a relation (as US-5, US-6, US-7), and resident roles change only through flat links (BR-8).

### US-11 Bulk import from Excel
As a Society Admin I want to load all wings, flats and residents from one Excel file so that setting up a society of hundreds of flats takes minutes, not days.
- **AC-11.1** (web) Given I am a Society Admin, When I choose "Import from Excel", Then I can download a template (`.xlsx`) with an instructions sheet, a "Flats" sheet and a "Residents" sheet with the columns of section 5.6 and an example row each.
- **AC-11.2** (web) Given a filled file (`.xlsx`, at most 5 MB and the row limits of BR-14), When I upload it, Then nothing is saved yet and I see a preview: numbers of new wings, new flats, new people, links to existing people, unchanged rows, and every error with sheet, row number, column and a message in my language.
- **AC-11.3** (web) Given the preview shows one or more errors, When I look at it, Then "Import" is not possible, and I can download the file back with an added "Errors" column filled per row.
- **AC-11.4** (web) Given the preview shows no errors, When I confirm "Import", Then all rows are saved together, or none if anything fails (BR-13); I see the result counts; every new person is "Invited" and no message is sent.
- **AC-11.5** Given a row for a flat that already exists with the same details, Then it is "unchanged" and skipped. Given a row for an existing flat with different details, Then it is an error "flat exists with different details; change it on the flat screen".
- **AC-11.6** Given a resident row whose number belongs to a person of my society, Then the row links that person; if the name differs, the preview shows a warning (not an error) and the existing name is kept. Given the number belongs to a person of another society, Then the row is an error with the neutral message of F-002 E-4.
- **AC-11.7** (O-S2) Given a cell that contains a spreadsheet formula, When I upload, Then that row is an error "formulas are not allowed; type the value". Given a text cell that starts with `=`, `+`, `-`, `@`, tab or carriage return in a name, wing or flat field, Then it is an error on that cell (BR-15). A mobile number written `+91…` is accepted as a number. *Manager ruling 2026-12-17 (F-003/BUG-11, `06-manager-review.md` C.4): spaces, tabs and carriage returns at the start or end of a cell are trimmed first; the rule on the first character then applies to the trimmed value (so `\t=1+1` is an error and `\tabc` is saved as `abc`).*
- **AC-11.8** Given the same mobile number twice in the file with different names, or two rows for the same flat number in the same wing, Then both rows are errors.
- **AC-11.9** Given two admins import at the same moment, or an admin imports twice by double-click, Then only one import runs and the other gets "an import is already running".
- **AC-11.10** Given a file of the row limit, When I upload and import it on the developer PC, Then the preview appears within 30 seconds and the import finishes within 60 seconds, with a progress or waiting indicator.
- **AC-11.11** Given an import was done, When the Tester reads the audit log, Then one row records who imported which file name and the counts, and each created link writes its audit row (AC-1.6).
- **AC-11.12** (mobile) Given the mobile app, When an admin looks for import, Then it is not offered; the flats and residents it created are visible on mobile like any others (Q10).

### US-12 Export flats and residents to Excel
As a Society Admin or Treasurer I want to download the list of flats and current residents so that I can check it, share it with the committee or use it for other work. *(Included because the F-002 carry-over O-S2 names "bulk import and export"; the product owner can drop it, Q10.)*
- **AC-12.1** (web) Given I am a Society Admin or Treasurer, When I choose "Export to Excel" on the flat list, Then I get an `.xlsx` with the same columns as the import template, for all flats of my society that match the current filters, with current links only.
- **AC-12.2** Given a text value that starts with `=`, `+`, `-`, `@`, tab or carriage return (e.g. in an email), When it is exported, Then the cell shows the text and is never run as a formula (O-S2).
- **AC-12.3** Given an exported file, When it is imported into a society with no flats, Then it gives no errors (the formats fit together). *Manager ruling 2026-12-17 (`06-manager-review.md` C.4): "no errors" holds when the mobile numbers in the file are free for that society (the same society after its structure is emptied, or a society whose residents are not in HSP yet). A number that belongs to a person of another society is reported as "number not available" (F-002 E-4); that is the isolation rule, not a format error.*
- **AC-12.4** Given the export, Then full mobile numbers appear only for roles that may see them (section 4a); for others the column holds masked numbers. One audit row records who exported and how many rows.
- **AC-12.5** Given a Committee member or a resident, When they ask for the export, also by direct API request, Then it is refused.

### US-13 Phase 0 quality items (B-009, B-002, B-008)
As the product owner I want the remaining Phase 0 items done in F-003 so that Phase 0 can be signed off.
- **AC-13.1** (B-009) Given a push to a feature branch or a pull request, When CI runs, Then it also runs the Playwright browser tests on the production build of the web app with a fresh database and the local mail catcher; any failing browser test makes the run red, and the screenshots and traces of a failure are kept as a download of the run.
- **AC-13.2** (B-002, confirmed default) Given the English texts of F-001, F-002 and F-003 (front-end JSON files and backend message files), When the developer finishes, Then a Hindi and a Marathi draft exists for every key, and the list of keys is the same in all three languages (a test checks it).
- **AC-13.3** (B-002) Given the drafts, When the product owner (or the person he names) approves them and the approval is recorded with name and date in `03-dev-notes.md`, Then a person who chose Hindi or Marathi sees all F-001 to F-003 screens in that language. Until approval, the drafts are not shown and the screens stay in English; AC-7.3 of F-002 stays "partly", which does not block (ADR-008).
- **AC-13.4** (B-008) Given the dependency audit and the container images, When CI runs, Then the moderate advisories in `glob` and `minimatch` are fixed or each is recorded with a reason, and `postgres:16-alpine` is pinned to a fixed version in every place it is used (compose, tests, CI).
- **AC-13.5** (web) Given every F-003 screen in section 6, When the Tester opens it in Chrome at 1280 px and 390 px, Then screenshots of the normal and the main error state are stored in this feature's `screenshots/` folder.
- **AC-13.6** (mobile) Given the mobile code, When CI runs, Then automated tests cover the F-003 screens of section 6 that exist on mobile, and the app bundles for Android and iOS without errors.
- **AC-13.7** Given the new screens and messages, When I look at the code, Then every visible text comes from a translation key and the English file is complete.
- **AC-13.8** Given the permission table in section 4a, When each role calls each new action through the API, Then allowed actions succeed and all others answer 403 or "not found"; one automated test covers every new cell (as F-002 AC-3.1). A flat, wing or link of society B is never visible or changeable from society A.

## 3a. Device checks: DEFERRED, not passed
Needs a real phone. Product owner's decision of 2026-12-11: after the web app is complete (B-007). No stage of F-003 may mark these as passed. **DC-1 to DC-6 of F-002 and AC-8.9 of F-002 stay not passed; F-003 does not change them.**

| ID | Check | From |
|---|---|---|
| DC-7 (new) | Flat list, flat details, move-in, move-out, "My flat" and "Add family member" are readable and usable on an Android phone and the iPhone 13, with the share sheet for the invitation text | US-4 to US-9 |

The Manager adds DC-7 to B-007.

## 4. Business rules
Numbers in BR-12 and BR-14 are proposals (Q5, Q9). The server takes them from settings.

| ID | Rule |
|---|---|
| BR-1 | Everything of this feature belongs to one society. Nobody sees or changes wings, flats or links of another society (F-002 BR-1). Residents see only flats they are currently linked to. |
| BR-2 | A flat belongs to exactly one wing. Its label is `<wing code>-<flat number>`. Wing codes are unique in the society, flat numbers are unique in the wing, both ignoring upper/lower case. (Q1) |
| BR-3 | Area is in sq.ft with at most 2 decimals, greater than 0 and at most 99,999.99. Which area it is (carpet, built-up, super built-up) is one setting for the whole society (Q2). Money and per-sq.ft rates are not part of F-003 (F-004). |
| BR-4 | A flat has at most one owner household and at most one current tenant household. Each household with people has exactly one primary person (primary owner, primary tenant). |
| BR-5 | A person can have current links to several flats of the same society (F-002 Q4), but at most one current link to one flat (not Owner and Family member of the same flat). |
| BR-6 | Move-in and move-out dates are dates in Asia/Kolkata, not in the future and not before 1 January 1950. A move-out date is on or after the move-in date. A link with no move-out date is current. |
| BR-7 | Ending links: a sale (transfer) ends all owner links and the owner-household family on the transfer date; a tenant move-out ends all tenant links and the tenant-household family on the move-out date. Ended links are kept as history and are never deleted, except a link removed as "entered by mistake" (audit row kept). |
| BR-8 | Resident roles follow flat links (Q4): a person has the role Owner while they have at least one current Owner link, Tenant while at least one current Tenant link, Family member while at least one current Family link. Admins no longer set these three roles by hand. Committee roles (Society Admin, Treasurer, Committee member) are set by hand as in F-002 and are independent of flats. Exception: people not yet linked after the upgrade keep their F-002 roles until linked (US-10). |
| BR-9 | Occupancy of a flat is shown, never typed: **Rented** if it has a current tenant household; otherwise **Owner-occupied** if the owner household is marked "lives here"; otherwise **Vacant**. |
| BR-10 | Who may do what is in section 4a. Owners and Tenants manage only the family of their own household. Only the Society Admin changes wings, flats, owners and tenants, and imports (F-002 BR-10). |
| BR-11 | When a person's last current link ends and they have no committee role, their access ends: their status becomes Deactivated as in F-002 AC-6.3 (sessions end with the next request), with an audit row. A person with another current link or a committee role keeps access, with the remaining roles. Linking a Deactivated person again asks the admin to confirm reactivation. (Q7) |
| BR-12 | At most 20 family members per household (Q5). |
| BR-13 | An import is all or nothing: if any row has an error, nothing is saved. It only creates wings, flats, people and links; it never changes or deletes existing data. Only one import per society runs at a time. (Q9) |
| BR-14 | An import file is `.xlsx`, at most 5 MB, at most 2,000 rows on "Flats" and 5,000 rows on "Residents" (Q9). |
| BR-15 | Names, wing codes, wing names and flat numbers refuse characters of the Unicode groups Cc and Cf (O-S1) and must start with a letter or a digit. On export, any text cell that starts with `=`, `+`, `-`, `@`, tab or carriage return is written so that a spreadsheet shows it as text and never runs it (O-S2). Import reads cell values as text and never runs formulas. |
| BR-16 | Every change of a link (create, end, date correction, removal by mistake, transfer), of a flat's area, of a wing code, of the society profile, every import and every export writes an audit row with who, when, what, and old and new value where there is one (SEC-27, F-002 BR-13). Audit rows hold no full mobile numbers. |
| BR-17 | No messages are sent by this feature. New people are "Invited" (30 days, F-002 BR-12) and the admin or resident shares the invitation text (F-002 Q6). Notifications come with F-010. |
| BR-18 | Edits of the profile, a wing, a flat or a link are refused when someone else changed the same record after it was opened (F-002 AC-6.7). |

## 4a. Permission table additions
Extends F-002 section 4a. "Own" means flats the person is currently linked to.

| Action | Society Admin | Treasurer | Committee member | Owner | Tenant | Family member |
|---|---|---|---|---|---|---|
| Society profile: view (without PAN, GSTIN) | Yes | Yes | Yes | Yes | Yes | Yes |
| Society profile: view PAN and GSTIN | Yes | Yes | No | No | No | No |
| Society profile: change | Yes | No | No | No | No | No |
| Wings, flats, residents and history of any flat: view | Yes | Yes | Yes | No | No | No |
| Wings and flats: create, change, delete | Yes | No | No | No | No | No |
| Owners and tenants of any flat: add, move in, move out, transfer, correct, remove by mistake | Yes | No | No | No | No | No |
| Family members of any flat: add, remove | Yes | No | No | No | No | No |
| Link residents to flats (US-10) | Yes | No | No | No | No | No |
| Import from Excel | Yes | No | No | No | No | No |
| Export to Excel | Yes | Yes | No | No | No | No |
| My flat: view own flats | if linked | if linked | if linked | Yes | Yes | Yes |
| Family members of own household: add, remove | (as Admin) | No | No | Yes, owner household | Yes, tenant household | No |

Full mobile numbers in flat screens follow the F-002 row "See the full mobile number": Society Admin and Treasurer only, plus AC-9.2 (household head sees own household).

## 5. Data (business view)
### 5.1 Society profile
| Field | Required | Validation / format | Notes |
|---|---|---|---|
| Name | Yes | 2 to 150 characters (F-002), BR-15 | Exists since F-002 |
| Registration number | No | Up to 50 characters | E.g. under the state co-operative societies act |
| Registration date | No | Date, not in the future | |
| Address line 1 | Yes | Up to 150 characters | Required when the profile is saved; the society created by the F-002 set-up has none until then |
| Address line 2, locality | No | Up to 150 characters each | |
| City | Yes | Up to 80 characters | |
| State | Yes | One of the Indian states and union territories | |
| PIN code | Yes | 6 digits, first digit not 0 | |
| Society email | No | Valid email, up to 254 characters | |
| Society phone | No | Indian mobile or landline with STD code | |
| PAN | No | `AAAAA9999A` | Admin and Treasurer only |
| GSTIN | No | 15 characters, standard GSTIN format | Admin and Treasurer only; used by billing later |
| Area basis | Yes | Carpet, Built-up, Super built-up | Default Carpet (Q2) |

### 5.2 Wing / block
| Field | Required | Validation / format | Notes |
|---|---|---|---|
| Code | Yes | 1 to 10 letters or digits, unique in the society ignoring case | Used in the flat label |
| Name | No | 1 to 50 characters, BR-15 | E.g. "Orchid Tower" |

### 5.3 Flat
| Field | Required | Validation / format | Notes |
|---|---|---|---|
| Wing | Yes | An existing wing | |
| Flat number | Yes | 1 to 10 characters: letters, digits, `-`, `/`; starts with a letter or digit; unique in the wing ignoring case | E.g. `302`, `G-1`, `S/4` |
| Floor | Yes | Whole number from -3 to 200; 0 = ground | |
| Type | Yes | 1RK, 1BHK, 2BHK, 3BHK, 4BHK, 5BHK or more, Penthouse, Row house, Shop, Office, Other (Q3) | |
| Use | Yes | Residential, Commercial | Default from the type (Shop, Office → Commercial); billing may differ (F-004) |
| Area (sq.ft) | Yes | BR-3 | Basis from the society profile |
| Share certificate number | No | Up to 30 characters | Issued per flat by co-operative societies |
| Owner household lives here | Yes | Yes / No | Default Yes; drives occupancy (BR-9) |
| Label, occupancy | System | BR-2, BR-9 | Shown, never typed |

### 5.4 Link of a person to a flat
| Field | Required | Validation / format | Notes |
|---|---|---|---|
| Person | Yes | Existing person of the society, or new: name and mobile as F-002 (Indian numbers only, F-002 Q10) | New people are "Invited" |
| Relation | Yes | Owner, Tenant, Family member | |
| Household | For family members | Owner household or tenant household | Owners and tenants are their own household |
| Family relation | For family members | Spouse, Son, Daughter, Father, Mother, Brother, Sister, Other relative | |
| Primary | System + Admin | One per household | First person by default |
| Move-in date ("owner since" for owners) | Yes, except links created by US-10 | BR-6 | US-10 links show "before <date>" |
| Move-out date | No | BR-6 | Empty = current |
| Added by, added on | System | | Shown to the admin (AC-7.8) |

### 5.5 Tenancy (tenant household)
| Field | Required | Validation / format | Notes |
|---|---|---|---|
| Agreement start, agreement end | No | Dates; end after start | Typical leave-and-licence of 11 months; end may be in the future |
| Police verification | No | Not recorded, Pending, Done (with date) | Information only; no document upload in F-003 |

### 5.6 Import template columns
- **Flats sheet:** Wing code, Wing name, Flat number, Floor, Type, Use, Area (sq.ft), Share certificate number, Owner household lives here (Y/N).
- **Residents sheet:** Wing code, Flat number, Relation (Owner, Tenant, Family of owner, Family of tenant), Family relation, Name, Mobile, Email, Primary (Y/N), Move-in date, Agreement start, Agreement end, Police verification.
- Dates as `DD-MM-YYYY` or real Excel dates; mobile numbers in any form F-002 AC-1.3 accepts.
- The architect may add a hidden version marker to reject old templates.

## 6. Screens & flows
Same screens on web and mobile, except import and export (web only, Q10). The menu depends on the role (F-002).

| # | Screen | Who | Content |
|---|---|---|---|
| S-10 | Society profile | All (view); Society Admin (edit) | Section 5.1 fields, edit button for the admin |
| S-11 | Wings | Admin, Treasurer, Committee (view); Admin (edit) | List: code, name, flats, occupied; add, edit, delete |
| S-12 | Flats | Admin, Treasurer, Committee | `ListPage`/`ListScreen`: label, floor, type, use, area, occupancy, primary owner, tenant; search, filters; "Add flat", "Import", "Export" (web, by role) |
| S-13 | Flat details | Admin, Treasurer, Committee | Flat data; owner household; tenant household with agreement and police verification; past residents; actions for the admin: edit, add owner, transfer, move tenants in or out, add or remove family, correct dates, remove by mistake |
| S-14 | Add / move-in form | Admin (all), Owner/Tenant (family of own household) | Choose existing person or enter name and number; relation; dates; then "Copy invitation text" for new people |
| S-15 | Move-out / transfer form | Admin | Date, who leaves, new owners for a transfer; summary of who loses access (BR-11) before confirming |
| S-16 | Link residents to flats | Admin | US-10 proposals, confirm one or all, choose by hand |
| S-17 | Import from Excel (web) | Admin | Steps: download template → upload → preview with counts, errors, download error file → import → result |
| S-18 | My flat | Residents with a current link | US-9; "Add family member" and "Remove" for the household head |
| S-5 / S-6 / S-7 / S-8 changed | People, Invite, Person details, My profile (F-002) | As in F-002 | Flat column shows all current flat labels; filter "Not linked to a flat"; invite of a resident = choose flat and relation instead of free text; person details show current and past flats; profile shows flat labels |

```
 S-12 Flats (web)                                                    S-18 My flat (mobile)
+---------------------------------------------------------------+   +--------------------------+
| Flats                         [Import] [Export] [+ Add flat]  |   | My flat                  |
| Search [______]  Wing [v]  Type [v]  Use [v]  Occupancy [v]   |   | A-302 · Wing A · Floor 3 |
| A-101  1  2BHK  Res  850.00  Owner-occ  Asha Patil      -     |   | 2BHK · 850.00 sq.ft      |
| A-302  3  2BHK  Res  850.00  Rented     R. Kulkarni  S. Shah  |   | You: Owner (primary)     |
| B-G1   0  Shop  Com  210.50  Vacant     M. Deshmukh     -     |   | Household                |
| 1-20 of 312                                         < 1 2 >   |   |  Sunita Patil  Spouse    |
+---------------------------------------------------------------+   |   ******4410  Active     |
                                                                    | [+ Add family member]    |
 S-17 Import (web)                                                  +--------------------------+
 1 Download template  2 Upload [choose .xlsx]  3 Preview  4 Done
 Preview: 3 new wings · 312 new flats · 540 new people · 12 links to existing people · 0 unchanged
 Errors (4): Residents row 17, Mobile: "not a valid Indian mobile number" ...   [Download file with errors]
```
Flows:
- Set-up: profile (S-10) → wings (S-11) → flats (S-12) one by one or import (S-17) → link F-002 residents (S-16).
- Tenant arrives: flat details (S-13) → move tenants in (S-14) → copy invitation text → tenant adds own family (S-18).
- Tenant leaves: flat details → move-out (S-15) → summary of who loses access → confirm.
- Sale: flat details → transfer (S-15) with new owners → old owners in past residents.

## 7. Notifications
| Event | Channel | To whom | Message idea |
|---|---|---|---|
| Person added (owner, tenant, family, import) | None from the system. The admin or resident copies the F-002 invitation text and shares it (F-002 Q6) | The new person | F-002 invitation text |

Ideas for **F-010**, not built here: family member added by a resident → Society Admin; tenant agreement ends in 30 days → Society Admin and primary owner; access ended by move-out → the person.

## 8. Edge cases & errors
| # | Case | Expected |
|---|---|---|
| E-1 | Society without wings (one building, or row houses) | The admin creates one wing (e.g. code `A` or `R`); labels carry that code (Q1) |
| E-2 | Builder-owned unsold flat, or owner unknown | A flat may have no owner; occupancy "Vacant" |
| E-3 | Owner lives abroad with only a foreign number | Cannot be added as a person (F-002 Q10, Indian numbers only); the flat may stay without owner link; listed in Q6 |
| E-4 | Children or elderly without their own mobile number | Not recorded in F-003 (one person = one number, F-002 BR-4, E-3); Q6 |
| E-5 | Two unrelated flatmates rent one flat | One tenant household with two co-tenants, one primary |
| E-6 | Owner is also a committee member | Owner link plus committee role; moving out removes the Owner role only, access stays (BR-11) |
| E-7 | Owner rents out the flat and moves elsewhere in the same society | Owner link stays ("lives here" = No) and a new link to the other flat (as Tenant or Owner) is added; both labels shown |
| E-8 | Tenant becomes the owner (buys the flat) | Transfer to that person; the tenant household moves out on the same date; the person keeps access (new Owner link) |
| E-9 | Move-out recorded for the only Society Admin's flat | Access stays because of the committee role (BR-11); F-002 BR-11 still protects the last admin |
| E-10 | Primary owner's link ends while co-owners stay | Admin must choose a new primary owner first (AC-5.7) |
| E-11 | Import file with an empty sheet, wrong columns, an old template, a password, or not an `.xlsx` | Refused before the preview with one clear message; nothing saved |
| E-12 | Import file with merged cells, hidden rows or extra sheets | Hidden rows are read like others; merged cells use the top-left value; extra sheets are ignored and named in the preview |
| E-13 | The admin leaves the import page during the preview | Nothing saved; the next upload starts again |
| E-14 | The server stops in the middle of an import | Nothing saved (BR-13) |
| E-15 | A person in the import already exists in my society as Deactivated | Error on the row: "deactivated person; reactivate on the people screen first" |
| E-16 | Wing code changed while another admin edits a flat of that wing | The flat edit still saves; labels follow the new code |
| E-17 | Number search in the flat list by a Committee member | Same rule as the people list (AC-1.2): only last 4 digits or fewer |
| E-18 | A resident opens "My flat" right after the admin ended their link | "Not found" for that flat; if no link and no committee role is left, login screen on the next request (BR-11) |
| E-19 | Flat number typed with spaces (`A 302`) | Refused on the flat number field (letters, digits, `-`, `/` only); the import shows the same error |
| E-20 | A family member removed by the owner is also a committee member | Only the Family member link and role end; access stays |

## 9. Out of scope
- Billing, charge heads, rates per sq.ft, opening balances or dues per flat (F-004, F-005). Ownership share percentages.
- Parking slots and vehicles (F-020); staff, domestic help (F-021); visitors (F-014).
- Uploading documents: sale deed, leave-and-licence agreement, police verification form, society logo (file storage comes with F-007; documents with F-017). NOC and share-certificate transfer workflow (F-017).
- People without a mobile number, and foreign numbers (Q6, F-002 Q10).
- Several societies per person (F-023). Merging or splitting flats.
- Sending any message (F-010, F-025). Bulk "copy invitation texts" for many people at once.
- Import that updates or deletes existing data; import from `.xls`, `.csv` or Google Sheets; import or export on mobile (Q10).
- Configurable permissions for committee members and tenants (B-006). Resident directory (F-019).
- Device checks (section 3a). DC-1 to DC-6 and AC-8.9 of F-002 stay open.
- Row-level security inside the database: F-024, right after F-003. Every new table of F-003 is a society table and will be covered there.

## 10. Open questions (for product owner)
"Blocks the architect" means the answer changes the data or the main flow. If you agree with all defaults, answer "defaults OK".

| # | Question | Proposed default | Blocks the architect | Answer |
|---|---|---|---|---|
| Q1 | Is one level of grouping enough: a wing (or block, or building) that holds flats? Some large societies have buildings that each have wings (Building 2, Wing B). | One level. A society with buildings and wings uses codes such as `2B`. A society without wings creates one wing. Labels are always `<wing code>-<flat number>` | **Yes** | Product owner, 2026-12-12: "defaults OK" (default accepted) |
| Q2 | Which area is recorded for a flat, and is one number enough? Billing per sq.ft (F-004) needs to know. | One area per flat in sq.ft; the society chooses once whether it is carpet, built-up or super built-up area (default carpet) | **Yes** | Product owner, 2026-12-12: "defaults OK" (default accepted) |
| Q3 | Is a fixed list of flat types enough (section 5.3), or should each society define its own? | Fixed list plus "Other", and a separate "Use" (Residential, Commercial) | **Yes** | Product owner, 2026-12-12: "defaults OK" (default accepted) |
| Q4 | Should the roles Owner, Tenant and Family member follow the flat links automatically (BR-8), so an admin cannot give someone the Owner role without a flat? | Yes, automatic. Committee roles stay manual | **Yes** | Product owner, 2026-12-12: "defaults OK" (default accepted) |
| Q5 | May an Owner or Tenant add family members (who then get a login) without the committee's approval? What is the maximum per household? | Yes, no approval; the admin sees "added by" and can remove them; at most 20 per household | **Yes** | Product owner, 2026-12-12: "defaults OK" (default accepted) |
| Q6 | Should the society record people who have no Indian mobile number (children, elderly parents, owners abroad)? They would have no login. | Not in F-003. Ask again with the resident directory (F-019) or billing (F-004) | No | Product owner, 2026-12-12: "defaults OK" (default accepted) |
| Q7 | When someone moves out and has no other flat and no committee role, should their login end automatically? | Yes, at once when the move-out is saved; the admin sees who loses access before confirming (S-15) | **Yes** | Product owner, 2026-12-12: "defaults OK" (default accepted) |
| Q8 | Should an owner and the tenant of the same flat see each other's full mobile number in "My flat"? | No: names and masked numbers only (privacy). They exchange numbers privately | No | Product owner, 2026-12-12: "defaults OK" (default accepted) |
| Q9 | Import: all or nothing, create only, up to 2,000 flats and 5,000 residents per file, 5 MB? | Yes to all four | **Yes** | Product owner, 2026-12-12: "defaults OK" (default accepted) |
| Q10 | Import and export only on the web (not on mobile), and is the export (US-12) wanted in F-003 at all? | Web only; yes, keep the export (Society Admin and Treasurer) | No | Product owner, 2026-12-12: "defaults OK" (default accepted) |
| Q11 | Should a sale (transfer) need anything more, such as a NOC or the society's approval step? | No: the admin records the transfer once it has happened. NOC with F-017 | No | Product owner, 2026-12-12: "defaults OK" (default accepted) |
| Q12 | Are the society profile fields (section 5.1) and the tenant fields (agreement dates, police verification) the right ones? | Yes as listed; logo with file storage later | No | Product owner, 2026-12-12: "defaults OK" (default accepted) |
| Q13 | May the Treasurer or Committee members also change flats or move people in and out? | No, only the Society Admin (as F-002 BR-10). Configurable later (B-006) | No | Product owner, 2026-12-12: "defaults OK" (default accepted) |
| Q14 | When a tenant's agreement end date has passed, should anything happen automatically? | No; it only shows "Agreement expired". Reminders with F-010 | No | Product owner, 2026-12-12: "defaults OK" (default accepted) |
| Q15 | People invited in F-002 whose flat label matches no flat: is it fine that they keep their access and show "Not linked" until an admin links them? | Yes; nobody loses access by the upgrade | No | Product owner, 2026-12-12: "defaults OK" (default accepted) |
| Q16 | B-002: the developer drafts Hindi and Marathi texts and you approve them. Who approves, you or a person you name? | Recorded as the confirmed default (no answer received); you approve unless you name someone | No | Product owner, 2026-12-12: "defaults OK" (Manager default accepted) |
| Q17 | F-002 Q12: who runs the timed clean-machine setup (F-002 AC-8.9), and on which PC? | No default. Without such a PC it stays open and Phase 0 cannot close | No (Phase 0 sign-off) | |
| Q18 | Phase 0 end checks list the phone checks that you deferred to the end of Phase 1. Should they move to the Phase 1 end checks? | Yes, move them to Phase 1 (matches your words of 2026-12-11); the Manager records it | No (Phase 0 sign-off) | Product owner, 2026-12-12: "defaults OK" (Manager default accepted: phone checks move to Phase 1) |

## 11. Reuse notes
Reuse check: searched `docs/FEATURE_REGISTRY.md`, the migrations (V1 to V8) and the people module. No wing, flat or link exists; `society_member.flat_label` (V2, up to 30 characters) is the free label to be replaced; `society` has only a name.

| Need | Existing candidate | Decision | Reason |
|---|---|---|---|
| Society profile | `Society` entity, `society` table (V2) | Extend with the profile fields | Same record; platform-level per ADR-007, so the architect keeps it in its own repository |
| Free flat label | `society_member.flat_label`, `needsFlatLabel`, `inviteSchema`, `personSchema` | Replace by links (US-10); keep the column read-only until all people are linked | F-002 Q3 promised this |
| People, invite, roles, status, deactivate | People module (`com.hsp.people`), `PeopleListScreen`, `InviteScreen`, `PersonScreen`, `RolePermissions` | Extend; new people from flat screens and import go through the same invite rules | One way to create a person |
| Flat, wing, link lists | `ListPage`, `DataTable`, `FilterBar` (web), `ListScreen` (mobile), `useListState`, `PageQuery`/`PageResponse` | Reuse as-is (after the BUG-6, BUG-7 fix in US-1) | Generic list kits |
| Forms, confirm dialogs | `FormField`, `TextField`, `CheckboxGroup`, `NativeSelect`, `ConfirmDialog`, `confirmAction` | Reuse | |
| Audit of every link change | `AuditLog`, `AuditAction` | Reuse, add actions | SEC-27 |
| Name, number and text rules | `nameSchema`, `mobileSchema`, `MobileNumber`, `@ValidMobile` | Extend `nameSchema` and the backend rule with BR-15 | One rule for every name field |
| Concurrent edits, one import at a time | `requireVersion`, `forceIncrementVersion`, `SocietyService.lock`, `AdvisoryLock` | Reuse | |
| Invitation text | `buildInviteText`, share sheet (mobile) | Reuse | |
| Permissions and menu | `Permission`, `RolePermissions`, `MENU`/`visibleMenu`, `RequirePermission` | Extend with section 4a | |
| Error answers and texts | `GlobalExceptionHandler`, `ErrorCode`, `describeError`, locale files | Extend | |
| Excel read and write | none | Create new (generic): one spreadsheet reader/writer with the formula rules of BR-15, usable by F-012 reports | F-012 also exports to Excel |
| Browser tests in CI | Playwright set-up in `web/e2e` | Extend CI (B-009) | |
| Dates in IST | `BusinessTime`, `formatDate` | Reuse | Move dates are IST dates |

## 12. Traceability (request → stories)
| Request point | Covered by |
|---|---|
| Society profile | US-2, section 5.1, Q12 |
| Wings / blocks | US-3, BR-2, Q1 |
| Flats (area sq.ft, type) | US-4, BR-3, section 5.3, Q2, Q3 |
| Owners / tenants | US-5, US-6, BR-4, BR-5, BR-8, Q4 |
| Family members | US-7, BR-12, Q5 |
| Move-in / move-out | US-6, US-5 (transfer), US-8, BR-6, BR-7, BR-11, Q7 |
| Bulk import from Excel | US-11, BR-13 to BR-15, section 5.6, Q9 |
| Residents see only their own flat's data | US-9 (AC-9.4), BR-1, AC-13.8 |
| Flats replace the F-002 free flat label (migration) | US-10, AC-9.6, Q15 |
| B-012: BUG-8, SEC-26, BUG-4, SEC-30, SEC-28 app part, SEC-27, BUG-6, BUG-7, O-B7 | US-1 (AC-1.1 to AC-1.9), AC-1.6 also BR-16 |
| O-S1 (Cc/Cf in names and labels) | AC-1.10, BR-15 |
| O-S2 (formulas in import and export) | AC-11.7, AC-12.2, BR-15 |
| ARCHITECTURE.md update, F-002 design section 0 note | Architect tasks (HANDOFF note), AC-1.2 |
| B-009 Playwright in CI | AC-13.1 |
| B-002 Hindi and Marathi texts | AC-13.2, AC-13.3, Q16 |
| B-008 npm advisories, PostgreSQL image | AC-13.4 |
| Reuse ListPage/ListScreen, people module, AuditLog, PageQuery | Section 11, AC-4.4 |
| F-024 follows F-003 | Section 9 |
| DC-1 to DC-6, AC-8.9 not passed | Section 3a, Q17, Q18 |
| Web and mobile together, web by screenshots | AC-13.5, AC-13.6, section 3a (DC-7) |

## 13. Size and proposed split
13 stories, more than F-002. My rough view, not an estimate: US-1 is about 1 to 1.5 days (Manager), US-5, US-6, US-7, US-10 and US-11 each likely exceed 2 developer days with web and mobile. Proposed slices on the same branch, each usable on its own:
- **Slice 0, "carry-over" (first):** US-1, AC-13.4 (B-008), AC-13.1 (B-009, early so later browser tests run in CI).
- **Slice A, "structure":** US-2, US-3, US-4.
- **Slice B, "residents":** US-5, US-6, US-7, US-8, US-9, US-10.
- **Slice C, "import and export":** US-11, US-12.
- **At the end:** AC-13.2, AC-13.3 (B-002 texts, so the F-003 keys are included), AC-13.5 to AC-13.8 per slice.

The Architect estimates; the Manager decides the split.

## 14. Self-verification
| Instruction | Status | Evidence |
|---|---|---|
| Seven scope points of the F-003 row | ✅ | Section 12, rows 1 to 7 |
| B-012 items, all nine, B-012 first | ✅ | US-1, AC-1.1 to AC-1.9, marked first task |
| O-S1, O-S2 for names, labels, import and export | ✅ | AC-1.10, AC-11.7, AC-12.2, BR-15 |
| B-009, B-002, B-008 | ✅ | AC-13.1 to AC-13.4; B-002 marked as confirmed default (Q16) |
| Reuse ListPage/ListScreen, people module, AuditLog, PageQuery | ✅ | Section 11 |
| Migration of existing flat labels | ✅ | US-10 |
| Residents see only their own flat | ✅ | AC-9.4, BR-1, AC-13.8 |
| F-024 follows F-003 | ✅ | Section 9 |
| DC-1 to DC-6, AC-8.9 not marked passed | ✅ | Section 3a; Q17, Q18 |
| Business decisions not guessed | ✅ | Q1 to Q18 with defaults; 7 block the architect (Q1, Q2, Q3, Q4, Q5, Q7, Q9) |
| No technical design | ⚠️ | Only where B-012 names code (test names, method), as given by the Manager |

## Remark 2026-12-27 (architect, F-025 design): what F-025 changes here
Nothing above is rewritten. F-025 "Login codes by e-mail" (`docs/features/F-025-login-codes-by-email/02-design.md` sections 3 and 7.5) changes these points once it is built:
- **S-14 (add and move-in forms):** a new person (name and number) needs an e-mail address; an existing person has no address field and keeps the stored address.
- **S-18 "Add family member":** the address is required. Decision D-1 (the answer 409 for a number that is in HSP) stays; new are a limit per resident (5 refused tries, 10 added people in 24 hours) and the records `FAMILY_ADD_REFUSED` and `FAMILY_ADD_LIMIT_REACHED` (SEC-3, B-017).
- **S-17 and the import file:** the e-mail column is required for a row that creates a person; a row that matches an existing person never changes the stored address; sharing rules (at most 4 people of a society per address, none for committee roles) are row errors.
The limits and the sharing rules are defaults that are applied and not approved by the product owner.

## ▶ START NEXT AGENT
See the block at the end of the latest note in `HANDOFF.md`. Next: **You, the product owner** (Q1, Q2, Q3, Q4, Q5, Q7, Q9, or "defaults OK"), then `architect`.
