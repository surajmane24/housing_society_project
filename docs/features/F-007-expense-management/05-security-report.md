# F-007 Expense management: Security report
**Author:** security-tester · **Date:** 2026-12-24 · **Build/commit:** product code `2c2810d` (branch head `da1412c`, docs only) · **Round:** 1

## Verdict: PASS WITH RISKS
0 Critical, 0 High, **1 Medium (SEC-1)**, 1 Low (SEC-2). Nothing blocks the sign-off (ADR-008).

- Nobody reached an expense, a bill file, a decision or the setting of another society or of a person without the role; the file store is isolated by the row and the database (RLS), not by trust in the id.
- BR-4 ("nobody decides on what he sent") holds in **both** guards, service and database, proven apart.
- **SEC-1 (Medium):** a Society Admin or Treasurer can take the whole backend down with a few small image uploads. A 4:4:4 (three-component) ~50-megapixel progressive JPEG of a few hundred bytes needs about **330 MB of native memory per decode**; two at a time about **660 MB**, far above the ~300 MB the README/ADR document. On a 1 GB container with a 512 MB heap the process was **OOM-killed**. It needs a committee role today, so it does not block; it becomes **High the moment residents can upload** (F-009).

Scope is ADR-011: the code F-007 changes and the access rules it touches (uploads, download, approval, isolation, settings, the storage start-up, the new AWS SDK). "Ran" = shown by a request or a command I executed against my own throwaway stack; "Read" = code only.

## 1. Checklist
| # | Area | Result | Notes |
|---|---|---|---|
| 1 | Access control / IDOR | **Pass** (Ran) | Section 1.1. Cross-society 404, residents/committee 403, file owner-match 404, no DELETE for the app role |
| 2 | Authentication | N/A (not changed) | F-002. The new endpoints without a login give 401/403; sessions, status and roles are read per request (AC-2.9) |
| 3 | Injection | **Pass** (Ran/Read) | Section 1.3. No native SQL with input; the one cross-society read is a narrow `SECURITY DEFINER` function that takes only a timestamp and refuses < 1 h; no raw text in logs |
| 4 | Input validation / mass assignment | **Pass** (Ran) | DTOs, not entities; `status`, `sender`, `societyId`, `approved_by` are server-set; amount server-validated; 16 KB body limit |
| 5 | Sensitive data / PII / secrets | **Pass** (Ran) | No vendor/amount/phone/camera data in the logs (0 matches); audit holds category/amount/date/status/file-count only; image metadata re-encoded away; no secret in code |
| 6 | Payments | N/A | No payment or gateway in F-007 |
| 7 | File uploads | **Pass except SEC-1** (Ran) | Section 1.2. Content-sniff kind, re-encode strips metadata, PDF stored verbatim + download-only, size/count/pixel/rate limits, server-made names. **SEC-1**: decode memory/CPU not bounded by component count or scan count |
| 8 | Rate limiting / heavy requests | **Pass** (Ran) | 20 pending + 60/h per uploader; 16 KB body limit closes B-051 (40,000 null `fileIds` → 413 in 0.01 s); decode back-pressure 2-at-a-time + 503. See SEC-1 for the decode cost |
| 9 | Headers, CORS, mobile tokens | **Pass** (Ran/Read) | Download: `attachment`, `no-store`, `nosniff`, `CSP default-src 'none'; sandbox`, `CORP same-site`. Web CSP unchanged (`data:` pictures). Mobile keeps bytes in memory; shared copy deleted in `finally` + on logout (Read) |
| 10 | Dependencies | **Pass** (Ran) | AWS SDK 2.61.6 (all 20 modules) + `url-connection-client`: no OSV advisory. Netty/Apache HTTP clients excluded. Method validated with log4j-core 2.14.1 |
| 11 | Audit trail | **Pass** (Ran) | `EXPENSE_ENTERED/CHANGED/APPROVED/REJECTED/CANCELLED/SETTINGS_CHANGED` with actor + time; no PII |

### 1.1 Who reaches what (all Ran, over HTTP, on my own stack)
| Who | Result |
|---|---|
| Society B admin on A's expense: `GET`, file `GET`, `PUT`, cancel, approve, reject, file `DELETE` | **404** for every one (file: "not available any more"); nothing read or changed |
| Owner / Tenant / Committee member on an expense and its file | **403** on both (no `EXPENSES_VIEW`) |
| A file id used under a **different expense id of the same society** (owner mismatch) | **404** — the owner match, not just the society, is enforced |
| `DELETE` of a file already attached to an expense | **404** — only an own, unattached file can be discarded |
| Setup admin still `INVITED` (not activated) | **403** on upload/list/settings — a valid token with no active role is denied (not a bug; `CallerCheck`) |
| App DB role `hsp_app`: `DELETE FROM stored_file` / `DELETE FROM expense` | **permission denied** — a row is never deleted (ADR-017 rule 9); only cancel/remove columns change |

