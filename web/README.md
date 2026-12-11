# web

Next.js app for the admin and resident portal (`@hsp/web`).

## Screens (F-002, slice A)

| Address    | Screen                                                             |
| ---------- | ------------------------------------------------------------------ |
| `/login`   | S-1 number, S-2 code. `?next=` is the page to open after login     |
| `/welcome` | S-3 first login of an invited person                               |
| `/`        | S-4 home: name, society, roles, menu                               |
| `/people`  | Placeholder behind the permission check; the list comes in slice B |
| `/profile` | S-8 own data, log out, log out of all devices                      |
| `/status`  | S-9 system status (the F-001 starter screen; link on My profile)   |

Everything except `/login` needs a login. The menu comes from one list in `@hsp/shared/auth` (`MENU`), shared with the mobile app.

## Security headers

`src/proxy.ts` (Next 16 name for middleware) sets a content security policy with a nonce per request; `next.config.ts` sets `nosniff`, `Referrer-Policy`, `X-Frame-Options: DENY` and removes `X-Powered-By`. The root layout calls `await connection()`, so every page is made per request and gets the nonce. Without it the scripts would be blocked. Schemas use `z` from `@hsp/shared/validation` (zod without `new Function`); ESLint forbids importing `zod` directly.

## Browser tests (Playwright, F-002)

They run in the installed Google Chrome (no browser download) against the **production build** and a running backend. They use their own database, never `hsp`.

```
# 1. services and a separate database
pnpm infra:up
docker exec hsp-postgres-1 psql -U hsp -d postgres -c "CREATE DATABASE hsp_f002_web"

# 2. the first society and admin (invented data the tests expect)
DB_URL=jdbc:postgresql://localhost:5432/hsp_f002_web HSP_SETUP_SOCIETY_NAME="Green Meadows Society" \
  HSP_SETUP_ADMIN_NAME="Asha Patil" HSP_SETUP_ADMIN_MOBILE=9000000101 pnpm setup:first-society

# 3. the backend on that database (local profile) in one terminal
cd backend && DB_URL=jdbc:postgresql://localhost:5432/hsp_f002_web ./mvnw.cmd spring-boot:run

# 4. the production build of the web app in another terminal
pnpm --filter @hsp/web build && pnpm --filter @hsp/web exec next start -p 3000

# 5. the tests (about 1.5 minutes: one test waits for the 60 seconds between two codes)
pnpm --filter @hsp/web e2e
```

Before each run `e2e/global-setup.ts` puts the test data back (resident `e2e/seed-resident.sql`, admin invited again, no sessions or codes, `e2e/reset.sql`). It talks to the database through `docker exec hsp-postgres-1 psql`; set `E2E_DATABASE`, `E2E_DB_CONTAINER` or `E2E_SKIP_RESET=1` to change that. The login code is read from Mailpit (`e2e/support.ts`, `E2E_MAILPIT_URL`). Screenshots at 1280 and 390 px are written to `docs/features/F-002-authentication-roles/screenshots/`. The tests fail on any CSP violation or console error.
