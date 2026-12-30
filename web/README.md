# web

Next.js app for the admin and resident portal (`@hsp/web`).

## Screens (F-002, slice A)

| Address    | Screen                                                                                                                 |
| ---------- | ---------------------------------------------------------------------------------------------------------------------- |
| `/login`   | S-1 number, S-2 code. `?next=` is the page to open after login                                                         |
| `/welcome` | S-3 first login of an invited person                                                                                   |
| `/`        | S-4 home: name, society, roles, menu                                                                                   |
| `/people`  | S-5 the people of the society (search, filters, paging); `/people/invite` S-6, `/people/[id]` S-7. Needs `PEOPLE_VIEW` |
| `/profile` | S-8 own data, log out, log out of all devices                                                                          |
| `/status`  | S-9 system status (the F-001 starter screen; link on My profile)                                                       |

Everything except `/login` needs a login. The menu comes from one list in `@hsp/shared/auth` (`MENU`), shared with the mobile app.

## Security headers

`src/proxy.ts` (Next 16 name for middleware) sets a content security policy with a nonce per request; `next.config.ts` sets `nosniff`, `Referrer-Policy`, `X-Frame-Options: DENY` and removes `X-Powered-By`. The root layout calls `await connection()`, so every page is made per request and gets the nonce. Without it the scripts would be blocked. Schemas use `z` from `@hsp/shared/validation` (zod without `new Function`); ESLint forbids importing `zod` directly.

## Browser tests (Playwright, F-002)

They run in the installed Google Chrome (no browser download) against the **production build** and a running backend. They use their own database, never `hsp`. The steps below start from a **new, empty database**: the example name is `hsp_f002_web`. If that name exists already, take another new name in every command (for example `hsp_f002_web2`) and set `E2E_DATABASE` to it for step 5. Nothing else has to be prepared by hand: the test people are created by the files in `web/e2e` (see below).

```
# 1. services and a separate database
pnpm infra:up
docker exec hsp-postgres-1 psql -U hsp -d postgres -c "CREATE DATABASE hsp_f002_web"

# 2. the first society and admin (invented data the tests expect)
#    Needs: (a) the backend has started ONCE on this new database, so that Flyway has made the tables (step 3, then stop it and
#    start step 2, or run step 3 first and open a second terminal for this one); (b) SPRING_PROFILES_ACTIVE=local (the dev settings; another profile in your shell, for example prod, makes the command stop), because
#    pnpm setup:first-society runs the backend in the setup mode with them.
SPRING_PROFILES_ACTIVE=local DB_URL=jdbc:postgresql://localhost:5432/hsp_f002_web HSP_SETUP_SOCIETY_NAME="Green Meadows Society" \
  HSP_SETUP_ADMIN_NAME="Asha Patil" HSP_SETUP_ADMIN_MOBILE=9000000101 HSP_SETUP_ADMIN_EMAIL=u9000000101@example.in pnpm setup:first-society

# 3. the backend on that database (local profile) in one terminal
cd backend && DB_URL=jdbc:postgresql://localhost:5432/hsp_f002_web ./mvnw.cmd spring-boot:run

# 4. the production build of the web app in another terminal
pnpm --filter @hsp/web build && pnpm --filter @hsp/web exec next start -p 3000

# 5. the tests (about 6 to 8 minutes on a small local computer: one test waits for the 60 seconds between two codes)
pnpm --filter @hsp/web e2e
```

F-024: the backend runs as the application role `hsp_app` (row-level security); on a volume from before F-024 run `pnpm db:app-role` once (root README, "Database users"). The e2e helpers (`e2e/db.ts`, `global-setup.ts`, the seed and reset SQL) keep using `psql -U hsp`, the table owner, on purpose: set-up and reset work across societies. Nothing else changes.

Before each run `e2e/global-setup.ts` creates the test people that are missing (the resident Ravi Kulkarni `9000000102` from `e2e/seed-resident.sql`, the six "QA Person 201" to "QA Person 206" with `9000000201` to `9000000206` from `e2e/seed-qa-people.sql`) and puts the data back (admin invited again, no sessions, no codes, no wrong-code records, no codes counted per mailbox: `e2e/reset.sql`). The login limits per number and per address therefore start from zero in every run. It talks to the database through `docker exec hsp-postgres-1 psql`; set `E2E_DATABASE`, `E2E_DB_CONTAINER` or `E2E_SKIP_RESET=1` to change that. The login code is read from Mailpit at the registered address of the person (F-025; `e2e/support.ts`, `E2E_MAILPIT_URL`): every test person has the invented address `u<10 digits>@example.in` (`emailOf`). A test that needs another address sets it with `setAddress` after the login and gives the usual one back. `reset.sql` and `clearLoginLimits` also forget the codes counted per mailbox (10 an hour). Screenshots at 1280 and 390 px are written to the git-ignored folder `web/e2e-screenshots/` (F-003/BUG-4: a normal run never touches the evidence of a signed-off feature). To collect them for a feature on purpose, set `E2E_SCREENSHOT_DIR` to its screenshots folder and run only that feature's specs (every spec writes there). The tests fail on any CSP violation or console error.

### Pictures of the main screens in Hindi and Marathi

`pnpm --filter @hsp/web e2e:pictures` (B-024) uses the same running stack and the same variables. It makes invented data, takes every main screen in both languages at 1280 and 390 px into `web/e2e-screenshots/pictures/<hi|mr>/<width>/`, and prints what a reader should not have to find: raw text keys, words cut in two, texts that do not fit, words in Latin letters. It is a tool and no test: CI does not run it. Set `E2E_PICTURES_DIR` to write into a phase folder on purpose; look at every picture before you commit it, the repository is public.

### Browser tests in CI (B-009, F-003)

The jobs `e2e-1`, `e2e-2` and `e2e-3` of `.github/workflows/ci.yml` run the same tests on every push, a third of the files each (`--shard=1/3` to `3/3`), in parallel with the other jobs: PostgreSQL and Mailpit from `compose.yaml` (`docker compose up -d --wait postgres mailpit`, the same pinned images), a new database `hsp_e2e_ci` (never `hsp`), the backend jar with the `local` profile after the first-society command with the README values, the production build of the web app with `next start`, then `pnpm --filter @hsp/web e2e --shard=…` in the Chrome that the runner has installed (`channel: 'chrome'`). With `CI=true` a failed test keeps its trace and a screenshot; the job uploads `web/test-results`, `backend.log` and `web.log` as the artifact `e2e-1-failure` (or `-2-`, `-3-`). To see a trace: download the artifact and run `pnpm exec playwright show-trace <trace.zip>`. The time limit of the job is 30 minutes.