### 1.2 File uploads (Ran, with inert samples made in memory)
- **Kind by content:** an HTML body named `bill.jpg`, a PDF named `<script>…</script>".pdf` — the sent name and type are never used; the stored kind is sniffed, the download name is **server-made** (`expense-2026-12-24-1.pdf`), the XSS name is dropped.
- **Pictures re-encoded:** a JPEG is stored and served as a fresh `image/jpeg`; EXIF orientation/camera/GPS and PNG text chunks do not survive (dev `ImageCleanerTest`, re-run; my own 4:4:4 and phone-metadata samples confirm the stored bytes carry only pixels).
- **PDF stored verbatim, download-only:** a PDF with `/JavaScript`/`/OpenAction` text is kept byte-for-byte and only ever sent as an `attachment` with the hardening headers; it is never parsed (ADR-017 D-4, Q12). Opened outside HSP only by a committee role of the same society.
- **Decompression bombs (Ran):** a PNG with a ~2 GB-inflating `zTXt`/`iCCP` chunk, and a 16-bit 7071×7071 PNG, are each handled in < 0.1–1.6 s with bounded memory (header pixel check first, subsampled decode). **Except SEC-1** (progressive JPEG, below).
- **Limits (Ran/Read):** 5 MB / 5 files / 50 MP; 20 unattached + 60 uploads an hour per uploader; `> 5 MB` → 413.

### 1.3 Injection / heavy requests (Ran)
- 40,000 null `fileIds` (234 KB) → **413 in 0.01 s**; 200 KB body → 413; search 5,000 chars → 400; 5,000 repeated `status` params → 414; bad `category` → 400. **B-051 does not recur**: the 16 KB `RequestBodyLimit` on `/api/v1/expenses/**` and `/api/v1/expense-settings` rejects the body before validation, and the `fileIds` element is not `@NotNull`.
- The only cross-society SQL is `hsp_rls.societies_with_file_work(timestamptz)` (`SECURITY DEFINER`, `search_path` pinned); it takes a timestamp only and **raises on an argument < 1 h ago** (Ran). Called by `FilePurgeJob` alone.

## 2. Findings
| ID | Severity | Title | Proof | Recommended fix |
|---|---|---|---|---|
| **SEC-1** | **Medium** | A committee user can OOM-kill the backend (or burn CPU) with a few small crafted image uploads; the documented memory sizing undercounts it | 2.1 | 2.1. Backlog; propose **Phase 1 phase-end fix round** with B-051, or Phase 2. **Must be fixed before F-009** (resident uploads), where it becomes High |
| SEC-2 | Low | O-3: one Society Admin alone can switch approval Off and record his own waiting expense | 2.2 | Product-owner decision (segregation of duties); no code change needed unless the policy changes |

### 2.1 SEC-1 (Medium) — image-decode memory / CPU amplification
Endpoint `POST /api/v1/expense-files` (`EXPENSES_MANAGE`, i.e. Society Admin or Treasurer). Measured on my own stack (backend in a container, `memory.peak` from the cgroup):

| Upload | Sent size | Backend peak memory | Time |
|---|---|---|---|
| idle | — | 613 MB | — |
| one 4:4:4 ~50 MP progressive JPEG | **178 bytes** | 944 MB (**+330 MB native**) | 1.0 s |
| two at the same time | 2 × 178 bytes | 1,273 MB (**+660 MB native**) | 1.0 s |
| (separate run) two of the above, 1 GB container / 512 MB heap | — | **process OOM-killed (exit 137)** | — |
| one 1-component JPEG with 1,000 progressive scans | **10 KB** | (bounded) | **43 s of CPU on one decode slot** |

- **Cause:** `ImageCleaner` caps the picture at `maxPixels` (50 MP) by width×height **only**, so a 4:4:4 image (three full-resolution components) costs ~3× the native memory of the typical 4:2:0 image the ADR measured (~145 MB). Two concurrent decodes (`max-concurrent` default 2) need ~660 MB native — the README tells an operator to "leave about 300 MB beside the heap … with the default of two at a time", so a server sized by that guidance is OOM-killed by two such uploads. Separately, the number of progressive scans is not bounded (a tiny file with 1,000 scans ties a decode slot for ~43 s).
- **Blast radius:** the whole backend process — every society on that instance goes down until it restarts.
- **Mitigations already present:** needs a committee role; `max-concurrent` bounds concurrency and a 3rd decode waits then 503s; the 50 MP header check runs before decoding. So this is availability only, by a semi-trusted role.
- **Why Medium (not High):** it needs `EXPENSES_MANAGE` (committee), and `HSP_STORAGE_IMAGE_MAX_CONCURRENT=1` plus honest memory sizing defuse it. Consistent with F-003/SEC-5 (an admin could stop the service, Medium) and F-006/SEC-1 (Medium). The Manager may re-rate. **It becomes High for F-009**, when residents upload complaint photos.
- **Fix, suggested:** bound the decode cost by component count — multiply the effective-pixel budget by the number of components (or read component count from the SOF and refuse > ~50 MP-equivalent), cap the number of progressive scans, and/or default `max-concurrent` to 1 on small instances; then correct the README sizing (≈ pixels × components). A regression test should pin the native cost of a 4:4:4 and a many-scan JPEG.

