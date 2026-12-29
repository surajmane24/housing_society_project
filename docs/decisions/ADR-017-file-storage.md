# ADR-017: File storage: one generic component, files in and out through HSP only, pictures re-encoded, real deletion
**Status:** Accepted · **Date:** 2026-12-23 · **Author:** architect · **Feature:** F-007 · **Design:** `docs/features/F-007-expense-management/02-design.md` (D-1 to D-5, D-8, sections 2.2, 4.1, 5.1, 7) · **Builds on:** ADR-004 (local S3), ADR-005, ADR-007, ADR-012 · **Changes:** the "Files" row of `ARCHITECTURE.md` ("signed URLs" is withdrawn)

## Context
F-007 is the first feature that keeps uploaded files (vendor bills as photo or PDF; they carry names, phone numbers, salaries, and photos carry the place they were taken). F-008, F-009, F-011 and F-017 will store files too. Until now there was no storage code, no S3 library, and nothing of HSP had talked to the S3 server of `compose.yaml`. The web app has a strict content security policy (`img-src 'self' data:`).

Facts checked on 2026-12-23 in throw-away containers (design 0.3): SeaweedFS 4.57 answers the S3 calls we need with AWS SDK for Java 2.61.6 over the JDK HTTP client; a deleted object is gone (no version, no delete marker); unsigned requests get 403. The JDK alone re-encodes JPEG and PNG without any metadata and can decode with subsampling, so a 50-megapixel picture needs a 64 MB heap; a progressive JPEG of that size takes about 145 MB outside the heap. The JDK also reads GIF, BMP and TIFF unless the reader is chosen by our own signature check.

## Decision
1. **One component, `com.hsp.common.storage`**, with a small public face (`FileStorageService`, `FilePolicy`, `FileKind`, `OwnerRef`) and everything else in `internal`. It checks, cleans, stores, attaches, reads and deletes. **It never decides who may read**: it has no endpoint; the owning feature has the endpoints and asks its own permission and visibility rules first. Limits (kinds, size, count, pixels) come from the feature's `FilePolicy`.
2. **S3 API only, AWS SDK for Java v2** (`s3` + `url-connection-client`; Netty and Apache clients excluded), static keys from settings, path style, short time limits, behind an internal port `ObjectStore`. Any S3-compatible server works (ADR-004).
3. **Files travel through HSP in both directions.** No pre-signed address, no public object, no link that works without a login. Every read is a normal API request: session, status and roles from the database, the feature's permission, the owner match, then the bytes. Files are small (hard limit 10 MB, held in memory).
4. **A database row is the only way to an object.** `stored_file` (row-level security like every society table) holds purpose, kind, size and SHA-256 of the stored bytes, status, uploader and owner. The object key is `<prefix>/<society id>/<purpose>/<file id>`, built from the row, never from input. A read compares size and hash; a missing or different object is "cannot be shown right now", never another file. One private bucket for all societies; isolation is the row, not the bucket.
5. **The kind is decided by the content** (signature bytes of JPEG, PNG, PDF). The name and the type the client sent are never read and never stored: there is no column for a name. Downloads get a made name.
6. **Pictures are re-encoded** with `javax.imageio` chosen by our recognised kind: size from the header first (pixel limit), subsampled decode, EXIF orientation applied, at most 2,000 pixels on the longer side, written with no metadata. The bytes that were sent are not stored anywhere. Two pictures at a time. **PDFs are stored as they came and are not parsed**; they are only ever downloaded.
7. **Every file answer is a download** (`FileResponses`): `attachment`, `no-store`, `nosniff`, `Content-Security-Policy: default-src 'none'; sandbox`. A page shows a picture from a `data:` address it builds from the bytes; the content security policy of the web app is **not widened**.
8. **Upload first, attach on save.** An upload is `PENDING` and belongs to its uploader, society and purpose; the feature attaches it by id inside its own transaction (all or nothing). Limits per uploader: 20 unattached, 60 uploads an hour. An unattached file expires after 12 hours.
9. **Real deletion.** A row is never deleted or soft-deleted. `REMOVED` (taken away, expired, discarded, failed upload) hides the file at once; `FilePurgeJob` deletes the object, checks that it is gone and sets `PURGED`. The job finds the societies through one narrow function (ADR-012). The bucket must not have versioning; strict profiles check it at start.
10. **Safe start.** `StartupSettingsGuard` refuses missing storage settings, an endpoint without https and the local keys of `.env.example` outside local, test and dev. `StorageStartupCheck` refuses a bucket that is missing, refused, public or versioned. A storage that cannot be reached at all does not stop the start: the rest of HSP runs and file calls answer 503.
11. **Tests use a real S3 server**: one SeaweedFS container per run through Testcontainers, the same pinned image as `compose.yaml`; the CI `e2e` job starts the `s3` service.

