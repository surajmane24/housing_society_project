# F-003 Society structure & residents: Technical design
**Author:** architect · **Date:** 2026-12-12 · **Based on:** `01-requirements.md` v1 (13 stories, 91 ACs; product owner 2026-12-12: "defaults OK" for Q1 to Q16 and Q18; Q17 open, Phase 0 sign-off only) · **Decisions:** ADR-009 (resident roles follow flat links), ADR-010 (spreadsheet import and export), ADR-007 amended (F-003 guard rails)

## 0. Summary
- **Four slices on one branch, in this order:** slice 0 "carry-over" (B-012 in its order, O-S1, B-008, B-009), slice A "structure" (profile, wings, flats), slice B "residents" (links, households, BR-8, BR-11, My flat, upgrade of the F-002 flat labels), slice C "import and export". Texts (B-002) and the closing checks come last.
- **Estimate: 35.85 developer days** (table in section 9): slice 0 4.6, A 7.75, B 14.75, C 6.0, end 2.75. US-1 alone (T-1 to T-9) is 3.1 days, more than the Manager's 1 to 1.5, because O-S1 and the web and mobile parts of BUG-6/BUG-7 are in it.
- **What can be cut if time runs short** (the Manager decides, section 9.2): slice C to a later batch (−6.0), only the export (−1.0), the rare admin flows on mobile (−1.25).
- **One new module** `com.hsp.flat` (wings, flats, tenancies, links, import, export) and one change to the society module (profile). The people module gets a small service for the flat module and a port the flat module implements, so there is no cycle (ADR-009).
- **No new direct SQL, no new entity-manager user, no `runAsPlatform`, no new query function.** Four new guard rails, each with a bad and a good example (section 7.3).
- **Changes to the F-002 API and schema are marked ⚠ F-002 CHANGE** (section 3.9 and 4.4). Existing data is kept: nobody loses a role or a session by the upgrade (AC-10.4).

Choices I made that a first reading of the requirements does not give:

| Point | Choice | Why |
|---|---|---|
| Where resident roles live (BR-8) | Still in `society_member.roles`, **written only by the link code** (one method in the people module), never read from the links at login | The login check (`AccessDirectory.loadAccess`) stays as it is: one row, no join, no change to the hottest path. ADR-009 |
| People not yet linked (US-10) | New column `society_member.roles_follow_links` (false for every F-002 person). The link code sets it to true on the first link | "Keep the F-002 roles until linked" becomes a fact in the data, not a guess. The filter "Not linked to a flat" is exact (AC-10.5) |
| A Deactivated person with no role | The roles check allows an empty role list only for `DEACTIVATED` | BR-11 ends access by removing the last resident role; the check of V2 would refuse that |
| Resident adds a family member whose number is already in HSP (AC-7.1) | Refused with the neutral `MOBILE_NOT_AVAILABLE` ("ask your Society Admin"), except "already linked to this flat" (AC-7.6) | Otherwise any resident could attach any person of the society to his household, and learn who is in the society. The admin can link existing people. Decision D-1, for the Manager (section 11) |
| Import model | Stateless: preview and import both upload the file; the import sends the hash of the previewed file and runs all checks again in one transaction | Nothing half-done is stored between the two steps (E-13); a changed file is refused. ADR-010 |
| Spreadsheet library | Apache POI `poi-ooxml` 5.4.0 or later (Apache-2.0) | Section 2.3, ADR-010 |
| Export cells starting with `=`, `+`, `-`, `@`, tab, CR | Written as text cells **with the "quote prefix" style**, value unchanged | Excel and LibreOffice show the text and keep it text when edited; the value stays the same, so the export imports again (AC-12.3) |
| Ids (SEC-30) | `UuidGenerator.Style.RANDOM` | Checked in Hibernate 7.4.15: `VERSION_7` exists too, but it puts the creation time into every id in a URL. RANDOM shows nothing |
| Number search (SEC-26, BUG-4) | One class `MobileSearch` in `com.hsp.common.contact`, used by the people list and the flat list | Same rule on every screen (E-17). Dated note on F-002 design section 0 |
| Cc/Cf exception for Devanagari (AC-1.10) | ZWNJ (U+200C) and ZWJ (U+200D) are allowed only **between two Devanagari characters** (U+0900 to U+097F, U+A8E0 to U+A8FF). Everything else in Cc, Cf, Zl, Zp and lone surrogates is refused | The joiners are needed for half forms (क्‍ष); at the start, at the end or next to Latin text they have no use and only hide text |

## 1. Reuse plan
Searched `docs/FEATURE_REGISTRY.md`, `backend/src` (all packages, migrations V1 to V8), `packages/shared`, `web/src`, `mobile/src`, `web/e2e`, `.github/workflows/ci.yml`. No wing, flat, tenancy, link, spreadsheet or file-upload code exists.

| Need | Existing component | Decision | Reason |
|---|---|---|---|
| Society profile | `Society` (platform-level), `SocietyRepository`, `SocietyService` | **Extend**: new columns, `SocietyProfileService` in `society.service` | Same record. Stays inside its own repository (ADR-007); new guard rail: `SocietyRepository` only in `com.hsp.society.service` |
| Serialise changes per society | `SocietyService.lock` | **Reuse as-is** | Every link change also changes roles and status of members, which the people code serialises with this lock (F-002 design 5.5). One lock order for both |
| One import at a time | `AdvisoryLock.lock` | **Extend**: `tryLock(key)` (`pg_try_advisory_xact_lock`), same class, already on the direct-SQL list | A second import must be refused at once (AC-11.9), not wait |
| Create people from flat screens and the import | `PeopleCommandService.invite` rules, `refuseNumberInUse`, `MobileNumber` | **Extend**: new `ResidentAccessService` in `people.service` reuses the same rules | One way to create a person (F-002 US-5); `PersonRepository` stays in `people.service` |
| End sessions when access ends | `AccessEnded` event, `AccessEndedListener` | **Reuse as-is** | BR-11 publishes the same event |
| Concurrency of edits | `requireVersion`, `forceIncrementVersion` | **Reuse** | BR-18 |
| Audit | `AuditLog.record`, `AuditAction` | **Extend** (new actions) | SEC-27, BR-16 |
| Errors | `ErrorCode`, `HspException`, `GlobalExceptionHandler` | **Extend**: new codes; constraint names mapped to codes (SEC-28) | One handler |
| Lists | `PageQuery`/`PageResponse`/`@SortableFields`, `ListPage`/`DataTable`/`FilterBar`, `ListScreen`, `useListState` | **Reuse**; **extend** `PageQuery.toPageable` so one sort name can map to several paths (label = wing code, then number); **fix** `ListPage` (`loadFailedText` prop) and `DataTable` (BUG-6, BUG-7) | Generic kits; the fix holds for every list |
| Number search | `PeopleQueryService.mobilePattern` | **Move and fix** into `common.contact.MobileSearch` | Used by people and flats |
| Text rules | `nameSchema`, `@Size` on DTOs | **Extend**: `SafeText` (Java `@SafeText`, TS `safeText`), one fixture file for both | O-S1 for every name field |
| Forms | `FormField`, `TextField`, `NativeSelect`, `CheckboxGroup`, `ConfirmDialog` (web); `TextField`, `Button`, `confirmAction` (mobile) | **Reuse** | |
| Invitation text | `buildInviteText`, share sheet | **Reuse** | New people from links, family, import |
| Menu and permissions | `Permission`, `RolePermissions`, `MENU`, `visibleMenu`, `RequirePermission` | **Extend**: new permissions; `MenuItem.webOnly` | Import and export are web only (Q10) |
| Dates | `BusinessTime`, `formatDate` | **Reuse** | Move dates are IST dates (BR-6) |
| Browser tests | `web/e2e` set-up, `shot()`, `db.ts` | **Reuse**; CI job added (B-009) | |
| Excel read and write | none | **Create new (generic)**: `com.hsp.common.spreadsheet` | F-012 reports export to Excel too |
| Wings, flats, households, links | none | **Create new**: module `com.hsp.flat` | |

## 2. Generic opportunities
| Building block | Where | Next users |
|---|---|---|
| `MobileSearch.pattern(text, mayViewMobile)` | `com.hsp.common.contact` | People, flats, later the resident directory (F-019), visitors (F-014) |
| `SafeText` (`@SafeText`, `TextRules.check`; TS `safeText` refinement), fixture `packages/shared/test-fixtures/safe-text.json` | `com.hsp.common.text`, `packages/shared/validation/text.ts` | Every name and label field; F-010 message texts (O-S2 note) |
| `ConstraintErrors`: database constraint name → error code and field | `com.hsp.common.error` | Every unique index from now on (SEC-28) |
| `SpreadsheetReader`, `SpreadsheetWriter`, `WorkbookSpec`, `SheetSpec`, `ColumnSpec`, `CellText.neutralise` | `com.hsp.common.spreadsheet` | F-012 (reports to Excel), F-022 (export for the auditor) |
| `AdvisoryLock.tryLock` | `com.hsp.common.db` | Jobs of F-004, F-005 that must not run twice |
| `PageQuery.toPageable` with several paths per sort name | `com.hsp.common.paging` | Any list sorted by a composed value |
| `IndianPhone` (mobile or landline to `+91…`), `IndianState` list | `com.hsp.common.contact`; `packages/shared/constants` | Vendors (F-021), emergency contacts (F-019) |
| `PersonPicker` (search an existing person, or enter name and number) | `web/src/components/people`, `mobile/src/components/people` | Owners, tenants, family, transfer; later committee, staff |
| `DateField` (IST date, not in the future by option) | `web/src/components/form`, `mobile/src/components/form` | Every date in later features |
| `DetailsList` (label and value rows, wraps long values) | `web/src/components/layout`, `mobile/src/components/layout` | Society profile, flat details, person details, later bills |
| `FileUpload` and `saveDownload` (web) and `uploadFile` / `downloadFile` calls | `web/src/components/form`, `packages/shared/api/files.ts` | F-007 bill photos, F-017 documents |
| `MenuItem.webOnly` | `packages/shared/auth/menu.ts` | Reports (F-012) |

### 2.3 Spreadsheet library: Apache POI `poi-ooxml`, 5.4.0 or later
| Option | Licence | Formula handling | Safety features | Decision |
|---|---|---|---|---|
| **Apache POI `poi-ooxml`** | Apache-2.0 | Reads the cell type (`FORMULA`) without evaluating anything; evaluation needs an explicit `FormulaEvaluator` | `ZipSecureFile` limits (inflate ratio, entry size, text size), XML parsers with external entities off (`XMLHelper`), refuses encrypted files with `EncryptedDocumentException`. Known advisory CVE-2025-31672 (duplicate zip entries) is fixed in 5.4.0 | **Chosen** |
| FastExcel (dhatim) | Apache-2.0 | Reader returns formula text and cached value; no type check as clear as POI's | Fewer guards documented; smaller | Not chosen: the formula and zip-bomb rules would be ours to write |
| SheetJS (browser) | Apache-2.0 (community) | Parsing in the browser | Server must check again anyway | Not chosen: the server is the only place that can be trusted |

- The developer takes **the newest 5.x release** at T-29 and records the version. The CI dependency scan (osv-scanner over the Maven SBOM, F-002 T-1) must stay green; the developer also runs it locally before the commit.
- POI brings `log4j-api` (API only, no Log4j core). Spring Boot's logging starter already routes it to SLF4J (`log4j-to-slf4j`); the developer checks that no `log4j-core` enters the tree (`./mvnw dependency:tree`).

## 3. API contract
Base `/api/v1`, problem+json, `Cache-Control: no-store`. A wing, flat, tenancy or link of another society, or one that does not exist, gives **404** (F-002 AC-3.4). Every write runs: `SocietyService.lock` → reload the caller's member and check it is still active (as F-002 `activeAdmin`, but for the permission of the endpoint) → load target → `requireVersion` → rules → change → role sync (ADR-009) → audit. Dates are `YYYY-MM-DD` (IST business dates); area is a decimal **string** (`"850.00"`), like money.

### 3.1 Society profile (US-2)
| Method | Path | Permission | Request | Response | Errors |
|---|---|---|---|---|---|
| GET | `/society` | `SOCIETY_VIEW` | | `SocietyProfile` | |
| PUT | `/society` | `SOCIETY_EDIT` | `SocietyProfileUpdate` | `SocietyProfile` | 400 field errors, 409 `CONCURRENT_MODIFICATION` |

