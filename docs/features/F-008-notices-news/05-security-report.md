# F-008 Notices & news: Security report
**Author:** security-tester · **Date:** 2026-12-25 · **Build/commit:** product code `39c8954` (branch `6c46d27`; later commits change documents and tests only) · **Round:** final run (gate G-1 of 2026-12-24: at the end, kept)

## Verdict: PASS WITH RISKS
**0 Critical, 0 High, 3 Medium, 1 Low.** Nothing blocks by ADR-008. **The load test T-23b passed again, all five marks,** now with uploads to both addresses (section 5).

## 1. Checklist
"Live" = requests over HTTP to my own server (jar of this branch, README memory 1,562 MB, own PostgreSQL, storage, mail; ports 38080, 35432, 39000, 31025, 33000).

| # | Area | Result | Notes |
|---|---|---|---|
| 1 | Access control / IDOR | **Pass** | Live, 314 checks, 0 wrong: 13 kinds of person × Draft, Published, Expired, Withdrawn × details, both files, feed, search, "Unread only", all notices, receipts. Section 3 |
| 2 | Authentication | **Pass** | Live: old access tokens of a person moved out (real "End link") and deactivated (real button): 401 with the next request; after logout access and renewal token 401; token without signature or with a changed content 401; token in the address of a file 401 |
| 3 | Injection | **Pass** | Live: `%`, `_`, `\`, `' OR 1=1--`, script, NUL and line breaks in the search of three lists: letters like any other, or 400. Sort only by the allowed field. No user text in a header or a file name |
| 4 | Input validation / mass assignment | **Pass** | Live: 13 extra fields (`status`, `societyId`, `createdByMemberId`, `publishedAt`, `pinnedAt`, `version` …) in "create" and "change" change nothing. Long lists and bodies: section 3 |
| 5 | Sensitive data / PII / secrets | **Pass** | Server log of my requests (all but the browser run): no title, text, reason, file name, name, number or token. Audit rows: no title or text; the reason of a withdrawal as designed. Read receipts: no number, no e-mail; Treasurer and residents 403. A resident gets no author, version or count. CI secret scan: no leaks |
| 6 | Payments | N/A | Nothing of it in this feature |
| 7 | File uploads | **Pass** | Section 3. PDFs are not scanned: B-065, known |
| 8 | Rate limiting | **Pass with risks** | Urgent, pins and accepted uploads hold under parallel requests. **SEC-1** (refused pictures do not count), **SEC-3** (normal notices have no limit) |
| 9 | Headers, CORS, mobile token storage | **Pass** | Files: `attachment`, `nosniff`, `default-src 'none'; sandbox`, `no-store`, made name, also when `disposition=inline` or `text/html` is asked for. A foreign origin gets 403. Web policy unchanged. No change of the token storage on the phone |
| 10 | Dependencies | **Pass** | `pom.xml`, `package.json`, lockfile unchanged in this branch. `pnpm audit` today: no known vulnerabilities. CI 51653931102: 167 Java packages, no issues |
| 11 | Audit trail | **Pass** | Seen: rows for created, published and withdrawn with actor and time (the other actions: the server tests); 12 publishes at once make one row |

## 2. Findings
| ID | Severity | Title | Proof | Recommended fix |
|---|---|---|---|---|
| **SEC-1** (= B-063, now proven) | **Medium**, High once residents can upload | One account can keep both picture places busy without a limit, with a refused picture of 814 bytes | 2.1 | Count tries before the picture is worked on. As planned: first developer task of F-009, before residents upload and before any server that others can reach |
| **SEC-2** (= BUG-3, new evidence) | **Medium** | Any person with a login can write about 28 KB into the server log with each small request | 2.2 | Refuse the page number with 400 in the shared page parameters. Phase 1 phase-end fix round, before any server that others can reach |
| **SEC-3** (new) | **Low** | No limit for normal notices: one manager published 40 in 2.1 seconds | 2.3 | A limit per society, for example 20 notices in 24 hours. Backlog, before the first real society |
| **B-065** (known) | **Medium**, unchanged | PDFs are not scanned | A PDF with `/JavaScript` was accepted (201) and handed out as it came, as a download only | As planned |

