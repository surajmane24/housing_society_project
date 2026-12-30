# ADR-006: Login sessions and tokens
**Status:** Accepted · **Date:** 2026-12-11 · **Author:** architect · **Feature:** F-002 · **Amended:** 2026-12-11, fix round of slice A (last section)

## Context
The stack fixes "Spring Security, JWT + refresh tokens". F-002 adds four demands that a plain JWT setup does not meet together:
- Logout, deactivation, number change and role change work with the **next request** (BR-9).
- No page script can read the renewal token on web (AC-2.8).
- Two tabs may renew at the same moment (AC-2.2), but a renewal token that is used again later ends the session (AC-2.6).
- Web (`:3000`) and API (`:8080`) are different origins.

## Decision
1. **Session row in the database.** Each login creates a `login_session`. It is the truth; the tokens only point to it.
2. **Access token:** JWT, HS256, 10 minutes, claims `iss=hsp`, `sub` (person id), `sid` (session id), `iat`, `exp`. It holds **no roles, no society and no personal data**. Every request loads session, member, roles and status from the database by `sid`. No cache.
3. **Renewal token:** opaque, 256 random bits, stored only as a keyed MAC (see Amended 2026-12-18). Each use returns a new one and marks the old one used (rotation).
4. **Reuse rule:** a used token is accepted again for **30 seconds** and then also gets a new token (two tabs, or a lost answer on a weak network). After 30 seconds it is refused and the whole session ends. The session row is locked during renewal.
5. **Web:** the API sets the renewal token as a cookie: `HttpOnly; Secure; SameSite=Strict; Path=/api/v1/auth`, host-only. It is never in a response body. The access token lives in page memory only. Tabs take turns through the browser's Web Locks.
6. **Mobile:** the renewal token is in the response body and stored with `expo-secure-store`. No cookies.
7. **CSRF:** only `POST /auth/refresh` acts on a cookie. It requires an `Origin` header from the CORS allow-list, in addition to `SameSite=Strict`. All other endpoints need the bearer token, which a foreign site cannot add. Spring's CSRF filter stays off.
8. **CORS:** credentials are allowed only for `/api/v1/auth/**`.

## Alternatives
| Option | Why not |
|---|---|
| Stateless JWT with roles inside | Changes apply only when the token expires: breaks BR-9 |
| JWT plus a blocklist | Also needs a lookup per request, and is open if the list is lost |
| Opaque access token without JWT | Would work, but changes the locked stack for little gain. The signature also rejects forged tokens without a database call |
| Renewal token in `localStorage` | Readable by any injected script |
| Next.js as proxy in front of the API | Same origin, but an extra hop, and the API no longer sees the caller's address, which BR-6 needs |
| No reuse window | Two tabs or one lost answer would log people out |

## Consequences
- Two small primary-key lookups per request. If this ever matters, add a short cache in one place (`SessionAuthenticator`) and accept the delay by decision.
- Web and API must share the same site in every environment (`app.example.in` and `api.example.in`). On another domain the cookie is not sent.
- Local work must use `http://localhost:3000`, not `127.0.0.1`.
- Changing `HSP_JWT_SECRET` logs nobody out: clients renew once.
- A thief who uses a stolen renewal token within 30 seconds of its real use is not detected by rotation. Accepted: "Log out of all devices", deactivation and the 90-day limit still work. **That access can last until 90 days after the login.** From the fix round on it is recorded.

## Amended 2026-12-11 (fix round, SEC-12, SEC-13, SEC-16)
**A. Reuse window (changes point 4). Accepted.**
- One token can be used at most **10 times** in total inside the 30 seconds (setting `hsp.auth.reuse-max-uses`).
- Each use after the first writes `SESSION_RENEWED_AGAIN` to the audit log.
- Over the limit: 429, no new token, the cookie stays, **the session does not end**. The client waits a second and renews again.
- After the 30 seconds nothing changes: the session ends (`SESSION_REUSED`).

Why 10 and not 3: in a try-out with Chrome without Web Locks, 5, 10 and 20 tabs opened at once used the same token 5, 10 and 20 times; with Web Locks always once. A limit of 3 would log honest people out. A thief needs only one use, so a low limit does not stop him. The record is what helps.

| Alternative | Why not |
|---|---|
| End the session at the limit | Punishes many tabs or a weak network, gains nothing against a thief |
| End the session when two tokens from one reuse are both used later | Would really find a thief, but needs links between tokens and more cases. Later, if the records show a need |

**B. Login codes (API contract). Proposed, waits for the product owner's answer to Q14 of F-002.**
- `POST /auth/otp` returns `codeRequestId` (random UUID) for every valid number. `POST /auth/login` requires it. It selects the code; "only the newest code" ends.
- Wrong codes are limited per address: 20 in 60 minutes, 60 in 24 hours. Over the limit every code is refused, also a correct one (`TOO_MANY_WRONG_CODES`, 429).