## Alternatives
| Alternative | Why not |
|---|---|
| Pre-signed addresses for upload and download (the old "Files" row) | A link works without a login for its lifetime and can be copied into a chat or a log; the storage host would have to be allowed in the content security policy; the server could not clean a photo before it is stored. Nothing here is large enough to need it |
| Files in PostgreSQL (`bytea`) | Simplest isolation, but backups and the database grow with every photo, and ADR-004 already chose S3 |
| A picture library (TwelveMonkeys, metadata-extractor, Thumbnailator) | The JDK does what is needed (checked); every extra parser of untrusted files is more to patch. A CMYK JPEG is refused: accepted |
| Removing metadata without re-encoding | Depends on knowing every metadata block of every format; re-encoding keeps only pixels |
| Parsing PDFs with PDFBox to check or clean them | A large parser on untrusted input for little gain while PDFs are only downloaded by committee roles; revisit when residents can upload PDFs or when a scan service is added |
| `blob:` in `img-src` | Works, but widens the policy for every page; `data:` is already allowed and the files are small |
| One bucket or one key pair per society | No extra safety over the row check for a server that holds all keys anyway; much more to operate |
| An in-memory stand-in for tests | Would hide exactly the behaviour that was never proven (delete, missing object, time limits) |

## Consequences
- Later features get uploads by writing a `FilePolicy`, three endpoints and their own "may read" rule; they add no storage code.
- The server needs the `java.desktop` module and about 300 MB of memory outside the heap in the worst case (two large progressive JPEGs), on top of what Java itself needs (figures: amendment A).
- Files larger than 10 MB, video, virus scanning, encryption by HSP itself and keys from the platform (instead of static keys) are not covered; each needs an amendment here. Encryption at rest and backup of the bucket are operator settings at the first deployment (B-004).
- "Deleted within 24 hours" depends on the storage being reachable; the row shows what is still waiting, and the job logs it.
- New build rules: the SDK and `javax.imageio` / `java.awt` only inside `com.hsp.common.storage.internal`; nobody outside the component uses `internal`.

## Amended 2026-12-24 (F-008 design, architect)
Design: `docs/features/F-008-notices-news/02-design.md` (D-4, D-8, sections 0.3 and 5.2). Two things change; everything else of the decision stands.

### A. Pictures: a budget of samples, a limit of scans, a time limit (B-056, F-007/SEC-1)
**What was wrong.** Rule 6 limited a picture by width × height only. The JDK keeps the coefficients of a JPEG with several scans in memory outside the Java heap, **2 bytes for each sample** of each colour component, and it draws the whole picture once for every scan. So a full-detail (4:4:4) picture needed twice the memory of the 4:2:0 picture that was measured, and a file with 1,000 scans kept a picture place for 43 seconds. The sentence "about 300 MB outside the heap in the worst case (two large progressive JPEGs)" under Consequences was not true for such pictures.

