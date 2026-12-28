# Phase 1 phase-end fix round: Test report
**Author:** tester · **Plan:** `fix-round-plan.md` · One part for each gate.

# Part "Gate G-1": batches 1 to 4
**Date:** 2026-12-28 · **Round:** 1 · **Tested state:** `9964c2a5` (product code), `b8e6160e` (with my three test classes) · **CI:** 52218937819, green in all eight jobs

## Verdict: PASS WITH MINOR ISSUES
No Critical and no Major defect is open, so the gate goes on to the security tester. Three Minor defects (section 3). None blocks (ADR-008).

| | Passed | Partly | Failed | Not run |
|---|---|---|---|---|
| Batch 1 (3 items) | 3 | 0 | 0 | 0 |
| Batches 2 to 4 (45 criteria) | 44 | 1 (AC-B004.9) | 0 | 0 |

**Not run, by nobody, and not counted as passed:** a real server, a real domain, a certificate of a public authority, a real mailbox, the device checks DC-1 to DC-17 (DC-6 is with F-026), the browser suites behind the proxy, the mobile app behind the proxy, IPv6, two servers behind one proxy, a strict profile (`staging`, `prod`) as a whole server.

**No default is approved.** D-8, D-10, D-14, D-19, D-29, D-30: **Default applied, product owner to review.**

## 1. Criteria
"Own" is what I ran or measured myself today; "read" is a developer's test that I read and that was green on my computer (R, 32 classes, 146 tests, in the opposite order of CI) or in CI only (CI).

### Batch 1
| Item | Result | Evidence |
|---|---|---|
| B-099 | ✅ passed | Own: the test reports of the three integration jobs of CI 52212696312 compared with the source: 373 classes, none twice, none missing (the one file without a run is an abstract class). Longest integration job 9:59 in the last run |
| B-015 | ✅ passed | Read in `ci.yml`: `retention-days: 7`. Not seen on a stored file: no `e2e` run has failed since |
| B-025 | ✅ passed | Read: every image by digest, two sources, no secret in the workflow. The check "the tests downloaded none themselves" is green in all Java jobs |

### Batch 2
| Criterion | Result | Evidence |
|---|---|---|
| AC-B062.1 | ✅ | 2,000 changed rows: 2.9 to 5.0 s in five CI runs (limit 10 s); my computer 8.0 s |
| AC-B062.2 | ✅ | 5,000 changed rows: 8.2 to 17.5 s in five CI runs (limit 30 s); my computer 22.0 s. The developer's "13.1 s at most" is older; 17.5 s is the slowest now |
| AC-B062.3 | ✅ | `OpeningBalanceTimingIT` read, R |
| AC-B062.4 | ✅ | The six old test classes have no change since `53da07e9`; CI |
| AC-B046.1 | ✅ | `NotificationDispatcherQueueIT` read, R. Hindi and Marathi are drafts (D-14) |
| AC-B046.2 | ✅ | `TestNotificationIT` read, R |
| AC-B046.3 | ✅ | `StrictNumbersIT` read, R; `StrictNumbersTest` CI |
| AC-B046.4 | ✅ | `StatementTimeLimitIT` R; `MoneyTypesTesterIT` with 500 flats CI |
| AC-B046.5 | ✅ | `LoginCodeWhileBusyIT` read, R |
| AC-B093.1 to .3 | ✅ ✅ ✅ | `NoSecretAnywhereIT` read, R. "Red without the change" is the developer's record; I did not repeat it |
| AC-B028.1 | ✅ | `RlsSecurityTesterIT.sec5_…`, `V34PersonNeedsMembershipIT` R; own: section 4, point 6 |
| AC-B028.2 | ✅ | The same, R |
| AC-B028.3 | ✅ | `EveryWayToCreateAPersonIT` R; own: `setup` and the first login on the started definition |

