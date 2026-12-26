# F-009 Complaints / helpdesk: Security report
**Author:** security-tester · **Date:** 2026-12-26 · **Build/commit:** product code `bbfdb03` (later commits change tests and documents only), my tests `ab0c8e4` · **Round:** 1

## Verdict: PASS WITH RISKS
**0 Critical, 0 High, 0 Medium, 4 Low.** Nothing blocks (ADR-008). **AC-1.20 is met** (section 2).

- In more than 5,000 checked answers nobody saw a complaint, photo, comment or internal note that US-5 does not give him.
- **Nothing was tried on a real phone or an emulator** (DC-14). What is said about the phone was read in the code and in the app configuration.
- **Q1 to Q32 are defaults; the product owner has approved none.** I tested against them, Q1 and Q2 (who reads complaints) included.
- The 120-minute load run was not repeated. The run of 25/26 December stays "not passed"; the one of 26 December, 04:43, passed.

"Live" below means: requests over HTTP to my own server (jar of this branch in a Linux container with 1,712 MB, own PostgreSQL, storage and mail; ports 38080, 38081, 35432, 39000, 38025, 33000). "Read" means: only by reading code.

## 1. Checklist
| # | Area | Result | Notes |
|---|---|---|---|
| 1 | Access control / IDOR | **Pass** | Live, section 3: who sees what, writes by the wrong person, ids swapped between complaints |
| 2 | Authentication | **Pass** | Live: no login 401 at every address; a person who moved out or was deactivated through the product gets 401 with his old token at the next request; a token in the address of a photo 401. No code of login, tokens or codes changed in F-009 |
| 3 | Injection | **Pass** | Live: `%%`, `__`, `\`, `' OR 1=1--`, `DROP TABLE`, script, NUL, line breaks and direction marks in the search of both lists: letters like any other, or 400. 14 wrong filters, sort fields and dates: 400, 414 or an empty list, never a 500. XML 415, deep JSON 4xx |
| 4 | Input validation / mass assignment | **Pass** | Live: 20 extra fields in "raise" (`status`, `societyId`, `raisedByMemberId`, `assigneeMemberId`, dates, stars …) change nothing. A note sent with `audience: ALL` stays internal; a comment sent as `COMMITTEE` stays "YOU". `kind: NOTE` at the raiser's address 400 |
| 5 | Sensitive data / PII / secrets | **Pass with risks** | **SEC-1, SEC-4.** No text, name, flat or number in any message, push, audit row or server log (searched with a marker in every free text). No mobile number in any complaint answer. gitleaks in CI: 606 commits, no leaks |
| 6 | Payments | N/A | F-009 has none |
| 7 | File uploads | **Pass with risks** | Section 4. **SEC-2** (known and accepted, now measured) |
| 8 | Rate limiting | **Pass with risks** | Live, all under requests at the same moment: 5 of 20 raisings, 20 of 30 comments, 1 of 5 ratings, at most 15 photos, 1 complaint for one form sent ten times, one winner of two "resolve" and one "withdraw". **SEC-3** |
| 9 | Headers, CORS, mobile token storage | **Pass** | Live: photos always `attachment`, `nosniff`, `no-store`, `default-src 'none'; sandbox`, a made name, also when `inline` or `text/html` is asked for; foreign origin 403. Web policy unchanged (script only with a nonce). Read: token storage of the phone unchanged |
| 10 | Dependencies | **Pass** | Section 6 |
| 11 | Audit trail | **Pass** | Live: every step of a complete flow has its row with person and time; ids, codes and counts only. The reason of a removal is the one free text, as designed (7.4) |