### 2.1 SEC-1 (Medium): refused pictures do not count towards 60 uploads an hour
**Steps:** log in as a Committee member. Send the same JPEG again and again to `POST /api/v1/notice-files`: 814 bytes, inside the picture limits, 50 passes. Each is worked on until the limit of 6 seconds and then refused (422 `UNREADABLE`).

| Run | Sent | Worked on and refused (422) | Busy (503) | 429 | Counted for the account | Another person uploads a bill meanwhile |
|---|---|---|---|---|---|---|
| 4 at the same time, 162 s | 103 | 52 | 51 | **0** | **0** | 2 to 4 s instead of 0.1 s; none refused as busy |
| 20 at the same time, 90 s | 334 | 32 | 302 | **0** | **0** | **9 of 13 refused with 503** |
| Control: 66 accepted small pictures | 66 | – | – | 6 | 60 | – |

- About 2 processors were busy all the time (325 s of processor time in 162 s). Reading notices stayed fast (0.07 s at most). The server was not stopped and worked normally 3 seconds after the end.
- An account that already has 60 accepted uploads is refused with 429 before the work. The gap is only that a refused picture does not count.
- **Why Medium:** needs a Society Admin, Treasurer or Committee member; only uploads of others suffer; it ends with the attack. **High from F-009 on:** any resident could then do it.
- Test for the fix: as in B-063 (the 61st refused picture in an hour gets 429 before any decoding), at both addresses.

### 2.2 SEC-2 (Medium): log flood through a very large page number
**Steps:** as an Owner, `GET /api/v1/notices?page=2147483647&size=100`, 50 times one after another. **Seen:** 50 answers 500 in 1.4 s; the log grew by 1,408 KB, about 28 KB for each request (full stack trace). The same fault is in 12 lists (04-test-report.md, BUG-3).
**Why higher than the tester's "Minor":** as a defect it is small, but every resident can do it, there is no limit on it, and one computer alone wrote about 1 MB a second. It can fill the disk of a server without log rotation and hide other errors. No data leaks, and the operator can stop the account: so not High.

### 2.3 SEC-3 (Low): no limit for normal notices
**Steps:** as a Committee member, 40 times `POST /api/v1/notices` with `publish: true`. **Seen:** 40 × 201 in 2.1 s; each makes an Inbox item for every reader. Pushes are limited by F-010 (10 an hour), Urgent notices to 3 in 24 hours. Trusted role, audited, each notice can be withdrawn, but the Inbox items stay.

### 2.4 Known points
| Point | Result |
|---|---|
| B-062, B-064 | No new evidence, not tested again. Ratings stay (Medium, Low) |
| BUG-1, BUG-2 | No security effect. Ratings stay |

### 2.5 Should a server without `MALLOC_ARENA_MAX=2` refuse to start? (the Manager decides)
**My view: yes,** on Linux in the strict profiles. Reasons: the developer's control run without it was stopped after 40 seconds, and then every society is without HSP; a line in the log is easily missed, a server that does not start is not; `StartupSettingsGuard` already refuses other weak settings; setting the variable costs nothing, also on a system that does not need it. It is not a blocker of F-008, because no server is in use. Best time: before B-004 (first deployment), at the latest before residents can upload (F-009).