**Decision.** In `com.hsp.common.storage.internal`, for every `FilePolicy` (the limits protect the server, so a feature cannot raise them):
1. **Budget: at most 75,000,000 samples.** Read from the bytes before a decoder is called: for a JPEG the frame header (for each component its width × height after its sampling factors; a full-detail picture is width × height × components), for a PNG `IHDR` (width × height × channels, twice for 16 bits). Above the budget: refused as "picture too large". `maxPixels` of the policy (at most 50 megapixels) and the 20,000-pixel side stay.
2. **At most 50 scans** in a JPEG (a usual progressive JPEG has 10), counted in the bytes before decoding: from the first start of scan, mark by mark, to the end-of-image mark (data that a phone adds behind the picture does not count; marks that no real picture has are refused). More: refused as "cannot be read".
3. **All passes are decoded** _(corrected by the developer, 2026-12-24, F-008 T-1)._ This point first said "only the last progressive pass is decoded (`setSourceProgressivePasses`)". Tried with a detailed picture: the JDK reader then returns the **first**, blurred pass, and the text on a bill cannot be read. So the time does grow with the number of scans; points 1, 2 and 4 bound it.
4. **Time limit: 6 seconds of decoding**, enforced on the decoding thread by a listener that calls `ImageReader.abort()`. (The JDK reader refuses `abort()` from another thread.) It checks at each progress report **and at the start of each pass**, because the JDK stops reporting progress after about 15 passes (50 scans ran 11.9 seconds with the progress report alone, 6.2 seconds with both). An aborted read returns a half picture without an error, so it is refused, never stored. With the wait for a place (5 seconds, unchanged) no picture holds a place longer than 10 seconds.
5. **`hsp.storage.image.max-concurrent` stays 2.**

**Figures (tried by the architect on 2026-12-24 with JDK 21 alone, in a container, `memory.peak` of the cgroup, `-Xmx300m`):** the heaviest picture the budget allows (50 megapixels, 4:2:0, progressive, 75 million samples): **222 MB** for the whole Java process with one picture, **429 MB** with two at the same moment; about **150 MB outside the heap per picture** and about 50 MB inside it. Decoding all 10 passes of a 24-megapixel picture took 1.69 s, the last pass alone 0.22 s. The same rule (2 bytes a sample) explains both figures of F-007/SEC-1 (145 MB and 330 MB).

**So for an operator:** see "Measured on the server". The interim advice of B-056 ("`HSP_STORAGE_IMAGE_MAX_CONCURRENT=1` and 400 MB") ends when this change is merged.

**Measured on the server (developer, 2026-12-24, F-008 T-2;** `eclipse-temurin:21-jre`, the real server with own PostgreSQL and storage, 1 MB = 1,048,576 bytes): the heaviest pictures the budget allows need **about 145 MB outside the heap each, about 290 MB for the default of two at a time** (one: +142 MB; two: +284 to +290 MB; the same for 4:2:0 with 50 megapixels and 4:4:4 with 25). A third picture waits and does not add to it. So two stay below 300 MB and **the default of `max-concurrent` stays 2**.

**The memory a server needs = heap + 900 MB:** 300 MB for two pictures and 600 MB for Java itself (classes, code, threads and memory that the C library keeps). Heap + 300 MB is **not** enough: with `-Xmx512m` the server alone needs up to about 550 MB beside a full heap, and a container of 812 MB was stopped (out of memory) by two pictures. A container of 1,412 MB (512 + 900) worked through 50 heavy uploads, two at a time next to 40 other requests, with a peak of 1,327 MB, and was not stopped. With `HSP_STORAGE_IMAGE_MAX_CONCURRENT=1`: heap + 750 MB (calculated, not tried).

> **Remark of 2026-12-24 (developer, F-008 T-23, B-061; approved by the Manager in the F-008 handoff of 2026-12-24 14:13).** The figures of the paragraph above hold for a **short burst** only. Under uploads without a pause a container of heap + 900 MB was stopped (out of memory) after 40 to 90 seconds, with and without `MALLOC_ARENA_MAX=2`; with one picture at a time even heap + 1,200 MB was not enough.
>
> **The real cause was not the pictures; there were two.** (1) Uploads were read with `MultipartFile.getBytes()`, in one piece. Java keeps a buffer of the size of the file outside the heap for the thread that did it, for up to 200 request threads (493 MB measured), and then answers uploads with HTTP 500. Since T-23a every upload is read in pieces of 8 KB by `UploadBytes.read`, and a build rule refuses every other way. (2) The C library of Linux keeps freed memory for each group of threads; `MALLOC_ARENA_MAX=2` limits that. **Neither correction is enough alone:** with only the variable a server of 1,412 MB was stopped after about 90 seconds, with only the reading in pieces one of 1,562 MB after about 40 seconds.
>
> **The memory a server needs = heap + 1,050 MB, with `MALLOC_ARENA_MAX=2`** (1,562 MB with `-Xmx512m`; `max-concurrent` stays 2). Measured for 60 minutes, two pictures at a time, 3,059 pictures stored: highest use of the process 1,352 MB (mark 1,406, which is 90 %), `memory.peak` 1,389 MB, median of minutes 50 to 60 only 9 MB above that of minutes 20 to 30, no HTTP 500, direct memory of Java at the end 1.6 MB. The variable is an environment variable of the process, so the server can only warn when it is missing. The runs are in `docs/features/F-008-notices-news/03-dev-notes.md` section 14.2.

