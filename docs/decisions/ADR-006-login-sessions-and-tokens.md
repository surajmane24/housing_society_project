# ADR-006: Login sessions and tokens
**Status:** Accepted · **Date:** 2026-12-11 · **Author:** architect · **Feature:** F-002

## Context
The stack fixes "Spring Security, JWT + refresh tokens". F-002 adds four demands that a plain JWT setup does not meet together:
- Logout, deactivation, number change and role change work with the **next request** (BR-9).
- No page script can read the renewal token on web (AC-2.8).
- Two tabs may renew at the same moment (AC-2.2), but a renewal token that is used again later ends the session (AC-2.6).
- Web (`:3000`) and API (`:8080`) are different origins.

## Decision
1. **Session row in the database.** Each login creates a `login_session`. It is the truth; the tokens only point to it.
2. **Access token:** JWT, HS256, 10 minutes, claims `iss=hsp`, `sub` (person id), `sid` (session id), `iat`, `exp`. It holds **no roles, no society and no personal data**. Every request loads session, member, roles and status from the database by `sid`. No cache.
3. **Renewal token:** opaque, 256 random bits, stored only as SHA-256. Each use returns a new one and marks the old one used (rotation).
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
- A thief who uses a stolen renewal token within 30 seconds of its real use is not detected by rotation. Accepted: "Log out of all devices", deactivation and the 90-day limit still work.