## 3. What was tested on the running server
| Task | Result |
|---|---|
| **Who reads** | Society Admin and Committee member (without a flat): every state. Treasurer, Owner, Tenant, Family member: Published only, else 404. No flat link, or a committee role lost and no flat: 403. Moved out, deactivated, not logged in: 401. Other society, admin and owner: 404 and an empty feed. The answer for a draft and for an unknown id is the same, field by field |
| **Files** | File of a draft, expired or withdrawn notice through a published one, of an expense through a notice and the reverse, notice id as expense id and the reverse: 404. A file taken away: 404 at once for the owner and the manager, and it cannot be attached again. An uploaded file that no notice uses cannot be read by anybody |
| **Foreign file ids** | Upload of another manager, of another society, an expense file, a file of another notice, unknown ids: attach 404, discard 404 at both addresses. Own expense upload to a notice and the reverse: 404 |
| **Writes by role** | Treasurer, Owner, Tenant, Family member, no flat, lost role: 403 on all 16 tries each; not logged in 401; admin of another society 404 on 14. Afterwards notices, files and audit rows are unchanged |
| **Versions and races** | Old version: `CONCURRENT_MODIFICATION`. 12 publishes of one draft at once: 1 done, 1 message, 1 audit row. 10 pins at once: 3. 12 Urgent at once: 3; withdrawing one frees no place |
| **Hostile text** | Stored as typed; direction marks, NUL, zero-width characters and line breaks in the title: 400. In the browser: no element, no dialog, no violation of the policy in form, notice, Inbox list, Inbox item, notification log and the reason of a withdrawal (new test, section 4). The push holds title, Inbox item id and priority, no more (read in `PushSender`) |
| **Uploads (B-056)** | Both addresses: 128-byte picture of 50 million pixels in full detail 35 to 60 ms; 10 KB with 1,000 passes 28 to 41 ms; PNG of 20,000 × 20,000 15 to 18 ms; all 422, memory +4 MB at most. SVG, HTML, GIF with a PDF inside, PDF with text in front, empty: 422. 5 MB + 1 byte and 7 MB: 413. Script behind a picture: gone after the cleaning |
| **Long lists (B-051)** | `fileIds` with 40,000 `null` or `{}`: 413 in 7 to 10 ms, also without a login; 5,000 `null`: 400 in 15 ms; body of 300 KB: 413; 20,000 nested brackets: 400 in 12 ms |
| **Database** | `notice` and `notice_read`: row-level security with read and write rule; `hsp_app` may select, insert, update, not delete or truncate, does not own them and cannot switch the rule off. Without a society: 0 rows, update of 0 rows, insert refused |
| **Storage** | A file and the list of the bucket without a key: 403 |
| **Code since G-1** | Read: `UploadBytes`, `FileStorageService`, `MallocArenaCheck`, the Source gate and `markRead` in `com.hsp.notification`, `FlatResidenceLookup`. No finding. The Treasurer sees nothing about notices in the notification log, so it shows no readings either |

## 4. Security tests added
`web/e2e/notices-security.spec.ts` (1 test, green on my own server): hostile title in Inbox list, Inbox item and notification log, hostile reason of a withdrawal, a PDF with a script and a hostile file name is only downloaded. Everything else above was already covered by the server tests of the feature; I repeated it over HTTP with my own scripts, which are not in the repository.

## 5. Load test T-23b again (AC-1.4)
2026-12-25, 07:04 to 08:04 IST, last and alone: no build, test or browser beside it. Only the product owner's own three containers and mine were up. On mains the whole time (56 % battery before, 76 and 95 % during).

**Set-up:** jar of this branch, container limit **1,562 MB**, `-Xmx512m -Xms512m -XX:+AlwaysPreTouch`, `MALLOC_ARENA_MAX=2`, 6 processors, two pictures at a time, new server, new database with 14 people and no notices. The developer's tool with one change: each of the 6 upload threads takes turns between `/expense-files` and `/notice-files`, so every kind of picture goes to both. 200 reading threads beside it.

| Mark | Required | Measured | |
|---|---|---|---|
| P1 | `oom_kill` 0, not restarted | 0; restarts 0 | ✅ |
| P2 | no HTTP 500, no `OutOfMemoryError` in the log | 0 of 756,469 requests in the server log; 0 lines | ✅ |
| P3 | highest `anon` at most 1,406 MB | **1,310 MB** (96 below) | ✅ |
| P4 | median of minutes 50 to 60 at most 15 MB above that of 20 to 30 | **+12.8 MB** (1,191.0 against 1,178.2) | ✅ (2.2 MB of air) |
| P5 | 60 minutes, 2,000 accepted pictures | **3,613 s; 3,126** (notices 1,572, expenses 1,554) | ✅ |

| Minutes | 0–10 | 10–20 | 20–30 | 30–40 | 40–50 | 50–60 |
|---|---|---|---|---|---|---|
| Median `anon`, MB | 1,140 | 1,201 | 1,178 | 1,156 | 1,180 | 1,191 |
| Highest `anon`, MB | 1,284 | 1,285 | 1,286 | 1,286 | 1,310 | 1,310 |