> **Remark of 2026-12-26 (developer, F-009 T-33; decided by the Manager in the F-009 handoff of 2026-12-26 03:26). The memory a server needs = heap + 1,200 MB, with `MALLOC_ARENA_MAX=2`** (1,712 MB with `-Xmx512m`; `max-concurrent` stays 2); it replaces heap + 1,050 MB. Residents now upload too, so the test ran for 120 minutes with uploads to three addresses. The run of 25/26 December at 1,562 MB did not pass: its highest use, 1,402 MB, was only 3.4 MB below the mark of 90 %, and one of the two marks for growth, a comparison of medians that also fails by chance, was missed. The Manager replaced both by a trend with its uncertainty and by the lowest values, before the next run. The run of 26 December at 1,712 MB passed all marks: 5,288 pictures stored, highest use 1,363 MB (mark 1,540.8), `memory.peak` 1,401 MB, trend +1.5 MB an hour with a standard error of 4.6, no HTTP 500, direct memory of Java at the end 1.6 MB. A steady growth below about 15 MB an hour cannot be excluded by this test. The runs are in `docs/features/F-009-complaints/03-dev-notes.md` sections 66 and 77.

**What is refused now that was accepted before:** a full-detail (4:4:4) picture above 25 megapixels, a 4:2:2 picture above 37.5 megapixels, an RGBA PNG above 18.75 megapixels, a JPEG with more than 50 scans. The web app makes every photo smaller before it is sent (2,000 pixels), so a person does not meet these limits; an app that uploads straight from a phone camera (F-009) must shrink first.

| Alternative | Why not |
|---|---|
| Width × height × number of components, without the sampling factors | Refuses the common 50-megapixel 4:2:0 photo that needs no more memory than before |
| `max-concurrent` 1 by default and no budget | Halves the upload speed for everybody and still allows 330 MB for one picture |
| Decode in a second process with a memory limit | The right answer for much larger files; a new moving part for pictures that a header check can bound |
| A watchdog thread that stops the decode | Not possible: the JDK JPEG reader is locked to its thread and native code cannot be interrupted |
| A picture library with its own limits | Rule 6 and the alternatives above stand: the JDK does what is needed |

### B. PDFs are now downloaded by residents (F-008 Q7)
The alternative "Parsing PDFs … while PDFs are only downloaded by committee roles; revisit when residents can upload PDFs or when a scan service is added" was written for F-007. From F-008 on **every resident can download a PDF that a Society Admin or Committee member attached to a notice**. Residents still upload nothing.

**Decision: rule 6 stays. A PDF is stored as it came, is not parsed, not changed and not scanned, and is only ever downloaded.** No content check is added:
- a search of the bytes for `/JavaScript`, `/OpenAction`, `/Launch`, `/EmbeddedFile` or `/Encrypt` is passed by a compressed object stream or a name written with `#` escapes, refuses honest PDFs (many set an opening view), and would be read as "HSP checked this file";
- parsing or re-writing every PDF puts a large parser on untrusted input on the server and still cleans nothing reliably; turning pages into pictures breaks text, search and accessibility.