### 2.2 SEC-2 (Low) — observation O-3 of the test report
With no other active approver needed, a single Society Admin can `PUT /expense-settings {approvalRequired:false}` and then record his own expense as `RECORDED` (counted), even if he had just sent it for approval. This is **AC-5.5 as written** and both steps are in the audit log, so it is not a flaw in the code; it is a segregation-of-duties question for the product owner (the same person can both remove the control and benefit from it). I concur with the tester: product decision, not a vulnerability. No backlog item unless the policy changes.

## 3. Security tests added
None. The access rules are already proven by `ExpensePermissionMatrixIT`, `ExpenseIsolationIT`, `FileStorageIsolationIT`, `ExpenseTesterIT`, `FilePurgeJobIT`, `StorageStartupCheckIT`, `StartupSettingsGuardTest` and `ImageCleanerTest` (all read and/or re-run green), so a new test would duplicate them. SEC-1 is a sizing/limit change for the developer and should ship with its own regression test (section 2.1). I reused `ExpenseApiSupport`, `TestPhotos` and the matrix/isolation classes as asked, and drove the running backend over HTTP for the live checks.

## 4. What was not tested
- A real phone or emulator (DC-12): the mobile `saveOrShareFile` cleanup (delete in `finally`, clear on logout/session end) and `AuthImage` in-memory `data:` use were **read only**.
- Real AWS S3, real push, a real mail server, a browser other than Chrome.
- SEC-1 at the exact README-recommended memory (I showed the native cost is ~660 MB for two 4:4:4 decodes, which already exceeds the documented ~300 MB; I did not run every container size).
- OWASP Dependency-Check was not run (no NVD database offline, as in earlier features); OSV (package + version only, validated with a known-bad) and the exclusion of Netty/Apache clients are the evidence.

**Environment:** Windows 11, my own throwaway copy at `2c2810d` — backend, PostgreSQL 16, SeaweedFS and Mailpit in my own containers on an isolated Docker network and my own host ports, with a memory limit on the backend for the load checks. The product owner's containers (`hsp-postgres-1`, `hsp-s3-1`, `hsp-mailpit-1`, ports 5432/9000/1025/8025/3000/8080) were never contacted; `backend/target` and `web/.next` were never touched (I built the jar in a separate archive copy). All my containers and the network were removed afterwards. Only inert samples (made in memory) were used; no live malware; no project code or data left the machine (OSV queries sent package names and versions only).

**CI:** run `51433130889` is green on the branch head `da1412c`; the last code push `2c2810d` is green on `51427039929` (backend, frontend, e2e). I pushed no product-code change.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `manager` |
| **Feature** | F-007 Expense management, folder `docs/features/F-007-expense-management/` |
| **Branch** | `feature/F-007-expense-management` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: `05-security-report.md` done (PASS WITH RISKS, no Critical/High), status Security done, pushed |
| **Command** | `/next-step F-007` |
| **Waiting on you** | Nothing blocks. Decide SEC-1's rating/phase and SEC-2/O-3 (segregation of duties, Q2). Also open from earlier stages: Q1–Q19, BUG-1/BUG-2 (backlog), BUG-3 (AC-1.9 vs BR-16 → BA), DC-12 (B-007) |

**Copy-paste prompt:**
> Use the **manager** agent for **F-007 Expense management** (`docs/features/F-007-expense-management/`).
> 1. Read first: `CLAUDE.md` → `01-requirements.md` → `02-design.md` → `03-dev-notes.md` → `04-test-report.md` → `05-security-report.md` → the latest note in `HANDOFF.md` (security-tester → manager).
> 2. Work on branch `feature/F-007-expense-management` (`git switch feature/F-007-expense-management`). Never commit to `housing_society_1`.
> 3. Check before starting: `05-security-report.md` has no Critical or High finding and the plan status of F-007 is Security done. If any is false, stop and report BLOCKED.
> 4. Your task: final review and sign-off of F-007 → deliver `06-manager-review.md`, committed and pushed; if signed off, the pull request to `housing_society_1`.
> 5. Focus on: rate SEC-1 (Medium; becomes High before F-009 resident uploads) and plan its fix (with B-051, or Phase 2); rule on SEC-2/O-3 (segregation of duties, Q2); plan BUG-1/BUG-2 to the backlog, BUG-3 (AC-1.9 vs BR-16) to the BA, DC-12 to B-007. Watch out: use your own database and ports, the owner's servers may run on 8080/3000/5432/9000.
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block.