- `memory.peak` 1,368 MB. 726 samples, largest gap 6 seconds. At most 234 server threads.
- **The log is complete:** from the start to the end, and its answers to uploads are the same numbers the client counted: 3,126 × 201, 226 × 422, 674 × 503.
- 503 (both places busy for 5 seconds) and 422 (50 passes, or a heavy picture that meets the limit of 6 seconds) are intended.
- One of the six reading addresses of the tool, `/me/notifications`, does not exist: 125,407 answers 404. It is the same in the developer's tool, so the runs can be compared.
- **P4 is close to its mark.** The medians go up and down between 1,156 and 1,201 MB, and the window of minutes 10 to 20 is higher than the last one, so I read it as noise and not as a leak. One hour cannot prove that; F-009 repeats this test anyway.
- **Not measured:** direct memory of Java, a run without the variable, more than 60 minutes, another heap or more than two pictures at a time.

## 6. Not tested
- The phone app on a device (DC-13); real pushes to a phone.
- The full test suites on my computer: CI only.
- That `MALLOC_ARENA_MAX` is needed: not repeated, taken from the developer's control run (03-dev-notes.md 14.2).

**CI:** run 51702311905 on `267b32e` (last push that contains tests): backend, frontend and browser tests green.

---

# Gate G-1 (2026-12-24, build `76d288b`)

### Verdict: PASS WITH RISKS

This run is **gate G-1 only** — the re-check of slice 0 (US-1, AC-1.18): B-056 (pictures), B-051 (lists) and B-058 ("Save" after a failed upload). The full security test of F-008 comes later, after the notices are built (design 7.5 "Final run"). Two Medium findings are carried forward; **neither is Critical or High, so neither blocks** (ADR-008).

**Gate result: PASS.** B-056 and B-051 are really closed; B-058 is closed. Slice 4 (stored notice files) may proceed after the Manager accepts this gate.

---

### G-1 result per item