**The guards are around the file** (F-008 design D-4): only the permission `NOTICES_MANAGE` can upload; the row `stored_file` keeps the uploader, the notice and the SHA-256 for ever, also after the object is purged, and the audit log names who created, changed and published; every answer is a download (rule 7), never shown inside an HSP page; the form warns the manager and the notice tells the resident that HSP does not check files for viruses; a manager can take a file away from a notice in every status, and it is then unreadable at once and deleted within 24 hours (rule 9).

**Risk that stays (accepted by default, product owner to review, F-008 Q7):** a careless manager or a misused committee account can spread a harmful PDF to every resident under the society's name. Pictures do not have this risk (rule 6: only pixels survive).

**What a virus scan needs** (not built; about one story; recommended before the first real society):
1. an SPI `FileScanner` in `com.hsp.common.storage` (`scan(bytes, kind)` → clean, infected, not available), called in `FileStorageService.upload` after the content check and before the store; infected = refused with a new `FileRefusal` reason; scanner not available = 503 for PDFs (fail closed), pictures go on (they are re-made);
2. two columns on `stored_file` (`scanned_at`, `scan_result`) and a job that scans stored PDFs again when the signatures change, found by `sha256`, and removes an infected one (`REMOVED`, rule 9) with a message to the society's managers;
3. a scan service to operate (for the usual open-source daemon: its own container, daily signature updates, about 1.2 GB of memory), its address in the settings and in `StartupSettingsGuard`;
4. an amendment of this ADR and of the README.
Residents uploading PDFs (not planned in any feature) must not be built before that.

## Amended 2026-12-25 (F-009 design, architect)
Design: `docs/features/F-009-complaints/02-design.md` (D-1, D-2, sections 0.3, 5.1, 6.4). From F-009 on **every resident with a flat can upload** (pictures only). Three things change; everything else of the decision and of amendments A and B stands.

### C. Rule 8: tries are counted, before any work, and one person works on one file at a time (B-063, F-008/SEC-1)
**What was wrong.** "60 uploads an hour" counted rows of `stored_file`. The row is written after the picture was worked on, so a picture that is refused (too many scans, time limit, cannot be read) never counted. One account could send such pictures without end and keep both picture places busy; other people got 503 (proven on a server, 9 of 13 uploads of a second person refused).

**Decision** (all inside `com.hsp.common.storage`; the public face of `FileStorageService` does not change, so every upload address, old and new, gets it without a line of its own):
1. **A try is one row of the new table `upload_attempt`** (society, member, moment), written and **committed in its own short transaction as the first step of `FileStorageService.upload`**, before the size check, the kind check and any decoder. The count is the rows of that person in the last 60 minutes, over all purposes. The 61st try is answered 429 (`RATE_LIMITED`, the existing text and waiting time) and is itself not counted. Everything else counts: stored, refused for any reason, too large, empty, the limit of 20 unattached files, and a try that met a busy server or a storage that did not answer (503).
2. **Shared by all servers, exact under requests at the same moment:** the count and the insert run under `AdvisoryLock("file-upload:<society>:<member>")`, the key that `upload` used already. PostgreSQL is the shared place; there is no Redis (stack) and a count in the memory of one server would allow 60 per server.
3. **No transaction of a feature can take a try back:** `upload` refuses to run inside a transaction (as before), and the try has its own commit before the work starts.
4. **One file of a person at a time, per server** (`UploadTurns`, in memory): a second upload of the same person waits up to 5 seconds for the first and is then answered 503. Why this is needed beside the count: 60 allowed tries of about 6 seconds each are 3 minutes of both picture places, enough to refuse everybody else for that time. With a turn per person one account holds at most one of the two places. The turn is per server on purpose: it protects the picture places of that server.
5. **Clean-up:** `hsp_rls.purge_upload_attempts()` (no parameter, deletes rows older than 24 hours), called by `FilePurgeJob` once per run. The application role has `SELECT, INSERT` only: a try can be neither changed nor taken back.
6. The limit of 20 unattached files per person and purpose stays as it is.

**What stays possible (accepted, named for the security tester):** two accounts that work together can hold both picture places for up to 6 minutes of an hour each (60 tries of 6 seconds); others then wait or get 503 in that time. More than that needs more accounts. The next step, if a test shows it matters, is a smaller scan limit or a third picture place with more memory, not another counter.