### Batch 3
| Criterion | Result | Evidence |
|---|---|---|
| AC-B004.1 | ✅ | `FlatImportLimitIT` R; own `LimitWindowTesterIT`: one person who never stops takes 20 of the 60 places of his society and no more |
| AC-B004.2 | ✅ | Own, through the proxy: the 7th preview in a minute is 429 with `Retry-After`; `BillRunPreviewLimitIT` R |
| AC-B004.3 | ✅ | `ReminderLimitIT` read, R |
| AC-B004.4 | ✅ | `ReadsLimitIT` read, R |
| AC-B004.5 | ✅ | `JsonBodyLimitIT` R; own, through the proxy: 1,048,576 bytes accepted at a large address, one more is 413 |
| AC-B004.6 | ✅ | `JsonBodyLimitIT` R: 20,000 accepted, 20,001 is 400 at the field |
| AC-B004.7 | ✅ | `SessionRenewedAgainCapIT` read, R |
| AC-B004.8 | ✅ | `ExportGateSecurityIT.sec3_…` read, R |
| **AC-B004.9** | ⚠️ **partly** | Measured again by me, section 4, point 1 |
| AC-B004.10 | ✅ | `RequestLimitIT` R (two servers, new objects as after a restart), `LimitFiguresTest` CI |
| AC-B004.11 | ✅ | Own `LimitWindowTesterIT`: the time to try again is the real one for four limits, 2 seconds earlier is refused. Timing and browser tests green with the default figures. The text beside it: **BUG-2** |

### Batch 4
| Criterion | Result | Evidence |
|---|---|---|
| AC-B004.12 | ✅ | Own: `smoke.sh` on this computer, 36 of 36 checks |
| AC-B004.13 | ✅ | `smoke.sh`: HSTS, 308 for a page, 403 for data over HTTP. Public certificate: not run |
| AC-B004.14 | ✅ | Own, on the started definition: 33 requests for a code, each with a new invented address in three headers: 30 accepted, then 429, one caller in the table. `ProxyLimitsIT` R: every other limit, also straight to the port |
| AC-B004.15 | ✅ | Own: the `Caddyfile` with its default limit in front of a slow server: an answer after 125 s arrives, one after 170 s is ended at 150 s. A real export of 120 s was not made |
| AC-B004.16 | ✅ | `smoke.sh`. Own: with a limit set too low on purpose the application ran out of memory, was started again by itself and worked |
| AC-B004.17 | ✅ | `DatabaseLogIT` read, R; `smoke.sh`: "terse" |
| AC-B004.18 | ✅ | Own: 5,600,000 bytes refused by the proxy, a PDF of exactly 5 MB stored through it. `ProxyIT` R. A file between 5 MB and 5 MB + 256 KB is refused by HSP, as the developer notes |
| AC-B004.19 | ✅ | `smoke.sh` leaves nothing behind (its last check, and I looked) |
| AC-B004.20 | ✅ | "Not run" is in the README, in `smoke.sh`, in the notes and here |
| AC-B030.1 | ✅ | `smoke.sh`, `MigrationStepIT` R |
| AC-B030.2 | ✅ | Own, on the definition: a database that is newer, changed, behind by one, and one at V33 with 100,000 people: refused in one line, rows, history and columns unchanged |
| AC-B030.3 | ✅ | `smoke.sh`: neither in the settings nor in the environment of the process |
| AC-B030.4 | ✅ | Own: empty database, and V33 with a large amount of data (section 2). Local start as before: browser tests in CI |
| AC-B073.1 | ✅ | `OperatorWarningsIT` read, R; own `OperatorWarningsTesterIT`: 11 runs, a good one, 11 runs give no warning |
| AC-B073.2 | ✅ | Own, on a real container for the first time: above 90 % for 5 minutes gave the line and the mail ("467 of 507 MB") |
| AC-B073.3 | ✅ | `MemoryWatchTest` read, CI: samples only. A rise over 12 real hours was not produced |
| AC-B073.4 | ✅ | Own: the mail as it arrived in the mail catcher holds the server name and figures only. A real mailbox: not run |
| AC-B073.5 | ✅ | Own `OperatorWarningsTesterIT`: not at 24 hours less a second, again at 24 hours; a cause that comes and goes 20 times in a day gives one warning and one "ended". "Ended" on the real container: told once, 15 minutes after the memory was low again, also after a restart in between |
| AC-B073.6 | ✅ | `OperatorWarningsIT`, `OperatorMailIT` R; own: the warning took a place of its own class, the login codes kept theirs |