#### B-056 — picture budget, scans, time, memory → PASS
Checked on a running server (my own copy, backend `eclipse-temurin:21-jre` with the real jar, own PostgreSQL/SeaweedFS/Mailpit on ports 25432/29000/21025, backend on 28080; the product owner's 8080/3000/5432/9000/1025/8025 and `backend/target`, `web/.next` were never touched), and with the real `ImageCleaner`/`ImageHeader` in a throw-away harness that reuses `TestPhotos`.

- **The two crafted amplification attacks of F-007/SEC-1 are closed.** On the running server, `POST /api/v1/expense-files`:
  - 178-byte 4:4:4 progressive ~50 MP JPEG (`TestPhotos.fullDetailHuge`, 149 M samples) → **422 TOO_MANY_PIXELS in 40 ms, process RSS +0 MB** (was +330 MB, F-007/SEC-1).
  - 10 KB 1,000-scan JPEG (`TestPhotos.manyScans(1000)`) → **422 UNREADABLE in 50 ms, +0 MB** (was 43 s of CPU on a decode slot).
  - `ImageHeader` reads sample count (per component, after sampling factors) and scan count from the bytes before any decoder; header reading itself is bounded in time (≤5 ms even on 5 MB files; segment walk capped at 2,000 segments). Budget 75 M samples, 50 scans, 6 s decode limit, all confirmed enforced.
- **`ImageHeader` vs the JDK decoder — no disagreement found.** ~1.23 million randomly-mutated JPEGs (4 threads, 55 s) fed to both `ImageHeader` and the real JDK reader: **zero** cases where the decoder made more passes than counted, and **zero** where it decoded a picture larger than the header claimed (the committed `ImageHeaderTest` invariant). Plus ~90 hand-built edge files: multiple/!length marks, two frames, DRI + 2.5 M restart marks, 5 MB fill/zero/random padding after the scan, appended second pictures and a "motion photo" film, Exif/JFXX/JFIF thumbnails (one claiming 7071×7071×3), ICC profiles of every colour space (incl. PYCC/CIEXYZ/LINEAR, which the JDK itself rejects — refused UNREADABLE, never stored), Adobe transform bytes, 12-bit, 4-component, CMYK, DNL height-0, 1,900 vs 5,000 leading segments, and PNG zTXt/iCCP/iTXt/IDAT 4-GB decompression bombs, second IHDR, cut/one-wrong-byte/missing-palette, 16-bit and interlaced. **Every case either refused quickly (+0 MB) or decoded bounded** (≤ ~160 MB, ≤ 6.3 s). An over-time decode returns a half picture → refused UNREADABLE, **never stored** (confirmed: `Duration.ZERO` limit and real 50-scan files both refuse).
- **A half-decoded picture is never stored**, and the decoder's own view of the picture is checked against the header (`reader.getWidth/Height` must equal `ImageHeader`), so a "size in front, different size decoded" trick is refused.
- **Ordinary photos still pass.** 12/24/48/50 MP phone photos at 4:2:0, 4:2:2 and 4:4:4, baseline and progressive, turned (Exif orientation), with ICC and comments; PNG rgb/rgba/palette/grey/grey-alpha/16-bit/interlaced and a 1170×2532 screenshot — all **accepted**, stored upright ≤2000 px, metadata stripped. The only behaviour the new header-check tightens vs. the old `ImageCleaner` is that **CMYK JPEGs and some non-RGB/-grey ICC colour spaces are now refused** (old code accepted CMYK); these are not phone photos and are acceptable collateral of the strict header. All F-007 file tests and the committed `ImageCleanerTest`/`ImageHeaderTest` run green (122 tests in `ImageHeaderTest, ImageCleanerTest, RequestListGuardTest, RequestListRulesTest, HeavyListRequestIT`: 0 failures).
- **Memory (AC-1.4) — the documented scenario passes.** README-sized container (`-Xmx512m -Xms512m -XX:+AlwaysPreTouch`, container limit **1,412 MB = heap + 900**): at rest ~900 MB; `max-concurrent`=2 heaviest pictures at the same moment → **+286–290 MB, cgroup peak ~1,224 MB, not stopped**. The developer's stress run (80 heavy uploads two-at-a-time next to 800 side requests) survived, cgroup peak 1,404 MB, no OOM. 2× rgb16/rgba16 PNG and 4:4:4 behave the same as 4:2:0 (≤290 MB). **A third picture** gets 201 after the first two finish (fast files) or **503 after the 5 s wait** (slow 50-scan files: 4×50-scan → 2×503 + 2×422 UNREADABLE at 6.1 s). 50 scans refused at ~6.2 s. All as documented.
- **One account cannot hold both decode places for long:** the per-uploader cap of 60 uploads/hour (`FileStorageService.MAX_UPLOADS_PER_HOUR`) stops a single committee account at 60 (then 429 RATE_LIMITED); a single Treasurer flooding 6-in-parallel → 60×201 then 15,384×429, **no OOM**.

**Residual (see SEC-G1-1 below):** the README figure "heap + 900 MB" is **not** a safe ceiling under *sustained* concurrent uploads — the README-sized container was OOM-killed under two committee accounts uploading continuously. This is an ops/sizing residual (availability by a semi-trusted role), **not** a re-opening of the crafted-input amplification, which is closed.

#### B-051 — large lists of empty elements → PASS
On the running server, all seven named requests plus the expense form, sent as a **Treasurer** and **anonymously**:
- **40,000 × `null`** and **40,000 × `{}`** (≈200 KB) → **400 VALIDATION_FAILED, one field error at the list (`validation.size`), in 12–130 ms** (was 109 s). `one-time-charges/preview`, `one-time-charges` (issue), `me/notification-settings`, `charge-heads/{id}/flats`, `flat-link-proposals/confirm`, `flats/{id}/transfer`, `flats/{id}/tenancy`, `opening-balances`. The expense form is 413 (body limit). The `{}` variant (the wider weakness the design found) is bounded too.
- **Anonymous callers** get **401 in 5–24 ms** — no list is processed at all.
- **Valid 5,000-element lists** stay bounded (`charge-heads/{id}/flats`, `opening-balances` with 5,000 `null` → 400 in <90 ms); the largest honest lists are still accepted (`HeavyListRequestIT.largestValidList_*`, green).
- `RequestListGuard` runs as `RequestBodyAdvice` before Bean Validation; the build rule `RequestListRulesTest` (62 request classes, green) refuses a new class that breaks the rule. **B-051 is really closed.**

#### B-058 — "Save" after a failed/refused upload → PASS
- **Server side (what a client that skips the screen does):** `FileStorageService.attach` (`@Transactional(MANDATORY)`) requires every `fileId` to be either already attached to this owner, or stored + unattached + waiting-for-this-member + not-expired; any other id → `FILE_NOT_FOUND` and the whole save rolls back. A never-uploaded id or a discarded id therefore **saves nothing**. Verified by code inspection and by `HeavyListRequestIT` (EXPENSE case, green: an invalid/empty `fileId` → 400 and the `expense` table is asserted empty).
- **Through the screen:** the rule lives in the shared `useFileUploads`/`FileUploadList` and is exercised by `web/e2e/expenses-tester.spec.ts` and `expenses.spec.ts` (both green in CI run 51469561731, 107 Playwright specs): "Save" with the storage down saves nothing; the refused sixth file must be removed before "Save"; message `This file was not uploaded. Remove it or choose it again.`
- **Not independently re-run live:** my direct API confirmation of `FILE_NOT_FOUND` could not complete because my own test harness exhausted the per-network-address OTP cap (30/hour, `wrong-codes`/`codes-per-address` BR-6) — a harness limit, not a product fault. B-058 is a UI-hardening item outside the blocking core; the code + green IT + green e2e are sufficient.

#### Developer deviation 1 (all passes decoded) and the heap + 900 MB figure → judged safe
- **All progressive passes are decoded** (not "last pass only"): confirmed the JDK's `setSourceProgressivePasses(last,1)` returns the blurred first pass, so decoding all passes is correct. The cost is bounded by the budget, 50-scan limit and 6 s time limit (50 scans refused at 6.2 s; a real 50 MP progressive photo decodes in ~2.8–3.3 s). **Safe.**
- **heap + 900 MB:** correct for the AC-1.4 burst scenario, but see SEC-G1-1 — not safe under sustained concurrency without `MALLOC_ARENA_MAX`.

#### 5,000 opening balances in one request → SEC-G1-2 (out of gate)
Rated below; out of the gate (not Critical/High).

---

### 1. Checklist (G-1 scope)
| # | Area | Result | Notes |
|---|---|---|---|
| 1 | Access control / IDOR | N/A | No new notice endpoint exists yet; slice 0 touches only shared file/validation code. Covered in the final run. |
| 2 | Authentication | Pass (incidental) | Anonymous B-051 requests blocked at 401 before any list work; per-uploader (60/h) and per-address OTP caps observed. |
| 3 | Injection | N/A | No new query/log path in slice 0. |
| 4 | Input validation / mass assignment | **Pass** | B-051: every list bounded before validation (`RequestListGuard`, `@NoNullElements`, build rule over 62 classes). |
| 5 | Sensitive data / PII / secrets | Pass | Pictures re-encoded without metadata (Exif/GPS/camera/thumbnail stripped), confirmed on crafted phone photos. No new secrets. |
| 6 | Payments | N/A | Not in slice 0. (SEC-G1-2 is a billing-write *performance* note, not a payment-integrity issue.) |
| 7 | File uploads | **Pass** | B-056: header budget + scan + time limits; half-decode never stored; crafted amplification closed; ordinary photos pass. |
| 8 | Rate limiting | Pass | 60 uploads/hour per uploader caps a single account; see SEC-G1-1 for multi-account sustained load. |
| 9 | Headers, CORS, mobile token storage | N/A | No change in slice 0. |
| 10 | Dependencies | N/A | No dependency change in slice 0 (`pom.xml`/lockfiles unchanged). Full scan in the final run. |
| 11 | Audit trail | N/A | No new audited action in slice 0. |

### 2. Findings
| ID | Severity | Title | Proof | Recommended fix |
|---|---|---|---|---|
| **SEC-G1-1** | **Medium** | README "heap + 900 MB" is not a safe ceiling under sustained concurrent uploads: the README-sized container can still be OOM-killed by committee accounts | §2.1 | §2.1. Backlog for the Manager; **must be fixed before F-009 (becomes High) and before any internet-reachable server.** |
| **SEC-G1-2** | **Medium** | `PUT /opening-balances` with 5,000 real amounts runs ~224 s holding the society billing lock | §2.2 | §2.2. Backlog for the Manager (out of gate). |

#### 2.1 SEC-G1-1 (Medium) — memory sizing under sustained concurrency
> **Correction of 2026-12-25 (security tester, final run).** This section says that Committee members can upload expense files. That was wrong. `EXPENSES_MANAGE` belongs to **Society Admin and Treasurer only** (`RolePermissions.java`); the final run got 403 for a Committee member at `POST /expense-files`. "Committee account(s)" in this section G-1 means these two roles. Since T-19 a Committee member can upload too, but through `POST /notice-files` (`NOTICES_MANAGE`: Society Admin and Committee member). The rating (Medium) does not change.

`POST /api/v1/expense-files` (`EXPENSES_MANAGE`: Society Admin, Treasurer, Committee member). README-sized container (`-Xmx512m`, limit 1,412 MB). The AC-1.4 burst (2 heaviest at the same moment) and the developer's documented stress run both pass. But under **sustained** concurrent uploads of small, legitimate-shaped pictures within the budget:

| Load | Result |
|---|---|
| 2 committee accounts, 6 upload threads, continuous | **OOM-killed, exit 137** at ~79 s (RSS drifted 1,022 → 1,420 MB) |
| the same + a GET flood (~230 Tomcat threads) | **OOM-killed, exit 137** at ~66 s |
| control: 180 concurrent GETs, no uploads | stable ~980 MB, no OOM |
| single account flooding | 60×201 then 429; no OOM (per-uploader cap) |
| **the same sustained 2-account upload flood + `MALLOC_ARENA_MAX=2`** | **no OOM**; rest RSS ~896 MB (vs ~1,055 MB) |

- **Cause:** only 2 pictures decode at once (semaphore), but each decode runs on a different Tomcat worker thread over time, and glibc keeps a per-thread `malloc` arena that retains freed native decode blocks. The off-heap RSS drifts upward with sustained decoding until it crosses heap + 900 MB. This is exactly the "grows with the number of threads that have worked on pictures" the developer noted (dev-notes 5.1) — the 900 MB figure under-accounts for it. `MALLOC_ARENA_MAX=2` holds it flat, proving the cause.
- **Blast radius:** the whole backend process → every society on that instance down until restart (recoverable).
- **Why Medium, not High:** availability only; needs a committee role (semi-trusted) and sustained multi-account effort (~80 s); the per-uploader 60/h cap limits a single account; recoverable by restart. Consistent with the prior rating of F-007/SEC-1 (Medium, accepted by the security tester and the Manager). The crafted-input amplification that defined B-056 is closed; this is a residual ops/sizing issue, so **it does not re-open B-056 and does not block the gate** (ADR-008). **It becomes High for F-009**, when residents upload and no committee-only / 60-per-account gate limits the number of uploaders.
- **Fix, recommended:** set `MALLOC_ARENA_MAX` (1 or 2) in the container and README (cheapest, proven here); and/or default `HSP_STORAGE_IMAGE_MAX_CONCURRENT` to 1 on small instances; and/or raise the documented memory. Correct the README/ADR-017: **heap + 900 MB is a burst figure, not a sustained-load ceiling** — re-measure under sustained concurrent uploads, not bursts. This does not require changing slice-0 product code for the gate.

#### 2.2 SEC-G1-2 (Medium, out of gate) — 5,000 opening balances hold the billing lock for minutes
`PUT /api/v1/opening-balances` with 5,000 rows that carry real amounts. `OpeningBalanceService.save` runs inside **one** `@Transactional` that first takes the society billing lock (`lock.acquireWaiting()`), then for every changed row does a `delete`+`flush`, a `saveAndFlush`, and `ledger.replaceOpening(...)` — thousands of sequential DB round-trips. Developer-measured **~224 s** (F-005 code, unchanged; I read the code and did not re-time live).
- **Effect on others:** for those minutes the society's billing lock is held, so every other billing write for that society returns `BILLING_BUSY`, and one DB connection is pinned.
- **Who:** only `PAYMENTS_MANAGE` (Society Admin / Treasurer), one society. All-or-nothing transaction → no partial corruption. The B-051 size guard does not help (5,000 rows is a *valid* list).
- **Why Medium / out of gate:** availability, highly-trusted role, single society, bounded, recoverable, no data-integrity impact. **For the Manager to plan** (e.g. batch the writes, or do it off the request thread). Not Critical/High, so outside the gate.

### 3. Security tests added
None committed in this gate run (the committed `ImageHeaderTest`, `ImageCleanerTest`, `RequestListGuardTest`, `RequestListRulesTest`, `HeavyListRequestIT`, `expenses-tester.spec.ts` already pin B-056/B-051/B-058 and all run green). My throw-away harness (crafted-file matrix, 1.23 M-file header/decoder fuzz, container memory and sustained-load OOM, live B-051 on all 7 requests) lives only in my scratchpad; nothing of it is in the repository. The `MALLOC_ARENA_MAX` evidence for SEC-G1-1 should become a documented ops setting (not a test) when the Manager plans the fix.

### What was tested by running vs. by reading
- **By running (own containers):** B-056 crafted attacks, header/decoder fuzz (1.23 M files), edge-file matrix, ordinary-photo acceptance, container memory at AC-1.4 and under sustained load (OOM reproduced), third-picture 201/503, per-uploader cap; B-051 all 7 requests × {null, {}} × {Treasurer, anonymous} + 5,000 valid; the backend IT suite (122 tests) green in a clean copy.
- **By reading (code) + green existing tests:** B-058 server-side (`attach` → FILE_NOT_FOUND + rollback) and UI (CI-green Playwright); SEC-G1-2 timing (dev-measured 224 s, code confirms one write per row under the lock).
- **Not tested:** live end-to-end B-058 via a fresh browser/API login (blocked by my harness exhausting the OTP per-address cap — not a product fault); the full F-008 security matrix (visibility, read receipts, Urgent limit, dependencies, headers) — these belong to the final run after the notices are built.

### CI
Green. Run `51473084940` on HEAD `76d288b` (docs commit): backend, frontend, e2e all success. Run `51469561731` on the last code push `0487c91`: backend, frontend, e2e (107 Playwright) all success. Tree clean at `76d288b`, in sync with `origin`.

---

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `manager` |
| **Feature** | F-008 Notices & news, folder `docs/features/F-008-notices-news/` |
| **Branch** | `feature/F-008-notices-news` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: `05-security-report.md` PASS WITH RISKS, 0 Critical and 0 High, load test passed, plan status "Security done", CI 51702311905 green on the last push that contains tests |
| **Command** | `/next-step F-008` |
| **Waiting on you** | Nothing blocks the Manager. Open, defaults are built: Q1 to Q25 (Q7: PDFs without a virus scan), B-052, B-060, the Hindi and Marathi texts |

**Copy-paste prompt:**
> Use the **manager** agent for **F-008 Notices & news** (`docs/features/F-008-notices-news/`).
> 1. Read first: `CLAUDE.md` → `01-requirements.md` → `02-design.md` → `03-dev-notes.md` (section 14) → `04-test-report.md` → `05-security-report.md` → the latest note in `HANDOFF.md` (security-tester → manager, 2026-12-25 08:06).
> 2. Work on branch `feature/F-008-notices-news` (`git switch feature/F-008-notices-news`). Never commit to `housing_society_1`.
> 3. Check before starting: `05-security-report.md` says "PASS WITH RISKS", the plan status of F-008 is "Security done", the working tree is clean. If any is false, stop and report BLOCKED.
> 4. Your task: the final review and sign-off of F-008 → deliver `06-manager-review.md`, committed and pushed on the feature branch, and prepare the pull request.
> 5. Focus on: the plan for SEC-1 (B-063), SEC-2 (BUG-3) and SEC-3; when BUG-1 to BUG-3 are fixed; whether a server without `MALLOC_ARENA_MAX=2` refuses to start (report 2.5); `countsByKind`; closing B-061 and AC-1.4.
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block.
