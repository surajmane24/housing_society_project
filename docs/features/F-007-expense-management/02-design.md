# F-007 Expense management: Technical design
**Author:** architect · **Date:** 2026-12-23 · **Based on:** 01-requirements.md v1 (defaults Q1 to Q19 applied)

**Read this first**
| You are | Read |
|---|---|
| Developer | 0 (decisions), 3 to 6, 9 (tasks, traps) |
| Tester | 10, 12 |
| Security tester | 0.1, 5.1, 7 |
| A later feature that stores files (F-008, F-009, F-011, F-017) | 2.2 (contract), ADR-017 |

## 0. Decisions
### 0.1 Answers to D-1 to D-8
| ID | Decision | Where |
|---|---|---|
| D-1 | **Files go in and out through HSP only.** No signed address, no link of any kind: the storage is reached by the server with its own keys, every read passes the login, the permission and the owner check of that request. `ARCHITECTURE.md` "signed URLs" is replaced (ADR-017). Pictures are shown from a `data:` address built in the page from the bytes the API sent, so the **content security policy is not widened at all** (`img-src 'self' data:` stays) | 3, 6, 7, ADR-017 |
| D-2 | **Upload first, one file per request, at the moment the file is chosen; attach by id on save.** The save is one small JSON request and one database transaction (all or nothing). An unattached file belongs to its uploader, its society and its purpose, expires after 12 hours and is then deleted from the storage | 5.1, 5.3 |
| D-3 | **Re-encoding on the server with the JDK (`javax.imageio`), no new picture library.** The size is read from the header before any pixel; the picture is decoded with subsampling, turned upright by the EXIF orientation, drawn into a new picture of at most 2,000 pixels and written without any metadata. Two pictures at most are worked on at the same time | 5.1.3 |
| D-4 | A PDF is recognised by its first bytes (`%PDF-1.` or `%PDF-2.` at byte 0) and `%%EOF` in the last 1,024 bytes. **It is not parsed**, so PDFBox stays in `com.hsp.common.pdf` and no parser of ours reads a stranger's PDF. It is stored as it came and only ever sent as a download | 5.1.2 |
| D-5 | The row of a file is **never deleted and never soft-deleted** (a CHECK forbids `deleted_at`). The bytes are really deleted from the storage; the row stays with status `PURGED` as the proof. Status `REMOVED` hides a file from everybody at once | 4.1, 5.1.6 |
| D-6 | The approval setting is `expense_settings` in the expense module (one row per society, no row = Off). Four permissions: `EXPENSES_VIEW`, `EXPENSES_MANAGE`, `EXPENSES_APPROVE`, `EXPENSE_SETTINGS_MANAGE` | 4.3, 7.1 |
| D-7 | New module `com.hsp.expense`. `RequestKeys` moves to `com.hsp.common.web` and `FinancialYear` to `com.hsp.common.time` (imports change, nothing else), so expense does not depend on billing. `CallerCheck` is called where it is (`com.hsp.people.service` is the published service; billing does the same) | 5.2, T-A0 |
| D-8 | Tests run against a real S3 server: one SeaweedFS container per test run through Testcontainers (the same pinned image as `compose.yaml`, `TestImages.S3`). The `e2e` job of CI starts the `s3` service of `compose.yaml` with its own bucket. Faults (storage down, object missing, object changed) are made with a test decorator of the internal `ObjectStore` port and with a client to a closed port | 10.1 |

### 0.2 Constraints C-1 to C-6
| ID | How |
|---|---|
| C-1 | `com.hsp.common.storage.FileStorageService` knows purposes, kinds, sizes, owners (type + id) and nothing about expenses or permissions. Limits come from a `FilePolicy` the feature passes. It has no controller: the endpoints and the "may this person read" answer belong to the feature. Rule `STORAGE_INTERNALS_STAY_INSIDE` (9.3) |
| C-2 | `ExpenseFigures` (5.2) is the one place with the word "counted": `countedByCategory(month)`, `countedByMonth(from, to)`, `waiting(month)`. The list total uses the same constant `ExpenseStatus.COUNTED` |
| C-3 | `ExpenseStatusPolicy` (pure class) decides "may decide", "may change" and "status after a save". It is called only inside `ExpenseLock` (5.3). A database CHECK is the second guard (4.2) |
| C-4 | Nothing in `com.hsp.notification` changes: rule `SocietyRoles` + `ExpenseNotificationAudience.refine` drops the Sender (8.1) |
| C-5 | `ExpenseForm.fileIds` is `@Size(max = 5) List<UUID>` with **no constraint on the elements**; null and repeated ids are refused in `ExpenseRules.clean`, after the size. Body limit 16 KB before the body is read (5.4) |
| C-6 | Every refinement of this design was checked against section 7; the list is 7.4 |

### 0.3 Tried for real on 2026-12-23 (throw-away containers and a scratch folder, all removed)
| What | Result |
|---|---|
| SeaweedFS `chrislusf/seaweedfs:4.57` started exactly as in `compose.yaml` (own container, own ports, own keys) | S3 port answered after about 3 seconds. An unsigned request gets 403 |
| AWS SDK for Java 2.61.6 (`s3` + `url-connection-client`, Netty and Apache clients excluded, 31 jars, all `software.amazon.awssdk` plus `reactive-streams`) against it, path style | create bucket, head bucket, put 3 MB, head, get (bytes equal), list by prefix, delete, delete again: all work, with the SDK's default checksums **and** with `WHEN_REQUIRED`. After a delete: get and head give 404, `listObjectVersions` shows 0 versions and 0 delete markers. `getBucketVersioning` answers (status empty = not versioned). Unsigned get and unsigned list: 403. Wrong secret and unknown access key: 403. Missing bucket: `NoSuchBucket` 404. `getBucketPolicyStatus`: 404 "no policy" (so it cannot be used as the public check) |
| Storage stopped | `SdkClientException` after 44 to 128 ms (2 tries), with connect 2 s / socket 5 s / call 10 s time limits set |
| Picture cleaning with the JDK only (the algorithm of 5.1.3) | JPEG with EXIF (camera, GPS block, orientation 6), a comment and an IPTC block: stored file has only `APP0, DQT, SOF, DHT, SOS` segments, none of the marker texts, and stands upright (red corner test). PNG with `tEXt` and `eXIf`: stored file has only `IHDR, IDAT, IEND`. HTML and SVG named as pictures: no reader. **GIF is read by the JDK** unless the reader is chosen by our own signature check (trap 3) |
| 50-megapixel pictures (8000 × 6250) with a 64 MB heap | baseline JPEG 0.5 s, PNG 0.6 s, a few MB outside the heap. **Progressive JPEG: 3 s and about 145 MB outside the heap** (the decoder keeps all coefficients). Hence the limit of two pictures at a time (5.1.3) |
| `design-sql/V21__file_storage.sql` and `V22__expenses.sql` on PostgreSQL 16.16 after V1 to V20 | both apply; every CHECK refuses what it should (self-approval, self-rejection, waiting without Sender, cancel without reason, amount 0 and 10 crore, soft delete, file shapes, two files on one place); `hsp_app` without a society sees 0 rows, has no DELETE, cannot insert; the narrow function answers and refuses a time less than one hour ago. 10,000 expenses: month total 1.4 ms, per category 0.8 ms, year by month 5 ms, search 4 ms |
| Advisories (OSV) for the SDK jars of 2.61.6 | none known. Licence Apache-2.0 |