## 2. AC-1.20: US-1 on a running server
| AC | What I did (live) | Result |
|---|---|---|
| AC-1.1 | 20 at a time, the refused 50-scan picture (814 bytes), 90 seconds, at each of the three addresses: complaints as a resident, notices as a Committee member, expenses as a Treasurer | ✅ Each time exactly 60 tries counted, then 429; the 61st in under 1 second. That no decoder runs for it cannot be seen from outside: read, and tested by the developer |
| AC-1.2 | One Society Admin, 60 refused files spread over the three addresses | ✅ 429 at all three afterwards. After the hour (times moved back in the database) he could upload again. The limit of 20 waiting files: 20 of 30 sent at the same moment |
| AC-1.3 | Two servers on one database, 100 uploads of one person, 20 at a time | ✅ 60 counted, 40 answered 429 |
| AC-1.4 | During each of the three attacks another resident uploaded 13 photos at the complaint address | ✅ 13 of 13 stored each time, 0.06 to 0.49 seconds |
| AC-1.6 | 5 page numbers that are too large or wrong at all 21 lists of the API description | ✅ 400 every time. About 230 bytes of log per request, no stack trace (F-008/SEC-2 was 28 KB) |
| AC-1.9 | `prod` start on Linux with `MALLOC_ARENA_MAX` missing, `0`, `3`, `x`, and `2` | ✅ The first four stop with the text of the AC. With `2` this check lets it pass; the server then stops because no login code sender for real phones exists yet, so a complete strict start cannot be shown |

In the first three scenes 57 of the 60 tries were answered 503 because the same person's files are worked on one after the other. They count as tries, so the attack ends sooner.

## 3. Who may see and do what
| Point | What was tried (live) | Result |
|---|---|---|
| Who sees what | 18 kinds of person and "no login", 12 complaints, both address families, details, each photo, the photo of a note, lists, search, numbers, list of handlers. Among them: other people of the same flat, the owner of a rented flat, a Treasurer with and without a flat, a handler who raised it himself, another society. **5,055 checks, 0 wrong** | ✅ |
| After access ended | Moved out and deactivated through the product: 401. Moved to another flat: the complaint of the old flat 404, that of the common area stays; "Open" in the Inbox follows. Role lost: handler addresses 403, his own complaint stays. (The second flat and the lost role were set in the database) | ✅ |
| Upload addresses marked `PROFILE_OWN` (ADR-007 exception) | 12 kinds of person and "no login", sending and taking back. Who may not gets 403, leaves no file and no try, and gets the same answer for a broken file | ✅ as design 7.2 |
| Writes by the wrong person | 6 steps of the raiser and 10 of the handler, each by 9 to 10 other people; a handler with a flat of his own at the raiser's steps of somebody else. The tables were the same afterwards. Assignee: a resident, a Treasurer, another society, an unknown id: one answer, 400 | ✅ |
| Ids swapped | Photo, comment and note of another complaint, waiting photo of somebody else, notice file, expense bill, own photo that is already used: 404 everywhere, also with "remove" and "take back" | ✅ |
| Internal steps | Notes with photos, assignment, "Work given to" and removals: the raiser's answer is **byte for byte the same**, no `ETag`, and he can withdraw with the number he read before. After a change of category only the category differs. Unknown and hidden complaints and photos: same body, same time (12 to 17 ms) | ✅ except SEC-4 |
| Idempotency keys | The key of an internal step, sent by the raiser: 409 that names nothing. The key of somebody else's form: 409 without an id. The same key in another society: a new complaint of his own | ✅ |
| Messages | 8 different texts in a complete flow: number, category, kind of event, last day; nothing else. **The message log**, which names recipients: the Treasurer finds no complaint message, neither in the list nor by its id; Committee members and residents 403 | ✅ |
| Waiting pushes, per person (B-064) | One handler lost the role and the raiser moved out while a push waited: both are skipped (`SOURCE_CLOSED`), the other two handlers get theirs. It was morning, so I set the finished pushes back to "waiting" in the database; the check is the one of the running server | ✅ |
| Row-level security, V24 to V26 | Application role with a genuine proof of society B: 0 rows of society A in all 6 tables, no change of A's rows, no row for A, no reference to a complaint of A. Without a society, or with a forged proof: 0 rows. `DELETE` and `TRUNCATE` refused. A note cannot be made public, the database refuses it. Both new functions have a fixed search path, take no parameter and only the application role may call them; one gives ids of societies, nothing else | ✅ |

