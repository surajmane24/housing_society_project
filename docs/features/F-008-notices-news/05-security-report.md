# F-008 Notices & news: Security report
**Author:** security-tester · **Date:** 2026-12-24 · **Build/commit:** `76d288b` (feature/F-008-notices-news) · **Round:** G-1 (gate only)

## Verdict: PASS WITH RISKS

This run is **gate G-1 only** — the re-check of slice 0 (US-1, AC-1.18): B-056 (pictures), B-051 (lists) and B-058 ("Save" after a failed upload). The full security test of F-008 comes later, after the notices are built (design 7.5 "Final run"). Two Medium findings are carried forward; **neither is Critical or High, so neither blocks** (ADR-008).

**Gate result: PASS.** B-056 and B-051 are really closed; B-058 is closed. Slice 4 (stored notice files) may proceed after the Manager accepts this gate.

---

## G-1 result per item

### B-056 — picture budget, scans, time, memory → PASS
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

### B-051 — large lists of empty elements → PASS
On the running server, all seven named requests plus the expense form, sent as a **Treasurer** and **anonymously**:
- **40,000 × `null`** and **40,000 × `{}`** (≈200 KB) → **400 VALIDATION_FAILED, one field error at the list (`validation.size`), in 12–130 ms** (was 109 s). `one-time-charges/preview`, `one-time-charges` (issue), `me/notification-settings`, `charge-heads/{id}/flats`, `flat-link-proposals/confirm`, `flats/{id}/transfer`, `flats/{id}/tenancy`, `opening-balances`. The expense form is 413 (body limit). The `{}` variant (the wider weakness the design found) is bounded too.
- **Anonymous callers** get **401 in 5–24 ms** — no list is processed at all.
- **Valid 5,000-element lists** stay bounded (`charge-heads/{id}/flats`, `opening-balances` with 5,000 `null` → 400 in <90 ms); the largest honest lists are still accepted (`HeavyListRequestIT.largestValidList_*`, green).
- `RequestListGuard` runs as `RequestBodyAdvice` before Bean Validation; the build rule `RequestListRulesTest` (62 request classes, green) refuses a new class that breaks the rule. **B-051 is really closed.**

### B-058 — "Save" after a failed/refused upload → PASS
- **Server side (what a client that skips the screen does):** `FileStorageService.attach` (`@Transactional(MANDATORY)`) requires every `fileId` to be either already attached to this owner, or stored + unattached + waiting-for-this-member + not-expired; any other id → `FILE_NOT_FOUND` and the whole save rolls back. A never-uploaded id or a discarded id therefore **saves nothing**. Verified by code inspection and by `HeavyListRequestIT` (EXPENSE case, green: an invalid/empty `fileId` → 400 and the `expense` table is asserted empty).
- **Through the screen:** the rule lives in the shared `useFileUploads`/`FileUploadList` and is exercised by `web/e2e/expenses-tester.spec.ts` and `expenses.spec.ts` (both green in CI run 51469561731, 107 Playwright specs): "Save" with the storage down saves nothing; the refused sixth file must be removed before "Save"; message `This file was not uploaded. Remove it or choose it again.`
- **Not independently re-run live:** my direct API confirmation of `FILE_NOT_FOUND` could not complete because my own test harness exhausted the per-network-address OTP cap (30/hour, `wrong-codes`/`codes-per-address` BR-6) — a harness limit, not a product fault. B-058 is a UI-hardening item outside the blocking core; the code + green IT + green e2e are sufficient.

### Developer deviation 1 (all passes decoded) and the heap + 900 MB figure → judged safe
- **All progressive passes are decoded** (not "last pass only"): confirmed the JDK's `setSourceProgressivePasses(last,1)` returns the blurred first pass, so decoding all passes is correct. The cost is bounded by the budget, 50-scan limit and 6 s time limit (50 scans refused at 6.2 s; a real 50 MP progressive photo decodes in ~2.8–3.3 s). **Safe.**
- **heap + 900 MB:** correct for the AC-1.4 burst scenario, but see SEC-G1-1 — not safe under sustained concurrency without `MALLOC_ARENA_MAX`.

### 5,000 opening balances in one request → SEC-G1-2 (out of gate)
Rated below; out of the gate (not Critical/High).

---

## 1. Checklist (G-1 scope)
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

## 2. Findings
| ID | Severity | Title | Proof | Recommended fix |
|---|---|---|---|---|
| **SEC-G1-1** | **Medium** | README "heap + 900 MB" is not a safe ceiling under sustained concurrent uploads: the README-sized container can still be OOM-killed by committee accounts | §2.1 | §2.1. Backlog for the Manager; **must be fixed before F-009 (becomes High) and before any internet-reachable server.** |
| **SEC-G1-2** | **Medium** | `PUT /opening-balances` with 5,000 real amounts runs ~224 s holding the society billing lock | §2.2 | §2.2. Backlog for the Manager (out of gate). |

### 2.1 SEC-G1-1 (Medium) — memory sizing under sustained concurrency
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

