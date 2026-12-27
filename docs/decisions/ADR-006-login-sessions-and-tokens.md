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