| Alternative | Why not |
|---|---|
| Count in the controller of each feature | Three places today, more later; one would be forgotten |
| A counter row per person and hour (`count = count + 1`) | A fixed window lets 120 through around the full hour; AC-1.3 says "in any hour" |
| Write the `stored_file` row first, as `PENDING`, and remove it on refusal | Mixes tries with files: the limit of unattached files, the purge job and every count of files would have to tell them apart |
| Count after the cheap checks (size, kind) | A wrong kind costs nothing, but then "60 tries" would have two meanings; and the count costs about a millisecond |
| Give a try back when the answer is 503 | Requests that wait for a place also keep others waiting; a person who causes his own 503 would never be counted |
| Redis or a count in memory | Not in the stack; not shared by two servers |

### D. `MALLOC_ARENA_MAX`: the server refuses to start (B-066)
Approved by the Manager in F-008 `06-manager-review.md` 4.4. Where amendment A says "the server can only warn when it is missing", it now reads: **in a strict profile (staging, prod) on Linux the server refuses to start when the variable `MALLOC_ARENA_MAX` of the process is missing, is not a number, or is not 1 or 2.** The message names the variable, the value that is needed and the README section "File storage". Not in `local`, `test`, `dev`; not on Windows or macOS; not for an operator command (`hsp.command`). The check runs while the application is being built up (not at "ready", where the old warning ran and the server already answered requests). The value itself is never written to the log.

### E. The phone takes, chooses and shrinks a photo (F-009 entry condition 6, AC-3.15)
**Context.** The phone app had no camera, gallery or picture library (`mobile/package.json`: Expo SDK 58, React Native 0.88). A photo straight from a phone camera can be above the limits of amendment A (12 to 200 megapixels, HEIC on an iPhone), so the phone must make it small before anything is sent.

**Decision: two official Expo modules, nothing else.**
| Need | Library | Use |
|---|---|---|
| Take a photo, choose one from the gallery | **`expo-image-picker`** (the version `npx expo install` gives for SDK 58) | `launchCameraAsync` after the camera permission was asked at that moment; `launchImageLibraryAsync` with the system photo chooser. Pictures only, one at a time, no editing step, no base64, no EXIF asked for |
| Shrink, turn upright, write as JPEG (also from HEIC) | **`expo-image-manipulator`** (same rule) | the context API `ImageManipulator.manipulate(uri)` → `resize` so that the longer side is at most 2,000 pixels (never enlarged) → `renderAsync()` → `saveAsync({ format: JPEG, compress: 0.8 })`; both objects are released afterwards |
| Size, delete the copies | `expo-file-system` (already in the app) | the new `File` API, as `saveOrShareFile` |

Rules for the app:
1. **Always shrink, always JPEG.** Every photo goes through the manipulator, also one that is small already: the result is a new JPEG made from pixels, so HEIC becomes JPEG and the camera data of the original is not in it. The picture the camera or the gallery gave is never sent. If the result is above 5 MB it is written again with `compress: 0.6`; if it still is, the photo is refused on the phone ("too large").
2. **The server stays the guard.** It decides the kind by the content, re-encodes every picture and stores no metadata (rule 6). So "no location in the stored picture" (AC-3.8) does not depend on the phone.
3. **Permissions, asked only when "Take a photo" is pressed:** the camera. The gallery uses the photo chooser of the system, which gives the app only the chosen picture and needs no permission to the whole library; the app does not ask for one. The config plugin sets the camera text and the photo text and switches the microphone permission off. A refusal is explained with the way to the settings; a complaint can be sent without a photo.
4. **Temporary copies** (the picker's copy and the manipulator's result, both in the cache folder of the app) are deleted when the upload has ended, when the form is left, at logout and at the next start of the app (lesson B-041). A taken photo is never saved to the gallery (the picker does not do that by itself; the app has no media library module).
5. **One generic piece** `usePhotoUploads` + `PhotoUploadList` in `mobile/src/components/files`, the twin of the web `useFileUploads`, for F-011 and later features. The body goes through `multipart` of `packages/shared`, which gets one more kind of value (a file of the phone by its address). The name sent is always `photo.jpg`.
6. Both modules are part of Expo Go and need no own native code in the project; a development build is needed only for what already needs one (real push, DC-10).

