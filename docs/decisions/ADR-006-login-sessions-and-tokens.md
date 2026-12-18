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