| Alternative | Why not |
|---|---|
| Id required, but still only the newest code | A stranger's request would still replace the person's code |
| Compare a typed code with all open codes of the number | Each guess would be up to five times as good |
| Keep the id in browser storage, so a reload keeps the code screen | Leaves a trace on shared computers; asking again takes at most 60 seconds |
| A limit for wrong codes over the whole system | One attacker could lock everybody out. It only writes a warning |

**Not solved by B:** using up the code requests of a number (E-10). Planned in F-025.

## Amended 2026-12-18 (F-024 rework, SEC-2)
The renewal token is no longer stored as a plain SHA-256. `refresh_token.token_hash` is now `HmacHasher.hash(token)`, the HMAC-SHA256 with `HSP_AUTH_HASH_KEY`. Two more keyed MACs (V13, column `seal` on `login_session` and on `refresh_token`) tie the rows to what the application wrote:
- `login_session.seal` = MAC of `session|id|person_id|member_id|society_id|client`;
- `refresh_token.seal` = MAC of `token|token_hash|session_id`.

`SessionService.renewInTransaction` checks both seals (and that the token row points at the session found) before it issues anything. A mismatch, or a missing seal, gives the same `Refused` as an unknown token (no new error code, no API change) and ends that session with reason `TAMPERED`; no audit row carries token data. Reason: the application role can write `login_session` and `refresh_token` for any society (they are class T, no policy, ADR-012), so a forged or changed row would otherwise give an access token of another society. Without the key the database role cannot produce a valid seal, so forged rows (the attacker knows a token), a token row pointed at another session, and an own session row changed to another person, member or society are all refused. Sessions from before V13 have no seal and are refused: users log in again. `HmacHasher.sha256` was removed (no other caller).

## Amended 2026-12-18 (F-004 design, B-032)
The session seal (V13) now also covers the session's times: `login_session.seal` = MAC of `session2|id|person_id|member_id|society_id|client|expires_at|last_used_at` (times as microseconds since the epoch; the application truncates its clock to microseconds before storing). A renewal (`touch`) writes a new seal; ending a session sets the seal to `NULL`, so a session un-ended by SQL has no valid seal. The seal is checked on **every request** (`SessionAuthenticator`) as well as at renewal; a mismatch is answered like an unknown session (401, renewal refused, the session ends with `TAMPERED` at its next renewal). `V14` clears every seal: every user logs in once more after the update (README "Release notes").

## Amended 2026-12-27 (F-025 design, architect): the mailbox is the key to the account
Design: `docs/features/F-025-login-codes-by-email/02-design.md` (D-2, D-3, D-9, D-10, sections 5.4, 5.8, 5.9, 7). Decided by the product owner on 2026-12-26: people type their mobile number and the login code goes to their registered e-mail address; SMS comes later (F-026). Every other business rule below rests on a default that is applied and **not approved** (F-025 requirements Q1 to Q19, design N-1 to N-9).

**1. What the second step proves.** A login proves that somebody can read the mailbox registered for the number. It does **not** prove who holds the number. Whoever can read the mailbox, or can change the address in HSP, can log in as that person. The session rules of this ADR (points 1 to 8 and the amendments) are unchanged: the code step only decides whether a session is created.

**2. The code.** Six random digits, stored only as a keyed MAC over the row id and the code, valid **10 minutes** (was 5: e-mail is slower than SMS), once, 5 tries, selected by `codeRequestId` and the number (amendment B of 2026-12-11, unchanged). New: a code is **bound to the address it was mailed to** (`login_code.mail_hash`, the keyed MAC of the normalised address). At login the person's current address must give the same MAC, else the code is not valid. Every change of an address also marks the open codes of the number used.

**3. The request reveals nothing, also not by time.** `POST /auth/otp` does nothing that depends on the number: it counts keyed hashes, stores a row that cannot be used yet (`deliverable = false`) and answers. A background stage then looks up the person and the address, takes the mail limits, **arms** the row (`deliverable = true`, `mail_hash`) and hands the mail to a second stage. A row that was never armed logs nobody in, so a stop of the server or a full queue loses a code and never sends one later. The answer holds no address and no part of one.

**4. One lock for a number.** A login and every change of an address take the advisory lock `otp-mobile:<keyed hash of the number>` first: the login before the code row, the change before the society lock. So a change either sees the session of a login that finished (and ends it) or the login sees the new address (and refuses the code). No other code takes this lock.