- `SocietyProfile = {id, name, registrationNo, registrationDate, addressLine1, addressLine2, locality, city, stateCode, pinCode, email, phone, pan, gstin, areaBasis, profileComplete, version}`. `pan` and `gstin` are **null** without `SOCIETY_VIEW_TAX` (AC-2.3). `profileComplete` = address line 1, city, state and PIN are set.
- `SocietyProfileUpdate` = every field above except `id`, `profileComplete`, plus `version`. Empty strings are stored as null.

| Field | Rule |
|---|---|
| name | `@SafeText`, 2 to 150 |
| registrationNo | 0 to 50, `@SafeText` |
| registrationDate | not after today (IST) |
| addressLine1 | required, 1 to 150, `@SafeText`; addressLine2, locality 0 to 150 |
| city | required, 1 to 80, `@SafeText` |
| stateCode | required, one of `IndianState` (ISO 3166-2:IN codes: `MH`, `KA`, … 36 states and union territories) |
| pinCode | `^[1-9][0-9]{5}$` |
| email | empty or valid, up to 254 |
| phone | empty or `IndianPhone`: after removing spaces, `-`, `(`, `)`: optional `+91`, `91` (12 digits) or `0` (11 digits), then `[1-9][0-9]{9}`. Stored `+91XXXXXXXXXX` |
| pan | empty or `^[A-Z]{5}[0-9]{4}[A-Z]$` (upper-cased first) |
| gstin | empty or `^[0-9]{2}[A-Z]{5}[0-9]{4}[A-Z][1-9A-Z]Z[0-9A-Z]$` (upper-cased first) |
| areaBasis | `CARPET`, `BUILT_UP`, `SUPER_BUILT_UP` (Q2, default `CARPET`) |

A Treasurer or Committee member sending `PUT` gets 403. A Treasurer's `GET` shows PAN and GSTIN; a Committee member's does not.

### 3.2 Wings (US-3)
| Method | Path | Permission | Request | Response | Errors |
|---|---|---|---|---|---|
| GET | `/wings` | `FLATS_VIEW` | `page, size, sort=code\|name` (default `code,asc`) | page of `WingItem` | 400 |
| GET | `/wings/{id}` | `FLATS_VIEW` | | `WingItem` | 404 |
| POST | `/wings` | `FLATS_EDIT` | `{code, name?}` | 201 `WingItem` + `Location` | 400, 409 `DUPLICATE_VALUE` (field `code`) |
| PUT | `/wings/{id}` | `FLATS_EDIT` | `{code, name?, version}` | `WingItem` | 400, 404, 409 `DUPLICATE_VALUE`, `CONCURRENT_MODIFICATION` |
| DELETE | `/wings/{id}?version=` | `FLATS_EDIT` | | 204 | 404, 409 `WING_HAS_FLATS`, `CONCURRENT_MODIFICATION` |

- `WingItem = {id, code, name, flatCount, occupiedFlatCount, version}`. Occupied = Owner-occupied or Rented (BR-9).
- `code`: trimmed, `^[A-Za-z0-9]{1,10}$`, stored as typed, unique ignoring case. `name`: `@SafeText`, 1 to 50 or empty.
- A code change of a wing with flats: the web and mobile form show "the labels of N flats change" (N = `flatCount`) and save only after the admin confirms (AC-3.3). The server does not ask again; labels are computed when read, so nothing else changes.

### 3.3 Flats (US-4, US-8 history)
| Method | Path | Permission | Request | Response | Errors |
|---|---|---|---|---|---|
| GET | `/flats` | `FLATS_VIEW` | `search, wingId, type, use, occupancy, page, size, sort=label\|floor\|area\|type` (default `label,asc`) | page of `FlatListItem` | 400 |
| GET | `/flats/{id}` | `FLATS_VIEW` | | `FlatDetails` | 404 |
| POST | `/flats` | `FLATS_EDIT` | `FlatRequest` | 201 `FlatDetails` | 400, 404 (wing), 409 `DUPLICATE_VALUE` (field `number`) |
| PUT | `/flats/{id}` | `FLATS_EDIT` | `FlatRequest` + `version` | `FlatDetails` | 400, 404, 409 `DUPLICATE_VALUE`, `CONCURRENT_MODIFICATION` |
| DELETE | `/flats/{id}?version=` | `FLATS_EDIT` | | 204 | 404, 409 `FLAT_HAS_HISTORY`, `CONCURRENT_MODIFICATION` |
| GET | `/flats/{id}/history` | `FLATS_VIEW` | `page, size` (newest move-out first) | page of `LinkView` (ended links) | 404 |
| GET | `/flats/export` | `FLATS_EXPORT` | same filters as `GET /flats` | `.xlsx` (section 3.8) | 400 |

- `FlatRequest = {wingId, number, floor, type, use, area, shareCertificateNo?, ownerLivesHere}`.
  - `number`: trimmed, `^[A-Za-z0-9][A-Za-z0-9/-]{0,9}$` (E-19: `A 302` is refused); unique in the wing ignoring case.
  - `floor`: integer −3 to 200. `type`: `ONE_RK, ONE_BHK, TWO_BHK, THREE_BHK, FOUR_BHK, FIVE_BHK_PLUS, PENTHOUSE, ROW_HOUSE, SHOP, OFFICE, OTHER` (Q3). `use`: `RESIDENTIAL`, `COMMERCIAL`; the form fills it from the type (Shop, Office → Commercial), the server only checks the value.
  - `area`: decimal string, `> 0`, `<= 99999.99`, at most 2 decimals (AC-4.3); `BigDecimal` with `@Digits(integer = 5, fraction = 2)` and `@DecimalMin(value = "0", inclusive = false)`.
  - `shareCertificateNo`: 0 to 30, `@SafeText`. `ownerLivesHere`: required boolean, default true in the forms.
- `FlatListItem = {id, label, wingId, floor, type, use, area, occupancy, primaryOwnerName, tenantName, agreementExpired, version}`; `occupancy` = `OWNER_OCCUPIED | RENTED | VACANT` (BR-9); `tenantName` = primary tenant; `agreementExpired` = current tenancy with `agreementEnd` before today (AC-6.5).
- `search`: up to 100 characters. Matches the label (`lower(concat(w.code, '-', f.number))`, also the label without `-`), the name of a person with a **current** link, and the number of such a person by `MobileSearch` (E-17). Same escaping as the people list.
- `FlatDetails = {id, label, wing{id, code, name}, number, floor, type, use, area, areaBasis, shareCertificateNo, ownerLivesHere, occupancy, hasHistory, version, ownerHousehold{members: LinkView[]}, tenantHousehold: null | {tenancyId, movedInOn, agreementStart, agreementEnd, agreementExpired, policeVerification, policeVerifiedOn, version, members: LinkView[]}}`.
- `LinkView = {linkId, memberId, name, maskedMobile, mobile, relation, familyRelation, household, primary, movedInOn, movedInBefore, movedOutOn, endReason, memberStatus, addedByName, addedOn, version}`. `mobile` is null without `PEOPLE_VIEW_MOBILE`. `movedInBefore` is the creation date of a US-10 link that has no move-in date ("before <date>", AC-10.2). Current household members are sorted: primary first, then owners or tenants, then family by name.
- Delete: allowed only when no link (current or ended; a link removed "by mistake" does not count) and no tenancy exists for the flat (AC-4.6). The audit row of a flat delete keeps the label.

### 3.4 Owners and households: admin (US-5, US-6, US-7, US-8)
All need `RESIDENTS_MANAGE`. `{flatId}` must be the flat of the link or tenancy in the path, otherwise 404.

`PersonChoice = {memberId}` **or** `{name, mobile}` (new person, invited exactly as F-002 US-5; `name` is `@SafeText` 2 to 100; `mobile` `@ValidMobile`), plus `reactivate?: boolean`.

| Method | Path | Request | Response | Errors |
|---|---|---|---|---|
| POST | `/flats/{flatId}/owners` | `{person: PersonChoice, ownerSince, primary?: boolean, flatVersion}` | 201 `LinkResult` | 400, 404, 409 `ALREADY_LINKED`, `MOBILE_IN_USE` (+`existingPersonId`, name; the form offers "use this person"), `MOBILE_NOT_AVAILABLE` (E-4), `REACTIVATION_NEEDED`, `CONCURRENT_MODIFICATION` |
| POST | `/flats/{flatId}/transfer` | `{date, newOwners: PersonChoice[1..10], primaryIndex, flatVersion}` | `FlatDetails` | as above, 400 dates |
| POST | `/flats/{flatId}/tenancy` | `{tenants: PersonChoice[1..10], primaryIndex, movedInOn, agreementStart?, agreementEnd?, policeVerification?, policeVerifiedOn?, flatVersion}` | 201 `FlatDetails` | as above, 409 `TENANCY_EXISTS` |
| PUT | `/flats/{flatId}/tenancy/{tenancyId}` | `{agreementStart?, agreementEnd?, policeVerification, policeVerifiedOn?, version}` | `FlatDetails` | 400, 404, 409 |
| POST | `/flats/{flatId}/tenancy/{tenancyId}/tenants` | `{person: PersonChoice, movedInOn, version}` (co-tenant, AC-6.2) | 201 `LinkResult` | as owners |
| POST | `/flats/{flatId}/tenancy/{tenancyId}/move-out` | `{date, version}` | `FlatDetails` | 400, 404, 409 |
| POST | `/flats/{flatId}/family` | `{household: OWNER\|TENANT, person: PersonChoice, familyRelation, movedInOn?}` | 201 `LinkResult` | as owners, 409 `FAMILY_LIMIT` (+`limit`), 409 `INVALID_STATE` (household has no owner or no current tenancy) |
| POST | `/flats/{flatId}/links/{linkId}/end` | `{date, version}` | `FlatDetails` | 400, 404, 409 `PRIMARY_MUST_CHANGE`, `CONCURRENT_MODIFICATION` |
| POST | `/flats/{flatId}/links/{linkId}/primary` | `{version}` | `FlatDetails` | 404, 409 `INVALID_STATE` (family or ended link) |
| PUT | `/flats/{flatId}/links/{linkId}/dates` | `{movedInOn, movedOutOn?, version}` (AC-8.2) | `FlatDetails` | 400, 404, 409 |
| DELETE | `/flats/{flatId}/links/{linkId}?version=` | "entered by mistake" (AC-8.3) | `FlatDetails` | 404, 409 `PRIMARY_MUST_CHANGE` |
| POST | `/flats/{flatId}/end-preview` | `{scope: OWNER_HOUSEHOLD\|TENANT_HOUSEHOLD\|LINK\|REMOVE_LINK, linkId?}` | `{endingLinks: LinkView[], losingAccess: [{memberId, name}]}` | 404 |

- `LinkResult = {link: LinkView, invited: boolean, flat: FlatDetails}`. `invited` is true when a new person was created; the screens then offer "Copy invitation text" (`buildInviteText`).
- **Primary:** the first owner (or the chosen `primary`/`primaryIndex`) is primary. Exactly one primary per household with people (BR-4, partial unique index). Ending or removing the primary link while others of the same relation stay in the household: 409 `PRIMARY_MUST_CHANGE` (AC-5.7, E-10).
- **Ending the last owner** by `/end` ends the owner household (owner and owner-household family) on that date; **ending the last tenant** ends the tenancy as a move-out. The end-preview shows it.
- **Transfer (AC-5.6, E-8):** ends every current owner link and owner-household family link on `date` (`endReason = TRANSFER`), links the new owners from `date`. A new owner who is a current tenant of the flat (E-8): the tenancy moves out on the same date, then the owner link is created. `date` must be on or after the move-in of every link it ends and not in the future.
- **Move-in, move-out and correction dates (BR-6, AC-6.4):** not after today (IST), not before 1950-01-01, move-out on or after move-in. `agreementEnd` may be in the future but must be after `agreementStart`. `policeVerifiedOn` only with `DONE`, not in the future.
- **Removal by mistake (AC-8.3):** soft delete of the link (`deleted_at`). It disappears from the flat and from history; the audit row keeps what it was. A tenancy whose last link is removed this way is soft-deleted too.
- **Reactivation (BR-11, Q7):** choosing a `DEACTIVATED` member without `reactivate: true` gives 409 `REACTIVATION_NEEDED` with the name; the form asks and sends again.