**Looked up on 2026-12-25** (Expo documentation, pages "ImagePicker" and "ImageManipulator" for SDK 58 and "latest"; search results, the pages themselves could not be opened from the design session): both modules exist for SDK 58 (recommended versions `~58.0.x`); the library needs no permission request; `manipulateAsync` is deprecated in favour of `manipulate` / `useImageManipulator`; save formats are JPEG, PNG and WEBP; a saved result carries no EXIF data (reported as an issue by people who wanted to keep it); the contexts must be released. **The developer reads both pages for v58 before T-28 and writes the option names that he used into the dev notes.** If a name differs from this text, the page wins and the rule here stays.

**Not proven without a device (DC-14, B-007):** that the camera and the chooser open, that an iPhone HEIC photo and a 50-megapixel photo really come out as an upright JPEG of at most 2,000 pixels, the memory of the phone while a 50-megapixel photo is made small, and the texts of the permission questions. The automated tests prove the order of the calls (permission → picker → manipulator → upload → delete), the options given to the modules, and every rule of the list above with the modules replaced by stand-ins.

| Alternative | Why not |
|---|---|
| `expo-camera` with an own camera screen | A screen to build and test for one button; the system camera through the picker is enough |
| `react-native-image-picker`, `react-native-vision-camera`, `react-native-image-resizer`, `react-native-compressor` | Native modules outside Expo: a development build for every change, a second update rhythm |
| `quality` of the picker instead of the manipulator | Lowers the quality, not the number of pixels; a 50-megapixel 4:4:4 picture stays above the server budget |
| `expo-media-library` for the gallery | Asks for the whole photo library; the system chooser gives one picture without it |
| Send as it is and let the server shrink | Refused by the limits of amendment A, 10 MB and more over a phone network, and the bytes of the original would reach the server |
| HEIC accepted by the server | A new decoder on untrusted input (rule 6 and its alternatives) |

**A stack addition (golden rule 7):** `expo-image-picker` and `expo-image-manipulator` join the mobile dependencies. Named for the Manager in the F-009 handoff.

#### E, amended 2026-12-25 (F-009 design review after slice 6, architect; F-009 `02-design.md` 0.8, A-10)
Built in T-28 with `expo-image-picker` 58.0.10 and `expo-image-manipulator` 58.0.16. Two things differ from the text above; the rules 1 to 6 stand. **Read in the installed sources and worked out; nothing was run on a phone or an emulator (DC-14).**

1. **The limit of 2,000 pixels is given when the picture is read, not as a `resize` afterwards.** The call is `ImageManipulator.manipulate(uri, { maxWidth: 2000, maxHeight: 2000 })` → `renderAsync()` → `saveAsync({ format: JPEG, compress: 0.8 })`, then 0.6 if the result is above 5 MB. There is no `resize` step. This replaces the `resize` of the table and of rule 1 above; the result is the same picture (longer side at most 2,000 pixels, never enlarged, upright, a new JPEG without camera data).
   - iOS (`ios/ImageDownsampling.swift`): the picture is decoded through an ImageIO thumbnail with the largest side wanted, with the orientation applied; the full picture is never made.
   - Android (`ImageManipulatorModule.kt`, `expo-image-loader` 58.0.3 `ImageLoaderService.kt`): the picture is loaded through Glide into a target of the wanted size, so it is sampled while decoding; the module then scales to the exact limit. **Depends on the loader:** the interface falls back to the full size when a loader has no bounded decoding. The installed one has it. An upgrade of either module is checked for this again.
2. **The photo is sent as bytes.** The `fetch` of Expo SDK 58 refuses the old part `{ uri, name, type }` ("Unsupported FormDataPart implementation"). The part is `PhoneFile { name, type, bytes() }` of `packages/shared/api/files.ts`, always named `photo.jpg` with the type `image/jpeg`; `bytes()` reads the small copy only when the request is built. This replaces "a file of the phone by its address" in rule 5. The picture the camera or the gallery gave is still never sent.
3. **Rule 4, made exact:** the copy the camera or the gallery gave is deleted as soon as the small picture exists. The small copy is deleted when the server accepted the photo or refused it for good; after an upload that failed for another reason it stays for "Try again" until the photo is removed, the form is left, the person logs out or the app starts again. The settings of the picker are in `app.config.ts`.