**5. What ends sessions (added to BR-9).**
| Event | Sessions of the person |
|---|---|
| The person changed his own address (two proofs) | all **other** sessions end; the one that made the change stays |
| A Society Admin or the operator changed the address | all end |
| Unchanged: logout, log out everywhere, deactivation, number change, cancelled invite, a renewal token used again after 30 seconds, a broken seal | as before |
In every case the open login codes of the number stop working.

**6. The known device (answer to "Not solved by B", E-10).** After a successful login the server gives the device a random mark of 256 bits and stores its keyed MAC with the keyed MAC of the number. Web: cookie `hsp_device`, `HttpOnly; Secure; SameSite=Strict; Path=/api/v1/auth`, 90 days, counted only when the request carries an `Origin` from the CORS allow-list. Phone: `expo-secure-store`, sent in the body of `/auth/otp`. The mark does one thing: when the limit of code requests per number (or per number and network address) is used up, a request with a valid mark for that number may still get up to 3 codes in 24 hours (per number, over all its devices). It is no credential: it is accepted by no other endpoint, and a code still goes only to the registered mailbox. It is forgotten 90 days after the last login, and at once when somebody else changes the number or the address or the person is deactivated. The row has no seal (amendment of 2026-12-18): a forged row gives three code requests, not a session.

**7. No stand-in sender in production code.** `LoginCodeSender` keeps one implementation for e-mail (`EmailLoginCodeSender`, ADR-016 amendment of 2026-12-27); `MailCatcherLoginCodeSender`, `deliversToRealPhones()` and `LoginCodeSenderGuard` are removed. `hsp.auth.code-delivery` has the one value `email`. Locally and in CI the mail host is the mail catcher; a strict start refuses a catcher or local host and a mail set-up without encryption, credentials or a valid From address. There is no fixed code and no way to show a code. F-026 adds a second implementation of the port for SMS and amends this ADR again.

| Alternative | Why not |
|---|---|
| Look the person up inside the request, as before, and send afterwards | The address look-up, its hash and the mail limits would run before the answer for some numbers only (F-025 AC-4.3) |
| Show a masked address on the code screen | Tells a stranger that the number is registered, and a part of the address (Q2, default applied) |
| Only cancel open codes at a change, no binding | A code armed between the change and its commit would still work |
| Only the binding, no lock | A session created with a code from the old mailbox could be committed after the change had ended the sessions |
| A login link ("magic link") instead of a code | A link works on any device that opens the mail; the code works only on the screen that asked (out of scope, requirements section 9) |
| The device mark in `localStorage` | Readable by any script on the page |
| A reserve per device | More than 13 code mails a day for one number |

**Consequences.** One more `UPDATE` per code that is really sent (arming). A person who is not logged in and has no address cannot log in; the Society Admin or the operator sets one. Rotating `HSP_AUTH_HASH_KEY` also ends open codes and known devices. **Still possible (defaults applied, product owner to review; written in the F-025 design 7.2):** a Society Admin or the operator can move an account to another mailbox (recorded and told, not prevented); a stranger can keep a person from logging in on a new device for as long as he goes on asking for codes (corrected 2026-12-27 after the security test of F-025; repairs B-089, B-090); everybody who reads a shared mailbox can log in as each of its people.

## Amended 2026-12-28 (Phase 1 fix round, architect): nobody is kept out by a stranger (B-089, B-090, B-095, B-092)
Design: `docs/phases/P1-core/02-design.md` (A-1, A-7, sections 5.4, 5.5). Every rule here rests on a default that is applied and **not approved** (D-5, D-15 to D-17, D-25, D-26).

**1. A device keeps up to 5 marks (changes point 6 of 2026-12-27).** The cookie `hsp_device` and the `deviceMark` of the phone hold a short list of marks, newest first, made and read by the server only; the clients store it as it is. Each mark still belongs to one number. The check runs as one statement with always 5 hashes. Nothing in the database ties the people of one device to each other. When the devices of one person are forgotten, the marks of the others keep working.

**2. "Known" has a second way: an address the operator opened.** The operator command `free-number --mobile --address` opens one number for one network address for 30 minutes (`operator_pass`, keyed hashes only). A request for a code is known when it carries a valid mark for the number or comes from such an address. A known request gets what a known device got before, and nothing more: when the limits of the number are used up it may take from the reserve of the number (3 in 24 hours, over devices and passes together). The pass is no credential: codes go only to the registered mailbox. It ends with the first login. The operator calls back the registered number before he acts (README).

**3. Two of the ten mail places an hour of a mailbox are kept for known requests.** The total stays 10 (F-025 AC-12.4 is unchanged).

**4. What a stranger sees does not change.** The answer of `/auth/otp` and its time are the same for every number, with or without a mark, with or without an open pass; both look-ups always run. A request from an address that was not opened is answered exactly as before the pass.

