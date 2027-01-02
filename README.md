# HSP: Housing Society Platform

[![CI](https://github.com/surajmane24/housing_society_project/actions/workflows/ci.yml/badge.svg)](https://github.com/surajmane24/housing_society_project/actions/workflows/ci.yml)

A platform where a housing society's committee manages money, communication and daily operations, and where
residents pay dues, raise issues and get updates. Web, Android and iOS, on one Java API.

Full scope and phases: [`docs/PROJECT_PLAN.md`](docs/PROJECT_PLAN.md). Team rules: [`CLAUDE.md`](CLAUDE.md).

## Repository layout

| Folder             | What it is                                                                                            |
| ------------------ | ----------------------------------------------------------------------------------------------------- |
| `backend/`         | Spring Boot API (Java 21, PostgreSQL 16, Flyway)                                                      |
| `web/`             | Next.js admin and resident portal                                                                     |
| `mobile/`          | Expo app for Android and iOS                                                                          |
| `packages/shared/` | TypeScript shared by web and mobile (API client, validation, i18n, formatting)                        |
| `tools/`           | Tools for the team: [`load-test`](tools/load-test/README.md) (memory of a server while people upload) |
| `docs/`            | Plan, architecture, decisions (ADRs), feature folders                                                 |

## Prerequisites

| Tool              | Version                                                  | Check           |
| ----------------- | -------------------------------------------------------- | --------------- |
| Git               | 2.40 or later                                            | `git --version` |
| Docker Desktop    | recent, running                                          | `docker ps`     |
| Java (JDK)        | 21                                                       | `java -version` |
| Node.js           | 24 LTS (see `.nvmrc`)                                    | `node -v`       |
| pnpm              | 10 (`corepack enable` or `npm i -g pnpm@10`)             | `pnpm -v`       |
| Mobile (optional) | Android Studio emulator, or a phone with the Expo Go app |                 |

Maven is not needed: the backend has its own wrapper. Run it from the `backend` folder; the file depends on your shell:

| Shell                     | Wrapper command |
| ------------------------- | --------------- |
| macOS / Linux (bash, zsh) | `./mvnw`        |
| PowerShell or cmd         | `.\mvnw.cmd`    |
| Git Bash on Windows       | `./mvnw.cmd`    |

On Windows use `mvnw.cmd` in every shell, Git Bash included. The script `mvnw` is for macOS and Linux only.

## Configuration

Copy `.env.example` to `.env`. Every value in it is a LOCAL ONLY default. `.env` is git-ignored.

```
# bash / macOS / Linux
cp .env.example .env
# PowerShell
Copy-Item .env.example .env
```

### Push notifications (F-010)

Local, test, dev and CI need no Firebase or Apple account: `HSP_PUSH_MODE=recording` (the default of the `local` and `dev`
profiles) keeps every push in memory. Staging and production use `HSP_PUSH_MODE=providers` (the default without a profile) and
refuse to start with `recording`. Settings, all from the environment, never in git:

| Setting                    | What                                                                         |
| -------------------------- | ---------------------------------------------------------------------------- |
| `HSP_PUSH_MODE`            | `recording` or `providers`                                                   |
| `HSP_FCM_CREDENTIALS_FILE` | path of the Firebase service-account JSON file (Android pushes, FCM HTTP v1) |
| `HSP_FCM_PROJECT_ID`       | optional; else `project_id` of that file                                     |
| `HSP_APNS_KEY_FILE`        | path of the Apple `.p8` push key (iOS pushes, APNs token authentication)     |
| `HSP_APNS_KEY_ID`          | the key id of that key                                                       |
| `HSP_APNS_TEAM_ID`         | the Apple developer team id                                                  |
| `HSP_APNS_TOPIC`           | the app's bundle id                                                          |
| `HSP_APNS_PRODUCTION`      | `true` for the production APNs host; else the sandbox                        |

A provider without its settings is off: the server starts, and pushes to its phones are "Not set up". Real pushes on a phone need
an EAS development build (device check DC-10).

### File storage (F-007, ADR-017)

Uploaded files (bills of expenses, files of notices, photos of complaints) live in one private bucket of any S3-compatible server. Locally that
is the `s3` service of `compose.yaml`, and the backend makes the bucket `hsp-local` at its first start. Staging and production need:

| Setting                            | What                                                                   |
| ---------------------------------- | ---------------------------------------------------------------------- |
| `S3_ENDPOINT`                      | address, `https://` only                                               |
| `S3_REGION`                        | region of the bucket                                                   |
| `S3_BUCKET`                        | name of the bucket; the operator makes it, the server never does       |
| `S3_ACCESS_KEY`, `S3_SECRET_KEY`   | keys that can only use this bucket (the secret at least 16 characters) |
| `HSP_STORAGE_IMAGE_MAX_CONCURRENT` | pictures worked on at the same time, 1 to 8 (default 2)                |
| `MALLOC_ARENA_MAX`                 | `2`; on Linux the server refuses to start without it (see Memory)      |

- **The bucket:** private (no public policy), **without versioning** (old versions would outlive a delete), encryption at rest on. The
  keys need `s3:ListBucket`, `s3:GetObject`, `s3:PutObject`, `s3:DeleteObject` and `s3:GetBucketVersioning`. The server checks the
  bucket at every start and stops when it is missing, refused, public or versioned. When the storage does not answer at all, the
  server starts and only files are "not available".
- **Memory:** give the server **the Java heap + 1,200 MB**, for example a container of 1,712 MB with `-Xmx512m`, and **set the
  environment variable `MALLOC_ARENA_MAX=2`** for the server process on Linux. It **must** be set: without it the same server was stopped
  (out of memory) after about 40 seconds of uploads without a pause. Outside local, dev and test the server
  **refuses to start** on Linux when it is missing, not a number or above 2 (the operator commands, for example `setup`, `change-mobile` and `change-email`, run without it).
  Measured on 26 December 2026 with uploads without a pause for 120 minutes at three addresses (expenses, notices, complaints), two
  pictures at a time: highest use 1,363 MB of 1,712, no steady growth found. A run of the day before at 1,562 MB reached 1,402 MB, too close to
  its mark of 90 %, so the older figure of heap + 1,050 MB is replaced. The heaviest picture that is accepted needs about 145 MB outside
  the heap, two about 290 MB (ADR-017, amendment A). How it is measured: `tools/load-test/README.md`. Another heap size or more than two pictures at a time was not measured.
- **Java:** the server needs a full JRE with the module `java.desktop` (for pictures); a "minimal" image without it does not work.
- **Backup:** the database has only the list of files; back up the bucket too. Files deleted in HSP must also leave the backups.
- **Log lines to watch:** `File storage: bucket ... is ready` at the start; `File storage: it cannot be reached`;
  `File purge: ... removed files are still in the storage after more than 23 hours` (the promise "gone within 24 hours" is at risk).

### Exports (F-012, ADR-018)

The two reports and the dues list can be saved as Excel (`.xlsx`) and PDF, the payments, the expenses and the list of flats as Excel only. A file is made when it is asked for, sent once and kept nowhere.

- **Limits:** one file of a person at a time, 30 in an hour (counted in the table `export_attempt`, shared by all servers, emptied after 24
  hours by the job that also deletes old files), and `HSP_EXPORT_MAX_CONCURRENT` files at the same moment on one server (default 2); the next
  person waits up to 10 seconds and then reads "Please try again in a minute" (429). A PDF has at most 2,000 rows, a dues file 10,000, a payments
  file 50,000 (both days needed, at most 366 days apart), an expenses file 20,000 (a month or a
  financial year needed).
- **Measured on a development laptop on battery, 26 December 2026.** Heap: the smallest `-Xmx` that was tried and was enough for a program
  that only makes this file.
- **Excel, not CSV:** in the Excel file every text is safe and shown as it was typed. A file that a person saves as CSV loses this protection for every text, because
  a CSV file cannot say "this is a text": a spreadsheet can then run a text that starts with `=`, `+`, `-` or `@`.
- **Memory of the server:** heap + 1,200 MB (see [File storage](#file-storage-f-007-adr-017)) is enough with exports too. Measured on 26 December 2026: two of the
  largest files at a time, without a pause, for 15 minutes beside uploads without a pause: highest use 1,391 MB of 1,712 (81 %), no error 500. The files then
  took up to 55 seconds, and very large pictures (50 megapixels) were mostly refused, because the server had too little processor time for both. More than
  two exports at a time were not measured; repeat the run of `tools/load-test/README.md` ("With exports") before you raise `HSP_EXPORT_MAX_CONCURRENT`.

| Largest file                                         | Size       | Time      | Heap         |
| ---------------------------------------------------- | ---------- | --------- | ------------ |
| Dues list, Excel, 10,000 rows                        | 371 KB     | 0.7 s     | 20 MB        |
| Dues list, PDF, 2,000 rows, Latin names              | 275 KB     | 0.2 s     | see below    |
| Dues list, PDF, 2,000 rows, long names in Devanagari | 288 KB     | 9 to 10 s | 24 MB        |
| Report of a year or of the complaints                | 4 to 26 KB | under 1 s | not measured |
| Payments, Excel, 50,000 rows with long texts         | 4.2 MB     | 16 s      | 20 MB        |
| Expenses, Excel, 20,000 rows with long texts         | 1.4 MB     | 3 s       | 16 MB        |

The payments and expenses rows were measured on mains power: size and time with a real server (`-Xmx512m`) and database, heap with the program that only makes the
file. Two payments files of 50,000 rows at once were made with a heap of 32 MB.

Two of the Excel files of the dues list at once, and two of the PDFs with Latin names at once, were made with a heap of 32 MB.

- **Log line:** `Export DUES PDF: 2000 rows, 508 ms, 183908 bytes`. Who made it and with which filters stands in the audit log (`EXPORT`),
  without a name, an amount or the search text.

### Bank statements (F-012.1, ADR-020)

Who may record payments uploads the statement of the society's bank account (`.xlsx` or `.csv`), HSP finds the flat of each line with money in, and a person records the payments.
Nothing is recorded by itself, and money out is not kept.

- **Sizes:** a file has at most 5 MB (`HSP_STATEMENT_MAX_BYTES`), 5,000 rows and 40 columns. The other settings, `hsp.statements.*`, stand with their reasons in
  `application.yml`. How often a person may send a file, match and record: [Limits for heavy requests](#limits-for-heavy-requests-b-004). The proxy of `infra/server` lets them through.
- **Memory:** one file is read at a time on each server (`hsp.statements.reads-at-a-time`); the next person waits 10 seconds and is then asked to try again (429). The largest allowed
  file fits into the heap of 512 MB that a server needs anyway. Measure again before you raise one of these sizes or read more files at the same moment.
- **What is kept:** never the file. Of each line with money in: date, amount, reference, bank text, payer and UPI ID. These belong to people who are often no users of HSP, so they are in no log,
  no audit row and no message, and only who may record payments sees them.
- **How long:** the job `StatementCleanupJob` (04:15 India time) deletes bank text, payer and UPI ID 12 months after the upload, or when the statement is deleted; date, amount, reference and
  receipt stay. A remembered payer is forgotten when he was not used for 24 months or his flat was deleted. **At least one server must run its jobs.** Deleted texts must also leave the backups.
- **What "Check" means for the treasurer:** HSP ticks a line only when it can say of every part of the bank text what it is. "The bank text holds more that HSP cannot read for sure" means: the
  flat beside it is a good guess, but something else stands there (a second number, another wing, a cut part). Read the text and choose the flat. The same for "money came back": a return or a refund is no
  payment of a flat. "The reference is almost the same" means: open the receipt first, the money may be in the books already. Zeros in front of a reference make no difference, in a statement and in
  the payment form.
- **The key:** HSP recognises a line and a payer by a keyed hash, made with `HSP_AUTH_HASH_KEY`. When that key is changed, lines of an overlapping period are added a second time and remembered
  payers are no longer found. Money that is recorded stays protected by its reference: such a line is "Already recorded" or "Check". Change the key only when you must, and tell the treasurer.
- **Another reference column:** the same happens for the rows of an overlapping period when the treasurer chooses another column for the reference. "0 lines were already known" for a period
  that was uploaded before is the sign; stop there and choose the former column.
- **A recording that stopped** (page closed, server restarted) has recorded every line completely or not at all. Open the statement and press "Record" again: nothing is recorded twice.

### Complaints (F-009)

- **Who sees a complaint:** the person who raised it, while he has a current link to the flat (for a common area: to any flat), and the
  handlers (Society Admin, Committee member). Nobody else of the same flat, and not the Treasurer.
- **One job does everything that only time brings** (`ComplaintClockJob`, every 5 minutes and 2 minutes after a start): it closes a complaint 7
  days after "Resolved", sends the reminders and the Monday summary, and takes the photos away 12 months after closing. After a stop it does
  what was missed; two servers at once do nothing twice. Settings, both optional: `hsp.complaint.clock-cron` (Spring cron, zone Asia/Kolkata,
  default `0 */5 * * * *`) and `hsp.complaint.clock-enabled=false`, which switches the job off on a server. **At least one server must run it.**
- A complaint that fails in every run is left out, and the log has an error for it every 5 minutes. After 12 runs in a row (an hour) the operator is warned: [Warnings to the operator](#warnings-to-the-operator-b-073).
- Residents attach JPEG and PNG only, no PDF, also with the [virus check of PDFs](#virus-check-of-pdfs-b-065) (decision D-6).

## Install dependencies

```
pnpm install
```

## Start local services

Needs Docker Desktop running. From the repository root:

```
pnpm infra:up      # starts PostgreSQL 16, S3-compatible storage and Mailpit, waits until all are healthy
pnpm infra:down    # stops them (data is kept in Docker volumes)
```

(The same works in PowerShell, cmd and bash. Without pnpm: `docker compose up -d --wait`.)

| Service                | Address                                           | Notes                                                                        |
| ---------------------- | ------------------------------------------------- | ---------------------------------------------------------------------------- |
| PostgreSQL 16          | `localhost:5432`                                  | database, user and password from `.env`                                      |
| S3 storage (SeaweedFS) | `http://localhost:9000`                           | master UI on `http://localhost:9001`; keys `S3_ACCESS_KEY` / `S3_SECRET_KEY` |
| Mailpit                | SMTP `localhost:1025`, UI `http://localhost:8025` | catches all local mail                                                       |

### Database users (F-024, row-level security)

The database has two users:

| User                                  | Variables                                | Used by                                                                 |
| ------------------------------------- | ---------------------------------------- | ----------------------------------------------------------------------- |
| Table owner `hsp` (= `POSTGRES_USER`) | `DB_OWNER_USERNAME`, `DB_OWNER_PASSWORD` | Flyway at start-up, the end-to-end test helpers, `psql`                 |
| Application role `hsp_app`            | `DB_USERNAME`, `DB_PASSWORD`             | the running backend; it owns nothing and is bound by row-level security |

- **New volume** (first `pnpm infra:up`, or after `docker compose down -v`): nothing to do, the role is created automatically by `infra/postgres/initdb/10-hsp-app-role.sh`.
- **Existing volume from before F-024** (the init folder does not run on existing data): copy the four `DB_` lines from `.env.example` into your `.env`, run `pnpm infra:up` (recreates the container with the script mounted; data is kept) and then `pnpm db:app-role` once. It is safe to run again. Then start the backend. The backend refuses to start with `DB_USERNAME=hsp` (the owner) and the message points here.
- **Existing volume at V12** (rework SEC-1): the backend start applies V13 (no temporary tables for `hsp_app`, session seals); nothing to run by hand. Everybody logs in again once (sessions before V13 have no seal).
- **A server:** three users, and the running application gets the name and password of the application role only: [Server](#server-b-004-b-030).

### Troubleshooting

- **"Cannot connect to the Docker daemon"**: start Docker Desktop and wait until it says it is running.
- **"port is already allocated"**: another program uses that port. Set a different `POSTGRES_PORT`, `S3_API_PORT`, `S3_CONSOLE_PORT`, `MAIL_SMTP_PORT` or `MAIL_UI_PORT` in `.env` and run `pnpm infra:up` again. If you change `POSTGRES_PORT`, change the port inside `DB_URL` too.
- **Windows firewall prompt**: allow Docker Desktop on private networks.
- **Start from scratch** (deletes local data): `docker compose down -v`.

## Run the backend

Needs the local services (above) and Java 21. From the repository root:

```
cd backend
./mvnw spring-boot:run        # macOS / Linux
.\mvnw.cmd spring-boot:run    # PowerShell or cmd
./mvnw.cmd spring-boot:run    # Git Bash on Windows
```

(Run the one line for your shell.)

`spring-boot:run` starts the `local` profile (set in `backend/pom.xml`); it reads `../.env`. The built jar has **no default profile**: without `SPRING_PROFILES_ACTIVE` it counts as strict and refuses to start with missing or weak settings (the reasons are printed). Check it: <http://localhost:8080/actuator/health> should answer `{"status":"UP",...}`.
Profiles: `SPRING_PROFILES_ACTIVE` = `local` | `test` | `dev` | `staging` | `prod`. Every value except the `local` defaults comes from environment variables (see `.env.example`). In `staging` and `prod` the API docs are switched off.
API docs (local, dev, test only): <http://localhost:8080/swagger-ui.html>.

Database connections (B-046): `HSP_DB_POOL_SIZE` is the number of connections of one server (default 20; all servers together must stay below `max_connections` of PostgreSQL, 100 by default). `HSP_DB_STATEMENT_TIMEOUT` stops a single statement (default `60s`; an export has its own limit of 120 seconds). Never set a time limit on the database role: the start is refused then.

### Limits for heavy requests (B-004)

One person cannot slow the server down for the others. The counts are in the database, so they hold after a restart and for all servers together. A refusal is 429 `RATE_LIMITED` with `Retry-After`; it is in the audit log once for each window (`REQUEST_LIMIT_REACHED`). A limit counts only people who have the permission.

| Setting                                                                               | Default   | Counts                                                                                                            |
| ------------------------------------------------------------------------------------- | --------- | ----------------------------------------------------------------------------------------------------------------- |
| `HSP_LIMIT_IMPORT_PREVIEW`, `HSP_LIMIT_IMPORT_PREVIEW_SOCIETY`                        | 20, 60    | previews of the flat import: a person in 10 minutes, a society in 1 h                                             |
| `HSP_LIMIT_IMPORT`, `HSP_LIMIT_IMPORT_SOCIETY`                                        | 10, 30    | flat imports, the same                                                                                            |
| `HSP_LIMIT_IMPORT_ERROR_FILE`, `HSP_LIMIT_IMPORT_ERROR_FILE_SOCIETY`                  | 20, 60    | files with the errors of an import, the same                                                                      |
| `HSP_LIMIT_BILL_RUN_PREVIEW`                                                          | 6         | previews of a bill run: a person in a minute                                                                      |
| `HSP_LIMIT_REMINDER_PREVIEW`, `HSP_LIMIT_REMINDER_SEND`                               | 6, 6      | bulk reminders: a person in a minute; a society sends one at a time (409 `REMINDERS_BUSY`)                        |
| `HSP_LIMIT_STATEMENT_FILE`, `HSP_LIMIT_STATEMENT_FILE_SOCIETY`                        | 60, 240   | bank statement files, looked at or saved (one statement needs two): a person in 1 h, a society in 1 h             |
| `HSP_LIMIT_STATEMENT_ROWS`                                                            | 120       | a changed column in the upload of a statement: a person in 10 minutes                                             |
| `HSP_LIMIT_STATEMENT_MATCH`, `HSP_LIMIT_STATEMENT_RECORD`                             | 20, 10    | matching a statement again; starts of "Record": a person in a minute                                              |
| `HSP_LIMIT_READS`                                                                     | 120       | dashboard and reports together: a person in a minute                                                              |
| `HSP_LIMIT_SESSION_RENEWED_AGAIN`                                                     | 60        | audit rows of one person in an hour; nothing is refused                                                           |
| `HSP_LIMIT_HEAVY_PICTURE`                                                             | 5         | pictures of a person in an hour that ended at the time limit of the server; then no further picture for that hour |
| `HSP_LIMIT_REQUESTS_RUNNING`, `HSP_LIMIT_REQUESTS_WAITING`, `HSP_LIMIT_REQUESTS_WAIT` | 4, 46, 5s | requests of one caller at the same moment on one server: at work, waiting for their turn, and the longest wait    |
| `HSP_LIMIT_UPLOADS_AT_A_TIME`, `HSP_LIMIT_DOWNLOADS_AT_A_TIME`                        | 3, 8      | files of one caller at the same moment on one server                                                              |
| `HSP_LIMIT_SOCIETY_WAITS`                                                             | 3         | changes of one society that wait for each other on one server                                                     |
| `HSP_WEB_JSON_MAX_BYTES`                                                              | 65536     | bytes of a request without a file (413 `REQUEST_TOO_LARGE`)                                                       |
| `HSP_WEB_JSON_LARGE_MAX_BYTES`                                                        | 1048576   | the same for the addresses with one row for every flat (`hsp.web.json-large-paths`)                               |
| `HSP_WEB_JSON_MAX_STRING`                                                             | 20000     | characters of one text in a request (400)                                                                         |

`HSP_NOTICE_NORMAL_PER_DAY` (default 20, from 1 to 200) is the number of normal notices a society can publish in 24 hours (B-067). Urgent notices have their own 3.

In staging and production the start is refused when a limit is 0 or more than 10 times its default. The figures are defaults: product owner to review (D-30).

The last places in the table are different (B-107, B-120): they are counted in the memory of one server, before the login check and before a database connection is taken. A caller is the person of a valid login; without one it is the network address, as the proxy reports it. The next request of the caller is answered 429 with `limit` `requests-at-a-time` or `file-transfers`, the next change of the society with `society-busy` (bills: `BILLING_BUSY`). The app asks again by itself when it was reading, never when something was to be changed. The three figures of one caller together may be three quarters of `HSP_DB_POOL_SIZE` at most, else the start is refused (staging and production). A refused caller has one line `WARN` in the log, at most once in 10 minutes: the ids of the person and the session, or a hash of the address. Defaults D-36 and D-46 to D-48: product owner to review.

## E-mail settings (F-010)

The notification service sends e-mail through SMTP. Locally every mail goes to Mailpit (<http://localhost:8025>) and nothing leaves your machine. Settings come from environment variables only:

| Variable                              | Meaning                                                                                                                                                                                                         | Default                                         |
| ------------------------------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ----------------------------------------------- |
| `HSP_CODE_DELIVERY`                   | how login codes are sent; the only value is `email` (F-025)                                                                                                                                                     | empty (`email` in `local` and `dev`)            |
| `HSP_MAIL_ENABLED`                    | switches e-mail on; off means every e-mail is skipped with "switched off"                                                                                                                                       | `false` (`true` in `local` and `dev`)           |
| `HSP_MAIL_FROM`                       | the From address (must be valid)                                                                                                                                                                                | empty                                           |
| `HSP_MAIL_LOGIN_PER_DAY`              | most login codes per day                                                                                                                                                                                        | `1000`                                          |
| `HSP_MAIL_ACCOUNT_PER_DAY`            | most other account mails per day: confirmation codes, the message to a new address, the test message                                                                                                            | `160`                                           |
| `HSP_MAIL_CHANGED_PER_DAY`            | most messages to the mailbox a person had, when his login address changed. One more has its place on one of the next two days; without one the address is not changed (B-091, B-113)                            | `40`                                            |
| `HSP_MAIL_OTHER_PER_DAY`              | most other e-mails per day: bills, reminders, notices, complaints; the old name `HSP_MAIL_DAILY_LIMIT` still works                                                                                              | `2000`                                          |
| `HSP_NOTIFICATION_LANGUAGES`          | languages whose notification texts are sent; others get English (hi and mr approved by the product owner 2026-12-21, Q11)                                                                                       | `en,hi,mr`                                      |
| `HSP_NOTIFICATION_UNAPPROVED_BUNDLES` | text bundles whose Hindi and Marathi texts are drafts; their mails go out in English                                                                                                                            | `notifications-f025,notifications-p1`           |
| `HSP_NOTIFICATION_DISPATCH_QUEUE`     | codes for an address and test messages that may wait or be sent at the same moment on one server; the next one is answered with "The server is busy sending messages" (B-046). Login codes have their own queue | `200`                                           |
| `MAIL_HOST`, `MAIL_SMTP_PORT`         | the SMTP server (staging, production)                                                                                                                                                                           | `MAIL_SMTP_PORT` 587                            |
| `MAIL_USERNAME`, `MAIL_PASSWORD`      | SMTP login (secrets, never commit)                                                                                                                                                                              | empty                                           |
| `MAIL_SMTP_STARTTLS_REQUIRED`         | staging, production: refuse to send when the server offers no STARTTLS                                                                                                                                          | `true` (never set `false` for a real mail host) |

The four daily limits are separate: a bill run never uses the places of the login codes. Their sum must fit the plan of your mail provider. With more than one society, each society gets only its share of each limit: the limit divided by the active societies, at least 200 login codes, 200 other e-mails, 20 account mails and 5 messages to a former address. E-mails over a limit are skipped for the day and show "daily limit" or "limit of this society" in the notification log. This also holds for the payments of a bank statement: each recorded line sends the usual message, so a first upload of several months can use up the e-mails of the society for that day; the payments are recorded all the same and every resident still finds the message in the app, but the skipped e-mails are not sent later. Two are different (B-091): a code for a change of an address is refused at once ("please try again in …"), and the message to a former address waits and goes out just after midnight, for at most 3 days. The server log warns at 80 % and at the limit, and shows the four limits at the start. One mailbox gets at most 3 confirmation codes an hour, whoever asks. More settings: `hsp.notification.email.limits.*` in `application.yml`.

**Login codes go by e-mail (F-025), so staging and production start only with a complete mail set-up:** `HSP_CODE_DELIVERY=email`, `HSP_MAIL_ENABLED=true`, a valid `HSP_MAIL_FROM`, `MAIL_HOST`, `MAIL_USERNAME`, `MAIL_PASSWORD`, and an encrypted connection. The message names every missing variable and no value. A name of a mail host that is not found does not stop the start; the log then says "login codes cannot be sent: mail host not found". The check looks at settings only: a start that passes is not a permission to open the server to other people.

In staging and production the mail connection must be encrypted with STARTTLS (`mail.smtp.starttls.required`) and the certificate must name the mail host (`mail.smtp.ssl.checkserveridentity`, always on). The worker settings `hsp.notification.lease` (default 2 minutes) and `hsp.notification.send-wait` (default 30 s) must keep `lease > 2 × send-wait`, else the server refuses to start.

Staging and production refuse to start when the mail host is a local catcher: by name (`localhost` and any `*.localhost`, `mailpit`, `mailhog`, `host.docker.internal`; case, a trailing dot and IPv6 brackets do not matter) or because it resolves to a loopback (`127.0.0.0/8`, `::1`), any-local (`0.0.0.0`, `::`) or link-local (`169.254.0.0/16`, `fe80::/10`) address. A relay on a private network (for example `10.x`) is allowed; a name that does not resolve at start does not stop the start (the mails then fail; an error line says so). The message never repeats the host. The start-up log shows one line, "Notification channels: in-app on, e-mail ..., push ...". E-mail is sent only to addresses the person has confirmed, in the profile or by a login with a code; login codes and the confirmation code also go to an address that is not confirmed yet.

## Mail provider (F-025)

Login codes go by e-mail, so without a mail provider nobody can log in on a server. Which provider and which sender domain is a decision of the product owner (Q18, open). Nothing in HSP depends on one provider: any SMTP service with STARTTLS works.

**1. Settings the provider needs.** `HSP_CODE_DELIVERY=email`, `HSP_MAIL_ENABLED=true`, `HSP_MAIL_FROM` (an address of your own domain), `MAIL_HOST`, `MAIL_SMTP_PORT` (587), `MAIL_USERNAME`, `MAIL_PASSWORD`; `MAIL_SMTP_STARTTLS_REQUIRED` stays `true`. The table is in [E-mail settings](#e-mail-settings-f-010). User name and password are secrets: environment only.

**2. The four daily limits.** They are separate, so bills never use up the login codes. Their sum must fit the plan of the provider (OC-3).

| Class   | Setting                    | Default | What counts                                                                                             |
| ------- | -------------------------- | ------- | ------------------------------------------------------------------------------------------------------- |
| LOGIN   | `HSP_MAIL_LOGIN_PER_DAY`   | 1,000   | login codes                                                                                             |
| ACCOUNT | `HSP_MAIL_ACCOUNT_PER_DAY` | 160     | confirmation codes, the message to a new address, the test message                                      |
| CHANGED | `HSP_MAIL_CHANGED_PER_DAY` | 40      | the message to the mailbox a person had (today or on one of the next two days; else nothing is changed) |
| OTHER   | `HSP_MAIL_OTHER_PER_DAY`   | 2,000   | bills, reminders, notices, complaints                                                                   |

Warnings to the operator have a class of their own with 20 mails a day (`OPERATOR`, no setting).

**3. The log lines of these limits, and what the operator does.** Each appears at most once a day for each class and server. A day ends at midnight in India.

| Line in the log                                                             | What to do                                                                                                                                                                                                                                                                                                                                                  |
| --------------------------------------------------------------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `80 % of the daily e-mail limit of … is used for the class …`               | Look whether the day is a special one (a bill run, a new society). If it comes often, raise the limit of the class, up to the plan of the provider                                                                                                                                                                                                          |
| `The daily e-mail limit of … is reached for the class …`                    | Mails of this class are skipped until midnight (`CHANGED`: they wait until then). For `LOGIN` **no new login is possible in any society**: raise the limit now and start the server again. People who are logged in notice nothing                                                                                                                          |
| `The society … has used its share of … e-mails of the class … for today: …` | Only this society is affected. For `LOGIN` nobody of it can log in anew until midnight, and nobody there is told: **tell its Society Admin.** Ask whether so many people really logged in. If not, somebody asks for codes for numbers of this society: look for the lines about many wrong codes, find the source at the proxy and block it (see "Server") |

**4. Records of the sender domain (OC-2).** In the DNS of the domain of `HSP_MAIL_FROM`: **SPF** (names the provider as allowed sender), **DKIM** (the key of the provider, so that each mail is signed) and **DMARC** (what a mailbox does with a mail that fails; begin with `p=none` and read the reports, then `quarantine`). Without them the codes end in the spam folder or are refused. The provider shows the exact records.

**5. First test.** `pnpm setup:mail-check` sends one mail without a code. "Accepted" means that the provider took it, not that it arrived.

**6. Open checks with a real provider. None of them was run. They are not passed until somebody ran them.**

| ID   | Check                                                                                                                                                | State   |
| ---- | ---------------------------------------------------------------------------------------------------------------------------------------------------- | ------- |
| OC-1 | A code mail arrives in the inbox (not the spam folder) of at least three common mailbox services within 60 seconds                                   | not run |
| OC-2 | The sender domain passes SPF, DKIM and DMARC for mails sent by the provider                                                                          | not run |
| OC-3 | The provider's limits per day and per hour are at least the sum of the four daily limits; the limits are set to fit the plan                         | not run |
| OC-4 | What the provider answers for an address that does not exist, and whether HSP learns of a mail that came back later (HSP does not read such answers) | not run |
| OC-5 | A full login on a computer with a code from a real mailbox                                                                                           | not run |
| OC-6 | Hindi and Marathi mails show correctly (subject and text) in real mail programs                                                                      | not run |
| OC-7 | The provider's contract: where mails are stored, for how long, who can read them; for the product owner and his legal adviser                        | not run |
| OC-8 | The encrypted connection to the provider works with its real certificate, and a wrong certificate is refused                                         | not run |

## Before any server (kept by hand)

The start-up check looks at settings only. **A server that starts is not a permission to let other people reach it.** The state of each point is in `docs/PROJECT_PLAN.md`; the Manager confirms the list in the Phase 1 phase-end checks.

**Before other people can reach a server:**

- B-004: the TLS proxy, HSTS, the real address of the caller and the limits behind it are built and tested with a certificate of their own ([Server](#server-b-004-b-030)); **a real server, a real domain and a public certificate: not run**
- B-107 (a few files at a time for each person), B-102 (check of the secrets), B-106 (the messages of the step `migrate`) and B-044 (push tokens stored encrypted, [The data key](#the-data-key)): built and checked in the Phase 1 fix round, like B-104 ("System status" behind the proxy) and B-105 (a text)
- **B-136: the load test of 120 minutes was not run for the present code** (stopped after 11 minutes on 30 December 2026; the last complete run is from 26 December 2026, before the fix round). It is run on this server or on a computer of its size, with the other measurements of B-136, and the results are saved
- B-134: the images of the server definition are checked for known weaknesses: not built yet
- B-073: `HSP_OPERATOR_EMAIL` is set and a warning was seen in that mailbox: not run ([Warnings to the operator](#warnings-to-the-operator-b-073))

**Before the first real society, besides these:**

- **A mail provider with your own sender domain is chosen (Q18)**, its settings and the DNS records are in place, and OC-1 to OC-8 above were run
- **A login was tried with a code from a real mailbox** (OC-5; on a phone DC-15)
- **Every Society Admin who exists before the update to F-025 has an e-mail address, entered before the update**, see the release notes; otherwise he cannot log in any more and cannot help the others
- **The product owner has read and approved the Hindi and Marathi texts of F-025 and of the Phase 1 fix round (`notifications-p1`).** Until then the mails go out in English. After the approval: `HSP_NOTIFICATION_UNAPPROVED_BUNDLES=` (empty). If only those of F-025 are approved: `HSP_NOTIFICATION_UNAPPROVED_BUNDLES=notifications-p1`
- B-091 and B-097 (the former mailbox is always told; a mail to an address nobody confirmed names nobody): built and checked in the Phase 1 fix round; the figures are approved by the product owner (2026-12-30)
- B-089, B-090 and B-095 (nobody can be kept out of his account by requests of somebody else): built and checked in the Phase 1 fix round; how the operator frees a number is approved by the product owner (2026-12-30)
- B-065 (virus check of uploaded PDFs): built and checked in the Phase 1 fix round; its figures are approved by the product owner (2026-12-30)
- B-141: the legal meaning of the word "defaulter" (the "defaulters list" of the reports) is checked by somebody who knows the law: **not done**
- B-125 (a warning when the virus signatures are old) and B-124 (two texts that still say that PDFs are not checked): **not built yet**

Before a second society uses the same server: B-137 (several callers together): **not built yet**.

Done in the Phase 1 fix round (28 to 30 December 2026): B-015, B-028, B-030, B-044, B-046, B-062, B-067, B-073 to B-077, B-082 to B-085 and B-093.

Done with F-025: B-010 (`renew-invite`), B-017 (limit for family members) and B-045 (separate mail limits).

## Server (B-004, B-030)

`infra/server` is the definition of a server (ADR-019): a proxy (Caddy), the API, the web app, the migration step and, if you want it there, PostgreSQL. It needs a Linux computer with Docker and nothing of a hosting provider. **It was started for tests only. A real server, a real domain and a certificate of a public authority: not run.** Read [Before any server](#before-any-server-kept-by-hand) first.

**What it does.** Only the proxy answers from outside, on the ports 80 and 443. It fetches and renews the certificates itself, sends HTTP pages on to HTTPS and takes no data over HTTP, sends `Strict-Transport-Security` for a year, and refuses a body that is too large (64 KB, 1 MB for the four addresses with a row for every flat, 5 MB + 256 KB for files) or that does not say its length, before HSP sees it. It waits 150 seconds for an answer, because an export may take 120. A slow caller waits at the proxy and not in the API: the proxy passes a body on when all of it is there, asks the API for the login before it takes a file, a body above 8 KB or a request for a stored file, and gives uploads and downloads 40 places each. One more waits up to 10 seconds for a place, then the answer is 503. A body that stops coming is cut (a file after 30 seconds, anything else after 15); 5 MB may take 11 minutes. The API believes the network address of a caller from this proxy and from nobody else. A process that stops is started again.

**First start**

1. Two names of one domain, one for the web app and one for the API, whose DNS entries (`A`) point to the server. **No `AAAA` entry:** over IPv6, with Docker Desktop and with Docker without root rights the proxy can see an address of Docker instead of the caller's, and then all callers share one limit.
2. `cp infra/server/.env.example infra/server/.env` and fill in every value; the file is git-ignored. Mail: [Mail provider](#mail-provider-f-025). Files: [File storage](#file-storage-f-007-adr-017).
3. Build the two images. The address of the API is written into the web pages, so the web image belongs to one server:

   ```
   cd backend && ./mvnw -DskipTests package && cd ..
   NEXT_PUBLIC_API_BASE_URL=https://<API host> HSP_WEB_STANDALONE=1 pnpm --filter @hsp/web build    # on Linux
   cd infra/server && docker compose build
   ```

4. `docker compose up -d --wait` starts everything: the database, then the step `migrate`, then the application when the step has ended well.
5. The first society: `docker compose run --rm --no-deps api setup`. The other operator commands work the same way.

**A new version.** The stop of the old application takes up to 60 seconds: it ends the running requests (at most 30 seconds) and the e-mails and pushes that are being sent (at most 15 seconds), gives everything it has not begun back to the queue, and the new version sends that. So stop it in the ordinary way (`docker compose up -d` and `stop` do) and never shorten `stop_grace_period`. A message that is being handed over in the very moment a server is killed, or that gets no answer within those 15 seconds, is shown as "Interrupted" in the notification log: nobody can know whether it went out, so HSP does not send it again. If it was important, ask the person. Build, back up the database, `docker compose run --rm migrate`, then `docker compose up -d --wait`. The step prints the versions and ends with 0. With 2 it ends in one of two ways: `NOT DONE.` with the reason (with `Nothing was changed.` when a check refused the database before the migrations: put the reason right and run the step again), or `The migrations are applied: the database is at V<n>. NOT READY, the server will not start:` with the reason (the new version is in the database; put the reason right, run the step again, and do not start the old application any more). An application that does not fit the database does not start, says so in one line (`The database is at V36, this version needs V37. Run the migration step first.`) and changes nothing.

When the `Caddyfile` has changed too, start the proxy again: `docker compose up -d --force-recreate proxy`. Docker does not notice a change inside that file.

**Users of the database**

| User                              | Who has the password                                   | Rights                                                      |
| --------------------------------- | ------------------------------------------------------ | ----------------------------------------------------------- |
| `postgres`                        | nobody outside the container of the database           | administrator; makes the two others when the volume is new  |
| Table owner (`DB_OWNER_USERNAME`) | the step `migrate` only, never the running application | owns the database `hsp` and its tables; no superuser rights |
| Application role (`DB_USERNAME`)  | the application and the step                           | reads and writes rows, bound by row-level security          |

- A database somewhere else (without `COMPOSE_PROFILES=db`): run `infra/server/postgres/05-hsp-owner-role.sh` and `infra/postgres/initdb/10-hsp-app-role.sh` there as its administrator, set `log_error_verbosity = terse`, and set `DB_URL`.
- `HSP_DB_BINDING_KEY` ties a society to a transaction (ADR-012). The step stores it in the database, where only the owner can read it, and the application gets the same value. To change it: stop the application, change `.env`, run the step, start the application.
- The application refuses to start in staging and production when it is told to migrate itself, or when `DB_OWNER_PASSWORD` is in its environment.

**Memory.** `HSP_API_HEAP_MB` (512) and `HSP_API_MEMORY_MB` (1712): the limit is at least the heap + 1,200 MB, see [File storage](#file-storage-f-007-adr-017). The proxy has 512 MB, enough for several thousand requests that wait at the same time (measured 2026-12-28).

**Very many connections.** The proxy counts all callers together, not each address. Somebody with very many connections or addresses can still fill it. Limit the connections of one address in the firewall of the server or at the provider; not tried by us. Leave room: a whole society can stand behind one address.

**Who is asking?** The proxy keeps no list of requests, because an address of HSP can hold a search text. To find the source of an attack, add `log` to the site of the API in the `Caddyfile` for a short time, restart the proxy, and block the address in the firewall of the server.

**The test of the definition.** `infra/server/smoke.sh` starts it with invented values, the project name `hsp-servertest` and the ports 18080 and 18443 of this computer only, checks it and removes everything again. It needs about 4 GB of free memory and the build of step 3 with `NEXT_PUBLIC_API_BASE_URL=https://api.hsp-servertest.localhost:18443`. CI runs it in the job `server`.

### The data key

The push tokens of the phones are stored encrypted (AES-256-GCM). `HSP_DATA_KEY` is the key: 32 bytes in base64, made with `openssl rand -base64 32`, only in the environment of the application, never in the database, and not needed by the step `migrate`. **Keep a copy apart from the backups of the database:** whoever has both can read the tokens. Locally there is nothing to do.

- **To change it:** (1) make a new key; (2) in `.env` move the former one to `HSP_DATA_KEY_OLD=1:<former key>`, set the new one as `HSP_DATA_KEY` and give it a new number, `HSP_DATA_KEY_ID=2`; (3) `docker compose up -d`; (4) `docker compose run --rm --no-deps api rekey-data`. It prints how many tokens have the new key, and it can be stopped and run again; (5) when it says "Done", empty `HSP_DATA_KEY_OLD` and run `docker compose up -d` again. Backups from before still need the former key.
- **"NOT DONE"** names how many tokens stay as they are and why: `KEY_MISSING` = this server does not have their key, `KEY_WRONG` = the key with their number does not open them, `IN_USE` = run it again.
- **The server does not start, "the data key number ... is not the key that the stored push tokens were written with":** the key was replaced without a new number. Put the former key back, or follow the steps above. Nothing was changed.
- **The log says "phones get no push: their tokens were written with the data key number ...":** that key is missing. Put it into `HSP_DATA_KEY_OLD`.
- **The key is lost:** set a new key with a new number. Nobody has to log in again: such a phone gets no push until its app is opened and registers again.
- After the update to V40 the application encrypts the rows that are there, at its start and once an hour. Backups made before still hold readable tokens, and so do deleted row versions in the files of the database until PostgreSQL has cleaned up (`VACUUM`).

### Virus check of PDFs (B-065)

Every PDF that is uploaded (notices and bills of expenses) is checked before it is stored. The check is ClamAV, a service of its own; HSP sends it the file over the network and stores the file only after the answer "nothing found". Pictures are not sent there: HSP makes each of them anew. PDFs that were stored before the update stay and are not checked later.

| Setting                          | Meaning                                                                                                                                                              |
| -------------------------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `COMPOSE_PROFILES=db,scan`       | starts the service `scan` of `infra/server/compose.yaml`: no port outside, only the application is in its network                                                    |
| `HSP_SCAN_HOST`, `HSP_SCAN_PORT` | where the service is; `scan` and 3310 in the server definition. Staging and production do not start without a host                                                   |
| `HSP_SCAN_MODE`                  | `clamav`; `stub` is the stand-in for a developer's computer (profiles `local` and `test`), which knows only the standard test file. Staging and production refuse it |

- **The service does not answer** (not started, stopped, too slow: 2 seconds to connect, 30 seconds for the whole file, or an answer HSP does not know): the PDF is refused with "PDF files cannot be checked at the moment", nothing is stored, photos go on. The application starts without the service and writes one line `WARN` about it. A PDF without a clean check is refused by the database too.
- **A find:** the person reads that the virus check refused the file, nothing is stored, and the audit log has `FILE_REFUSED_BY_SCAN` with who and when, without the file and its name.
- **Memory:** 2 GB for this service, beside the application. Measured on 29 December 2026 with ClamAV 1.4.7: 950 MB at rest, 1,150 MB with 40 files of 4.9 MB at the same moment, 1,770 MB while new signatures are fetched. While they are loaded, about 20 seconds, a PDF waits; now and then one is refused in that time.
- **The signatures need a way out.** The service fetches new ones at its start and every 6 hours from `database.clamav.net` (HTTPS). Without that way out it goes on with the signatures it has, at first those of its image, and **HSP does not notice: a PDF with a newer virus is then stored as clean.** Look at `docker compose logs scan` now and then: `freshclam` writes there whether it worked, and ClamAV warns when its signatures are older than 7 days. If the server may not reach that address, run a mirror of your own and set it in `infra/server/clamav/freshclam.conf`.
- **What the check cannot do:** it finds only what its signatures know, and it cannot look into a PDF that is locked with a password.
- **A new version of ClamAV:** change the tag and the digest in `compose.yaml`, `.github/scripts/ci-images.sh` and `TestImages`; the tests compare the three.

The test with the real service, `ClamAvScannerIT`, runs in CI. On your computer it needs 1 GB of memory and the switch `HSP_TEST_SCAN=1`.

### Warnings to the operator (B-073)

Some problems nobody sees on a screen. The server writes a line `Operator warning: ...` and, when `HSP_OPERATOR_EMAIL` is set, sends a mail in English. Both hold ids and figures only.

| Warning                          | When                                                                                                                                                                | What to do                                                                                               |
| -------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------- | -------------------------------------------------------------------------------------------------------- |
| `a complaint fails in every run` | the clock of the complaints failed 12 times in a row (an hour) for the same complaint                                                                               | look in the log for `complaint <id> was left out`; the reason follows                                    |
| `the memory is almost full`      | above 90 % of the limit in 5 samples in a row, one a minute; ended after 15 minutes below 85 %                                                                      | look whether it was a moment of many uploads; if it comes back, give the server more memory              |
| `the memory rises for hours`     | the lowest value of an hour is 60 MB above the one 12 hours before and at least 9 of these hours went up; not in the first 6 hours; ended after 12 hours without it | on the first busy morning it can be normal; if it goes on for a day, plan a restart and tell a developer |

One cause is told at most once in 24 hours, and once more (`ended: ...`) when it is over, also with two servers and after a restart. At most 20 such mails go out in a day, and they never use a place of a login code. The memory is the one of the container; without a limit of a container set `HSP_MEMORY_LIMIT_MB`, otherwise it is not watched. `HSP_SERVER_NAME` names the server in the warning. If the server is down or the mail provider does not work, nobody is warned: watch from outside too. The figures are defaults: product owner to review (D-19, D-29).

## Notification runbook (F-010)

**A request of a type this server does not know** (for example during a rolling deployment, when a newer server wrote it) stays `PENDING` and is looked at again after 5 minutes, 15 minutes, 1 hour and then every 4 hours; the log says "is not understood by this server". After 24 hours it becomes `FAILED` with `failure_code = 'UNKNOWN_TYPE'` and keeps its Values. Deploy a new notification type only when every server runs the new version (Phase 1 rule).

**Set a FAILED request back to PENDING** (after a mistaken deployment, once every server knows the type), as the database owner, for one society and only for requests that never produced a Notification:

```sql
UPDATE notification_request
   SET status = 'PENDING', failure_code = NULL, recipient_count = NULL, processed_at = NULL, not_before = now(),
       updated_at = now(), updated_by = 'runbook', version = version + 1
 WHERE society_id = '<society id>' AND status = 'FAILED' AND failure_code = 'UNKNOWN_TYPE' AND created_at > now() - interval '90 days';
```

The worker takes them within a few seconds. Requests that are `DONE` keep no Values (they cannot be sent again, and must never be).

**A money message whose person left the flat** (Bills & payments: bill issued, payment recorded or reversed, dues reminders): a push or e-mail that is still waiting (queued, held in quiet hours until 07:00, or waiting for a retry) is not sent when its person no longer holds a link to that flat with the relation it was made for (for example the owner sold the flat, or is now a tenant of it). The log shows it as "Skipped (No longer linked to the flat)", reason `NO_LONGER_LINKED`. Nothing to do: the inbox already hides such an item. Other messages (notices, account, committee alerts) are not affected.

**A message about something that was taken back** (a notice that was withdrawn, or whose last day is over): a push that is still waiting is not sent. The log shows it as "Skipped (No longer available)", reason `SOURCE_CLOSED`. Nothing to do. If the check itself fails, the log of the server says "The Source gate of ... failed", the message is tried again after 1, 5 and 30 minutes and then ends as Failed; messages about other things go out as always.

**Automatic dues reminders** (`DuesReminderJob`) run every day at 10:00 India time for each society that switched them on (Billing settings, "Reminders"). Change the time with `hsp.billing.dues-reminder-cron` (Spring cron, zone Asia/Kolkata, default `0 0 10 * * *`); `hsp.billing.dues-reminder-enabled=false` switches the job off on a server. A second run on the same day sends nothing again (request keys per flat and day, per bill).

## Database migrations

On a developer machine and in the profile `dev` Flyway runs on start-up. On a server the migration is a step of its own: [Server](#server-b-004-b-030). Migration files are in `backend/src/main/resources/db/migration` and are named `V<n>__<description>.sql` (two underscores, for example `V2__create_user.sql`).

- **Never edit a migration that has already been applied** (to any shared database). Flyway checks a checksum and the application refuses to start with "Migration checksum mismatch". Fix a mistake with a new `V<n+1>__` file.
- `V1__baseline.sql` has no tables. It holds the column conventions every business table must follow (id, society_id, audit columns, soft delete, version).
- Test-only tables live in `backend/src/test/resources/db/testmigration` (versions from 9000) and never reach the production jar.
- Tests run on a real PostgreSQL 16 started by Testcontainers (Docker must be running): `cd backend`, then `./mvnw verify` (macOS / Linux), `.\mvnw.cmd verify` (PowerShell, cmd) or `./mvnw.cmd verify` (Git Bash).

### Tests and the time zone (B-080)

A database connection keeps the time zone the JVM had when it was opened. A test that needs another zone uses `JvmTimeZone` (`com.hsp.common.testsupport`), never `TimeZone.setDefault`: it gives the zone back and renews the connections. CI runs in UTC and cannot see a zone that a test leaves behind, so there is a check for it, in the time zone of India (Docker must be running, 2 to 4 minutes). Run it after you add or change a test that uses another zone:

```
cd backend
./mvnw verify -Pzone-ist -DskipUnitTests=true -Dit.test=ZoneOrderCheck                 # macOS / Linux
.\mvnw.cmd verify -Pzone-ist "-DskipUnitTests=true" "-Dit.test=ZoneOrderCheck"          # PowerShell or cmd
./mvnw.cmd verify -Pzone-ist -DskipUnitTests=true -Dit.test=ZoneOrderCheck             # Git Bash on Windows
```

## Release notes

**F-004 (V14):** every user logs in once again after this update: the session seal now also covers the end date and the last use of a session (B-032). Nothing else is needed.

**F-005 (V16, V17):** the migrations run at the next backend start (they only add tables and columns; V1 to V15 are unchanged). Every flat starts with no dues from opening balances, every existing bill becomes an unpaid bill by itself (V16 back-fill), and the **late fee is Off** until the society switches it on in the billing settings (check the limits with your auditor first). The backend now includes PDFBox and two Mukta fonts (receipts and bills as PDF). The mobile app has two new Expo modules (`expo-file-system`, `expo-sharing`): run `pnpm install` and, for a development build, build the app again; Expo Go has both. Nothing else is needed.

**F-006 (V20):** the migration runs at the next backend start. It adds the table `one_time_charge` and new columns on the bills; existing bills keep their data. Bills lists are now ordered by bill date, newest first. "Cancel all bills of a month" cancels only the monthly bills. An unpaid one-time bill gets the late fee of the society on the next monthly bill, if the late fee is on. Nothing else is needed.

**F-007 (V21, V22): the server needs a file storage from this version on, and more memory.** The migrations run at the next backend start and only add tables (`stored_file`, `expense`, `expense_settings`). Before the update of staging or production:

1. Make a private bucket without versioning and set `S3_ENDPOINT` (`https://`), `S3_REGION`, `S3_BUCKET`, `S3_ACCESS_KEY` and `S3_SECRET_KEY` (settings `hsp.storage.*`; see [File storage](#file-storage-f-007-adr-017) for the rights of the key). Without them the server does not start. `HSP_STORAGE_IMAGE_MAX_CONCURRENT` can stay at its default 2.
2. Give the server **the Java heap + 1,200 MB** (1,712 MB with `-Xmx512m`; the figure of the load test of F-009) and set **`MALLOC_ARENA_MAX=2`**.
3. Use a full JRE with the module `java.desktop`, and back up the bucket together with the database.

The approval of expenses by a second person is Off until the society switches it on.

**F-008 (V23):** the migration runs at the next backend start and only adds the tables `notice` and `notice_read`. No new setting. The memory of the server is the one above: heap + 1,200 MB **with** `MALLOC_ARENA_MAX=2` (since F-009) replaces the older figures of heap + 900 MB and heap + 1,050 MB.

**F-009 (V24, V25, V26):** the migrations run at the next backend start. They add tables, `upload_attempt` (V24) and `complaint`, `complaint_entry`, `complaint_photo`, `complaint_reminder`, `complaint_counter` (V25), and one column each to `notice` and `notice_read` (V26); existing read receipts keep their meaning.

1. **On Linux a server outside local, dev and test now refuses to start when `MALLOC_ARENA_MAX` is not 1 or 2:** set it before the update. **Give the server the Java heap + 1,200 MB** (before: + 1,050 MB); more is under [File storage](#file-storage-f-007-adr-017).
2. No new secret and no setting you must set. The two settings of the complaint job are optional, see [Complaints](#complaints-f-009).
3. The mobile app has two new modules with native code (`expo-image-picker`, `expo-image-manipulator`): run `pnpm install` and build a development build again; Expo Go has both. The app asks for the camera and the photos when a person adds a photo.
4. What people notice: "60 uploads an hour" for one person now counts every try, also refused files, and one person's files are worked on one after the other. A failed file stays in the list of a form until it is removed or chosen again. A list that is asked for with a page number behind 2,147,483,647 rows answers 400.
5. Everybody finds a new category "Complaints" in the notification settings, switched on. No e-mail is sent for complaints.

**F-025 (V29 to V33): login codes go by e-mail. Prepare this update.** The migrations run at the next backend start. They change no address and delete nobody.

1. **Before the update every Society Admin who can log in needs an e-mail address in _My profile_** (in the version before F-025 each person enters it himself). After the update a person without one gets no code. The start of the server logs how many people have none and how many societies have no Society Admin with an address. If it is too late: `pnpm setup:change-email`, see [The only Society Admin cannot log in](#the-only-society-admin-cannot-log-in-f-025).
2. A staging or production server now needs the complete mail set-up, else it does not start: [Mail provider](#mail-provider-f-025) and [Before any server](#before-any-server-kept-by-hand).
3. Everybody else without an address sees a notice after the login and is shown as "Missing" in _People_. People stay logged in as long as their session lives.
4. An e-mail address is required for every new person: in all forms, in the import (new column in the template: download it again) and in `pnpm setup:first-society`.
5. New limits, all with a setting and a range that the start-up check enforces: a number gets at most 3 codes an hour and 5 a day from one network address (`hsp.auth.codes-per-number-address-hour`, `-day`), a known device 3 more a day (`hsp.auth.device-reserve-per-day`); a Society Admin changes at most 50 people an hour (`HSP_PEOPLE_ADMIN_ACTIONS_PER_HOUR`); a resident tries at most 5 numbers that are refused and adds at most 10 family members a day (`HSP_FLAT_FAMILY_REFUSED_PER_DAY`, `HSP_FLAT_FAMILY_ADDED_PER_DAY`).
6. Web: after a login the browser keeps one more cookie, `hsp_device`, for 90 days. No script can read it. It is no login.
7. The mobile app has no new module.

**Phase 1 fix round, batch 4 (V36): a staging or production server no longer migrates itself.** The migration only adds a table and rights. Local work does not change.

1. Such a server needs `HSP_DB_BINDING_KEY` and must not have `DB_OWNER_PASSWORD` any more. Run the step `migrate` first (`java -jar hsp-backend.jar migrate`, with `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `DB_OWNER_USERNAME`, `DB_OWNER_PASSWORD` and the same key), then start the application: [Server](#server-b-004-b-030).
2. The table owner must not be a superuser of the database. If it is one, let the administrator run `ALTER ROLE <owner> NOSUPERUSER NOCREATEDB NOCREATEROLE NOREPLICATION NOBYPASSRLS` and make it the owner of the database.
3. `server.forward-headers-strategy=native` needs the one address of the proxy in `server.tomcat.remoteip.internal-proxies`, in every profile.
4. Optional: `HSP_OPERATOR_EMAIL` and `HSP_SERVER_NAME`, see [Warnings to the operator](#warnings-to-the-operator-b-073).

**Phase 1 fix round, batch 5 (V37): known devices and `free-number`.** The migration adds a table and a column. No new secret.

1. A browser and a phone remember the last 5 people who logged in on them (before: only the last one). Nobody has to log in again; a device from before keeps working.
2. Of the 10 login codes an hour for one mailbox 2 are kept for known devices (`hsp.notification.email.limits.login-codes-kept-for-known`, smaller than `login-codes-per-address-hour`, else the server does not start). People who share a mailbox get at most 8 an hour on new devices.
3. New command `free-number`: [The only Society Admin cannot log in](#the-only-society-admin-cannot-log-in-f-025), the fourth case.

**Phase 1 fix round, batch 6 (V38): messages about an address.** The migration adds a table and three functions and changes one. No new secret.

1. The 200 account mails a day are now 160 account mails and 40 messages to a former address (`HSP_MAIL_CHANGED_PER_DAY`). Whoever set `HSP_MAIL_ACCOUNT_PER_DAY` himself lowers it by the same number, so that the sum still fits the mail provider. Each society has a share of both.
2. The message to a former address has its place from the moment of the change: today, or on one of the next two days. In the second case it is sent just after midnight (India) of that day, and the notification log shows "Waiting for the next day". When none of the three days has a place, the login address is not changed and the person reads when to try again. The log of the server has one line a day for such a society; `HSP_MAIL_CHANGED_PER_DAY` raises the number. `change-email` needs no place and is never refused for one. _Default applied, product owner to review (D-41)._
3. Mails to an address the person has not confirmed no longer name him. The new texts are in the bundle `notifications-p1`. Whoever set `HSP_NOTIFICATION_UNAPPROVED_BUNDLES` adds it: `notifications-f025,notifications-p1`; an empty value sends the drafts of both.
4. A refused invite or a refused number or address counts towards the 50 actions an hour of a Society Admin and leaves the record `ADMIN_ACTION_REFUSED`.
5. The other Society Admins are told about a changed login address or number also when the person had a committee role in the last 7 days, or gets one within 7 days.

**Phase 1 fix round, batch 7 (V39): PDFs are checked for viruses.** The migration adds two columns to `stored_file`; from that moment on the database takes no PDF without a clean check. PDFs from before stay readable and are not checked.

1. **The server needs a scan service, or it does not start:** set `HSP_SCAN_HOST`. In the server definition: `COMPOSE_PROFILES=db,scan` and `HSP_SCAN_HOST=scan`, with 2 GB of memory more and a way out to `database.clamav.net`. See [Virus check of PDFs](#virus-check-of-pdfs-b-065).
2. While the service does not answer, nobody can attach a PDF; photos and everything else work.
3. A picture whose reading took too long says so and asks to try again (B-084). The files of a notice and of an expense stand in the order of the form (B-069); records saved before keep the order they have.

**Phase 1 fix round, batch 8 (V40): push tokens are stored encrypted.** The migration adds two columns to `device_registration` and a function.

1. **A server needs a new secret, or it does not start:** `HSP_DATA_KEY`, see [The data key](#the-data-key). The step `migrate` does not need it. Locally nothing changes: no new line in `.env`.
2. **A staging or production server does not start when two of its four secrets are equal** (`HSP_JWT_SECRET`, `HSP_AUTH_HASH_KEY`, `HSP_DB_BINDING_KEY`, `HSP_DATA_KEY`) or when one is a value from a file of this repository (B-102). The message names the settings. A new `HSP_JWT_SECRET` ends the logins; for a new `HSP_DB_BINDING_KEY` run the step `migrate` again; with a new `HSP_AUTH_HASH_KEY` open codes and known devices are forgotten and phones register again when the app is opened.
3. The application encrypts the tokens that are there at its first start and says how many. Nobody has to log in again.
4. New command `rekey-data` for a change of the key.
5. A file that takes too long to make says so and counts as a try (B-083). _Flats → Export_ has the limits of every other export: 30 files an hour, one at a time (B-085).

**Phase 1 fix round, the other migrations (V34, V35, V41, V42).** No new secret.

1. V34 deletes people without any membership, whom no screen could show. It stops and changes nothing when other rows still refer to such a person.
2. V35 adds the counters of the request limits, see [Limits for heavy requests](#limits-for-heavy-requests-b-004).
3. V41 (complaints) and V42 (flat labels in natural order, 2 before 10) write tables anew, so **the server is stopped while the step `migrate` runs**. V42 took 20 seconds for about 360,000 bills and payments on a laptop. From about one million bills and payments on plan a longer stop, and have free disk of at least the size of the database.

**F-012.1 (V43 to V45): bank statements.** No new secret.

1. **Before the update:** make a backup of the database.
2. **The server is stopped while the step `migrate` runs.** V43 and V44 only add tables and columns. V45 (how references are compared) writes the table of the payments anew once, with its
   indexes, and nobody can read or write a payment meanwhile; no value of a payment changes. Have free disk of about the size of that table. From about one million payments on plan a longer stop.
3. The form "Record payment" asks more often whether a payment is in the books already: zeros in front of a reference make no difference any more, and a reference that differs only in the letters
   in front asks too. It refuses nothing that it took before.
4. What the treasurer sees and how long the lines are kept: [Bank statements](#bank-statements-f-0121-adr-020).

## First society and first login (F-002)

The system has no sign-up. The first Society Admin is created once by the person who runs the system (the operator), then logs in with a code and invites everybody else.

1. Start the local services (`pnpm infra:up`). Create the society and its first admin. From the repository root:

   ```
   pnpm setup:first-society
   ```

   It asks for the society name, the name of the admin, the admin's mobile number (10 digits, for example 98765 43210) and the admin's e-mail address (his login codes go there), then prints "Set-up done". Running it again changes nothing and says "already set up". Wrong input stops with a message and creates nothing. A changed number later: `pnpm setup:change-mobile`. A Society Admin who did not log in within 30 days: `pnpm setup:renew-invite` gives 30 more days. Does mail leave the server? `pnpm setup:mail-check` sends one test mail without a code and says "Accepted" or the kind of error (accepted does not prove that it arrives). On a server the operator runs the jar with the argument `setup`, `change-mobile`, `change-email`, `renew-invite` or `mail-check` and the `HSP_SETUP_*` variables (see `scripts/setup-command.mjs`). There is no web page or API endpoint for the set-up.

2. Start the backend (`spring-boot:run`) and the web app (`pnpm dev:web`), open <http://localhost:3000>. You are sent to the login page.
3. Enter the admin's mobile number and press **Send code**. **The code goes to the registered e-mail address of the person. Locally no mail leaves your machine: open Mailpit at <http://localhost:8025>; the newest mail to the admin's address says "123456 is the HSP login code for ...".** Type the six digits and press **Log in**.
4. The first login shows a welcome step (check your name, choose the language, read the privacy note). After **Continue** you see the home screen with your society, your roles and the menu.

Limits that apply while you try this: a new code at most once a minute, 5 per hour and 10 per day for one number (`HSP_AUTH_*` settings, BR-6). From one network address a number gets at most 3 an hour and 5 a day; when all codes of the number are used up, a browser or phone on which the person logged in within 90 days can still ask for 3 a day; it remembers the last 5 people who logged in on it. At most 10 login codes an hour go to one mailbox, and 2 of these 10 only for such a known device. A person without an e-mail address (everybody from before F-025) sees the normal code screen but gets no mail and cannot log in with a code until an address is set. The database holds the people; `docker compose down -v` would delete them (do not run it).

### The only Society Admin cannot log in (F-025)

Any other person who cannot log in asks a Society Admin of his society: _People → the person → Change e-mail address_. When there is no other Society Admin, the operator helps. There are four cases (the fourth can hit everybody, see below):

| Case                                                   | Command                    | What it does                                                                                                                                                                                                |
| ------------------------------------------------------ | -------------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| He cannot read his mailbox any more, or has no address | `pnpm setup:change-email`  | Asks for his mobile number and the new address, shows a short summary with hidden data and asks "yes" before it changes anything. Then all his sessions end and the next login code goes to the new address |
| He has another mobile number                           | `pnpm setup:change-mobile` | Asks for the old and the new number. The address stays                                                                                                                                                      |
| Somebody else keeps asking for codes for the number    | `pnpm setup:free-number`   | Asks for his mobile number and the public network address he is on now. For 30 minutes, until his first login, he gets codes from that address although the codes of the number are used up                 |
| He was invited and did not log in within 30 days       | `pnpm setup:renew-invite`  | Gives 30 more days                                                                                                                                                                                          |

Do this every time, before the command:

1. **Call back the mobile number that is registered** for him, never a number from the message that asks for help. Somebody who controls the mailbox of a Society Admin can log in as him. If the registered number does not work either, let a second member of the committee whom you know confirm who he is.
2. **Write down the date and the case** (which of the four, and who confirmed it), without the address, the number or a code. HSP keeps its own record of the change with the date.
3. Run the command. `change-email` tells the old and the new address and the other Society Admins about the change and says at the end whether these mails were sent. Each line gives the reason in plain words, with the word of the program in brackets. "Not sent yet" stands for the message to the old address: the running server tries again for up to 3 days, and the notification log shows the result; tell the person yourself only when it shows "Failed" later. When the last line says that no message was sent and none waits, tell the person yourself now.

**The fourth case: somebody else keeps asking for codes for the number (B-089).** The sign: the login screen says that there were too many requests, and it says so again the next day, although he did not ask. A browser or phone on which he logged in within the last 90 days still gets a code, so let him try that first. _Default applied, product owner to review._

1. The operator helps every registered person in this case, not only a Society Admin. **A resident asks through a Society Admin of his society**, who passes it on; the operator does not act on a message from the resident alone.
2. **Call back the registered mobile number of the person you free**, as above.
3. Ask him to stay on **one connection: Wi-Fi, not mobile data** (there the address changes), and to read out the **public** network address of that connection. A web search for "what is my IP address" shows it on the device he wants to log in with. It must be the IPv4 address, four numbers with dots. An address that starts with `10.`, `192.168.` or `172.16.` to `172.31.` is the one inside his home and does not help.
4. Run the command while he waits. It answers "is open for the network address", with hidden data, or `NOT DONE.` with the reason; then nothing was changed.
5. Ask him to request a code **within the 30 minutes**, on that connection. When the screen asks for a minute of patience, he waits and tries once more. The code goes to his registered e-mail address, as always. After the login his device is known, and the next time he does not need you.
6. Write down the date and the case, without the number and without the network address. HSP keeps its own record (`NUMBER_FREED`).

He gets at most 3 codes in 24 hours in this way, together with his known devices. If the address has changed, run the command again: it replaces the earlier one. Nothing changes for any other address, so the person who goes on asking sees nothing of it; only somebody on the same connection can see that requests work again. There is no button for this in the app. On a server the two values come from the environment, so that they are not in the list of processes:

```
read -r HSP_SETUP_MOBILE; read -r HSP_SETUP_NETWORK_ADDRESS; export HSP_SETUP_MOBILE HSP_SETUP_NETWORK_ADDRESS
docker compose run --rm --no-deps -e HSP_SETUP_MOBILE -e HSP_SETUP_NETWORK_ADDRESS api free-number
```

If no mail leaves the server at all, `pnpm setup:mail-check` shows the kind of error; another address does not help then.

## Run the web app

```
pnpm dev:web        # http://localhost:3000  (the backend must be running for the API status to say "Connected")
```

After login the web app has: home (name, society, roles, menu), My profile (view, log out, log out of all devices) and System status (the F-001 starter screen, linked from My profile). The API address is `NEXT_PUBLIC_API_BASE_URL` (default `http://localhost:8080`).

The production build (`pnpm --filter @hsp/web build`, then `pnpm --filter @hsp/web exec next start`) sets the security headers and a content security policy with a nonce for each request (SEC-7). `next dev` relaxes the policy for hot reload only.

## Run the mobile app

```
pnpm dev:mobile     # starts Expo; scan the QR code with Expo Go, or press "a" for an Android emulator
```

- A **real phone** must be on the same Wi-Fi as your computer. The app finds the API at the computer's address, port 8080 (taken from the Expo host). Windows may ask to allow Node and Java through the firewall: allow it on private networks.
- Emulator: the API is reached through `10.0.2.2:8080`.
- Override with `EXPO_PUBLIC_API_BASE_URL` (for example an HTTPS tunnel). If Expo Go cannot reach the computer, try `npx expo start --tunnel`.
- Check on the device: the status says "Connected", the language switch works, and the Hindi/Marathi lines show the conjuncts (क्षत्रिय, ज्ञान, श्री / ळ, क्ष, ज्ञ) without broken letters.

## API contract and the shared client

The backend publishes its API as OpenAPI. The web and mobile apps never call the network themselves: they use `@hsp/shared/api`, whose types are generated from the contract. After changing any endpoint or DTO:

```
pnpm api:sync       # runs the backend export test, then regenerates packages/shared/api/schema.d.ts
```

Commit `packages/shared/api`. CI fails with "API contract changed but packages/shared/api was not regenerated" when you forget. Money is always a string in JSON (`"1234.50"`); show it with `formatInr` from `@hsp/shared/format`.

## Checks

| Command                             | What it does                                                                            |
| ----------------------------------- | --------------------------------------------------------------------------------------- |
| `pnpm lint`                         | ESLint, including the rule that forbids `fetch`, `axios` and friends in web and mobile  |
| `pnpm format` / `pnpm format:check` | Prettier (write / check)                                                                |
| `pnpm typecheck`                    | TypeScript in shared, web and mobile                                                    |
| `pnpm test`                         | Vitest (shared, web) and jest-expo (mobile)                                             |
| `pnpm --filter @hsp/web build`      | Production build of the web app (CI runs it)                                            |
| `pnpm --filter @hsp/mobile export`  | Bundles the mobile app for Android and iOS (CI runs it)                                 |
| `pnpm --filter @hsp/web e2e`        | Browser tests in Chrome (needs the running stack, see [`web/README.md`](web/README.md)) |
| `cd backend` then wrapper `verify`  | Backend unit and integration tests (needs Docker)                                       |

## CI

GitHub Actions (`.github/workflows/ci.yml`) runs on every push and on pull requests to `housing_society_1`. Ten jobs run in parallel: **backend** (secret scan, dependency scan, unit tests and build rules), **backend-integration-1**, **-2**, **-3** and **-4** (integration tests on a real database, a part in each; the second also the contract-drift check), **frontend** (format, lint, typecheck, unit tests, `next build`, `expo export` for Android and iOS) and **e2e-1**, **e2e-2** and **e2e-3** (a third of the browser test files each: PostgreSQL, Mailpit and the S3 server from `compose.yaml`, the backend jar as `hsp_app`, the production web build, then the Playwright browser tests in Chrome; traces and screenshots are kept when a test fails) and **server** (`infra/server/smoke.sh`: the server definition is started, checked and removed). Each step is named, so a red run shows which part failed. To make the checks block merging, enable branch protection on `housing_society_1` with the ten jobs `backend`, `backend-integration-1`, `backend-integration-2`, `backend-integration-3`, `backend-integration-4`, `frontend`, `e2e-1`, `e2e-2`, `e2e-3` and `server` as required checks (a repository owner action; on 26 December 2026 the branch was not protected).

The backend tests are in five jobs because one took too long (B-078, B-099); every test runs in exactly one of them: the unit tests in `backend` (`-DskipITs`), the integration tests in the other four (`-DskipUnitTests=true`). `backend/src/test/it-part-1.txt`, `it-part-3.txt` and `it-part-4.txt` name the packages of the first, the third and the fourth integration job, and the second runs everything else, so a class of a new package goes there by itself; to balance them, move a line. All five, the `e2e` jobs and the `server` job first download everything the build needs in a step of its own (`.github/scripts/maven-download.sh`, at most 3 tries with a pause, no test runs) and then build and test **offline** (`-o`) and **once**: a test that fails stays red. After a change of `backend/pom.xml` they start from the last Maven cache and download only what is new (B-086). If a test step says that something is missing in offline mode, the download step has to learn about it.

The container images of CI come from public mirrors, not from Docker Hub, which limits downloads without an account (B-025): `.github/scripts/ci-images.sh` fetches each one by its digest, so it is the same image, tries two sources up to 3 times and gives it its usual name. No account and no secret is needed. After raising the version of an image, change its line in that script too; CI is red if a test downloads an image itself. Local work is not affected.

## Troubleshooting (general)

- **`./mvnw` in Git Bash on Windows fails with "Permission denied" or "fail to move MAVEN_HOME":** use `./mvnw.cmd` instead. Running the same command again does not help: the shell script cannot move the downloaded Maven into your `.m2` folder on Windows.
- **First `mvnw.cmd` run fails with "access denied" while unpacking Maven:** run the same command again. Antivirus software can lock the freshly downloaded files.
- **`mvnw: command not found` (exit 127) in bash or Linux:** type `./mvnw`; the current folder is not on the PATH.
- **`pnpm install` says up to date but a package is missing:** delete `node_modules/.pnpm-workspace-state.json` and run `pnpm install` again.
- **Windows:** all root scripts are Node-based and work in PowerShell, cmd and Git Bash.
- **`git status` shows `web/next-env.d.ts` or `web/AGENTS.md` after `pnpm dev:web` or a web build:** they are generated by Next.js and ignored by git (`.gitignore`, `.prettierignore`). `web/next.config.ts` sets `agentRules: false` and `experimental.agentUpgrade: false`, so `next dev` does not write `AGENTS.md`. `next-env.d.ts` is missing in a fresh clone until the first `dev` or `build`; lint, format check, typecheck and tests do not need it.