## 2. The update from V33 with much data
A database as `infra/server` makes it (owner without superuser rights), at V33: 50 societies, 102,000 people (2,000 of them without a membership), 100,000 memberships (10,000 deleted), 100,000 sessions, 100,000 known devices, 50,000 confirmations, 1,000,000 counted actions, 500,000 audit rows, 50,000 flats.
- The application against it: refused, nothing changed.
- `migrate` with the owner of the tables: 51 s in all, V36. Exactly the 2,000 people without a membership are gone. The rows of every other table have the same count and check sum as before.
- Most of the time went into the deletion of these 2,000 (each one is looked up in the tables that refer to a person). No database in use has such people, so this is no finding.

## 3. Defects
| ID | Severity | Title | Steps | Expected | Actual | Where |
|---|---|---|---|---|---|---|
| **BUG-1** | Minor | "System status" says "Not reachable" on every server | Start the definition, log in, profile, "System status" | "Connected" while the API works (F-001) | "Not reachable" in red, although every other page works. The proxy answers 404 without the header that lets the page read it | `infra/server/Caddyfile` (`@internal`), `useHealth.ts` |
| **BUG-2** | Minor | "Wait a minute" is wrong for the import limits | Use up the previews of the flat import (20 in 10 minutes, 60 an hour for the society), then try again after a minute | The person reads when he can go on | "Please wait a minute and try again", for up to 10 minutes, or an hour for the society. The right time is in the answer, and no screen shows it | `errors.RATE_LIMITED_REQUESTS` in `packages/shared/i18n`, text of the requirement AC-B004.11 |
| **BUG-3** | Minor | The step says "NOT DONE" after it has migrated | Give the step a database whose application role may still make temporary tables (for example a backup restored into a new database), run `migrate` | The refusal comes before anything is changed, or the line says that the database is at the new version | All migrations are applied and stay, then `NOT DONE. The server does not start: …` and exit code 2. The operator can think that the old version still fits | `DatabaseStart.migrate`, `DatabaseRoleCheck.afterMigration` |

## 4. The points I was asked to judge
1. **AC-B004.9, the open part: partly met, no defect.** My own run of `HeavyPictures` (same limits, 2 minutes a scene):

   | Scene, 2 minutes each (the first 1 minute) | His uploads refused, mine | The developer's, with the remedy |
   |---|---|---|
   | Nobody else | 0 of 15 | 0 of 15 |
   | Two people, slow pictures, one at a time | 2 of 29 (seconds 1 and 19) | 2 of 29 |
   | Two people, slow pictures, 20 at a time | 1 of 30 (second 1) | 1 of 30 |
   | Three people, slow pictures, 20 at a time | 2 of 29 (seconds 6 and 19) | 2 of 29 |
   | Two people, large photos, one at a time | 0 of 30 | 0 of 30 |
   | Two people, large photos, 20 at a time | 0 of 29 | 0 of 29 |
   | Three people, large photos, 20 at a time | **2 of 29** (seconds 7 and 13) | 0 of 29 |
   | **All** | **7 of 191** | 5 of 191 |

   Large photos can cause a refusal too, which the developer's run did not show; the limit for slow pictures does not count them, only the 60 uploads an hour end it. The server was not restarted and did not run out of memory. The started server definition was idle next to this run.

   The measurement and the remedy that the criterion asks for are there. In every scene the last refusal came within the first 20 seconds; the developer measured that without the remedy they go on. What stays is a short time in which another person reads "try again"; his next try is stored. I do not call it met, because the criterion says "if others are still refused, the architect names the remedy", and they still are. **For the architect and the Manager:** accept the rest, or name something more. It does not block the gate.