**5. The proof of an address change (B-092).** F-025 AC-8.7 gives way: the proof of step one lives as long as the code from the new mailbox that was asked for with it. A new address can be named only in the first 15 minutes, so the proof ends after 30 minutes at the latest.

| Alternative | Why not |
|---|---|
| The command resets the counts of the number for everybody | Whoever goes on asking takes the new places at once, and sees from the answers that the number was freed, so that it is registered |
| A code that the operator reads out, or a pass code by mail typed on the login screen | The first breaks "codes go only to the mailbox"; the second needs a new field on the login screen and a count of tries that a stranger can use up |
| A link in a mail that makes the device known | A link in a mail was ruled out in F-025; it does not reach the phone app |
| A mark for each person stored as one shared mark of the device | The database would show which people share a device |
| The screen and the mail show the real time left of the proof | A code asked for late would be valid for a minute or two; the person starts again and uses one of his three starts of the day |

**As built (developer, 2026-12-28, V37), for the review at gate G-2:** the command takes its two values from `HSP_SETUP_MOBILE` and `HSP_SETUP_NETWORK_ADDRESS` like the other commands and not as `--mobile --address`, so that they are in no list of processes. A number is open for one address at a time; the command given again replaces the pass. It refuses a person who may not log in or has no e-mail address. The mark of a person that has ended is left out of the text of the device at the next login, so it takes no place. The phone sends its text with the login too (`deviceMark` in `/auth/login`).

**As built (developer, 2026-12-28, V38, B-092):** a change lives at most 45 minutes: the code to the present address, the proof made with it, the code to the new address, 15 minutes each. After the proof has ended no other new address can be named and no new code can be asked for; a code that was sent before stays valid for its own 15 minutes.

**Still possible (named, not hidden):** somebody on the same network address as the freed person sees for up to 30 minutes that requests for the number work again. A person without a known device who cannot name a stable network address (mobile data) is helped only by trying again on Wi-Fi, or by a new mobile number.

## Ratified and amended 2026-12-28 (architect, before gate G-2 of the P1 fix round)
Design: `docs/phases/P1-core/02-design.md` section 14. Defaults applied and **not approved**: D-38, and the wording of D-26.

**Ratified as built (the two notes "As built" above):** the command takes its values from environment variables (the rule for every operator command now); one address at a time for a number; the command refuses a person a code could not help; an ended mark leaves the text of the device; the phone sends its text with the login. The 30 minutes of a pass are a constant; they become a setting if the product owner changes the figure of D-25.

**6. The pause between two codes never tells of the reserve (B-111; changes F-025 AC-12.1; built 2026-12-28, task T-5.6).** What a request that is not known is answered depends only on rows that every number can have: the general codes of the number, the codes of its network address, the wrong codes of that address. A code from the reserve, a mark and a pass never enter it. So for a request that is not known the 60 seconds count from the last code that did not come from the reserve; for a known request they count from the last code of any kind. Two codes of one number can then be less than 60 seconds apart when exactly one is from the reserve, at most 3 times in 24 hours; every count of F-025 AC-12.1 to 12.4 stays. Before this rule the answer to somebody else could differ for at most a minute after a code from the reserve (Low; it existed since F-025).

| Alternative | Why not |
|---|---|
| Leave it and name it | Allowed for a Low, but "nothing is told" would hold by the odds and not by the build |
| No pause at all for codes from the reserve | A known device could fetch its three mails within seconds, for no gain |
| A made-up pause for numbers nobody has | An answer that must look like a real one breaks with the next change |

**Point 5, said exactly (B-092; the rule is the same).** The proof of step one lives at most 30 minutes **from the moment the code of step one is entered**. That code is valid for 15 minutes before. So a whole change takes at most 45 minutes from its first code, in three steps of at most 15 minutes each. The note "As built … B-092" above describes the design, not a deviation from it.

**Rule for later changes of `/auth/otp`:** a new input to the answer of a request that is not known needs a line here, and `SameAnswerIT` gets a case for it.

## Amended 2026-12-28 (architect, after gate G-2 of the P1 fix round): a change of a login address needs the place of its message
Design: `docs/phases/P1-core/02-design.md` section 15.1 (B-113, default D-41, not approved; it changes D-7 and D-27). Not built yet when this note was written; **built 2026-12-29** (T-6.8, `docs/phases/P1-core/03-dev-notes.md`, "Repairs after gate G-2").

The message to the former mailbox is the one sign a person gets when somebody else changed his login address. So a change of a login address by the person or by a Society Admin is accepted only when that message has its place of the day, today or on one of the next two days; otherwise nothing is changed and the caller reads when to try again. The operator's command is never refused for a place. The rule and its alternatives are in ADR-016 (amendment of the same date, point 7). The steps, the times and the proofs of a change (point 5 and its notes above) do not change, and the answer to a request that is not known (point 6) is not touched.