**Memory of the phone for one photo of 50 megapixels (8,160 × 6,120), worked out:**
| Step | Memory |
|---|---|
| The whole picture as pixels, **which is avoided** | about 200 MB |
| Decoding with the limit | iOS: in the order of the result, about 12 MB. Android: Glide samples in steps of two and scales afterwards; 12 MB for this size, and up to about 48 MB for a short time for a size just under a step (a side of almost 4,000 pixels before the last scaling) |
| The picture that is saved, 2,000 × 1,500 | about 12 MB, held while it is written once or twice and while the preview of 160 pixels is made |
| The JPEG as bytes in JavaScript, and the body of the request | at most 5 MB each |
| **Peak** | **about 25 to 70 MB**, one photo at a time (the uploads of a form run one after the other) |

A photo of 200 megapixels gives the same numbers, because the sampling grows with the picture. **Not measured.** For DC-14 (B-007): take a 50-megapixel and, if the phone has one, a 200-megapixel photo on an Android phone with 3 to 4 GB of memory and on an iPhone, three in one form, and watch that the app is not closed; and send a photo over a slow network (the 5 MB of bytes stay in the memory until the request has ended).

## Amended 2026-12-28 (Phase 1 fix round, architect): the virus scan of PDFs is built (B-065)
Design: `docs/phases/P1-core/02-design.md` (A-11, sections 4, 5.6, 8.3). Defaults applied, not approved: D-6, D-20, D-31. This replaces "not built" in "What a virus scan needs" above.
1. **SPI `FileScanner`** in `com.hsp.common.storage`, called for PDFs in `FileStorageService.upload` after the content check and before the store. Clean: stored, with `scan_result` and `scanned_at`. Infected: refused, nothing stored, an audit row without the file and its name. Service not reachable: 503 for PDFs; pictures go on, because they are made anew (rule 6).
2. **The service is ClamAV** (1.4, the long-term line), in its own container, asked over the network with `INSTREAM`. HSP links and ships no code of it (GPL-2.0 stays with the service). The definition of a server holds it as the profile `scan`.
3. **Memory:** 2,048 MB for the container, with `ConcurrentDatabaseReload no` (the official advice without that setting is 3 to 4 GiB). During a reload of the signatures PDFs are refused for some seconds. The figure is measured in the round and corrected here if it differs. It is beside the memory of the API.
4. **Start:** `StartupSettingsGuard` refuses a staging or production server without the address of the service or with the stand-in. A server **does** start when the service does not answer: one WARN line, and PDFs are refused until it is back.
5. **Stand-in** for local, test and dev: it refuses only the standard test file. It keeps a laptop free of 2 GB.
6. **The database is the second guard:** a PDF stored from now on without a clean scan is refused by a check on `stored_file`. PDFs stored before stay as they are (no real society has data).

**Not built (named for the Manager):** point 2 of the old list, scanning stored PDFs again when the signatures change. Residents still attach no PDF.

**Built and measured on 2026-12-29 (developer, batch 7, run 7b), with ClamAV 1.4.7:**
- **Memory (point 3): the limit of 2,048 MB is enough and stays.** At rest 950 MB, 40 files of 4.9 MB at once 1,144 MB, highest while new signatures were fetched, tried and loaded 1,764 MB. The measurement ran on a laptop with the signatures of that day; they grow with the years.
- **During a reload (about 20 seconds) a file waits; it is not refused at once.** It is refused only when the 30 seconds are over.
- **Network:** the service has a network of its own with the application instead of the internal one of the database, because it must fetch signatures. It has no port outside.
- **`AlertExceedsMax yes`:** a file ClamAV could not read to its end counts as a find. Its default would be to answer "nothing found".
- **The number of scans at the same moment has no limit of its own** beyond one per person and the 40 upload places of the proxy. Named as an open question in the notes of the round.