### 2.2 SEC-G1-2 (Medium, out of gate) — 5,000 opening balances hold the billing lock for minutes
`PUT /api/v1/opening-balances` with 5,000 rows that carry real amounts. `OpeningBalanceService.save` runs inside **one** `@Transactional` that first takes the society billing lock (`lock.acquireWaiting()`), then for every changed row does a `delete`+`flush`, a `saveAndFlush`, and `ledger.replaceOpening(...)` — thousands of sequential DB round-trips. Developer-measured **~224 s** (F-005 code, unchanged; I read the code and did not re-time live).
- **Effect on others:** for those minutes the society's billing lock is held, so every other billing write for that society returns `BILLING_BUSY`, and one DB connection is pinned.
- **Who:** only `PAYMENTS_MANAGE` (Society Admin / Treasurer), one society. All-or-nothing transaction → no partial corruption. The B-051 size guard does not help (5,000 rows is a *valid* list).
- **Why Medium / out of gate:** availability, highly-trusted role, single society, bounded, recoverable, no data-integrity impact. **For the Manager to plan** (e.g. batch the writes, or do it off the request thread). Not Critical/High, so outside the gate.

## 3. Security tests added
None committed in this gate run (the committed `ImageHeaderTest`, `ImageCleanerTest`, `RequestListGuardTest`, `RequestListRulesTest`, `HeavyListRequestIT`, `expenses-tester.spec.ts` already pin B-056/B-051/B-058 and all run green). My throw-away harness (crafted-file matrix, 1.23 M-file header/decoder fuzz, container memory and sustained-load OOM, live B-051 on all 7 requests) lives only in my scratchpad; nothing of it is in the repository. The `MALLOC_ARENA_MAX` evidence for SEC-G1-1 should become a documented ops setting (not a test) when the Manager plans the fix.

## What was tested by running vs. by reading
- **By running (own containers):** B-056 crafted attacks, header/decoder fuzz (1.23 M files), edge-file matrix, ordinary-photo acceptance, container memory at AC-1.4 and under sustained load (OOM reproduced), third-picture 201/503, per-uploader cap; B-051 all 7 requests × {null, {}} × {Treasurer, anonymous} + 5,000 valid; the backend IT suite (122 tests) green in a clean copy.
- **By reading (code) + green existing tests:** B-058 server-side (`attach` → FILE_NOT_FOUND + rollback) and UI (CI-green Playwright); SEC-G1-2 timing (dev-measured 224 s, code confirms one write per row under the lock).
- **Not tested:** live end-to-end B-058 via a fresh browser/API login (blocked by my harness exhausting the OTP per-address cap — not a product fault); the full F-008 security matrix (visibility, read receipts, Urgent limit, dependencies, headers) — these belong to the final run after the notices are built.

## CI
Green. Run `51473084940` on HEAD `76d288b` (docs commit): backend, frontend, e2e all success. Run `51469561731` on the last code push `0487c91`: backend, frontend, e2e (107 Playwright) all success. Tree clean at `76d288b`, in sync with `origin`.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `developer` (slice 1, T-5 to T-9) |
| **Feature** | F-008 Notices & news, folder `docs/features/F-008-notices-news/` |
| **Branch** | `feature/F-008-notices-news` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: gate G-1 **PASS**; slice 0 (B-056, B-051, B-058) re-checked on a running server, 05-security-report.md written, committed and pushed; CI green on HEAD. |
| **Command** | `/next-step F-008` |
| **Waiting on you** | Nothing blocks slice 1 (slices 1–3 store no file). **Before slice 4 (stored notice files) and before F-009:** the Manager should accept the gate and plan **SEC-G1-1** (MALLOC_ARENA_MAX / README sizing). **SEC-G1-2** is for the Manager to plan (out of gate). |

**Copy-paste prompt:**
> Use the **developer** agent for **F-008 Notices & news** (`docs/features/F-008-notices-news/`), **slice 1 (T-5 to T-9)**.
> 1. Read first: `03-dev-notes.md`, `02-design.md` (slice 1 tasks, section 9), `05-security-report.md` ("G-1" — gate PASS; carry-forward findings SEC-G1-1 and SEC-G1-2), the latest `HANDOFF.md` note.
> 2. Gate G-1 PASS: B-056, B-051, B-058 are closed. You may build slices 1–3 (no file is stored). **Slice 4 (stored notice files) must not start until the Manager accepts the gate and SEC-G1-1 is planned.**
> 3. Branch `feature/F-008-notices-news`; commit per task; never commit to `housing_society_1`.
> 4. Carry-forward for the Manager (do not fix in product code now): **SEC-G1-1** (Medium → High for F-009): README "heap + 900 MB" OOMs under sustained concurrent committee uploads; fix with `MALLOC_ARENA_MAX`/sizing before F-009 and before any reachable server. **SEC-G1-2** (Medium, out of gate): 5,000 opening balances ~224 s holding the billing lock.