2. **The three attack tests still prove what they proved.** I read each change. Only the sender of a part of the requests is another one; he is of the same society and has the same role, and every request, file and assertion is the same. The attacks are on the content (formulas, leading characters, search texts), and none depends on who sends. What they no longer show is that one person can send all of them in a row, and since B-004 he may not.
3. **`OneTimeTimingIT` is still a fair test of F-006 AC-7.7.** The limit of 20 % is the same and each measurement must make all 2,000 requests. A real slowdown raises all three values, so the middle one too; one pause of the machine does not. The three values of four CI runs lie within 2 to 14 ms of the middle (7.1 to 9.8 % of the rest). One remark, not new: the step with the notifications is measured once, so a pause there makes the percentage smaller, not larger.
4. **"System status": a defect, Minor (BUG-1).** It is wrong for every person on every server, in the web app and by its code on the phone, and it can send people to the committee for nothing. Nobody is kept from any work and no data is concerned. **It should be repaired before the first server that other people use.** The way is a decision of the architect, because the proxy hides these addresses on purpose.
5. **"Wait a minute": a defect, Minor (BUG-2).** The limit itself is right and the time in the answer is exact (tested). But the sentence is false, and a secretary who follows it is refused again up to ten times. The texts of other limits already name the real time (`{{wait}}`), so the repair is a text in three languages. The wording is that of the requirement, so the business analyst has to agree.
6. **V34 deletes nobody else.** I took the list of tables from the database, not from the migration. Five foreign keys point to a person: the membership itself, `society_member.invited_by`, `login_session`, `known_device` and `email_confirmation`. The migration names all four others, and each one alone stops it: exit code 2, the number of people and nothing about them, still V33, nobody deleted (tried with the command, and now in `V34ReferencesTesterIT`, which turns red when a table is missing). A person who has only a deleted membership stays.
   **One limit:** the audit log and the columns `created_by` / `updated_by` hold the id of a person as text, without a foreign key. V34 does not look there, so a person who is named only there is deleted and the id stays in the log without a person. No way of HSP leads to this: whoever acts has a membership, and the application may not delete one. An observation, not a defect.

## 5. Tests
### Added
| Class | Tests | What |
|---|---|---|
| `people/V34ReferencesTesterIT` | 1 | Every foreign key to a person stops V34 |
| `common/limit/LimitWindowTesterIT` | 5 | The time to try again; a refused person takes no place of his society |
| `common/ops/OperatorWarningsTesterIT` | 3 | 24 hours to the second, a cause that comes and goes, runs in a row |

### Counts
| Run | Unit | Integration (parts 1 + 2 + 3) | Skipped | Browser | Shared / web / phone |
|---|---|---|---|---|---|
| 52153391726, before the round | 1,624 | 2,118 | 2 | 135 | |
| 52212696312, before my tests | 1,701 | 703 + 855 + 647 = 2,205 | 2 | 71 + 64 = 135 | 1,095 / 720 / 456 |
| **52218937819, with my tests** | 1,701 | 703 + 864 + 647 = **2,214** | 2 | 71 + 64 = 135 | the same |

- 2,214 is 2,205 and my 9. Skipped as before: `BillingAutoRunJobIT.notDueBeforeTheBillDay` (from the 28th to the end of a month) and one of `PeopleTesterIT` (B-013).
- Job times of 52218937819: backend 2:49, integration 9:59, 8:40, 7:47, frontend 3:05, e2e 7:38 and 8:13, server 3:14. None above 13 minutes.
- No test was deleted or switched off since `53da07e9`.
- No full local run: the full run is CI. The 32 classes above ran here in the opposite order.

## 6. Observations
- `HSP_DB_BINDING_KEY` is new and not in the design. It works as described (`MigrationStepIT`); whether it is safe is a question for the security tester.
- The output of a step that V34 refuses holds the path of the jar on the server. Only the operator sees it.
- Across the whole test of the definition the log of the database and of the application held neither the number nor the address of the test person (searched for both).
- `smoke.sh` prints some lines "curl: (23)" on Windows. They come from `/dev/null` there and change no result.

## ▶ START NEXT AGENT
See the end of the note "tester → security-tester (gate G-1)" in `HANDOFF.md`.