**Not tried** (the developer's first checks): the SDK inside the Spring Boot 4.2.1 application; SeaweedFS started by Testcontainers and in the CI job; the canvas shrink in a browser; a `data:` picture in React Native; orientations 5 and 7 against an independent sample (the spike proved 6 independently, the other seven only against its own inverse); HEIC; a bucket with versioning switched on; real AWS S3.

## 1. Reuse plan (reuse-check on registry and code, 2026-12-23)
BA claims checked against the code: no expense code, no `com.hsp.common.storage`, no S3 or picture library in `pom.xml`, CI starts only `postgres` and `mailpit`, multipart 5 MB / 6 MB, `img-src 'self' data:`, `FileUpload` takes one file, `multipart` is private in `files.ts`, the phone has no picker, `StartupSettingsGuard` knows no storage, `RecipientRule` has three kinds, V20 is the last migration: **all true**. One correction: the S3 server of `compose.yaml` is running on the product owner's machine (healthy), so "nothing has ever talked to it" is true for HSP code only.

| Need | Existing component | Decision | Reason |
|---|---|---|---|
| Store, check, clean, read, delete files | none | **New (generic)** `com.hsp.common.storage` | 2.2 |
| Download answer | `FileResponses.attachment` | Extend: adds `Content-Security-Policy: default-src 'none'; sandbox` and `Cross-Origin-Resource-Policy: same-site` to every download | PDFs and pictures served safely; receipts gain the same |
| Same form once | `RequestKeys` | Reuse, moved to `com.hsp.common.web` | D-7 |
| Financial year | `billing.service.FinancialYear` | Reuse, moved to `com.hsp.common.time` (if it is not a pure class, the developer leaves it and adds `FinancialYears.of(date)` there, used by both) | D-7 |
| Caller still allowed | `CallerCheck.requireStillAllowed` | Reuse as-is | AC-6.6 |
| Lock | `AdvisoryLock.lock` | Reuse in new `ExpenseLock` (`expense:<society>`, waits) | 5.3 |
| Names of members | `ResidentAccessService.summaries(ids, false)` | Reuse as-is | history, "Only <name>" |
| Active Admins and Treasurers | `NotificationContacts.membersWithRoles` | Reuse as-is (javadoc gains "also F-007") | AC-5.3, audience |
| Audit, permissions, matrix test, RLS inventory | `AuditLog`, `AuditAction`, `Permission`, `RolePermissions`, `AbstractPermissionMatrixIT`, `RlsInventoryIT`, `RlsFixture` | Extend | 7 |
| Text, money, dates | `@SafeText`, `TextRules`, `PlainBigDecimalDeserializer`, `BusinessTime.today`, `InrFormat` | Reuse as-is | |
| Search, paging | `SearchText.contains`, `PageQuery`, `@SortableFields` | Reuse as-is | |
| Notifications | `NotificationService.request`, `NotificationTypeDefinition`, `RecipientRule.societyRoles` / `persons`, `NotificationAudience`, `NotificationSourceAccess`, `Categories.COMMITTEE_ALERTS`, `Value.label` | Extend by beans in the expense module | 8.1 |
| Settings checked at start | `StartupSettingsGuard` | Extend | 5.1.7 |
| Cross-society job | pattern of `NotificationWorker` + narrow function | Reuse pattern | 5.1.6 |
| Web list, forms, dialogs | `ListPage`, `DataTable`, `FilterBar`, `useListState`, `DetailsList`, `FormField`, `TextField`, `TextAreaField`, `NativeSelect`, `DateField`, `FormAlert`, `ConfirmDialog`, `CancelBillsDialog`, `RequirePermission` | Reuse; `CancelBillsDialog` is used for "Cancel expense" and "Reject" (reason only) | |
| File chooser | `FileUpload` | Extend: `multiple`, `items` with preview / state / remove; the single-file props keep working for the import | trap 5 |
| Upload / download calls | `files.ts` (`multipart`, `download`, `DownloadedFile`), `saveDownload`, mobile `saveOrShareFile` | Extend: `multipart` exported; `saveOrShareFile` gets a type and cleans up (closes B-041, 6.3) | |
| Phone list, details | `ListScreen`, `ChoiceFilter`, `DetailsList`, `confirmAction`, `useSimpleForm` | Reuse as-is | |
| Request body limit | none | **New (generic)** `RequestBodyLimitFilter` | AC-9.7; the B-051 fix round can use it |

## 2. Generic building blocks (the developer adds each to `FEATURE_REGISTRY.md`)
### 2.1 What becomes shared
| Block | Place | For whom |
|---|---|---|
| `FileStorageService`, `FilePolicy`, `FileKind`, `OwnerRef`, `StoredFileInfo`, `FileContent`, `FileRefusal` | `com.hsp.common.storage` | F-008, F-009, F-011, F-017 |
| `RequestBodyLimitFilter` + `RequestBodyLimit` beans | `com.hsp.common.web` | any JSON endpoint; B-051 |
| `RequestKeys` (moved), `FinancialYear` (moved) | `com.hsp.common.web`, `com.hsp.common.time` | every module |
| `TestStorage`, `TestPhotos`, `FaultyObjectStore` | test support | every later file test |
| `uploadFile` / `multipart`, `blobToDataUrl`, `FILE_KINDS` | `packages/shared/api/files.ts`, `format/files.ts` | web + mobile |
| `FileUpload` (several files), `AuthImage`, `shrinkImage` | `web/src/components/form`, `components/files`, `lib` | every web upload |
| `AuthImage`, `saveOrShareFile(file, type)` | `mobile/src/components/files`, `mobile/src/lib` | every phone file |
| `ExpenseFigures` | `com.hsp.expense.service` | F-012, F-022 |

### 2.2 The file contract (what a feature writes)
```java
public static final FilePolicy BILLS = FilePolicy.of("EXPENSE_BILL")       // purpose, stored on the row
        .kinds(FileKind.JPEG, FileKind.PNG, FileKind.PDF)
        .maxBytes(5 * 1024 * 1024).maxPerOwner(5)
        .maxPixels(50_000_000).maxSide(2000).maxPendingPerUploader(20).build();

StoredFileInfo info = files.upload(BILLS, caller, bytes);                   // no transaction; checks, cleans, stores
files.discard(BILLS, caller, fileId);                                       // own unattached file
AttachResult r = files.attach(BILLS, OwnerRef.of("EXPENSE", id), ids, caller.memberId());  // in the feature's transaction
List<StoredFileInfo> list = files.filesOf(OwnerRef.of("EXPENSE", id));
Map<UUID, Integer> counts = files.countsOf("EXPENSE", ids);
FileContent c = files.read(OwnerRef.of("EXPENSE", id), fileId);             // after the feature decided the caller may see the owner
```
Rules of the contract: no method takes a society, an object key, a file name or a content type from the caller. `attach` sets the files of the owner to exactly the given ids (kept, added, removed) and returns the counts for the audit row. A feature that deletes its owner calls `attach(policy, owner, List.of(), …)`. A new kind (for example DOCX for F-017) is a new `FileKind` with its signature check inside the component. Hard limits no policy can pass: 10 MB per file (files are held in memory; larger files need streaming and an amendment of ADR-017), 20 files per owner.

## 3. API contract
All under `/api/v1`, JSON, RFC 7807 errors. Amounts are decimal strings. Every list parameter out of range is a 400.
| # | Method, path | Permission | Request | Response | Errors |
|---|---|---|---|---|---|
| E1 | GET `/expenses` | `EXPENSES_VIEW` | `month` (`yyyy-MM`, absent = all months), `category`, `status` (repeatable), `search` (2 to 100 characters), `page`, `size`, `sort` (`expenseDate`, `amount`; default `expenseDate,desc`, tie-break `id`) | `{items[ExpenseListItem], page, size, totalItems, countedTotal, waitingForMe}` | 400 |
| E2 | GET `/expenses/{id}` | `EXPENSES_VIEW` | | `ExpenseDetails` | 404 |
| E3 | POST `/expenses` | `EXPENSES_MANAGE` | header `Idempotency-Key` (UUID); `ExpenseForm` | 201 `ExpenseDetails`; 200 for the same key and content | 400, 404 `FILE_NOT_FOUND`, 409 `EXPENSE_ALREADY_SAVED`, 413 |
| E4 | PUT `/expenses/{id}` | `EXPENSES_MANAGE` | `ExpenseForm` + `version` | 200 `ExpenseDetails` | 400, 404, 409 `EXPENSE_APPROVED_LOCKED`, `EXPENSE_CANCELLED`, `EXPENSE_SENDER_ONLY` (`senderName`), `EXPENSE_TOO_OLD`, `CONCURRENT_MODIFICATION` |
| E5 | POST `/expenses/{id}/cancel` | `EXPENSES_MANAGE` | `{version, reason}` | 200 `ExpenseDetails` | 400, 404, 409 `EXPENSE_CANCELLED`, `CONCURRENT_MODIFICATION` |
| E6 | POST `/expenses/{id}/approve` | `EXPENSES_APPROVE` | `{version}` | 200 `ExpenseDetails` | 404, 409 `EXPENSE_NOT_WAITING` (`status`), `EXPENSE_OWN_APPROVAL`, `CONCURRENT_MODIFICATION` |
| E7 | POST `/expenses/{id}/reject` | `EXPENSES_APPROVE` | `{version, reason}` | 200 `ExpenseDetails` | as E6, 400 |
| E8 | GET `/expense-summary` | `EXPENSES_VIEW` | `month` (`yyyy-MM`, default current month IST) | `{month, rows[{category, count, amount}], total{count, amount}, waiting{count, amount}, financialYear{label, months[{month, amount}], total}}` | 400 |
| E9 | GET `/expense-settings` | `EXPENSES_VIEW` | | `{approvalRequired, version, approvers}` (`approvers` = Active Admins and Treasurers now) | |
| E10 | PUT `/expense-settings` | `EXPENSE_SETTINGS_MANAGE` | `{approvalRequired, version}` | 200 as E9 | 409 `APPROVAL_NEEDS_TWO`, `CONCURRENT_MODIFICATION` |
| E11 | POST `/expense-files` | `EXPENSES_MANAGE` | multipart, one part `file` | 201 `{id, kind, sizeBytes, width, height}` | 413 `FILE_TOO_LARGE`, 422 `FILE_REFUSED` (`reason`: `EMPTY`, `TYPE`, `UNREADABLE`, `TOO_MANY_PIXELS`), 409 `FILE_LIMIT_REACHED`, 429 `RATE_LIMITED`, 503 `FILE_STORAGE_UNAVAILABLE` |
| E12 | DELETE `/expense-files/{fileId}` | `EXPENSES_MANAGE` | | 204 (own unattached file; anything else 404) | 404 |
| E13 | GET `/expenses/{id}/files/{fileId}` | `EXPENSES_VIEW` | | the bytes; `Content-Type` `image/jpeg`, `image/png` or `application/pdf` from the row; `Content-Disposition: attachment; filename="expense-2026-12-23-1.pdf"`; `no-store`; `nosniff`; `Content-Security-Policy: default-src 'none'; sandbox` | 404, 503 `FILE_STORAGE_UNAVAILABLE` |

`ExpenseForm`: `expenseDate`, `category`, `vendor`, `amount`, `description?`, `billNumber?`, `paymentMode?`, `paymentReference?`, `fileIds` (0 to 5, the wanted files of the expense).
`ExpenseListItem`: `id, expenseDate, category, vendor, description, amount, status, fileCount`.
`ExpenseDetails`: the form fields, `status, version, files[{id, kind, sizeBytes, width, height, position}]`, history (`enteredBy/At`, `changedBy/At`, `sentBy/At`, `approvedBy/At`, `rejectedBy/At`, `rejectReason`, `cancelledBy/At`, `cancelReason`; names, never ids of persons), `counted`, `allowed{change, cancel, decide}`, `waitingFor` (`OTHERS` when the caller is the Sender of a waiting expense), `senderName`.
Validation (server, all errors at once, AC-1.4 to AC-1.6): lengths after `strip()`; `@SafeText` on every text (`startsWithLetterOrDigit` on `vendor`); amount through `PlainBigDecimalDeserializer`, scale at most 2, 0.01 to 99999999.99; date from today − 365 to today (IST); empty optional texts become null. Field names of the errors are the form names.

## 4. Data model
Migrations: **`V21__file_storage.sql`** (slice A) and **`V22__expenses.sql`** (slice B). The files are in `design-sql/`, checked on PostgreSQL 16.16 (0.3): **copy unchanged**. Before T-A1 run `git fetch origin` and look at `origin/housing_society_1`: if another feature took V21, renumber both and say so in the dev notes.

### 4.1 `stored_file` (V21, society table)
Standard block, then: `purpose`, `kind` (JPEG, PNG, PDF), `size_bytes` and `sha256` **of the stored bytes**, `width`, `height` (pictures), `status` (`PENDING` → `ATTACHED` → `REMOVED` → `PURGED`), `uploaded_by_member_id`, `stored_at` (the storage confirmed the object), `owner_type`, `owner_id`, `position`, `attached_at`, `removed_at`, `remove_reason` (`DETACHED`, `EXPIRED`, `DISCARDED`, `UPLOAD_FAILED`), `purged_at`, `purge_attempts`. **No column for a file name.** CHECK per status shape; unique `(society_id, owner_type, owner_id, position)` while `ATTACHED`; RLS, policy, grants `SELECT, INSERT, UPDATE` (no DELETE). Narrow function `hsp_rls.societies_with_file_work(timestamptz)` (ADR-012 X-10).
`RlsInventoryIT`: `Map.entry("stored_file", new Line("S", true, Set.of("society_isolation"), "SIU"))`.

### 4.2 `expense` (V22, society table)
Fields of requirement 5.1, `status`, `entered_by/at`, `changed_by/at`, `sender_member_id`, `sent_at`, `submission_no`, `approved_by/at`, `rejected_by/at` + `reject_reason` (the newest rejection, kept when sent again), `cancelled_by/at` + `cancel_reason`, `request_key`, `request_hash`. No file column, no stored total. CHECKs: category list, amount range, lengths, status shapes, **`ck_expense_not_self_approved`** and **`ck_expense_not_self_rejected`** (BR-4 in the database), no soft delete. Indexes: unique `(society_id, request_key)`, `(society_id, expense_date DESC, id)`, waiting ones by Sender.
### 4.3 `expense_settings` (V22, society table)
`approval_required boolean`, one row per society (unique index), made at the first change.
`RlsInventoryIT`: two lines `"expense"`, `"expense_settings"`, both `"S", true, society_isolation, "SIU"`.

## 5. Backend
### 5.1 `com.hsp.common.storage` (slice A)
Public: `FileStorageService`, `FilePolicy`, `FileKind`, `OwnerRef`, `StoredFileInfo`, `AttachResult`, `FileContent`, `FileRefusal` (exception → `FILE_REFUSED`). Package `internal`: `StoredFile` (entity), `StoredFileRepository`, `StoredFileStore` (the narrow function, direct SQL), `ObjectStore` (port: `put`, `get`, `delete`, `exists`), `S3ObjectStore`, `FileSniffer`, `ImageCleaner`, `PdfCheck`, `FilePurgeJob`, `StorageProperties`, `StorageConfig`, `StorageStartupCheck`.

**5.1.1 Upload** (`upload`, `Propagation.NEVER`; no database transaction is open while a picture is decoded or the storage is called):
1. Size: empty → `EMPTY`; over `policy.maxBytes` → `FILE_TOO_LARGE`. A quick count of the caller's unattached files (limit 20 → `FILE_LIMIT_REACHED`) and of his uploads of the last hour (limit 60 → `RATE_LIMITED` with `retryAfterSeconds`) before any heavy work.
2. Kind by content (`FileSniffer`, 5.1.2); not in the policy → `TYPE`. The name and the type the browser sent are never read.
3. Picture → `ImageCleaner` (5.1.3). PDF → kept as it came. The bytes that were sent are dropped here; only the result goes on.
4. Transaction 1: `AdvisoryLock.lock("file-upload:<society>:<member>")`, the two counts again, insert the row `PENDING` with size, hash, width, height.
5. `ObjectStore.put(key, bytes, contentType)`. Failure → the row becomes `REMOVED / UPLOAD_FAILED` (the job deletes whatever arrived) → 503.
6. Transaction 2: `stored_at`. Answer 201. A row without `stored_at` can never be attached or read.

**5.1.2 Kind by content.** JPEG = `FF D8 FF`; PNG = the 8 signature bytes; PDF = `%PDF-1.` / `%PDF-2.` at byte 0 and `%%EOF` in the last 1,024 bytes. Nothing else exists: HTML, SVG, GIF, HEIC, ZIP and programs have no signature here and are `TYPE`.

**5.1.3 Picture cleaning** (the algorithm of the spike, 0.3):
- The reader is taken **by the kind we recognised** (`getImageReadersByFormatName("jpeg" | "png")`), never by `ImageIO.getImageReaders(stream)` or `ImageIO.read` (they would accept GIF, BMP, TIFF). `ImageIO.setUseCache(false)`.
- `reader.getWidth(0) × getHeight(0)` from the header; over `policy.maxPixels`, a side over 20,000 or under 1 → `TOO_MANY_PIXELS`. More than one picture in the file is ignored (index 0 only).
- Decode with `setSourceSubsampling(step, step, 0, 0)`, `step = max(1, longerSide / (2 × maxSide))`: at most about 4,000 × 4,000 pixels are ever in memory. Any exception or `OutOfMemoryError` of the decode → `UNREADABLE`.
- JPEG orientation: `ExifOrientation.of(bytes)` reads only tag `0x0112` of the first Exif segment with bounded loops; anything odd = 1. Draw with the transform into a new `TYPE_INT_RGB` picture on white (PNG with alpha: `TYPE_INT_ARGB`), longer side at most `maxSide`, bilinear.
- Write with a null metadata tree: JPEG quality 0.85, PNG as PNG. A PNG whose result is over `policy.maxBytes` is written as JPEG on white instead (kind `JPEG`).
- A `Semaphore(hsp.storage.image.max-concurrent = 2)` around decode and write; no permit within 5 seconds → 503 `FILE_STORAGE_UNAVAILABLE`. Worst case outside the heap: 2 × 145 MB (README sizing note).
- Known limit: a CMYK JPEG is `UNREADABLE` (the JDK cannot read it).

**5.1.4 Attach** (`attach`, `Propagation.MANDATORY`): more ids than `policy.maxPerOwner` or a repeated id → validation error on `fileIds`. Lock the wanted rows and the owner's attached rows (`PESSIMISTIC_WRITE`, ordered by id). A wanted id is accepted when it is already attached to **this** owner, or is `PENDING`, stored, of this purpose, **uploaded by this caller** and younger than the pending time; anything else (other society, other uploader, other owner, removed, expired, unknown) → 404 `FILE_NOT_FOUND`, one text for all. Attached rows that are not wanted → `REMOVED / DETACHED` now. Kept files keep their position; new files take the lowest free positions (no swap, so the unique index never trips).

**5.1.5 Read** (`read`): the row must be `ATTACHED` to exactly this owner (else 404). The key is built from the row (`<prefix>/<society_id>/<purpose>/<id>`). The bytes are checked against `size_bytes` and `sha256`; a missing object, a different hash or a storage error → 503 `FILE_STORAGE_UNAVAILABLE` and one ERROR line with the file id only. So an object of another society or a changed object is never sent, whatever is in the bucket.

**5.1.6 Real deletion** (`FilePurgeJob`): cron `hsp.storage.purge-cron` (default every hour at :20) and 3 minutes after start. `StoredFileStore.societiesWithWork(now − pendingTtl)` → per society `SocietyContext.runAs` → up to 200 rows, each in its own transaction with the row locked and its status read again: `PENDING` older than `hsp.storage.pending-ttl` (12 h) → `REMOVED / EXPIRED`; `REMOVED` → `ObjectStore.delete`, then `exists` must be false → `PURGED`; otherwise `purge_attempts + 1` and the next run tries again. One ERROR line per run with the number of `REMOVED` rows older than 23 hours. One failing society never stops the next. Times: a removed file is unreadable at once and gone within about one hour; an abandoned upload is gone within about 13 hours.

**5.1.7 Settings and start.**
`hsp.storage.endpoint` (`S3_ENDPOINT`), `.region` (`S3_REGION`), `.bucket` (`S3_BUCKET`), `.access-key` (`S3_ACCESS_KEY`), `.secret-key` (`S3_SECRET_KEY`), `.path-style` (true), `.key-prefix` (`files`), `.create-bucket` (false), `.pending-ttl`, `.purge-cron`, `.image.max-concurrent`. Only `application-local.yml` and `application-test.yml` have values (`http://localhost:${S3_API_PORT:9000}`, bucket `hsp-local`, the keys of `.env.example`, `create-bucket: true`).
Client: `UrlConnectionHttpClient`, connect 2 s, socket 5 s, attempt 5 s, call 10 s, 2 attempts, `RequestChecksumCalculation.WHEN_REQUIRED` and `ResponseChecksumValidation.WHEN_REQUIRED` (our own hash is the check), static credentials only (the SDK's default chain is not used, so no key is picked up from the machine by accident).
`StartupSettingsGuard` (strict profiles, messages name the variable, never a value): all five required; endpoint starts with `https://`; access key and secret are not `hsp_local_access` / `hsp_local_secret_only` and contain neither `local_only` nor `local-only-`; secret at least 16 characters; bucket matches `^[a-z0-9][a-z0-9.-]{2,62}$`; `create-bucket` not true; `pending-ttl` between 1 h and 22 h; `image.max-concurrent` 1 to 8; the two multipart limits at least 5 MB.
`StorageStartupCheck` (after the context is ready): local, test, dev → creates the bucket when `create-bucket`, a storage that does not answer is a WARN. Strict → `headBucket` must work, an unsigned list request must not be 2xx, versioning must not be `Enabled` or `Suspended` (old versions would outlive a delete): any of these **stops the start**. A storage that cannot be reached at all is an ERROR line and the server starts (bills and payments must not go down with the storage); uploads and reads answer 503 until it is back.

### 5.2 `com.hsp.expense`
`controller` (`ExpenseController` E1 to E7, `ExpenseSummaryController` E8, `ExpenseSettingsController` E9, E10, `ExpenseFileController` E11 to E13), `dto`, `entity` (`Expense`, `ExpenseSettings`, `ExpenseStatus` with `COUNTED = {RECORDED, APPROVED}`, `ExpenseCategory`, `ExpensePaymentMode`), `repository`, `service`:
| Class | Does |
|---|---|
| `ExpenseLock` | `AdvisoryLock.lock("expense:" + society)`; first call of every expense write and of the setting change |
| `ExpenseRules` | `clean(form)` and `validate(command, today)`: pure, all field errors at once |
| `ExpenseStatusPolicy` | pure: `afterSave(current, approvalOn, callerIsSender)`, `mayChange`, `mayDecide`, `mayCancel` (table 5.3) |
| `ExpenseCommandService` | `create`, `change`, `cancel`, `approve`, `reject` |
| `ExpenseQueryService` | list (Specification, one count query for the page's files, one sum query for `countedTotal`, one count for `waitingForMe`), details |
| `ExpenseFigures` | C-2; JPQL `sum` / `count` grouped by category and by `year(e.expenseDate), month(e.expenseDate)`; sums are `BigDecimal`, months without rows filled with `0.00` in Java |
| `ExpenseSettingsService` | read; change under `SocietyService.lock` then `ExpenseLock` |
| `ExpenseFiles` | `FilePolicy BILLS`, owner type `EXPENSE`, the download name `expense-<date>-<position>.<jpg|png|pdf>` |
| `ExpenseAudit` | the six audit rows (7.3) |
| `ExpenseNotificationTypes`, `ExpenseNotifications`, `ExpenseNotificationAudience`, `ExpenseSourceAccess` | 8.1 |

### 5.3 Writes (every one: one transaction, in this order)
`ExpenseLock` → `CallerCheck.requireStillAllowed(caller, permission)` → load (404) → status rule → Sender rule → `requireVersion` → validation → `files.attach` → save and flush → audit → notification. Nothing is read before the lock.

| Current status | Save by | Approval Off | Approval On |
|---|---|---|---|
| (new) | anyone with `EXPENSES_MANAGE` | `RECORDED` | `WAITING_APPROVAL`, Sender = caller, `submission_no + 1`, notify |
| `RECORDED` | anyone | `RECORDED` | `WAITING_APPROVAL`, Sender = caller, `+ 1`, notify **(AC-4.2)** |
| `WAITING_APPROVAL` | its Sender only (`EXPENSE_SENDER_ONLY`) | `RECORDED` | stays `WAITING_APPROVAL`, no `+ 1`, no notification |
| `REJECTED` | its Sender only | `RECORDED` | `WAITING_APPROVAL`, `+ 1`, notify; the rejection columns stay |
| `APPROVED` | nobody (`EXPENSE_APPROVED_LOCKED`) | | |
| `CANCELLED` | nobody (`EXPENSE_CANCELLED`) | | |

- The setting is read **inside the lock**, and its change takes the same lock, so no save runs on an old value.
- **Create:** `RequestKeys.parse` → lock → caller → `findByRequestKey`: same hash → the stored expense, 200, nothing else happens (no second notification); other hash → `EXPENSE_ALREADY_SAVED`. Hash = `RequestKeys.sha256` of the cleaned fields, the file ids in order and the caller's member id.
- **Change:** a stored date older than today − 365 → `EXPENSE_TOO_OLD` (AC-4.9). The audit row gets the names of the changed fields, old and new value for amount, date, category and status, files added and removed as counts.
- **Cancel:** any status except `CANCELLED`; reason 5 to 200 after `strip()`; files stay.
- **Approve / reject:** not `WAITING_APPROVAL` → `EXPENSE_NOT_WAITING` with the status (the second of two approvers reads "already approved"); caller is the Sender → `EXPENSE_OWN_APPROVAL`; then `requireVersion` (he decides what he saw, AC-6.4). The Sender check compares member ids, so roles do not matter.
- **Setting:** `SocietyService.lock` → `ExpenseLock` → caller (`EXPENSE_SETTINGS_MANAGE`) → version → turning On needs `membersWithRoles(SOCIETY_ADMIN, TREASURER).size() >= 2` → audit old and new. No expense row is touched (AC-5.4, AC-5.5).

### 5.4 `RequestBodyLimitFilter`
Before the security chain reads a body: a feature declares `@Bean RequestBodyLimit("/api/v1/expenses/**", 16 KB)` (also `/expense-settings`). A `Content-Length` over the limit → 413 `FILE_TOO_LARGE` at once; without a length the stream is counted and cut at the limit. Multipart paths keep Spring's limits (5 MB / 6 MB; one file per request fits).

## 6. Front-end
### 6.1 Shared
`api/expenses.ts` + `api/hooks/expenses.ts` (`useExpenses`, `useExpense`, `useExpenseSummary`, `useExpenseSettings`, `useSaveExpense`, `useCancelExpense`, `useDecideExpense`, `useSaveExpenseSettings`, `useUploadExpenseFile`, `useDiscardExpenseFile`, `useExpenseFile`); every write invalidates list, details, summary and the inbox. `api/files.ts`: `multipart` exported, `uploadFile(client, path, blob)`. `format/files.ts`: `blobToDataUrl(blob, kind)` (only `JPEG` → `image/jpeg`, `PNG` → `image/png`, from the **kind of the JSON**, never from the blob), `fileProblemText`. `validation/expenses.ts`: `checkExpense`, `expenseBody`, `reasonSchema` (5 to 200 after trim), `EXPENSE_CATEGORIES`, `EXPENSE_STATUSES`, `PAYMENT_MODES`, `fileChoiceProblem` (count, size, type by first bytes). Menu: `{ labelKey: 'menu.expenses', path: '/expenses', permission: 'EXPENSES_VIEW' }`. `notificationTarget`: `EXPENSE` → `/expenses/<id>`. i18n en, hi, mr in the same commit.

### 6.2 Web
| Screen | Route | Built from |
|---|---|---|
| S-45 `ExpensesListScreen` | `/expenses` | `ListPage`, month select (`monthRange`, "All months"), category, status, search; line "n expenses · counted total"; banner "n expenses wait for your approval" → status filter, all months; initial filters from the query string (AC-7.4) |
| S-46 `ExpenseFormScreen` | `/expenses/new`, `/expenses/[id]/edit` | form pieces, `FileUpload` (several), one `newRequestKey()` per opened form, the approval line from E9 |
| S-47 `ExpenseScreen` | `/expenses/[id]` | `DetailsList`, `AuthImage`, download buttons (`saveDownload`), `CancelBillsDialog` for cancel and reject, `ConfirmDialog` for approve; buttons from `allowed` |
| S-48 `ExpenseSummaryScreen` | `/expenses/summary` | table, rows link to S-45 with month, category and the counted statuses |
| S-49 `ExpenseSettingsScreen` | `/expenses/settings` | switch (read-only without `EXPENSE_SETTINGS_MANAGE`) |
- **Choosing a file:** `fileChoiceProblem` → `shrinkImage` (`createImageBitmap(file, { imageOrientation: 'from-image' })`, canvas, longer side 2,000, same type, quality 0.85; a failure sends the file as it is) → E11 at once → the item shows a small picture (from the canvas, a `data:` address) or a PDF mark, a spinner, or the server's reason. "Remove" calls E12 for a file that was never saved. Save is disabled while an upload runs. After a failed save the form keeps values and items (AC-1.8).
- **Showing a picture:** `AuthImage` fetches E13 through the shared client and sets `<img src="data:…">`. No `blob:` address, no storage host, **no change of `web/src/lib/csp.ts`**. A 503 shows "This file cannot be shown right now". A PDF has only "Download".

### 6.3 Mobile
`ExpensesListScreen` (`ListScreen`, filters month / status, search), `ExpenseScreen` (details, `AuthImage` with a full-screen view that toggles fit and 2.5×, "Download" through the share sheet, Approve and Reject with `confirmAction` and a reason form). No entering, changing, cancelling, summary or setting (Q15).
`saveOrShareFile(file, { mimeType, uti })`: writes into `Paths.cache/shared-files`, deletes the file in a `finally` after sharing, and the folder is emptied at logout, logout-all and app start. Receipts and bill PDFs use the same function, so **B-041 is closed by this task** (the Manager confirms; the phone check stays with DC-9 / DC-12).

## 7. Security design
### 7.1 Permissions
| Permission | Society Admin | Treasurer | others |
|---|---|---|---|
| `EXPENSES_VIEW`, `EXPENSES_MANAGE`, `EXPENSES_APPROVE` | yes | yes | no |
| `EXPENSE_SETTINGS_MANAGE` | yes | no | no |

### 7.2 Endpoints and data
| Endpoint / data | Who | Scoping rule |
|---|---|---|
| E1, E2, E8, E9, E13 | `EXPENSES_VIEW` | tenant filter + RLS; another society's id = 404 |
| E3, E4, E5, E11, E12 | `EXPENSES_MANAGE` | as above; E4 Sender rule; E12 own unattached file only |
| E6, E7 | `EXPENSES_APPROVE` | never the Sender (service + CHECK) |
| E10 | `EXPENSE_SETTINGS_MANAGE` | |
| A file | whoever may see its expense, asked on every request (session, status and roles are read from the database per request, so AC-2.9 holds from the next request) | row by id inside the society, then owner match, then key from the row, then hash |
| The bucket | the server's keys only | private, no public policy, unsigned request refused (checked at start in strict profiles) |
| Object key | `<prefix>/<society>/<purpose>/<file id>` | ids only; never a name, never from input |

### 7.3 Logs and audit
Audit rows (`AuditAction` + target `EXPENSE` or `EXPENSE_SETTINGS`): `EXPENSE_ENTERED` (category, amount, expenseDate, status, files), `EXPENSE_CHANGED` (fields; from/to of amount, date, category, status; filesAdded, filesRemoved), `EXPENSE_APPROVED`, `EXPENSE_REJECTED` (reason), `EXPENSE_CANCELLED` (reason), `EXPENSE_SETTINGS_CHANGED` (from, to). Never vendor, description, bill number, payment reference or a file name. Opening a file writes no row. Logs: ids and codes only; no vendor, amount, text, file content. `Expense.toString` and the DTOs print no text field.

### 7.4 Refinements checked against this section (C-6)
| Refinement | Risk looked at | Answer |
|---|---|---|
| Upload before save | storage filled by one person; a file id used by somebody else | 20 unattached, 60 an hour, 12 h life; uploader + society + purpose + single owner at attach |
| Server shrinks pictures | huge picture, slow decode | header check first, subsampling, two at a time, 5 s wait |
| `data:` pictures | script in a picture address | the type is one of two constants; the server sends only re-encoded JPEG or PNG; SVG can never be stored |
| PDF not parsed | harmful PDF | only downloaded, `attachment`, `nosniff`, `sandbox`; opened outside HSP by an Admin or Treasurer of the same society. A scan is out of scope (Q12) |
| Server starts when the storage cannot be reached | wrong settings unnoticed | wrong settings (403, 404, public, versioned) still stop the start |
| Same error for every bad file id | probing for ids of other societies | one 404 text |
| `EXPENSE_SENDER_ONLY` carries the Sender's name | name shown to a person without access | only callers with `EXPENSES_MANAGE` reach it |
| Narrow function over all societies | job reads other societies | returns ids only; refuses a time under one hour; one caller |

## 8. Jobs, notifications, integrations
### 8.1 Notifications (recipe F-010 2.3; nothing in `com.hsp.notification` changes)
| Type | When | Key | Recipients | Values |
|---|---|---|---|---|
| `EXPENSE_APPROVAL_NEEDED` | every row of 5.3 marked "notify" | `expense:<id>:sent:<submission_no>` | `societyRoles(SOCIETY_ADMIN, TREASURER)`; audience drops the Sender, and everybody when the expense is no longer waiting | `vendor` (text), `amount` (money), `category` (label) |
| `EXPENSE_DECIDED` | approve, reject | `expense:<id>:decided:<submission_no>` | `persons(sender)`; audience keeps him only while he is Active with `EXPENSES_VIEW` | `headline` (label approved / rejected), `vendor`, `amount`, `hint` (label "Open it to see the reason." or `Value.omit()`) |
Category `COMMITTEE_ALERTS`, channels inbox, push, e-mail, Source `EXPENSE` + id. Templates and labels in `notifications*.properties` (en, hi, mr), keys in the style of `BILL_RUN_FAILED`; labels `notificationType.*` in the shared locales. `ExpenseSourceAccess`: available while the member is Active and his roles give `EXPENSES_VIEW`. No reason, no file, no link in any text.
### 8.2 Job
`FilePurgeJob` (5.1.6). ADR-007 lists: `DIRECT_SQL_ALLOWED` + `StoredFileStore`; `SOCIETY_CONTEXT_ALLOWED` + `FilePurgeJob: runAs`; narrow path `StoredFileStore.societiesWithWork` ← `FilePurgeJob`; `SqlNameRules.ONLY_IN` + `societies_with_file_work` in `StoredFileStore.java`.
### 8.3 Settings for the operator
README section "File storage": the variables of 5.1.7, a private bucket without versioning made by the operator, encryption at rest switched on at the storage (first deployment, B-004), memory sizing, the two log lines to watch (overdue deletions, storage not reachable). `.env.example`: `S3_ENDPOINT`, `S3_REGION`, `S3_BUCKET` as comments for servers.

## 9. Instructions for the developer
### 9.1 Tasks (each one commit, in this order; a slice is one run)
| Task | Description | Satisfies | Proved by | Est. (days) |
|---|---|---|---|---|
| **Slice A: file storage** | | | | **4.75** |
| T-A0 | Move `RequestKeys` and `FinancialYear`; `FileResponses` headers; `RequestBodyLimitFilter` | AC-9.7, AC-2.6 | `RequestBodyLimitFilterTest`, `FileResponsesTest`, existing billing tests unchanged | 0.5 |
| T-A1 | V21, `StoredFile`, repository, `StoredFileStore`, guard-rail lists, inventory line | AC-9.1 | `RlsInventoryIT`, `StoredFileSchemaIT` (no name column, shapes, narrow function) | 0.5 |
| T-A2 | SDK dependency, `StorageProperties`, `ObjectStore`, `S3ObjectStore`, guard, start check, yml, `.env.example`, `TestImages.S3`, `TestStorage`, CI `e2e` starts `s3` | AC-9.8, AC-2.8 | `S3ObjectStoreIT`, `StartupSettingsGuardTest` (storage cases), `StorageStartupCheckIT`, `TestImagesTest` | 1.0 |
| T-A3 | `FilePolicy`, `FileSniffer`, `PdfCheck`, `ExifOrientation`, `ImageCleaner`, `TestPhotos` | AC-2.2, AC-2.4 | `FileSnifferTest`, `ImageCleanerTest`, `ExifOrientationTest` | 1.0 |
| T-A4 | `FileStorageService` (upload, discard, attach, filesOf, countsOf, read), limits | AC-2.5, AC-2.10 (unreadable at once), AC-2.12, AC-2.13, AC-9.3 | `FileStorageServiceIT`, `FileStorageIsolationIT`, `FileStorageFaultIT`, `FileAttachConcurrencyIT` | 1.25 |
| T-A5 | `FilePurgeJob` | AC-2.10 | `FilePurgeJobIT` | 0.25 |
| T-A6 | ArchUnit rules (9.3), registry, README | C-1 | `GuardRailRulesTest`, bad examples | 0.25 |
| **Slice B: expenses** | | | | **6.75** |
| T-B1 | V22, entities, enums, permissions, audit actions, error codes and texts (3 languages), inventory lines, `ExpenseLock` | AC-9.1, AC-9.9 | `RlsInventoryIT`, `I18nTranslationsTest` | 0.5 |
| T-B2 | `ExpenseRules`, `ExpenseStatusPolicy` | AC-1.4 to AC-1.6, BR-4, BR-5 | `ExpenseRulesTest`, `ExpenseStatusPolicyTest` (every cell of 5.3) | 0.5 |
| T-B3 | Create, change, cancel (E3 to E5), file endpoints (E11 to E13), audit | US-1, US-2, US-4 | `ExpenseCreateIT`, `ExpenseChangeIT`, `ExpenseCancelIT`, `ExpenseFilesIT`, `ExpenseConcurrencyIT` | 1.5 |
| T-B4 | List, details, `ExpenseFigures`, summary (E1, E2, E8) | US-3, US-7 | `ExpenseListIT`, `ExpenseSummaryIT`, `ExpenseTimingIT` | 1.0 |
| T-B5 | Matrix, isolation, audit and log content | US-9 | `ExpensePermissionMatrixIT`, `ExpenseIsolationIT`, `ExpenseAuditIT`, `ExpenseLogIT` | 0.5 |
| T-B6 | Shared: API, hooks, validation, format, menu, texts, `pnpm api:sync` | AC-3.6, AC-9.9 | Vitest `expenses.test.ts`, `files.test.ts`, `menu.test.ts`, `translations.test.ts` | 0.75 |
| T-B7 | Web S-45 to S-48, `FileUpload`, `AuthImage`, `shrinkImage` | US-1 to US-4, US-7 (web) | Vitest per screen, `csp.test.ts` unchanged | 1.5 |
| T-B8 | Mobile S-45, S-47 (read), `AuthImage`, `saveOrShareFile` | US-3, AC-2.6, B-041 | Jest `ExpensesListScreen.test`, `ExpenseScreen.test`, `saveOrShareFile.test` | 0.5 |
| **Slice C: approval** | | | | **2.75** |
| T-C1 | Settings E9, E10, web S-49 | US-5 | `ExpenseSettingsIT`, Vitest | 0.5 |
| T-C2 | Approve, reject (E6, E7), `waitingForMe`, `allowed` | US-6 | `ExpenseApprovalIT`, `ExpenseApprovalConcurrencyIT` (ten rounds each) | 1.0 |
| T-C3 | Notification types, audience, source access, Templates, target | US-8 | `ExpenseNotificationsIT` | 0.75 |
| T-C4 | Web and mobile: Approve, Reject, banner, "Waiting for another Admin or Treasurer" | AC-6.1 to AC-6.3, AC-6.8 | Vitest, Jest | 0.5 |
| **T-END** | Playwright `expenses.spec.ts` (enter with a turned GPS photo and a PDF, shrink of a 4000 × 3000 picture, list, summary, change, cancel, approval by a second person, inbox "Open"; screenshots 1280 and 390 in en, hi, mr; CSP watcher silent), registry, dev notes with the AC table | all | the spec, CI green | 1.0 |
Total about 15 days. Slice A can be reviewed alone. Cut option if time runs out: T-C4 phone part.

### 9.2 New dependency (backend `pom.xml`)
`software.amazon.awssdk:s3` and `software.amazon.awssdk:url-connection-client`, both **2.61.6** (property `awssdk.version`), with exclusions of `netty-nio-client`, `apache-client` and `apache5-client` on `s3`. Apache-2.0, no known advisory on 2026-12-23; the CI osv-scanner checks every build. No picture library, no new front-end package.

### 9.3 Build rules to add (`GuardRails`, each with a bad example)
`S3_SDK_ONLY_IN_STORAGE` (`software.amazon.awssdk..` only in `com.hsp.common.storage.internal`); `IMAGEIO_ONLY_IN_STORAGE` (`javax.imageio..`, `java.awt..` only there); `STORAGE_INTERNALS_STAY_INSIDE` (nobody outside `com.hsp.common.storage..` uses its `internal` package); `EXPENSE_DOES_NOT_USE_BILLING`.

### 9.4 Traps
1. **Status after a change (AC-4.2):** only `ExpenseStatusPolicy.afterSave` sets a status after a save; the setting is read after `ExpenseLock`. A test for every cell of 5.3.
2. **BR-4:** compare member ids; the CHECK names are mapped in `ConstraintErrors` to `EXPENSE_OWN_APPROVAL` so a slip becomes a 409, not a 500.
3. **GIF:** never `ImageIO.read` or `getImageReaders(stream)`.
4. **No transaction around decode or storage calls** (upload). `attach` is database only.
5. **B-051:** no `@NotNull` or `@Valid` on `fileIds` elements. Keep `@Size(max = 5)`.
6. **Positions:** never swap two attached files (unique index).
7. **Sums:** `sum()` returns `BigDecimal`; never put a total into a `numeric(12,2)` column or a `double`.
8. **Audit:** no vendor and no payment reference; the reason texts are allowed (BR-13).
9. **CSP:** `web/src/lib/csp.ts` must not change. `URL.createObjectURL` only in `saveDownload`.
10. **Checksums:** keep `WHEN_REQUIRED`; do not rely on the ETag.
11. **Tests never use the bucket or the server of `compose.yaml` on port 9000**; `TestStorage` has its own container. The local e2e backend uses `S3_BUCKET=hsp-e2e`.
12. **`FileResponses` change** adds headers to receipts and bill PDFs: run the F-005 document tests.
13. A PUT sent twice answers the second time with `CONCURRENT_MODIFICATION`; only the create is "same key, same answer". The web disables Save while saving.
14. V21 / V22 numbers: check `origin/housing_society_1` first.
15. `java.desktop` is needed at run time; the deployment image must be a full JRE (README).

## 10. Instructions for the tester
### 10.1 What must be covered
- **Unit:** `ImageCleanerTest` (stored JPEG has only `APP0/DQT/SOF/DHT/SOS`, stored PNG only `IHDR/IDAT/IEND`; marker texts of GPS, camera, comment absent; red-corner upright test for orientations 1 to 8, with 5 and 7 built by explicit pixel maps; 50 MP accepted, 50,000,001 refused by the header; truncated file; GIF, HTML, SVG, HEIC, ZIP, EXE named `.jpg`; PNG that grows becomes JPEG), `ExpenseStatusPolicyTest`, `ExpenseRulesTest` (boundaries of AC-1.4 to AC-1.6, 00:30 IST on 01-Jan-2027).
- **Integration (real PostgreSQL and real S3 server):** every endpoint; `FileStorageIsolationIT` (file id of society A in a save of B, of another uploader, for a second expense, after expiry: all 404 and nothing saved; `hsp_app` bound to A sees no row of B); `FileStorageFaultIT` (put fails → nothing attached, 503; object deleted behind our back → 503 on read, details still load; object replaced by other bytes → 503; closed port → answer within 12 s); `FilePurgeJobIT` (removed file: unreadable at once, object gone and row `PURGED` after the job, `listObjectVersions` empty; abandoned upload after 12 h; storage down → stays `REMOVED`, gone at the next run); `ExpenseApprovalConcurrencyIT` (two approvers; approve against change; approve against cancel; Sender with both roles; ten rounds each, exactly one winner).
- **E2E (Playwright):** T-END flow; the downloaded photo has no EXIF and is upright; the CSP watcher reports nothing; no request goes to another host than web and API.
- **By hand:** the bill text is readable in the stored 2,000-pixel picture (screenshot); `docker compose up s3` and one upload through the local app; the bucket listing shows keys of ids only.
- **Not passed until run:** DC-12 (B-007).
### 10.2 Edge cases
E-1 to E-20 of the requirements; plus: save with 6 ids and with 40,000 nulls (under 1 s); a 17 KB JSON body; 21st unattached upload; 61st upload in an hour; three uploads at once of 50 MP progressive JPEGs (third waits or gets 503, the server stays up).

## 11. Risks & decisions
| Risk / decision | Handling |
|---|---|
| ADR-017 file storage (new); ADR-007 and ADR-012 amended; `ARCHITECTURE.md` row "Files" and module table updated | written with this design |
| First use of the SDK inside the application, and of SeaweedFS under Testcontainers and CI | T-A2 is early and small; if the image fails in CI, `S3_IMAGE` can be swapped (ADR-004), the code does not change |
| Memory of progressive JPEGs | two at a time; sizing note; `max-concurrent` setting |
| "Within 24 hours" cannot hold while the storage is down for about a day | file is unreadable at once; ERROR line; next run deletes |
| Files in memory, 10 MB hard limit | enough for bills, notices, complaint photos; F-017 may need streaming: amendment then |
| No virus scan, PDF not inspected (Q12) | download only, safe headers; backlog idea for the Manager when residents can upload (F-009) |
| Encryption at rest, backup of the bucket | operator settings at the first deployment (B-004) |

### 11.1 Deviations from the requirements (for the product owner and the Manager)
1. An unattached upload lives **12 hours**, not 24, so that it is really gone within 24 (AC-2.10, AC-2.13).
2. The **server** also brings pictures to 2,000 pixels and may store a PNG as JPEG when it would be over 5 MB.
3. No short-time links at all (AC-2.8 allowed them).
4. A repeated **change** request is answered "changed by someone else"; only entering is "once" (AC-1.7).
5. The expense shows the **newest** rejection; earlier ones are in the audit log (AC-4.3).
6. Extra, small: "remove" of a never-saved upload deletes it at once; 60 uploads per person and hour.
7. `saveOrShareFile` is changed for all phone downloads, which closes **B-041**.
8. In staging and production a storage that cannot be reached does not stop the start; wrong storage settings do (AC-9.8).
9. A CMYK JPEG is refused as "cannot be read".

## 12. AC → task → endpoint / screen → test
| AC | Task | Endpoint / screen | Test |
|---|---|---|---|
| 1.1 | T-B7, T-C1 | S-46, E9 | `ExpenseFormScreen.test` |
| 1.2 | T-B3 | E3 | `ExpenseCreateIT.recordedWhenOff` |
| 1.3 | T-B3 | E3 | `ExpenseCreateIT.waitingWhenOn` |
| 1.4 | T-B2, T-B6 | E3, S-46 | `ExpenseRulesTest`, `expenses.test.ts` |
| 1.5 | T-B2 | E3 | `ExpenseRulesTest.amounts`, `ExpenseCreateIT.exponentRefused` |
| 1.6 | T-B2 | E3 | `ExpenseRulesTest.dates` |
| 1.7 | T-B3 | E3 | `ExpenseCreateIT.sameKey*`, `ExpenseConcurrencyIT.twoSaves` |
| 1.8 | T-B3, T-B7 | E3, S-46 | `ExpenseCreateIT.nothingSavedOnError`, `ExpenseFormScreen.test` |
| 1.9 | T-B7, T-C3 | S-45, S-47 | `ExpenseScreen.test`, `ExpenseNotificationsIT.plainText`, e2e |
| 2.1 | T-B7 | S-46, E11 | `FileUpload.test`, e2e |
| 2.2 | T-A3, T-A4 | E11 | `FileSnifferTest`, `ImageCleanerTest`, `ExpenseFilesIT.refusals` |
| 2.3 | T-B7 | S-46 | `shrinkImage.test`, e2e (stored width 2000) |
| 2.4 | T-A3 | E11, E13 | `ImageCleanerTest`, `ExpenseFilesIT.downloadHasNoMetadata`, e2e |
| 2.5 | T-A1, T-A4 | E11, E13 | `StoredFileSchemaIT.noNameColumn`, `ExpenseFilesIT.madeName`, `ExpenseLogIT` |
| 2.6 | T-A0, T-B3, T-B7 | E13, S-47 | `ExpenseFilesIT.headers`, `ExpenseScreen.test` |
| 2.7 | T-B5 | E13 | `ExpensePermissionMatrixIT`, `ExpenseIsolationIT` |
| 2.8 | T-A2, T-B3 | E13 | `S3ObjectStoreIT.unsignedRefused`, `ExpenseFilesIT.noLogin401`, `ExpenseLogIT` |
| 2.9 | T-B5 | E13 | `ExpenseFilesIT.afterDeactivation` |
| 2.10 | T-A4, T-A5 | E4, job | `FilePurgeJobIT`, `ExpenseChangeIT.removedFile` |
| 2.11 | T-B3 | E4, E13 | `ExpenseChangeIT.approvedLocked`, `ExpenseFilesIT.cancelledStillReadable` |
| 2.12 | T-A4, T-B7 | E11, E13, S-47 | `FileStorageFaultIT`, `ExpenseScreen.test` |
| 2.13 | T-A4 | E11 | `FileStorageServiceIT.pendingLimit` |
| 3.1 | T-B4, T-B7, T-B8 | E1, S-45 | `ExpenseListIT`, screen tests |
| 3.2 | T-B4 | E1 | `ExpenseListIT.filtersAndCountedTotal` |
| 3.3 | T-B4 | E1 | `ExpenseListIT.search` |
| 3.4 | T-B4, T-B7, T-B8 | E2, S-47 | `ExpenseListIT.details`, screen tests |
| 3.5 | T-B7, T-B8 | S-45 | screen tests |
| 3.6 | T-B6 | menu | `menu.test.ts` |
| 3.7 | T-B4 | E1, E8 | `ExpenseTimingIT` |
| 4.1 | T-B3 | E4 | `ExpenseChangeIT.recordedOff`, `ExpenseAuditIT` |
| 4.2 | T-B2, T-B3 | E4 | `ExpenseStatusPolicyTest`, `ExpenseChangeIT.recordedOnWaitsAgain` |
| 4.3 | T-B3 | E4 | `ExpenseChangeIT.senderOnly`, `.rejectedSentAgain` |
| 4.4 | T-B3 | E4, S-47 | `ExpenseChangeIT.approvedLocked` |
| 4.5 | T-B3 | E5 | `ExpenseCancelIT` |
| 4.6 | T-B3 | E4 to E7 | `ExpenseCancelIT.final` |
| 4.7 | T-B3, T-C2 | E4 to E7 | `ExpenseConcurrencyIT`, `ExpenseApprovalConcurrencyIT` |
| 4.8 | T-B4 | E4, E8 | `ExpenseSummaryIT.dateMoves` |
| 4.9 | T-B3 | E4, E5 | `ExpenseChangeIT.tooOld` |
| 5.1 | T-C1 | E9 | `ExpenseSettingsIT.offByDefault` |
| 5.2 | T-C1 | E10, S-49 | `ExpenseSettingsIT`, `ExpensePermissionMatrixIT` |
| 5.3 | T-C1 | E10 | `ExpenseSettingsIT.needsTwo` |
| 5.4 | T-C1 | E10 | `ExpenseSettingsIT.onKeepsRecorded` |
| 5.5 | T-C1, T-C2 | E10, E4, E6 | `ExpenseSettingsIT.offKeepsWaiting` |
| 6.1 | T-C2, T-C4 | E6, S-47 | `ExpenseApprovalIT.approve` |
| 6.2 | T-C2, T-C4 | E6, E7 | `ExpenseApprovalIT.ownRefused` (also both roles) |
| 6.3 | T-C2 | E7 | `ExpenseApprovalIT.reject` |
| 6.4 | T-C2 | E6, E7 | `ExpenseApprovalIT.staleVersion` |
| 6.5 | T-C2 | E6, E7 | `ExpenseApprovalConcurrencyIT.twoApprovers` |
| 6.6 | T-C2 | E6 | `ExpenseApprovalIT.deactivatedCaller` |
| 6.7 | T-C2 | E6, E7 | `ExpenseApprovalIT.notWaiting` |
| 6.8 | T-C2, T-C4 | E1, S-45 | `ExpenseListIT.waitingForMe`, screen tests |
| 6.9 | T-B3 | E4 | `ExpenseChangeIT.approvedLocked` |
| 7.1 | T-B4, T-B7 | E8, S-48 | `ExpenseSummaryIT.december` |
| 7.2 | T-B4 | E8 | `ExpenseSummaryIT.waitingApart` |
| 7.3 | T-B4 | E8 | `ExpenseSummaryIT.financialYear` |
| 7.4 | T-B7 | S-48 → S-45 | `ExpenseSummaryScreen.test`, e2e |
| 7.5 | T-B4 | E8 | `ExpenseSummaryIT.exactSum` |
| 7.6 | T-B4 | E8 | `ExpenseSummaryIT.monthAndYearEdges` |
| 7.7 | T-B7 | S-48 | `ExpenseSummaryScreen.test` |
| 7.8 | T-B4 | E8 | `ExpenseSummaryIT.alwaysCurrent` |
| 8.1 | T-C3 | | `ExpenseNotificationsIT.approvalNeeded`, `.noSecondOnChange` |
| 8.2 | T-C3 | | `ExpenseNotificationsIT.decided` |
| 8.3 | T-C3 | inbox | `ExpenseNotificationsIT.open` |
| 8.4 | T-C3 | | `ExpenseNotificationsIT.sameSaveOnce` |
| 8.5 | T-C3 | | `ExpenseNotificationsIT.noneWhenRecorded` |
| 8.6 | T-C3 | | catalogue start check, `I18nTranslationsTest` |
| 8.7 | T-C3 | | `ExpenseNotificationsIT.settingsAndLog` |
| 9.1 | T-A1, T-B1 | | `RlsInventoryIT` |
| 9.2 | T-B5 | all | `ExpenseIsolationIT` |
| 9.3 | T-A4 | E3, E4 | `FileStorageIsolationIT` |
| 9.4 | T-B5 | all | `ExpensePermissionMatrixIT` |
| 9.5 | T-B5 | | `ExpenseAuditIT` |
| 9.6 | T-B5 | | `ExpenseLogIT`, contract (`format: decimal`) |
| 9.7 | T-A0, T-B3 | E3, E4 | `RequestBodyLimitFilterTest`, `ExpenseCreateIT.manyFileIdsFast` |
| 9.8 | T-A2 | | `StartupSettingsGuardTest`, `StorageStartupCheckIT` |
| 9.9 | T-B1, T-B6, T-C3 | | translation tests |
| 9.10 | T-END | | full suite; dev notes list any changed test |
77 of 77 ACs mapped.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `developer` |
| **Feature** | F-007 Expense management, folder `docs/features/F-007-expense-management/` |
| **Branch** | `feature/F-007-expense-management` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: `02-design.md`, `design-sql/V21`, `V22` and ADR-017 done, status Design done, no blocking question |
| **Command** | `/next-step F-007` |
| **Waiting on you** | Nothing blocks. For review: Q1 to Q19 (requirements 10) and the nine deviations of design 11.1 |

**Copy-paste prompt:**
> Use the **developer** agent for **F-007 Expense management** (`docs/features/F-007-expense-management/`).
> 1. Read first: `CLAUDE.md` → `01-requirements.md` → `02-design.md` (all; sections 0, 5, 9 closely) → `design-sql/V21__file_storage.sql`, `V22__expenses.sql` → `docs/decisions/ADR-017-file-storage.md` → `docs/FEATURE_REGISTRY.md` → the latest note in `HANDOFF.md` (architect → developer, 2026-12-23).
> 2. Work on branch `feature/F-007-expense-management` (`git switch feature/F-007-expense-management`). Never commit to `housing_society_1`.
> 3. Check before starting: `02-design.md` exists and the plan status of F-007 is Design done; `git fetch origin` and V21 is still free on `origin/housing_society_1`. If any is false, stop and report BLOCKED.
> 4. Your task: build slice A (T-A0 to T-A6), then slice B, then slice C and T-END of design 9.1, one commit per task with its named tests green → deliver the code and `03-dev-notes.md`, committed and pushed on the feature branch.
> 5. Focus on: US-1 to US-9 (77 ACs, table in design 12). Reuse: `AdvisoryLock`, `CallerCheck`, `RequestKeys`, `AuditLog`, `SearchText`, `FileResponses`, `ListPage`, `FileUpload`, `NotificationService`, `RlsInventoryIT`, `AbstractPermissionMatrixIT`. Watch out: the fifteen traps of design 9.4, first AC-4.2 (status after a change), BR-4, GIF through ImageIO, no transaction around decode or storage calls, no `@NotNull` on list elements, `csp.ts` unchanged, tests never use the storage on port 9000.
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block.