## 4. Photos and removed things
- **Kinds:** GIF, SVG, HTML, PDF, HEIC, WebP, program, ZIP, TIFF, BMP, GIF+JPEG, empty, cut off, HTML behind a JPEG head, all named `photo.jpg`: 422. Above 5 MB 413. A picture of 60,000 × 60,000 pixels: 422 in 0.02 seconds.
- **Location data:** a JPEG with GPS, camera, comment, XMP and a script behind the picture. Nothing of it is in the download **or in the bytes in the storage**; the picture is turned upright. The storage answers 403 without a key.
- **Removed texts:** 9 kinds of text with a marker each. Afterwards none is in any table, search, view, message or audit row. What stays is SEC-1.
- **Removed photos:** 404 at once, cannot be attached again, and the bytes were gone from the storage after the next hourly clean-up.
- **Script text:** a script in 11 free texts, read by the other side in Chrome on web pages and lists: shown as characters, no dialog, no violation of the content security policy (new test). Phone: read, texts are plain `Text`, no web view.

## 5. Findings
| ID | Severity | Title | Proof | Recommended fix |
|---|---|---|---|---|
| **SEC-1** (tester's O-4) | **Low** | A short text that was removed can be found again from `request_hash` by somebody who can read the database or a backup | Live: comment "Call Ravi on 90000…" removed by a handler. `complaint_entry.text` is NULL, but the SHA-256 without a secret stays. Trying the last five digits found the number in 0.3 seconds. AC-11.2 wants the text gone, not only hidden. Low, because no answer of the server gives the hash and access to the database is needed | With the removal, overwrite the hash with a random value of the same form (complaint: title, description; entry: text). No migration. The same request sent again is then 409 instead of 200. Phase 1 phase-end fix round |
| **SEC-2** (accepted rest of ADR-017 C, measured) | **Low** | Two residents together can slow down the uploads of all others for up to 6 minutes of an hour | Live: two accounts, one heavy picture after the other each: others waited 3.1 to 5.0 seconds instead of 0.1; 13 of 14 stored, 1 answered 503. Two or three accounts with 20 at a time: 2 and 3 of 13 refused, all in the first 15 seconds (server starts ran beside the scene with two). One account alone: no effect. Reading stayed at 0.05 seconds, no restart | None now. More accounts make it last longer, so look at it again with B-004, before the first server that others can reach |
| **SEC-3** (like F-008/SEC-3, B-067) | **Low** | A handler can fill the Inbox of a person | Live: "resolve" and "reopen" 30 times and 30 assignments in 4.4 seconds: 60 Inbox items for the raiser, 15 for another handler. Pushes stay limited (10 an hour, then skipped). Needs a committee role, and every step is in the audit log | A limit per complaint and hour for steps that send a message. With B-067 |
| **SEC-4** (known rest R-8) | **Low** | The raiser can learn that internal notes with photos exist | Live: he sees 1 photo, wants to add one and reads "This complaint already has 15 photos." Nothing of the content. The limit of 100 entries does the same (read) | A text without a number, for example "No more photos can be added to this complaint.", and the same for comments. Phase 1 phase-end fix round |

**B-074 (tester's BUG-1), my view:** confirmed live, a name and number typed as the place stay in both views and cannot be removed. That is personal data of a third person without a way to delete it. I support `PLACE` in the removals in the same fix round. No finding of its own.

**Remarks, no findings:**
- The reason of a removal is kept for good, in the history for handlers and in the audit log. A handler who copies the personal data into the reason keeps it. A short hint beside the field would help.
- A complaint about a committee member is read by all handlers, him included. That is Q2, for the product owner.

## 6. New phone packages, dependencies, secrets
- `expo-image-picker` 58.0.10, `expo-image-manipulator` 58.0.16 and, through them, `expo-image-loader` 58.0.3: published by the Expo team, MIT, no install scripts. `pnpm audit` today: no known vulnerability. CI 51886723513: no issue in the Java libraries, no secret.
- **Permissions, worked out from the app configuration, no app was built:** the package brings the camera, and storage up to Android 12 only; the microphone is removed. The internal screens of the picker are not open to other apps.
- **Read:** the camera is asked for only at "Take a photo"; no camera data is requested; the picture is drawn anew before it is sent; the copies are deleted after the upload, when the form is left, at logout and at the next start.

## 7. Security tests added
No product code and no existing test was changed (commit `ab0c8e4`).
| File | Tests |
|---|---|
| `backend/src/test/java/com/hsp/complaint/ComplaintSecurityTesterIT.java` | 2: the message log tells the Treasurer nothing about complaints; fields nobody may set |
| `web/e2e/complaints-security.spec.ts` | 1: a script in every free text, read by the resident and by the committee, pages and lists |

Both green in my copy; also run there: `ComplaintPermissionMatrixIT`, `ComplaintVisibilityTableIT`, `RlsInventoryIT` and `complaints-tester.spec.ts`, green. **CI 51892697258 on `ab0c8e4`: all three jobs green, at the second attempt.** In the first one the backend job stopped before any test: Maven Central answered 429 to the download of the dependency scan. I started only that job again, nothing was changed.

## 8. Not tested
A real phone, a real push, a finished app package; a complete strict start; a virus scan (B-065, no PDF is accepted here); OWASP Dependency-Check (as in earlier features, `pnpm audit` and osv-scanner are the evidence); the automatic closing and the reminders on a server (the tester did, S-8).

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `manager` (mode C, final review and sign-off) |
| **Feature** | F-009 Complaints / helpdesk, folder `docs/features/F-009-complaints/` |
| **Branch** | `feature/F-009-complaints` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: `05-security-report.md` is done (PASS WITH RISKS, nothing blocks), CI is green on the last push with tests (`ab0c8e4`), status "Security done" |
| **Command** | `/next-step F-009` |
| **Waiting on you** | Nothing blocks. Q1 to Q32 have their defaults applied for your review; none is approved. A real phone is needed for DC-14 (B-007) |

**Copy-paste prompt:**
> Use the **manager** agent, mode C (final review and sign-off), for **F-009 Complaints / helpdesk** (`docs/features/F-009-complaints/`).
> 1. Read first: `CLAUDE.md` → the latest note in `HANDOFF.md` (security-tester → manager, 2026-12-26) → `05-security-report.md` → `04-test-report.md` → `01-requirements.md` (version 2, 175 ACs) → `02-design.md` with section 0.8 → `03-dev-notes.md` sections 69 to 80 → your own decisions of 2026-12-26 in `docs/PROJECT_PLAN.md`.
> 2. Work on branch `feature/F-009-complaints` (`git switch feature/F-009-complaints`). Never commit to `housing_society_1`, never force-push, never rewrite history.
> 3. Check before starting: the plan status of F-009 is "Security done", `05-security-report.md` exists with the verdict PASS WITH RISKS, the tree is clean, CI 51892697258 on `ab0c8e4` is green (second attempt), and `ab0c8e4` and later commits change tests and documents only. If any is false, stop and report BLOCKED.
> 4. Your task: check all stages against their input and decide on the sign-off → `06-manager-review.md`, committed and pushed on the feature branch. If you sign off: status "Done" and the pull request to `housing_society_1`, which the product owner merges.
> 5. Focus on: (a) 175 criteria: 173 met (AC-1.20 is new), AC-3.5 and 3.6 partly, because there was no real phone; (b) a phase for B-074 (Minor) and B-075 to B-077 (Low); SEC-2 is the accepted rest of ADR-017 C, now measured, to look at again with B-004; (c) the points of design 0.8 "For the Manager" (exception in ADR-007, code of Done features touched in slice 2), and O-1 and O-2 of the test report (CI time, a test close to its time limit); (d) say openly: the load run of 25/26 December stays "not passed", the one of 26 December 04:43 passed; nothing was tried on a real phone (DC-14); Q1 to Q32 are defaults, none approved. Do not repeat the 120-minute load run. Never touch the product owner's ports 8080, 3000, 5432, 9000, 1025, 8025, his containers `hsp-postgres-1`, `hsp-s3-1`, `hsp-mailpit-1`, `backend/target` or `web/.next`.
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block (next: the product owner for the merge, then the next feature of the plan; or the agent for rework).
