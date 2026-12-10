# F-002 Dev notes (slice A, partial: T-1 to T-9 done; T-10 to T-12 NOT done)

## Task checklist
| Task | Status | Commit / evidence |
|---|---|---|
| T-1 hardening, CI pins, Maven wrapper checksum, BUG-1 | done | c817e6c, 915ea4a |
| T-2 settings, profiles, StartupSettingsGuard, guard rails (ArchUnit) | done | e5d0579; StartupSettingsGuardTest, GuardRail*Test |
| T-3 V2 schema, entities, roles/permissions, MobileNumber | done | d7007a5, 008cf9f |
| T-4 sessions, JWT resource server, society context, audit log (V3, V4) | done | 4005ef5; SessionAuthenticationIT, AuditLogIT |
| T-5 login codes /auth/otp, /auth/login, limits, mail catcher | done | 12d31f5; LoginCodeIT, MailCatcherIT |
| T-6 refresh (reuse window, two parallel renewals), logout, logout-all | done | 51fc7ff; RefreshAndLogoutIT |
| T-7 set-up and change-mobile commands | done | FirstSetupIT |
| T-8 GET /me, POST /me/activation | done | MeIT (9 tests) |
| T-9 shared: session, client renewal, hooks, schemas, errors, return path, contract | done | d0009f0 + fix commit; 128 shared tests |
| T-10 web (CSP, screens, screenshots) | NOT DONE | |
| T-11 mobile (secure store, navigation, screens) | NOT DONE | |
| T-12 CI build of web/mobile, Playwright, README | NOT DONE | |

## Results
Backend `./mvnw.cmd -B verify`: 83 unit + 192 integration tests, 0 failures. Shared: 128 tests pass, tsc, eslint, prettier clean. Mobile: 10 pass.
CI: the T-8 run (48639457523) was red for 3 backend tests; cause fixed in the next commit: the new mail starter added a mail health check that fails without a mail server (health returned 503), now `management.health.mail.enabled=false`; and LoginCodeIT read audit rows of other tests with null detail (filtered). CI of the final commit: see HANDOFF.

## What the product owner must do to run this version
`pnpm infra:up` (new ports bound to 127.0.0.1, pinned images), restart the backend (migrations V2 to V4 apply to `hsp`; local profile uses local-only secrets), then `pnpm setup:first-society`. I did not touch the `hsp` database or the running processes. I created an extra database `hsp_f002_dev` in the compose Postgres; it can be dropped.

## Deviations / limits
- `Translate` type in shared is loose (`(...args:any[])=>any`) so i18next `t` fits.
- Expired first-admin invite has no renewal path (known). DC-1 to DC-6 and AC-8.9 not passed; secure store in Expo Go unproven.
- Maven 3.10.3 was installed by hand into the wrapper cache on this Windows machine (Defender blocked the rename).
- Registry (`docs/FEATURE_REGISTRY.md`) NOT yet updated; do it when T-10 to T-12 are done.
- Self-verification table of the 61 ACs is NOT done; slice A is incomplete, so no AC of the web or mobile screens is claimed.