### 3.5 My flat: residents (US-9, US-7)
| Method | Path | Permission | Request | Response | Errors |
|---|---|---|---|---|---|
| GET | `/my-flats` | `MY_FLAT` | | `MyFlat[]` (current links only; a person has few) | |
| GET | `/my-flats/{flatId}` | `MY_FLAT` | | `MyFlat` | 404 when the caller has no current link to it (AC-9.4) |
| POST | `/my-flats/{flatId}/family` | `HOUSEHOLD_FAMILY` | `{name, mobile, familyRelation, movedInOn?}` (default today) | 201 `MyFlat` + `invited: true` | 400, 403 (caller is a family member of this flat), 404 (not linked), 409 `ALREADY_LINKED`, `MOBILE_NOT_AVAILABLE`, `FAMILY_LIMIT` |
| POST | `/my-flats/{flatId}/family/{linkId}/end` | `HOUSEHOLD_FAMILY` | `{date, version}` | `MyFlat` | 400, 403, 404 (link not in the caller's own household, AC-7.4), 409 |

- `MyFlat = {flatId, label, wingName, floor, type, area, areaBasis, myLinkId, myRelation, myHousehold, primary, head, household: HouseholdMember[], primaryOwnerName, primaryOwnerMaskedMobile, primaryTenantName, primaryTenantMaskedMobile}`.
- `head` = the caller's link is `OWNER` or `TENANT` (the household head of AC-9.2). `HouseholdMember = {linkId, name, relation, familyRelation, primary, status, maskedMobile, mobile, addedByName, version}`; `mobile` only when `head` (AC-9.2). Only the caller's **own** household is listed; the other household gives only the primary names with masked numbers (AC-9.3, Q8); no past residents.
- The household is the caller's own household on that flat; there is no household parameter, so an owner cannot reach the tenant household (AC-7.4). The caller's own link is never a target of `/end` here (an owner moves out through the admin).
- **Number already in HSP** (decision D-1): number of a person with a current Owner or Tenant link to this flat → 409 `ALREADY_LINKED` (AC-7.6); any other existing number → 409 `MOBILE_NOT_AVAILABLE` with the text "ask your Society Admin". Same answer for own society and others, so a resident learns nothing new.
- The menu item "My flat" needs `MY_FLAT` **and** at least one flat; the apps read `me.flatLabels` (AC-9.5).

### 3.6 Link residents to flats: the upgrade (US-10)
| Method | Path | Permission | Request | Response | Errors |
|---|---|---|---|---|---|
| GET | `/flat-link-proposals` | `RESIDENTS_MANAGE` | `page, size` | page of `Proposal` | |
| POST | `/flat-link-proposals/confirm` | `RESIDENTS_MANAGE` | `{items: [{memberId, memberVersion, flatId, relation, household, familyRelation?}] (1..200)}` | `{linked: n}` | 400, 404, 409 (any item: nothing is saved) |

- `Proposal = {memberId, memberVersion, name, maskedMobile, roles, legacyFlatLabel, proposedFlat: {id, label} | null, proposedRelation, proposedHousehold, matchCount}`. Lists members with `roles_follow_links = false` and at least one resident role (the "Not linked" set, AC-10.5).
- Matching (AC-10.1): `normalise(x) = lower(x)` without spaces, `-` and `/`. A flat matches when `normalise(wing.code + flat.number) = normalise(legacyFlatLabel)`. Exactly one match → proposed; none → "Not linked: <old label>" (AC-10.3); two or more (`A3`+`02` and `A`+`302`) → no proposal, `matchCount` shown, chosen by hand.
- Relation from the F-002 role: Owner → owner household; Tenant → tenant household (a current tenancy is created with move-in "unknown" if the flat has none); Family member → owner household unless the admin chooses the tenant household. A person with two resident roles (F-002 allowed `OWNER` + `TENANT` on one label) gets one proposal for the first of Owner, Tenant, Family; the screen says which role is dropped.
- Confirm creates links with `moved_in_on = null` (and a tenancy with `moved_in_on` = today when one is needed; the tenancy row needs a date, see trap 9), sets `roles_follow_links = true`, syncs roles (normally the same resident role, so the person keeps status and roles, AC-10.2), writes one audit row per link.

### 3.7 Import (US-11, web only)
| Method | Path | Permission | Request | Response | Errors |
|---|---|---|---|---|---|
| GET | `/flat-imports/template` | `FLATS_IMPORT` | | `.xlsx` | |
| POST | `/flat-imports/preview` | `FLATS_IMPORT` | `multipart/form-data`: `file` | `ImportPreview` | 400 `IMPORT_FILE_INVALID` (+`reason`), 413 `FILE_TOO_LARGE` |
| POST | `/flat-imports/error-file` | `FLATS_IMPORT` | `multipart`: `file` | `.xlsx` with an "Errors" column per sheet | as preview |
| POST | `/flat-imports` | `FLATS_IMPORT` | `multipart`: `file`, `fileHash` | `ImportResult` | 400, 413, 409 `IMPORT_RUNNING`, 409 `IMPORT_FILE_CHANGED`, 422 `IMPORT_HAS_ERRORS` (+ the preview) |

- `ImportPreview = {fileName, fileHash, ignoredSheets[], counts: {newWings, newFlats, unchangedFlats, newPeople, linksToExistingPeople, newLinks}, errorCount, warningCount, errors: RowMessage[] (first 500), warnings: RowMessage[] (first 500), canImport}`; `RowMessage = {sheet, row, column, messageKey, params}`. Messages are translation keys (`import.errors.*`), so the web shows them in the person's language (AC-11.2). The error file writes them in the `Accept-Language` of the request.
- `fileHash` = SHA-256 of the uploaded bytes, hex. `ImportResult = {counts, durationMs}`.
- `IMPORT_FILE_INVALID` reasons (E-11): `NOT_XLSX`, `ENCRYPTED`, `MISSING_SHEET`, `WRONG_COLUMNS`, `OLD_TEMPLATE`, `TOO_MANY_ROWS`, `UNREADABLE`.
- Rules per row: section 5.6. All of BR-13 to BR-15, AC-11.5 to 11.8, E-12, E-15.

### 3.8 Export (US-12, web only)
`GET /flats/export` (`FLATS_EXPORT`): the same filters as the list, every matching flat (no paging), current links only; the two sheets of the template with the same columns plus the hidden marker sheet, so the file imports into an empty society without errors (AC-12.3). Mobile numbers: full with `PEOPLE_VIEW_MOBILE`, masked otherwise (AC-12.4; today both export roles have the right). Every text cell that starts with `=`, `+`, `-`, `@`, tab or CR gets the quote-prefix style (AC-12.2). `Content-Disposition: attachment; filename="flats-<yyyy-MM-dd>.xlsx"`. One audit row `EXPORT` with the row counts.

### 3.9 ⚠ F-002 CHANGE: people and profile endpoints
| Endpoint | Before (F-002) | After (F-003) | Old clients |
|---|---|---|---|
| `GET /people` | `PersonListItem.flatLabel`; `sort=name\|flatLabel\|invitedAt`; search matches `flatLabel` | `flatLabels: string[]` (current links, `A-302, B-101` order by label, AC-5.3), `legacyFlatLabel` (only while not linked, AC-10.3), new filter `linked=true\|false` (AC-10.5); `sort=name\|invitedAt`; search matches name, number (`MobileSearch`) and `legacyFlatLabel` | Web and mobile change in the same task (T-27, T-28); no other client exists |
| `GET /people/{id}` | `flatLabel` | `flatLabels`, `legacyFlatLabel`, `residences: [{flatId, label, relation, household, movedInOn, movedInBefore, movedOutOn, current}]` (AC-8.4), `addedByName` | same |
| `POST /people` | `{name, mobile, roles, flatLabel?}` | `{name, mobile, roles}`; `roles` only `SOCIETY_ADMIN`, `TREASURER`, `COMMITTEE_MEMBER`; a resident role gives 400 `validation.residentRoleViaFlat` (AC-10.6). Residents are invited from the flat screens | same |
| `PUT /people/{id}` | `{name, roles, flatLabel?, version}` | `{name, roles, version}`, `roles` = committee roles only; the member's resident roles are kept as they are | same |
| `POST /people/{id}/reactivate` | DEACTIVATED → ACTIVE | Refused with 409 `INVALID_STATE` when the person has no committee role and no current link (nothing to give back). A person who never finished the welcome step (`activated_at` null) goes back to INVITED with a new invite period | same |
| `GET /me` | `flatLabel` | `flatLabels: string[]` from current links, or `[legacyFlatLabel]` while not linked (AC-9.6) | same |
| `GET /people` search by number | see F-002 design section 0 | `MobileSearch` (SEC-26, BUG-4; dated note on F-002 section 0) | |

`society_member.flat_label` stays as a read-only column until every society has linked its people; it is dropped by a later migration, never by editing V2.

### 3.10 New error codes
`DUPLICATE_VALUE` 409 (with `fieldErrors`), `WING_HAS_FLATS` 409, `FLAT_HAS_HISTORY` 409, `ALREADY_LINKED` 409, `TENANCY_EXISTS` 409, `PRIMARY_MUST_CHANGE` 409, `FAMILY_LIMIT` 409 (+`limit`), `REACTIVATION_NEEDED` 409 (+`existingName`), `IMPORT_RUNNING` 409, `IMPORT_FILE_CHANGED` 409, `IMPORT_HAS_ERRORS` 422, `IMPORT_FILE_INVALID` 400 (+`reason`), `FILE_TOO_LARGE` 413 (from `MaxUploadSizeExceededException`). Texts in `messages.properties` and `en.json` (`errors.<CODE>`).

## 4. Data model
"Std" = the standard column block of V1. **Every new table** has `society_id uuid NOT NULL REFERENCES society(id)` with the zero-UUID check of V2, `UNIQUE (id, society_id)`, and **composite foreign keys `(parent_id, society_id) → parent(id, society_id)`**, so a row can never point to a parent of another society, even through a bug. All are society tables with `@TenantId` and fit the F-024 policy `society_id = current_setting('hsp.society_id')::uuid` without exceptions.

### 4.1 `V9__society_profile.sql` (⚠ F-002 CHANGE: columns added to `society`, nothing removed)
| Column | Type | Constraint |
|---|---|---|
| `registration_no` | varchar(50) NULL | |
| `registration_date` | date NULL | |
| `address_line1`, `address_line2`, `locality` | varchar(150) NULL | |
| `city` | varchar(80) NULL | |
| `state_code` | varchar(2) NULL | CHECK in the 36 codes |
| `pin_code` | char(6) NULL | CHECK `~ '^[1-9][0-9]{5}$'` |
| `email` | varchar(254) NULL | |
| `phone` | varchar(16) NULL | |
| `pan` | char(10) NULL | CHECK `~ '^[A-Z]{5}[0-9]{4}[A-Z]$'` |
| `gstin` | char(15) NULL | CHECK standard format |
| `area_basis` | varchar(20) NOT NULL DEFAULT `'CARPET'` | CHECK in (`CARPET`,`BUILT_UP`,`SUPER_BUILT_UP`) |

Existing societies keep their name and get `CARPET`; address fields stay empty until the admin saves the profile.

### 4.2 `V10__wing_flat.sql`
| Table | Columns | Constraints and indexes |
|---|---|---|
| `wing` | Std, `society_id`, `code varchar(10) NOT NULL`, `name varchar(50) NULL` | CHECK `code ~ '^[A-Za-z0-9]{1,10}$'`; UNIQUE `(id, society_id)`; `ux_wing_code` UNIQUE `(society_id, lower(code)) WHERE deleted_at IS NULL` |
| `flat` | Std, `society_id`, `wing_id uuid NOT NULL`, `number varchar(10) NOT NULL`, `floor smallint NOT NULL`, `type varchar(20) NOT NULL`, `use varchar(20) NOT NULL`, `area numeric(7,2) NOT NULL`, `share_certificate_no varchar(30) NULL`, `owner_lives_here boolean NOT NULL DEFAULT true` | FK `(wing_id, society_id) → wing(id, society_id)`; CHECK number pattern, `floor BETWEEN -3 AND 200`, type and use lists, `area > 0`; UNIQUE `(id, society_id)`; `ux_flat_number` UNIQUE `(wing_id, lower(number)) WHERE deleted_at IS NULL`; INDEX `(society_id, wing_id)` |

### 4.3 `V11__tenancy_flat_link.sql`
| Table | Columns | Constraints and indexes |
|---|---|---|
| `tenancy` | Std, `society_id`, `flat_id uuid NOT NULL`, `moved_in_on date NOT NULL`, `moved_out_on date NULL`, `agreement_start date NULL`, `agreement_end date NULL`, `police_verification varchar(20) NOT NULL DEFAULT 'NOT_RECORDED'`, `police_verified_on date NULL` | FK `(flat_id, society_id) → flat`; UNIQUE `(id, flat_id, society_id)`; CHECK `moved_in_on >= '1950-01-01'`, `moved_out_on >= moved_in_on`, `agreement_end > agreement_start` (when both), police list, `police_verified_on IS NULL OR police_verification = 'DONE'`; `ux_tenancy_current` UNIQUE `(flat_id) WHERE moved_out_on IS NULL AND deleted_at IS NULL` (BR-4) |
| `flat_link` | Std, `society_id`, `flat_id uuid NOT NULL`, `member_id uuid NOT NULL`, `tenancy_id uuid NULL`, `relation varchar(10) NOT NULL`, `household varchar(10) NOT NULL`, `family_relation varchar(20) NULL`, `is_primary boolean NOT NULL DEFAULT false`, `moved_in_on date NULL`, `moved_out_on date NULL`, `end_reason varchar(20) NULL`, `added_by_member_id uuid NULL` | FKs `(flat_id, society_id) → flat`, `(member_id, society_id) → society_member`, `(tenancy_id, flat_id, society_id) → tenancy(id, flat_id, society_id)` (the tenancy of the same flat), `(added_by_member_id, society_id) → society_member`; CHECKs: relation in (`OWNER`,`TENANT`,`FAMILY`); household in (`OWNER`,`TENANT`); `relation = 'FAMILY' OR relation = household`; `(relation = 'FAMILY') = (family_relation IS NOT NULL)`; family relation list; `(household = 'TENANT') = (tenancy_id IS NOT NULL)`; `NOT (is_primary AND relation = 'FAMILY')`; `moved_in_on >= '1950-01-01'`; `moved_out_on >= moved_in_on`; `(moved_out_on IS NULL) = (end_reason IS NULL)`; end reason in (`MOVED_OUT`,`TRANSFER`,`LEFT`). `ux_flat_link_current` UNIQUE `(flat_id, member_id) WHERE moved_out_on IS NULL AND deleted_at IS NULL` (BR-5); `ux_flat_link_primary` UNIQUE `(flat_id, household) WHERE is_primary AND moved_out_on IS NULL AND deleted_at IS NULL` (BR-4); INDEX `(society_id, member_id) WHERE moved_out_on IS NULL AND deleted_at IS NULL`; INDEX `(flat_id, moved_out_on)` |

**⚠ F-002 CHANGE in V11 (`society_member`):**
- `ALTER TABLE society_member ADD CONSTRAINT uq_member_id_society UNIQUE (id, society_id)` (target of the composite keys).
- `ADD COLUMN roles_follow_links boolean NOT NULL DEFAULT false`. Every F-002 row gets false: its roles stay exactly as they are (AC-10.4).
- `DROP CONSTRAINT ck_member_roles`, then the same check with one change: `(cardinality(roles) >= 1 OR status = 'DEACTIVATED')`. Existing rows all have at least one role, so the new check holds for them.
- `flat_label` is not touched (read-only from now on, section 3.9).

Families of the owner household have `household = OWNER` and no tenancy: the owner household is "the current owners of the flat", so a transfer ends it by ending every current link with `household = OWNER`. A tenant household is a `tenancy` row; its people carry its id.

### 4.4 Settings (`hsp.flat.*`, each with an environment variable; `StartupSettingsGuard` checks them in strict mode)
| Setting | Default | Strict limit |
|---|---|---|
| `max-family-per-household` | 20 (BR-12) | 1 to 50 |
| `import.max-file-bytes` | 5 MB (BR-14) | at most 10 MB |
| `import.max-flat-rows`, `import.max-resident-rows` | 2,000, 5,000 | at most 10,000, 20,000 |
| `spring.servlet.multipart.max-file-size`, `max-request-size` | 5MB, 6MB | must be at least the import limit (else Spring answers first with a different error) |
| `spring.jpa.properties.hibernate.jdbc.batch_size`, `order_inserts` | 50, true | |
| `spring.datasource.hikari.data-source-properties.logServerErrorDetail` | false (SEC-28) | must be false |

## 5. Backend components

### 5.1 Packages
| Package | Classes |
|---|---|
| `common.contact` | `MobileSearch` (new, SEC-26/BUG-4), `IndianPhone`, `@ValidIndianPhone` |
| `common.text` (new) | `TextRules` (`isSafe`, `startsWithLetterOrDigit`), `@SafeText` and its validator |
| `common.error` | `ConstraintErrors` (constraint name → `ErrorCode`, field); `GlobalExceptionHandler` reads `org.hibernate.exception.ConstraintViolationException.getConstraintName()` from the cause of `DataIntegrityViolationException` and logs **only the constraint name** |
| `common.db` | `AdvisoryLock.tryLock(String key)` → boolean |
| `common.paging` | `PageQuery.toPageable(Map<String, List<String>> …)` overload |
| `common.spreadsheet` (new) | `WorkbookSpec`, `SheetSpec`, `ColumnSpec` (header, type `TEXT\|INTEGER\|DECIMAL\|DATE\|MOBILE\|YES_NO\|CHOICE`, required, `nameLike` for BR-15), `SpreadsheetReader` (→ `ParsedWorkbook`: per sheet a list of `ParsedRow{rowNumber, Map<column, String>, List<CellProblem>}`), `SpreadsheetWriter` (streaming `SXSSFWorkbook`), `CellText` (`needsQuotePrefix`), `SpreadsheetLimits`, `SpreadsheetException(reason)` |
| `society` | `Society` (+ profile fields), `SocietyProfileService`, `SocietyController`, `dto/SocietyProfile`, `dto/SocietyProfileUpdate`, `AreaBasis`, `IndianState` |
| `people.service` | `ResidentAccessService` (new, ADR-009), `ResidenceLookup` (interface, implemented in `flat`); `PeopleQueryService` and `PeopleCommandService` changed (section 3.9) |
| `flat.entity` | `Wing`, `Flat`, `Tenancy`, `FlatLink`; enums `FlatType`, `FlatUse`, `LinkRelation`, `Household`, `FamilyRelation`, `PoliceVerification`, `EndReason`, `Occupancy` |
| `flat.repository` | `WingRepository`, `FlatRepository`, `TenancyRepository`, `FlatLinkRepository` |
| `flat.service` | `WingService`, `FlatQueryService`, `FlatCommandService`, `LinkCommandService` (the **only** writer of links and tenancies), `LinkQueryService`, `MyFlatService`, `LinkProposalService`, `FlatResidenceLookup` (implements `ResidenceLookup`), `FlatImportService`, `FlatImportValidator`, `FlatExportService`, `FlatSheets` (the `WorkbookSpec` of template, import and export: one definition) |
| `flat.controller` | `WingController`, `FlatController`, `HouseholdController` (section 3.4), `MyFlatController`, `LinkProposalController`, `FlatImportController` |
| `flat.dto`, `flat.mapper` | Records of section 3; mappers build `LinkView` from links plus `ResidentAccessService.summaries` |

### 5.2 Resident roles and access (ADR-009)
`ResidentAccessService` (people module) is the one place that changes roles and status because of links:
- `MemberRef inviteResident(String name, MobileNumber mobile, Role residentRole, UUID invitedByPersonId)`: the F-002 invite rules (`refuseNumberInUse`, status INVITED, 30 days), `roles = {residentRole}`, `roles_follow_links = true`, audit `INVITE`. No message is sent (BR-17).
- `MemberRef requireLinkable(UUID memberId, boolean reactivate)`: the member of this society; DEACTIVATED without `reactivate` → `REACTIVATION_NEEDED`.
- `void applyResidentRoles(UUID memberId, Set<Role> residentRoles)`: `roles = committee roles ∪ residentRoles`, `roles_follow_links = true`; audit `ROLES_CHANGED` when they differ. If the result is empty (no committee role, no current link) and the status is ACTIVE or INVITED: status DEACTIVATED, audit `DEACTIVATED` with `reason: LAST_LINK_ENDED`, publish `AccessEnded` (BR-11, AC-5.8, AC-6.3, AC-7.5). If the member was DEACTIVATED and gets a role back (`reactivate` was confirmed): ACTIVE, or INVITED with a new invite period when `activated_at` is null; audit `REACTIVATED`.
- `Set<UUID> wouldLoseAccess(Map<UUID, Set<Role>> residentRolesAfter)`: the same rule without saving, for `end-preview` (S-15).
- `Map<UUID, MemberSummary> summaries(Set<UUID> memberIds, boolean mayViewMobile)`: name, masked and full number, status, for the flat screens (the flat module never touches `Person`).
- `Map<MobileNumber, ExistingPerson> findByMobiles(Set<MobileNumber>)`: for the import (own society: member id, name, status; other society: flag only). Uses `PersonRepository.findByMobileIn` (derived query, chunks of 1,000).

`LinkCommandService` computes, after each change and **inside the same transaction**, the resident roles of every member whose links changed (Owner if any current OWNER link in the society, and so on) and calls `applyResidentRoles`. F-002 BR-11 (last admin) is untouched: a Society Admin keeps the committee role, so a move-out never removes his access (E-9).

### 5.3 Order inside one change
`societies.lock(societyId)` → caller member still active with the permission (admin) or with a current Owner/Tenant link to the flat (resident) → load flat (and tenancy, link) → `requireVersion` → rules → change links → `flush` (unique indexes fire here, mapped by `ConstraintErrors`) → role sync for the changed members → audit rows → answer. Household changes send the **flat** version (owners, transfer, new tenancy) or the **tenancy** version (co-tenant, move-out, agreement) and raise it with `forceIncrementVersion`, so two admins who change the same household are told "someone changed this" (BR-18). A single link carries its own version.

### 5.4 Audit (BR-16, SEC-27)
New `AuditAction`s: `SOCIETY_PROFILE_CHANGED` (`fields`), `WING_CREATED`, `WING_CHANGED` (`field: code`, `from`, `to`), `WING_DELETED`, `FLAT_CREATED`, `FLAT_CHANGED` (`fields`; for area also `from`, `to`), `FLAT_DELETED` (`label`), `LINK_CREATED`, `LINK_ENDED`, `LINK_DATES_CORRECTED`, `LINK_REMOVED_BY_MISTAKE`, `LINK_PRIMARY_CHANGED`, `TENANCY_CHANGED`, `IMPORT`, `EXPORT`.
- **Every link row** (SEC-27, AC-1.6): target `("flat_link", linkId)`, detail `{memberId, field: "residence", flat: "A-302", from, to}` where `from`/`to` are `{relation, household, movedInOn, movedOutOn}` or null. A transfer writes one row per ended and per new link (AC-5.6).
- F-002 part of SEC-27 (T-6, before links exist): `PERSON_CHANGED` with `{field: "flatLabel", from, to}` when the free label changes.
- `IMPORT`: `{fileName, counts}`; the file name is cut to 100 characters and passed through `TextRules` (unsafe characters replaced by `?`), because it is user input. `EXPORT`: `{rows, filters}` (no search text: it can be a number).
- No full mobile number in any detail.

### 5.5 Import (ADR-010)
1. **Read** (`SpreadsheetReader`): size limit first (`max-file-bytes`), then the magic bytes `PK\x03\x04` (else `NOT_XLSX`); `ZipSecureFile.setMinInflateRatio(0.01)`, `setMaxEntrySize(20 MB)`, `setMaxTextSize(10 MB)`; `EncryptedDocumentException`/`OfficeXmlFileException` → `ENCRYPTED`/`NOT_XLSX`. Hidden sheet `_hsp` cell A1 must be `HSP-FLATS-1` (else `OLD_TEMPLATE`). Sheets `Flats` and `Residents` must exist; headers must equal the spec (trimmed, ignoring case); other sheets are named in `ignoredSheets` (E-12). Row count per sheet before reading cells (`TOO_MANY_ROWS`).
2. **Cells:** never evaluated. A `FORMULA` cell → row error `import.errors.formula` (AC-11.7). Text cells as they are; numbers in `TEXT`/`MOBILE` columns through `BigDecimal.valueOf(cell.getNumericCellValue()).toPlainString()` without `.0` (trap 6); dates: date-formatted numeric cells → `LocalDate`, text `DD-MM-YYYY` strictly. Merged cells: the top-left value (POI gives it; others are blank) (E-12). Hidden rows are read (E-12). Blank rows are skipped.
3. **Validate** (`FlatImportValidator`, in memory, no write): field rules of sections 3.2 to 3.4 per cell, `SafeText` and "starts with letter or digit" on wing code, wing name, flat number, name (BR-15; a mobile `+91…` is a number, not a name, so it is fine). Then across rows: same flat twice in a wing (both rows, AC-11.8); same number with different names (both rows); existing flat with the same values → unchanged, with other values → error (AC-11.5); number of a member of this society → link existing person, a warning if the name differs (AC-11.6), an error if DEACTIVATED (E-15); number of another society → error with the E-4 text; residents rows whose flat is neither in the file nor in the society → error; household rules (one primary per household, family needs a head in the file or in the society, tenant rows of one flat form one new tenancy, an existing current tenancy plus new tenant rows → error "record the move-out first"), family limit, BR-6 dates.
4. **Preview** = counts, errors, warnings, `fileHash`. Nothing is written.
5. **Import:** `@Transactional(timeout = 120)`. `AdvisoryLock.tryLock("flat-import:" + societyId)` → false gives `IMPORT_RUNNING` (AC-11.9). Then `SocietyService.lock`. Compare `fileHash` (else `IMPORT_FILE_CHANGED`). Run steps 1 to 3 again **against the data as it is now**; any error → 422 with the preview, nothing saved. Then create wings, flats, people (`ResidentAccessService.inviteResident`), tenancies, links (through `LinkCommandService` batch methods, so the role sync and the link audit rows are the same code as on the screens), one `IMPORT` audit row. A server stop rolls the whole transaction back (E-14).
6. **Error file:** a new workbook with the same sheets and columns (the text values as read, formula cells as the text `(formula)`), plus an "Errors" column; written by `SpreadsheetWriter`, so it is neutralised too.
7. **Performance (AC-11.10):** everything is preloaded in maps (wings, flats, members by number); inserts are batched (4.4). Expected on the developer PC: preview well under 10 s and import under 30 s for 2,000 + 5,000 rows; the test in T-31 proves it with a generated file and measures heap use.

### 5.6 Queries (all `@Query` JPQL on society entities; no new function name, no Criteria API)
- Flat list: `select f from Flat f join f.wing w where (:wingId is null …)`-style filters as in `MemberRepository.search` (empty string instead of null for text, a fixed "no wing" UUID or a separate boolean for the wing filter). Occupancy as `case when exists (select t.id from Tenancy t where t.flat = f and t.movedOutOn is null) then 'RENTED' when f.ownerLivesHere = true and exists (select l.id from FlatLink l where l.flat = f and l.relation = … OWNER and l.movedOutOn is null) then 'OWNER_OCCUPIED' else 'VACANT' end`. Search by resident name and number: `exists (select l.id from FlatLink l join l.member m join m.person p where l.flat = f and l.movedOutOn is null and (lower(p.name) like :pattern escape '\\' or (:mobilePattern <> '' and p.mobile like :mobilePattern)))`. `join m.person p` is allowed (ADR-007); `Person` is never named.
- Primary owner and tenant names of one page: one query for the current primary links of the page's flats, then `summaries(...)`.
- Every word before a bracket in these texts (`exists`, `lower`, `concat`, `case`, `coalesce`, `count`) is already on `QUERY_WORDS_BEFORE_BRACKET`. A query that needs another one stops the build: then it needs a line here and in the list.

## 6. Front-end (web + mobile)

### 6.1 Shared (`packages/shared`)
| Part | Content |
|---|---|
| `api/society.ts`, `api/flats.ts`, `api/households.ts`, `api/myFlats.ts`, `api/flatImports.ts`, `api/files.ts`; hooks in `api/hooks/*` | Typed calls and TanStack hooks for every endpoint of section 3; every write sends the version; `files.ts`: `uploadFile(client, path, formData)` and `downloadFile(client, path, query) → {blob, fileName}` (openapi-fetch `bodySerializer` / `parseAs: 'blob'`). Query keys: `['flats', …]`, `['flat', id]`, `['myFlats']`; a household change invalidates flat, flats, people and `me` |
| `validation/text.ts` | `safeText` refinement (same fixture as Java), used by `nameSchema` and every label schema |
| `validation/society.ts`, `validation/flats.ts`, `validation/households.ts` | `societyProfileSchema` (PIN, PAN, GSTIN, phone, email), `wingSchema`, `flatSchema` (area: string, 2 decimals, `> 0`, `<= 99999.99`), `personChoiceSchema`, `ownerSchema`, `tenancySchema`, `familySchema`, `endLinkSchema`, `transferSchema`; dates through `isoDateNotFutureIST` |
| `validation/people.ts` | ⚠ `inviteSchema`, `personSchema` lose `flatLabel`; `needsFlatLabel` is removed; roles limited to `COMMITTEE_ROLES` |
| `constants` | `FLAT_TYPES`, `FLAT_USES`, `defaultUseFor(type)`, `FAMILY_RELATIONS`, `INDIAN_STATES`, `AREA_BASES`, `OCCUPANCIES`, `COMMITTEE_ROLES` |
| `auth/menu.ts` | New items: Society profile `/society` (`SOCIETY_VIEW`), Wings `/wings` (`FLATS_VIEW`), Flats `/flats` (`FLATS_VIEW`), My flat `/my-flat` (`MY_FLAT`, only with `me.flatLabels.length > 0`), Link residents `/flats/link-residents` (`RESIDENTS_MANAGE`), Import `/flats/import` (`FLATS_IMPORT`, `webOnly`). `visibleMenu(permissions, menu, {platform, hasFlat})` |
| `format` | `formatArea("850.00") → "850.00 sq.ft"`, `formatMovedIn(link)` ("before 12-Dec-2026" for US-10 links) |
| `i18n/locales/en.json` | `society.*`, `wings.*`, `flats.*`, `households.*`, `myFlat.*`, `linkResidents.*`, `import.*` (with `import.errors.*`), `errors.<NEW CODES>` |

### 6.2 Web (`web/`)
| Route | Screen | Notes |
|---|---|---|
| `/society` | S-10 | `DetailsList` view; "Edit" for `SOCIETY_EDIT`; form with `NativeSelect` for state and area basis |
| `/wings` | S-11 | `ListPage`; add and edit in a dialog; code change with `flatCount > 0` asks first (AC-3.3); delete with `ConfirmDialog` |
| `/flats` | S-12 | `ListPage` with `FilterBar` (search, wing, type, use, occupancy); "Add flat", "Import", "Export" by permission; "Agreement expired" badge |
| `/flats/new`, `/flats/[id]/edit` | S-12 form | `use` filled from the type, can be changed |
| `/flats/[id]` | S-13 | Flat data, owner household, tenant household (agreement, police verification), past residents (paged), admin actions per row: end, make primary, correct dates, remove by mistake |
| `/flats/[id]/owners/new`, `/flats/[id]/tenancy/new`, `/flats/[id]/family/new` | S-14 | `PersonPicker` (search existing via `usePeople`, or name and number), `DateField`; after a new person: "Copy invitation text" |
| `/flats/[id]/transfer`, `/flats/[id]/move-out` | S-15 | Date, who leaves; `end-preview` shows "These people lose access" before the confirm button |
| `/flats/link-residents` | S-16 | `ListPage` of proposals; confirm one, confirm all on the page, choose a flat by hand (searchable flat picker) |
| `/flats/import` | S-17 | Four steps: download template → `FileUpload` (.xlsx, 5 MB checked in the browser too) → preview (counts, error table, "Download file with errors") → import with a waiting state → result |
| `/my-flat` | S-18 | One card per flat; household list; "Add family member" and "Remove" for the head |
| `/people` (S-5), `/people/invite` (S-6), `/people/[id]` (S-7), `/profile` (S-8) | changed | Flat column shows `flatLabels` or "Not linked: <old label>"; filter "Not linked to a flat"; invite: committee roles only, with the hint "Residents are added on the flat" and a link to Flats; person details: current and past flats; profile: flat labels |

`ListPage` gets the prop `loadFailedText` (people pass `t('people.loadFailed')`). `DataTable` (BUG-6, BUG-7): cells get `[overflow-wrap:anywhere]` and `min-w-0`; a column can be `stackOnSmall` instead of `hideOnSmall`: on small screens its value is shown as a second line inside the first cell, so the masked number and roles stay visible at 390 px (people list: number and roles stack; flats: owner and tenant stack). The table wrapper never makes the page scroll sideways.

### 6.3 Mobile (`mobile/`)
Same screens with expo-router under `(app)`: `society`, `wings`, `flats/index`, `flats/[id]`, `flats/[id]/owners/new`, `tenancy/new`, `family/new`, `transfer`, `move-out`, `flats/link-residents`, `my-flat`; people screens changed as on the web. **No import and no export screen** (Q10, AC-11.12): the menu item is `webOnly`, and a test checks that the mobile menu never shows it and that no import route exists. `ListScreen` with `stackOnSmall`-like rows is already row-based; long names use `flexShrink: 1` and wrap (BUG-6). Share sheet for the invitation text as in F-002.

### 6.4 Language (B-002)
- Drafts live in `packages/shared/i18n/drafts/hi.json`, `drafts/mr.json` and `backend/src/main/i18n-drafts/messages_hi.properties`, `messages_mr.properties`: **not loaded** by the apps or the server, so screens stay English until approval (AC-13.3).
- Tests (AC-13.2): the key set of `en.json` equals that of each draft (plus the approved file); `messages.properties` equals each backend draft. Placeholders (`{{name}}`, `{0}`) must be the same in each language.
- Approval (AC-13.3): the product owner (or the person he names) approves; the developer records name and date in `03-dev-notes.md` and moves the drafts into `locales/hi.json`, `locales/mr.json` and `messages_hi/mr.properties` in one commit. Then the test of F-001 for the Devanagari line keeps passing and the new test checks completeness.

## 7. Security design

### 7.1 Permissions (`Permission`, `RolePermissions`)
| Permission | Society Admin | Treasurer | Committee member | Owner | Tenant | Family member |
|---|---|---|---|---|---|---|
| `SOCIETY_VIEW` | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ |
| `SOCIETY_VIEW_TAX` | ✓ | ✓ | | | | |
| `SOCIETY_EDIT` | ✓ | | | | | |
| `FLATS_VIEW` (wings, flats, households, history) | ✓ | ✓ | ✓ | | | |
| `FLATS_EDIT` (wings, flats) | ✓ | | | | | |
| `RESIDENTS_MANAGE` (owners, tenants, family of any flat, US-10) | ✓ | | | | | |
| `FLATS_IMPORT` | ✓ | | | | | |
| `FLATS_EXPORT` | ✓ | ✓ | | | | |
| `MY_FLAT` | | | | ✓ | ✓ | ✓ |
| `HOUSEHOLD_FAMILY` | | | | ✓ | ✓ | |

"My flat: if linked" for committee roles (section 4a) holds through BR-8: a committee member with a current link also has a resident role, so `MY_FLAT` comes with it. An Invited person before the welcome step keeps only `PROFILE_OWN` and `SESSION_OWN` (unchanged). `beforeWelcome()` is not changed.

### 7.2 Scoping
| Endpoint / data | Who | Scoping rule |
|---|---|---|
| `/society` | Every member of the society | The society of the session; never an id from the request. PAN/GSTIN by `SOCIETY_VIEW_TAX` |
| `/wings`, `/flats`, `/flats/{id}/history`, export | Admin, Treasurer, Committee | `@TenantId`; composite FKs; full numbers only with `PEOPLE_VIEW_MOBILE`; number search by `MobileSearch` |
| Household writes, US-10 | Society Admin | `@TenantId`; the flat in the path must own the link or tenancy; the caller is re-checked after the society lock |
| `/my-flats/**` | Residents | Only flats with a **current** link of the caller's member (`memberId` from the session); a flat of another society, a past flat or a flat of a neighbour is 404 (AC-9.4); family writes only in the caller's own household; full numbers only for the head and only of the own household |
| Import | Society Admin | Size, type, zip and row limits before parsing; one per society; formulas never evaluated; error texts never echo raw cell content longer than 50 characters |

### 7.3 Guard rails (ADR-007 amended 2026-12-12 for F-003). No new allowed entries in the direct-SQL, entity-manager or society-context lists
| # | New rule | Bad example (must fail) | Good example (must pass) |
|---|---|---|---|
| G-F3-1 | `SocietyRepository` is used only in `com.hsp.society.service` (like `PersonRepository`) | `com.hsp.flat.badexamples.BadSocietyRepositoryUser` reads the society through the repository | `SocietyProfileService` (production) and `goodexamples.GoodSocietyRead` calling `SocietyService.nameOf` |
| G-F3-2 | `Member.setRoles`, `Member.setStatus` and the new `Member.setRolesFollowLinks` are called only in `com.hsp.people.service` | `com.hsp.flat.badexamples.BadRoleWriter` sets roles from a flat service | `ResidentAccessService` |
| G-F3-3 | The write methods (`save*`, `delete*`, `forceIncrementVersion`) of `FlatLinkRepository` and `TenancyRepository` are called only in `LinkCommandService` (so the role sync and the link audit row always run) | `com.hsp.flat.badexamples.BadLinkWriter` saves a link from another service | `LinkCommandService`; `FlatImportService` calling `LinkCommandService` batch methods |
| G-F3-4 | `org.apache.poi..` is used only in `com.hsp.common.spreadsheet`; nobody uses `FormulaEvaluator`, `createFormulaEvaluator`, `evaluate*` or `setCellFormula` | `com.hsp.badexamples.BadFormulaEvaluation` (evaluates a cell) and `BadPoiOutsideSpreadsheet` | `SpreadsheetReader`, `SpreadsheetWriter` |

Each bad example gets a test in `GuardRailBadExamplesTest`; each good example is checked in `GuardRailGoodExamplesTest`. Queries of section 5.6 go into `goodexamples/GoodFlatQueries` so the query-text rules prove they accept them (lesson of S24-1).

### 7.4 Sensitive data and limits
- Numbers in logs: none (`MobileNumber.toString` masks; SEC-28: `logServerErrorDetail=false`, handler logs the constraint name only). Search texts are never logged (request log has no query string).
- PAN and GSTIN: not secret in law, but shown only by role (Q12, section 4a).
- Upload: 5 MB at Spring level and in the service; only `.xlsx`; zip limits; no file is stored on disk or in S3 (parsed in memory, then dropped).
- Residents creating people: at most 20 family members per household (BR-12); the platform-wide limit of invites per person is B-014 (Phase 1, F-025). Accepted for the demo.
- **Accepted risk:** the admin's `MOBILE_IN_USE`/`MOBILE_NOT_AVAILABLE` answer on the flat screens is the same "is this number in HSP" bit as in F-002 (B-014). Residents do not get it (decision D-1).

## 8. Jobs / notifications / integrations
| What | Design |
|---|---|
| Jobs | None. "Agreement expired" is computed when read (AC-6.5, Q14) |
| Notifications | None (BR-17). Invitation text copied by the person who adds (F-002 Q6). Ideas for F-010 in requirements section 7 |
| CI (B-009, AC-13.1) | New job `e2e` in `.github/workflows/ci.yml`, after nothing (parallel): checkout → Java 21, Node 24, pnpm → `docker compose up -d --wait postgres mailpit` (the same compose file, so `db.ts` works with `hsp-postgres-1`) → `createdb hsp_e2e_ci` (never `hsp`; `db.ts` refuses it) → build the jar (`./mvnw -B -DskipTests package`) → first society through the jar's `setup` command with the README values → start the jar with `local` profile and `DB_URL` on `hsp_e2e_ci` in the background, wait for `/actuator/health` → `pnpm --filter @hsp/web build` and `next start -p 3000` in the background → `E2E_DATABASE=hsp_e2e_ci pnpm --filter @hsp/web e2e` → on failure upload `web/test-results` (traces, screenshots) and the backend log as an artifact (`if: failure()`). Playwright: `trace: process.env.CI ? 'retain-on-failure' : 'off'`, `screenshot: 'only-on-failure'` in CI; Chrome of the runner (`channel: chrome`, preinstalled on `ubuntu-latest`). Time limit 30 minutes |
| B-008 (AC-13.4) | `postgres:16-alpine` → one exact version `postgres:16.<n>-alpine` (the newest 16.x at T-10) in `compose.yaml`, `AbstractIntegrationTest`, `FirstSetupIT` and the e2e job; one constant `TestImages.POSTGRES` in `src/test` so it is written once in Java. `glob`/`minimatch`: `pnpm why`, then a `pnpm.overrides` entry to the patched versions, or a line per advisory with the reason in `03-dev-notes.md` if no fix exists. `pnpm audit --audit-level moderate` run once and its result recorded |

## 9. Task breakdown for developer
**One commit per task** (`F-003: dev — T-n <what>`), push after each. US-1 tasks are first and follow the B-012 order. Before T-1: `git fetch origin` and check that `origin/housing_society_1` is contained in the branch (it is at `9f81118`).

### 9.1 Tasks
| Task | Description | Satisfies | Est. (days) |
|---|---|---|---|
| **Slice 0: carry-over** | | | |
| T-1 | **BUG-8.** `PeopleTesterIT.withoutTheRight…`: draw the random number again while any search piece of 4 digits or fewer is the end of it (or the first digit equals the last); add a short unit test of that helper. The expected "found" list is rewritten in T-2 | AC-1.1 | 0.25 |
| T-2 | **SEC-26.** New `MobileSearch.pattern(text, mayViewMobile)`. Without the right: digits only (spaces, `-`, `+` removed) and at most 4 → suffix pattern `%dddd`; anything else → no number search (a full number in any form, 5 or more digits). Name and legacy-label matching stay. `PeopleQueryService` uses it. Turn `knownGap_aCommitteeMemberConfirms…` round (name it `aCommitteeMemberCannotConfirmAGuessedFullNumber`); adapt the T-1 test (full number forms now find nobody) | AC-1.2 | 0.25 |
| T-3 | **BUG-4** in the same class. With the right: text that `MobileNumber.parse` accepts → exact E.164 match; other digit-only text → `+91%<digits>%` (the country code is never searched). Remove `@Disabled` of `anAdminFindsAPersonByTheNumberInEveryFormOfAC13…`; unit tests for both branches | AC-1.3 | 0.25 |
| T-4 | **SEC-30.** `@UuidGenerator(style = RANDOM)` in `AuditedEntity`. Turn `knownGap_entityIdsAreTimeBased…` round: 1,000 new ids have version 4 and no shared node part. No migration | AC-1.4 | 0.25 |
| T-5 | **SEC-28 (application part).** `ConstraintErrors` map (`ux_person_mobile` → `MOBILE_NOT_AVAILABLE`, later the F-003 indexes); handler reads the constraint name; `logServerErrorDetail=false`; `org.hibernate.engine.jdbc.spi.SqlExceptionHelper` at `OFF` (the handler logs one WARN with the constraint name). Test: two parallel invites of one number → one 201, one 409 `MOBILE_IN_USE`/`MOBILE_NOT_AVAILABLE`, and the captured log has no `+91` number and no `Detail` | AC-1.5 | 0.5 |
| T-6 | **SEC-27 (F-002 part).** `PERSON_CHANGED` `{field: "flatLabel", from, to}` when the free label changes in `PUT /people/{id}`. Turn `knownGap_aChangeOfTheFlatLabelAlone…` round. The link part comes with T-19 to T-22 | AC-1.6 | 0.25 |
| T-7 | **BUG-6, BUG-7** in the kits: `ListPage.loadFailedText` prop (no more `people.loadFailed` inside), `DataTable` wrapping and `stackOnSmall`; mobile `ListScreen` rows wrap. People list uses `stackOnSmall` for number and roles. Web tests at 390 px width (no element wider than the viewport); Playwright screenshot of the people list with a 100-character name | AC-1.7, AC-1.8 | 0.75 |
| T-8 | **O-B7.** `web/README.md`: `/people` is the people screen | AC-1.9 | 0.1 |
| T-9 | **O-S1.** `TextRules`, `@SafeText` (Java) and `safeText` (TS), one fixture `test-fixtures/safe-text.json` read by both test suites (cases: NUL, TAB, ZWSP, RLM, BOM, U+2028, lone surrogate, ZWJ/ZWNJ inside and outside Devanagari, `क्‍ष`, Marathi names, a leading `=`/`@`). Apply to every F-002 name field (`InviteRequest`, `UpdatePersonRequest`, `UpdateMeRequest`, `ActivationRequest`) and to `nameSchema`; 400 field error, never 409/500 | AC-1.10 | 0.5 |
| T-10 | **B-008.** Pin the PostgreSQL image everywhere (`TestImages.POSTGRES`), `glob`/`minimatch` overrides or recorded reasons | AC-13.4 | 0.5 |
| T-11 | **B-009.** The `e2e` CI job (section 8); `playwright.config.ts` CI options; README "Browser tests in CI". Prove once that a failing test makes the run red and keeps the trace (a throw-away commit on the branch, reverted) | AC-13.1 | 1.0 |
| **Slice A: structure** | | | |
| T-12 | Permissions of 7.1 in `Permission`/`RolePermissions`; `RolePermissionsTest`; menu items and `webOnly` in `menu.ts`; the F-003 rows of the permission matrix test as a table that later tasks fill | AC-13.8 (base), AC-9.5 (menu) | 0.5 |
| T-13 | **V9**, `Society` profile fields, `AreaBasis`, `IndianState`, `IndianPhone`, `SocietyProfileService`, `SocietyController` (`GET/PUT /society`), audit; guard rail G-F3-1 with its bad and good example | US-2 (AC-2.1 to 2.5) | 1.0 |
| T-14 | **V10**, `Wing`, `Flat` entities and repositories, `WingService`, `WingController`; `DUPLICATE_VALUE`, `WING_HAS_FLATS`; `ConstraintErrors` entries `ux_wing_code`, `ux_flat_number`; audit | US-3 (AC-3.1 to 3.5) | 1.0 |
| T-15 | Flats: `POST/GET/PUT/DELETE /flats`, list with search (label), wing, type, use filters, sort by label (two paths, `PageQuery` extension); occupancy shown as `VACANT` until T-23; `FLAT_HAS_HISTORY` ready for T-19; audit of area change; `goodexamples/GoodFlatQueries` | US-4 (AC-4.1 to 4.3, 4.5, 4.6, 4.8; 4.4 without occupancy and residents) | 1.25 |
| T-16 | Shared slice A: `pnpm api:sync`, calls and hooks, schemas, constants, `formatArea`, `DetailsList` data helpers, `en.json` keys | AC-13.7 (slice A) | 0.75 |
| T-17 | Web S-10, S-11, S-12 (list and form), S-13 (flat data part); React tests; Playwright spec `structure.spec.ts` with screenshots at 1280 and 390 px into `docs/features/F-003-society-structure/screenshots/` | US-2 to US-4 web, AC-13.5 (slice A) | 1.75 |
| T-18 | Mobile S-10 to S-13 (same parts); jest tests; `expo export` green | US-2 to US-4 mobile, AC-13.6 (slice A) | 1.5 |
| **Slice B: residents** | | | |
| T-19 | **V11** (⚠ F-002 schema change, section 4.3), `Tenancy`, `FlatLink`, `ResidentAccessService` (5.2), `ResidenceLookup` port and `FlatResidenceLookup`, `LinkCommandService` skeleton with the role sync; guard rails G-F3-2 and G-F3-3 with examples; `ConstraintErrors` for `ux_flat_link_current`, `ux_flat_link_primary`, `ux_tenancy_current`. Unit tests of the role rule (BR-8) and of BR-11 (committee role kept, last admin untouched) | BR-8, BR-11, AC-5.8, AC-10.4 | 1.5 |
| T-20 | Owners: add (existing or new person, reactivation), primary, end one link, transfer (also E-8), `end-preview`; link audit rows | US-5 (AC-5.1 to 5.8), AC-1.6 (links) | 1.5 |
| T-21 | Tenancy: move-in, co-tenant, agreement and police verification, move-out | US-6 (AC-6.1 to 6.4, 6.6) | 1.0 |
| T-22 | Family: admin endpoint and `/my-flats/{id}/family` endpoints, household rule, limit, D-1 rule, "added by" | US-7 (AC-7.1 to 7.8) | 1.0 |
| T-23 | Flat details complete (households, `hasHistory`), `GET /flats/{id}/history`, date correction, removal by mistake, list: occupancy, primary owner, tenant, occupancy filter, search by resident name and number (`MobileSearch`), "Agreement expired"; wing counts with occupied flats | US-8 (AC-8.1 to 8.3), AC-4.4, 4.7, 3.5, 6.5, E-17 | 1.25 |
| T-24 | `GET /my-flats[/{id}]`; ⚠ F-002 API changes of section 3.9 (`/me`, `/people` list and details, invite and edit without resident roles, reactivate rule) | US-9 (AC-9.1 to 9.4, 9.6), AC-5.3, 8.4, 10.5, 10.6 | 1.25 |
| T-25 | US-10: `GET /flat-link-proposals`, `POST …/confirm` with matching, tenancy creation for tenants, audit | US-10 (AC-10.1 to 10.3) | 0.75 |
| T-26 | Shared slice B: `api:sync`, calls, hooks, schemas (⚠ invite and person schemas), `formatMovedIn`, `visibleMenu` with `hasFlat`, keys | AC-9.5, AC-13.7 (slice B) | 1.0 |
| T-27 | Web: S-13 households and actions, S-14, S-15 with the access-loss summary, S-16, S-18, `PersonPicker`, `DateField`; people screens S-5 to S-8 changed; Playwright `residents.spec.ts` with screenshots | US-5 to US-10 web, AC-13.5 (slice B) | 3.0 |
| T-28 | Mobile: the same screens; jest tests; `expo export` | US-5 to US-10 mobile, AC-13.6 (slice B) | 2.5 |
| **Slice C: import and export** | | | |
| T-29 | `common.spreadsheet` with Apache POI (2.3): reader, writer, specs, quote prefix, limits; guard rail G-F3-4 with examples; tests: formula cell, `=cmd` text, password file, `.xls` renamed to `.xlsx`, zip bomb (inflate ratio), XXE in a sheet part, merged cells, hidden rows, numbers as text, dates both ways. osv-scanner green with POI | BR-15, AC-11.7, AC-12.2 (component) | 1.5 |
| T-30 | `FlatSheets`, template download, `FlatImportValidator`, `POST /flat-imports/preview`; every rule of 5.5 step 3 with a test file | AC-11.1, 11.2, 11.5 to 11.8, E-11, E-12, E-15 | 1.5 |
| T-31 | `POST /flat-imports` (try-lock, hash, re-validation, all or nothing), error file, `IMPORT` audit; tests: double submit (one `IMPORT_RUNNING`), a failure in the middle saves nothing, timing test with 2,000 + 5,000 generated rows (logs the times and heap) | AC-11.3, 11.4, 11.9 to 11.11, BR-13, E-13, E-14 | 1.25 |
| T-32 | `GET /flats/export` with filters, masking, quote prefix, `EXPORT` audit; round-trip test: export → import into an empty society → 0 errors | US-12 (AC-12.1 to 12.5) | 0.5 |
| T-33 | Shared `files.ts`, web S-17 and the export button, `FileUpload`, `saveDownload`; mobile test that import and export are absent; Playwright `import.spec.ts` with screenshots | AC-11.1 to 11.4 web, AC-11.12, AC-12.1 web | 1.25 |
| **End** | | | |
| T-34 | **B-002:** Hindi and Marathi drafts for every key of F-001 to F-003 (front-end and backend), not loaded; key and placeholder equality tests; approval procedure in `03-dev-notes.md` | AC-13.2, AC-13.3 (prepared) | 1.5 |
| T-35 | Close: permission matrix test complete over every new endpoint and role (AC-13.8), society B test for every new endpoint, `FEATURE_REGISTRY.md`, `03-dev-notes.md` with the AC table, screenshots of every F-003 screen (normal and main error state, 1280 and 390 px), all suites green locally and in CI | AC-13.5 to 13.8 | 1.25 |
| | **Slice 0 4.6 · A 7.75 · B 14.75 · C 6.0 · End 2.75** | | **35.85** |

### 9.2 What can be cut, and what not
| Option | Saves | Effect |
|---|---|---|
| (1) Slice C to a later batch of Phase 0 (or Phase 1, before F-004) | 6.0 | No import and export in F-003; admins type flats one by one or link F-002 people. US-11, US-12 move with it. Needs the product owner (Q9, Q10 said keep) |
| (2) Only the export (US-12) | 1.0 | Q10 said keep it; the import stays |
| (3) Rare admin flows web only: transfer (S-15 sale part), link residents (S-16), wing edit on mobile (view stays) | 1.25 | Mobile admins use the web for these; AC-13.6 covers only the mobile screens that exist |
| **Not cuttable** | | Slice 0 (Phase 0 sign-off needs B-012, B-009, B-008), BR-8 and BR-11 (the F-002 invite form changes with them), US-10 (nobody may lose access) |

**Proposal for the stages (the Manager decides):** developer slice 0 + A → tester and security tester once for both (SEC-26 re-check is in there) → developer B → tester, security tester → developer C + end → tester, security tester → Manager. Slice 0 alone is too small for its own test round.

### 9.3 Traps
1. **The role sync must run in the same transaction as the link change and after `flush`.** A link saved without `applyResidentRoles` leaves a person with a role he should not have (or without access). G-F3-3 makes `LinkCommandService` the only writer; the import calls it too.
2. **The society lock comes first, always** (`SocietyService.lock`, then the caller, then the target). A link change that takes it after loading the member can deadlock with a people change (F-002 design 5.5).
3. **`Person` must not appear in the flat module**, not even through `member.getPerson()`. Use `ResidentAccessService.summaries`. The build fails otherwise.
4. **Composite foreign keys need `UNIQUE (id, society_id)` on the parent first** (V10, V11 order: the `society_member` unique constraint before `flat_link`).
5. **`ux_*` partial indexes fire at flush**, not at `save`. Call `saveAndFlush` (or `flush`) before the role sync, and map the name in `ConstraintErrors`, else a race gives a plain 409 `CONFLICT`.
6. **Excel numbers:** `9876543210` and `302` come as numeric cells. `DataFormatter` can give `9.87654E+09`; use `BigDecimal.valueOf(...).toPlainString()` and strip `.0`. A text `+91 98765 43210` is fine for `MobileNumber.parse`.
7. **Multipart limit:** Spring's default is 1 MB. Without `spring.servlet.multipart.max-file-size: 5MB` a 2 MB file fails before our code with a different error. Map `MaxUploadSizeExceededException` to 413 `FILE_TOO_LARGE`.
8. **Uploads through the shared client:** openapi-fetch must not set `Content-Type` for `FormData` (the browser sets the boundary). Downloads need `parseAs: 'blob'`; the file name comes from `Content-Disposition`, which CORS must expose (`Access-Control-Expose-Headers`; same site today, but set it).
9. **US-10 tenants:** a tenancy row needs `moved_in_on`. For an upgrade link use the confirm date (today) on the tenancy and `null` on the link; the screen shows the link's "before <date>".
10. **Dates are IST business dates.** "Not in the future" = `LocalDate.now(clock.withZone(BusinessTime.ASIA_KOLKATA))`. Never `LocalDate.now()` without the clock (MutableClock tests).
11. **Search tests share one database** (F-002 BUG-8 lesson): never assert that a random piece finds nobody unless the test has excluded that the piece is part of the number. Prefer fixed, unique test data per test class for flats (`Wing code = random 6 letters`).
12. **Integration tests share 127.0.0.1 and the wrong-code limit:** log in through `AuthApi` (random address per login). Never depend on test order.
13. **Never use the database `hsp`** for any test, also not in CI (`hsp_e2e_ci`); `db.ts` refuses it.
14. **Mobile number columns in the export** are text cells (`+919876543210` would otherwise start with `+` and be "neutralised" — that is fine: the quote prefix does not change the value).
15. **Do not stop processes on ports 3000 and 8080 that you did not start.**

## 10. Test strategy hints
| Level | Must cover |
|---|---|
| Unit | `MobileSearch` (each form of AC-1.2 and AC-1.3, 4/5-digit border); `TextRules` against the shared fixture; `IndianPhone`, PAN, GSTIN, PIN; the role rule and BR-11 (`ResidentAccessService`) with every role mix; `FlatImportValidator` per rule; `CellText.needsQuotePrefix`; label normalisation of US-10 (`a 302`, `A/302`, ambiguous) |
| Integration | Every endpoint once (CLAUDE.md §6). Permission matrix: 6 roles × every new action (AC-13.8). Society B for every path with an id (404) and every list (absent). Resident: own flat, past flat, neighbour's flat, other society (AC-9.4); owner vs tenant household (AC-7.4); family member trying to add (AC-7.3). Races: two admins add the primary owner, move in two tenancies, edit the same flat (409s, never 500). BR-11: last link ends → next request 401; admin moving out keeps access (E-9). US-10: an F-002 person logs in before and after the upgrade with the same roles (AC-10.4). Audit rows for every link change with `field`, `from`, `to` and no full number |
| Import | Files built in the test with POI: each E-11 reason, formulas, `=` text, `+91` numbers, merged cells, hidden rows, extra sheet, duplicates, deactivated person, other society; all-or-nothing (inject a failure after half the rows); double submit; 2,000 + 5,000 rows timing (AC-11.10) |
| Web | React tests per screen (forms, errors, stacked columns at 390 px); Playwright on the production build: set-up flow (profile → wing → flat), tenant in and out with the access summary, owner adds family, My flat as resident, import with errors and without, export download; screenshots 1280 and 390 px for every F-003 screen, normal and main error state (AC-13.5); no CSP or console errors |
| Mobile | jest-expo per screen; menu without import/export (AC-11.12); `expo export` (AC-13.6) |
| Security | SEC-26 re-check (committee member, 10-digit guesses find nobody; also on `/flats?search=`); SEC-27, SEC-28, SEC-30 known-gap tests turned round; upload limits; formulas; masking in export; `Person` never in the flat module (build) |

- AC-1.1: the tester runs the BUG-8 test 30 times in a row (`-Dit.test=PeopleTesterIT#withoutTheRight* -Dfailsafe.rerunFailingTestsCount=0` in a loop).
- **DC-1 to DC-6, F-002 AC-8.9 and DC-7 are not passed and are not touched by F-003.**

## 11. Risks & decisions (ADRs)
| Item | Where |
|---|---|
| Resident roles follow links, stored in `society_member.roles`, one writer, port for flat labels | ADR-009 |
| Spreadsheet: Apache POI, no formulas, quote prefix, stateless preview, all or nothing, try-lock | ADR-010 |
| Four new guard rails, no new allowed entries | ADR-007 amended (section "Amended 2026-12-12 (F-003 design)") |
| **D-1 (for the Manager):** a resident cannot add a family member whose number is already in HSP; the admin does it | Section 3.5. Tightens Q5 slightly to avoid abuse; reversible by a setting later |
| **D-2 (for the Manager):** people search no longer matches current flat labels (only the old label of people not yet linked); flat search is on the Flats screen | Section 3.9. Avoids a query from people over flat tables |
| Estimate 35.85 days, larger than F-002 slice A + B (25.5) | Manager: slices and cuts of 9.2 |
| Import of 7,000 rows in one request and one transaction holds the society lock up to about 30 s: other admins' saves wait | Accepted (rare, admin only); measured in T-31. If too slow: move to a background job with a status (later) |
| POI memory for a large `.xlsx` (DOM model) | Entry size limit 20 MB; heap measured in T-31 |
| The e2e job adds about 10 minutes to CI and needs Docker on the runner | Runs in parallel with the other jobs |
| Hindi and Marathi texts drafted by the developer (not a native speaker) | Product owner approves (Q16); until then English |
| F-024 must cover `wing`, `flat`, `tenancy`, `flat_link` | All society tables, composite FKs, no direct SQL; listed in ADR-009 for F-024 |

**Checked by me (no spike code left):** `UuidGenerator.Style` in Hibernate 7.4.15 has `RANDOM`, `TIME`, `VERSION_6`, `VERSION_7`; every JPQL word planned in 5.6 is on `QUERY_WORDS_BEFORE_BRACKET`; `MobileNumber` test data are shared with TS through `packages/shared/test-fixtures` (pattern reused for `safe-text.json`); CI already has osv-scanner on the Maven SBOM and `pnpm audit`. **Not checked:** POI's behaviour with our exact limits on a crafted zip bomb (T-29 proves it), the Chrome channel on the CI runner (T-11 proves it).

## 12. AC → design mapping
| AC | Task(s) | Endpoint / screen / rule |
|---|---|---|
| 1.1 | T-1 | `PeopleTesterIT` |
| 1.2 | T-2 | `MobileSearch`; `GET /people`; F-002 design section 0 note |
| 1.3 | T-3 | `MobileSearch`; `GET /people` |
| 1.4 | T-4 | `AuditedEntity` |
| 1.5 | T-5 | `ConstraintErrors`, `GlobalExceptionHandler`, `logServerErrorDetail` |
| 1.6 | T-6, T-20 to T-25, T-31 | Audit rows `PERSON_CHANGED`, `LINK_*` |
| 1.7, 1.8 | T-7 | `DataTable`, `ListPage`, `ListScreen` |
| 1.9 | T-8 | `web/README.md` |
| 1.10 | T-9, T-13 to T-15, T-30 | `@SafeText`, `safeText` |
| 2.1, 2.2 | T-13, T-16 to T-18 | `GET/PUT /society`; S-10 |
| 2.3 | T-13, T-17, T-18 | `SOCIETY_VIEW`, `SOCIETY_VIEW_TAX`; S-10 |
| 2.4 | T-13 | `version` on `PUT /society` |
| 2.5 | T-13 | `SOCIETY_PROFILE_CHANGED` |
| 3.1, 3.2, 3.4 | T-14, T-17, T-18 | `/wings`; S-11 |
| 3.3 | T-14, T-17, T-18 | `PUT /wings/{id}`, labels computed; S-11 warning; `WING_CHANGED` |
| 3.5 | T-14, T-23 | `WingItem` counts; S-11 |
| 4.1 to 4.3, 4.5, 4.6, 4.8 | T-15, T-17, T-18 | `/flats`; S-12 form |
| 4.4 | T-15, T-23, T-17, T-27 | `GET /flats`; S-12 (`ListPage`, `ListScreen`) |
| 4.7 | T-23, T-27, T-28 | `GET /flats/{id}`; S-13 |
| 5.1, 5.2, 5.4, 5.5 | T-20, T-27, T-28 | `POST /flats/{id}/owners`, primary; S-14; BR-9 |
| 5.3 | T-24, T-27 | `GET /people` `flatLabels`; S-5 |
| 5.6 | T-20 | `POST /flats/{id}/transfer`; S-15 |
| 5.7 | T-20 | `/links/{id}/end`, `/primary`, `PRIMARY_MUST_CHANGE` |
| 5.8 | T-19, T-20 | `ResidentAccessService.applyResidentRoles` (BR-11) |
| 6.1 to 6.4, 6.6 | T-21, T-27, T-28 | `/tenancy`, `/tenants`, `/move-out`; S-14, S-15 |
| 6.5 | T-23 | `agreementExpired`; S-12, S-13 |
| 7.1, 7.5 | T-22, T-27, T-28 | `/my-flats/{id}/family[...]`; S-18 |
| 7.2, 7.8 | T-22, T-23, T-27 | `POST /flats/{id}/family`, `addedByName`; S-13 |
| 7.3, 7.4 | T-22 | `HOUSEHOLD_FAMILY`, own household only |
| 7.6, 7.7 | T-22 | `ALREADY_LINKED`, `FAMILY_LIMIT` |
| 8.1 | T-23, T-27, T-28 | `GET /flats/{id}/history`; S-13 |
| 8.2, 8.3 | T-23 | `PUT …/dates`, `DELETE …/links/{id}` |
| 8.4 | T-24, T-27, T-28 | `PersonDetails.residences`; S-7 |
| 9.1 to 9.4 | T-24, T-27, T-28 | `GET /my-flats`; S-18 |
| 9.5 | T-12, T-26 | `MY_FLAT`, `visibleMenu` with `hasFlat` |
| 9.6 | T-24 | `GET /me` `flatLabels`; S-8 |
| 10.1 to 10.3 | T-25, T-27, T-28 | `/flat-link-proposals`; S-16 |
| 10.4 | T-19 | `roles_follow_links = false` keeps F-002 roles; test logs in before and after |
| 10.5 | T-24 | `GET /people?linked=false`; S-5 |
| 10.6 | T-24, T-26, T-27, T-28 | `POST/PUT /people` committee roles only; S-6, S-7 |
| 11.1 | T-30, T-33 | `GET /flat-imports/template`; S-17 |
| 11.2, 11.5 to 11.8 | T-29, T-30, T-33 | `POST /flat-imports/preview`; S-17 |
| 11.3 | T-31, T-33 | `POST /flat-imports/error-file`; S-17 |
| 11.4, 11.9 to 11.11 | T-31, T-33 | `POST /flat-imports`; S-17 |
| 11.12 | T-12, T-33 | `webOnly` menu item; mobile test |
| 12.1 to 12.5 | T-32, T-33 | `GET /flats/export`; S-12 button |
| 13.1 | T-11 | CI `e2e` job |
| 13.2, 13.3 | T-34 | Drafts, key tests, approval step |
| 13.4 | T-10 | Pinned image, overrides |
| 13.5 | T-17, T-27, T-33, T-35 | Playwright specs with `shot()` |
| 13.6 | T-18, T-28, T-33, T-35 | jest-expo, `expo export` |
| 13.7 | T-16, T-26, T-33, T-35 | `en.json`, `messages.properties` |
| 13.8 | T-12, T-35 | Permission matrix test, society B test |
| DC-7 | none | Deferred device check (B-007), not passed |

BR-1 T-14 to T-25 (`@TenantId`, composite FKs); BR-2 T-14, T-15; BR-3 T-13, T-15; BR-4 T-19 to T-21; BR-5 T-19; BR-6 T-20 to T-23; BR-7 T-20, T-21, T-23; BR-8 T-19, T-24; BR-9 T-23; BR-10 T-12; BR-11 T-19; BR-12 T-22; BR-13 T-31; BR-14 T-29, T-30; BR-15 T-9, T-29, T-30, T-32; BR-16 T-13 to T-32; BR-17 no messages anywhere; BR-18 T-13 to T-23. E-1 to E-20: E-1, E-2 T-14/T-15; E-3, E-4 out of scope (F-002 Q10, Q6); E-5 T-21; E-6, E-9, E-20 T-19; E-7 T-20; E-8 T-20; E-10 T-20; E-11 to E-15 T-29 to T-31; E-16 labels computed (T-14); E-17 T-23; E-18 T-24 (404, then 401 by BR-11); E-19 T-15, T-30.

## 13. Self-verification
| Instruction | Status | Evidence |
|---|---|---|
| Preconditions (requirements committed, status, Q1 to Q5, Q7, Q9 answered) | ✅ | Requirements section 10; commit `6ab2a66` |
| US-1 (B-012) first, in B-012 order | ✅ | T-1 BUG-8, T-2 SEC-26, T-3 BUG-4, T-4 SEC-30, T-5 SEC-28, T-6 SEC-27, T-7 BUG-6/7, T-8 O-B7, then O-S1 |
| 91 of 91 ACs mapped to a task and an endpoint, screen or rule | ✅ | Section 12 (DC-7 deferred) |
| BR-8, BR-11, US-10, BR-13 to BR-15, generic spreadsheet component, B-009 | ✅ | 5.2, 3.6, 5.5, 2.3, 8; ADR-009, ADR-010 |
| SEC-26 note on F-002 design section 0, Devanagari joiner exception | ✅ | F-002 `02-design.md` section 0 (dated); section 0 here |
| ARCHITECTURE.md (people module, society lock, list kits, F-003) | ✅ | `docs/architecture/ARCHITECTURE.md` |
| Guard rails with bad and good examples; new query functions | ✅ | 7.3 (four rules, no new function name) |
| New tables fit F-024 | ✅ | Section 4 (society id, composite FKs, no direct SQL) |
| F-002 API and schema changes marked with migration and data kept | ✅ | 3.9, 4.1, 4.3 (⚠ F-002 CHANGE) |
| Library with clean licence and no known advisory, checked by the scan | ✅ designed | 2.3 (POI ≥ 5.4.0, osv-scanner in T-29) |
| Estimates per slice, cut options | ✅ | 9.1, 9.2 |
| DC-1 to DC-6, F-002 AC-8.9 not marked passed; database `hsp` never used | ✅ | Section 10, trap 13 |

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `developer` |
| **Feature** | F-003 Society structure & residents, folder `docs/features/F-003-society-structure/` |
| **Branch** | `feature/F-003-society-structure` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: `02-design.md` committed and pushed, status Design done |
| **Command** | `/next-step F-003` |
| **Waiting on you** | none to start. Later: Q17 (Phase 0 sign-off), approval of the Hindi and Marathi drafts (after T-34). The Manager may confirm D-1, D-2 and the slice split (design 9.2) at any time |

**Copy-paste prompt:**
> Use the **developer** agent for **F-003 Society structure & residents** (`docs/features/F-003-society-structure/`).
> 1. Read first: `CLAUDE.md` → `docs/features/F-003-society-structure/02-design.md` (sections 0, 3, 4, 5, 7.3, 9 with the traps in 9.3) → `01-requirements.md` (sections 3, 4, 4a, 5) → `docs/decisions/ADR-009-resident-roles-follow-flat-links.md`, `ADR-010-spreadsheet-import-export.md`, `ADR-007-data-access-guards.md` (section "Amended 2026-12-12 (F-003 design)") → F-002 `02-design.md` section 0 (note of 2026-12-12) → `docs/FEATURE_REGISTRY.md` → the latest note in `docs/features/F-003-society-structure/HANDOFF.md` (architect → developer, 2026-12-12 18:32).
> 2. Work on branch `feature/F-003-society-structure` (`git switch feature/F-003-society-structure`). Never commit to `housing_society_1`.
> 3. Check before starting: `02-design.md` exists and the F-003 status in `docs/PROJECT_PLAN.md` is "Design done"; the working tree is clean. If any is false, stop and report BLOCKED.
> 4. Your task: build F-003 by the task list of design section 9.1, starting with slice 0 in the B-012 order (T-1 BUG-8, T-2 SEC-26, T-3 BUG-4, T-4 SEC-30, T-5 SEC-28, T-6 SEC-27, T-7 BUG-6/BUG-7, T-8 O-B7, T-9 O-S1, T-10 B-008, T-11 B-009), then slice A (T-12 to T-18) and onwards as the Manager's slice decision allows → deliver code, tests and `docs/features/F-003-society-structure/03-dev-notes.md`, one commit per task (`F-003: dev — T-n <what>`), pushed, CI green.
> 5. Focus on: every AC of the tasks you build (design section 12); the ⚠ F-002 changes (design 3.9, 4.1, 4.3) with web and mobile changed in the same task; the four guard rails G-F3-1 to G-F3-4 each with a bad and a good example. Reuse: `SocietyService.lock`, `AdvisoryLock`, `PageQuery`, `ListPage`/`ListScreen`, `useListState`, `AuditLog`, `RolePermissions`, people invite rules, `buildInviteText`, `web/e2e`. Watch out: role sync only through `LinkCommandService` after `flush`; society lock first; `Person` never in `com.hsp.flat`; tests independent of order and random data; never the database `hsp`; DC-1 to DC-7 and F-002 AC-8.9 are not passed. Add every reusable piece to `docs/FEATURE_REGISTRY.md`.
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block.
