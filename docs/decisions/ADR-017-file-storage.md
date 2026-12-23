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
- The server needs the `java.desktop` module and about 300 MB of memory outside the heap in the worst case (two large progressive JPEGs).
- Files larger than 10 MB, video, virus scanning, encryption by HSP itself and keys from the platform (instead of static keys) are not covered; each needs an amendment here. Encryption at rest and backup of the bucket are operator settings at the first deployment (B-004).
- "Deleted within 24 hours" depends on the storage being reachable; the row shows what is still waiting, and the job logs it.
- New build rules: the SDK and `javax.imageio` / `java.awt` only inside `com.hsp.common.storage.internal`; nobody outside the component uses `internal`.
