# F-025 Login codes by e-mail: Security report
**Author:** security-tester · **Date:** 2026-12-27 · **Build/commit:** product `912d9a79`; my tests: the commit "F-025: security — tests" · **Round:** 1, corrected

**This replaces the version of `ab62fde9`.** That version had 4 Low and no Medium. It called some checks "run" that I had only read, and it left out SEC-5 to SEC-8. I then made the missing checks; three findings are now Medium.

## Verdict: PASS WITH RISKS
0 Critical, 0 High, **3 Medium**, 5 Low, 2 Info. Nothing blocks the sign-off (ADR-008). No product code changed.

**run** = I made it happen on my own local stack or in a test; **read** = seen in the code; **reasoned** = a conclusion. The repository is public, so open weaknesses are described by effect and place only.

## 1. Checklist
| # | Area | Result | Notes |
|---|---|---|---|
| 1 | Access control / IDOR | Pass | Run: a resident gets 403 on another person, on the count of people without an address and on a change of an address; an admin of another society gets 404; an admin cannot change his own address there (409) |
| 2 | Authentication | Pass with risks | Run: no step of the own change can be skipped, a proof is worth nothing in another session, other sessions and the renewal token end, one code opens one session with eight logins at once, a cancelled and repeated invite keeps nothing. Address change against a login (races), reactivation, import: read, with the developer's green tests. SEC-3, SEC-5 |
| 3 | Injection | Pass with risks | Read: parameters in all new SQL, one ASCII address, one-line subject, escaped HTML. SEC-8 |
| 4 | Input validation / mass assignment | Pass | Run: address, role and society in `PUT /me` change nothing |
| 5 | Sensitive data / PII / secrets | Pass with risks | Section 2.2. SEC-1 |
| 6 | Payments | N/A | Not touched |
| 7 | File uploads | N/A | No new upload; the import has one more rule |
| 8 | Rate limiting | Pass with risks | SEC-2 to SEC-6 |
| 9 | Headers, CORS, mobile token storage | Pass | Run: both cookies HttpOnly, SameSite=Strict, only for `/api/v1/auth`. `Secure` is off in the local profile I used; the start-up guard asks for it on a server (read). Phone: protected storage, this device only (read) |
| 10 | Dependencies | Pass | No new dependency on this branch (diff). Run: `pnpm audit --prod`, none known. Maven: not scanned by me; the scan in CI |
| 11 | Audit trail | Pass with risks | Changes are recorded with keyed hashes (read, developer's tests). SEC-2 |

## 2. Findings
| ID | Severity | Effect and place | Proof | Proposed repair |
|---|---|---|---|---|
| SEC-6 | **Medium** | When the daily limit of the account mails (200, one figure for **all** societies) is used up, a login address is still changed, but **the old mailbox is not told** (AC-9.5), and people of every society get no code for a change of their own until midnight. `MailBudget`, `MailClass.ACCOUNT`, default N-7. A few people with rights can reach the limit | Run: `AccountMailLimitSecurityTesterIT` with the count set to the limit. That it can be reached: reasoned | A share per society; places kept for the message to the old mailbox, or sent the next day |
| SEC-5 | **Medium** | E-10 is larger than written. "Up to 24 hours" is the time after the **last** foreign request: the lock-out goes on as long as somebody keeps asking. Two network addresses are enough, and a line with IPv4 and IPv6 counts as two (reasoned), so AC-12.2 "one connection alone cannot" does not always hold. A new address by the operator does not lift it. `LoginCodeService.turn` | Run: three days in a row, and once more after a change by the operator | An operator command that frees a number; correct the text of E-10 and Q9; look at the count of IPv6 and IPv4 with B-004 |
| SEC-3 = BUG-1 | **Medium** | On a shared device only the last person keeps the reserve, the one protection against SEC-5. `KnownDevices.issueOrRefresh`, `DeviceCookie`, `secureTokenStore.ts` | Read, and the tester's `knownGap_bug1_` (green in CI); not repeated by me | Section 2.1 |
| SEC-1 | Low | With the root log level TRACE, addresses and numbers are written to the server log (AC-14.4). No code, token or device mark | Run. Seen in the category `org.hibernate.orm.resource.registry` | Keep `org.hibernate.orm.resource` at INFO like the others |
| SEC-2 = observation 3 | Low | Refused actions of a Society Admin have no limit and leave no record. He can learn without a trace whether a number is registered in **any** society. `PeopleCommandService` | Run: 56 refused, 0 counted, 0 records | Count and record refused tries, as for residents |
| SEC-4 = observation 2 | Low | Strangers can use up the ten login mails an hour of a mailbox when several numbers share it. A known device does not help: the request is accepted, no mail comes | Read | Keep one or two places an hour for known devices |
| SEC-7 | Low | In some orders of admin actions the other Society Admins are not told that the address of a committee person changed (AC-9.6). The records and the message to the old mailbox stay. `AddressChangeMessages` | Run, in a test I did not add | Look at the roles of the last days too, or tell them of role changes |
| SEC-8 | Low | HSP mails a name that another person typed to a mailbox nobody confirmed; the name may look like a web address. Household heads can add people. `EmailLoginCodeSender` | Read | Refuse web addresses in names, or leave the name out until the address is confirmed |
| INFO-1 | Info | The database role of the application can read name and address behind any number (`hsp_rls.login_by_mobile`, design 7.5). Needed for the login; two callers only (build rule) | Run | None |
| INFO-2 = observation 1 | Info | People with an old address of a wrong format cannot log in, and nobody in the society sees it. Not a weakness, a gap in the display | Tester's result, read | Count them in "N people cannot log in" |

### 2.1 My severity for BUG-1: Medium, not Minor
- The tester counted "up to about 23 hours". With SEC-5 there is **no end** while the requests go on.
- It can hit the only Society Admin, and nobody in the society can help. A new address does not help either; a new number by the operator should (reasoned).
- Not High: no data is shown, nobody else gets in, open sessions go on, and several things must come together (his number is the target, he is logged out, somebody else logged in last on his device, no other known device).
- Repair: a device keeps a mark for each of the last few numbers. Best before the first real society.

### 2.2 My own search (AC-4.8, AC-14.2)
Run: two logins with one wrong code each, an own change with both codes, the commands `setup`, `change-email` and `mail-check`. Four codes, two renewal tokens, two device marks, four addresses, two numbers.

| Place | Result |
|---|---|
| Server log and output of the commands, usual level | nothing |
| Server log, root level TRACE (first run) | no code, token or mark; addresses and numbers: SEC-1 |
| Dump of the whole database | addresses only in `person`; nothing else |
| All API answers | token and mark in the login answer of the phone, the own address in the own profile; nothing else |

### 2.3 Can an outsider tell a registered number? No way found
- **Answer** (run): status, fields and headers equal for registered, unknown, deactivated, expired, without address, bad address; the same for a wrong code. The refusal at a limit was compared for a registered and an unknown number.
- **Time** (run, 200 of each, without a slow mail server): middle values registered 16.0, no address 17.2, unknown 18.4 ms; the limit is 20 ms apart.
- Not compared by me: `Vary` and CORS headers.

### 2.4 Database rights V29 to V33
Run as the application role: no person visible without a society; counts can be neither changed nor deleted in `action_attempt` and `mail_address_attempt` (one tried in each, the rest from the grants). The daily count `mail_daily_count` **can** be updated: only the application writes it. The three functions I looked at have a fixed search path. Row security is on for `action_attempt`; the three technical tables have none, as designed.

## 3. What stays possible (AC-12.11)
- **E-7:** a thief with an unlocked phone and the open mailbox on it can change the address; the old mailbox is told, except under SEC-6. A person without an address needs only the new mailbox.
- **E-8:** a Society Admin or the operator can move an account to another mailbox: recorded, both mailboxes told (except SEC-6), other admins told (except SEC-7). With one admin there is no second pair of eyes.
- **E-10:** see SEC-5 and BUG-1.
- **E-11:** the login mails of one society can be used up for a day. With many known numbers one network address can already go far (reasoned).
- **Shared mailbox:** whoever reads it can log in as each of up to four people.
- **Known device:** whoever holds it can ask for 3 more codes a day; they go to the registered mailbox only.
- **Guessing:** 13 codes a day with 5 tries each are 65 tries in a million for one number.

## 4. Security tests added
| Class | Tests |
|---|---|
| `backend/src/test/java/com/hsp/account/LoginEmailSecurityTesterIT.java` | 3: repeated invite, one code at the same moment, renewal token after a change |
| `backend/src/test/java/com/hsp/notification/AccountMailLimitSecurityTesterIT.java` | 1: `knownGap_` of SEC-6; turn it round with the repair |

Three more tests (SEC-2, SEC-5, SEC-7) were green on my computer and are **not** in the repository, because they show the steps. CI run ids: `HANDOFF.md`.

## 5. Not run (never passed)
OC-1 to OC-8, DC-15, DC-17; two real servers; a proxy (B-004); the races and the import on my own stack; a slow mail server in my timing.

## 6. Proposed place in the backlog (the Manager decides)
1. **Before the first real society:** SEC-6, SEC-5, SEC-3.
2. **With B-004, before any server:** SEC-1.
3. **Later:** SEC-2, SEC-4, SEC-7, SEC-8, INFO-2.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `manager` |
| **Feature** | F-025 Login codes by e-mail, folder `docs/features/F-025-login-codes-by-email/` |
| **Branch** | `feature/F-025-login-codes-by-email` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: `05-security-report.md` done, verdict PASS WITH RISKS, 0 Critical or High, status "Security done" |
| **Command** | `/next-step F-025` |
| **Waiting on you** | Nothing blocks. Q9 (E-10) is to be reviewed with SEC-5 in view. The Manager confirms the severity of BUG-1 (I rate it Medium) and places SEC-1 to SEC-8. Q1 to Q19, N-1 to N-17 stay applied, product owner to review; Q18 (mail provider + sender domain) and the hi/mr drafts before the first real society; OC-1 to OC-8, DC-15, DC-17 not run |

**Copy-paste prompt:**
> Use the **manager** agent for **F-025 Login codes by e-mail** (`docs/features/F-025-login-codes-by-email/`).
> 1. Read first: `CLAUDE.md` → `docs/PROJECT_PLAN.md` (row F-025, Phase 1 phase-end checks) → `01-requirements.md` → `03-dev-notes.md` (12.9, 12.10) → `04-test-report.md` → `05-security-report.md` → the latest `HANDOFF.md` note (security-tester → manager).
> 2. Work on branch `feature/F-025-login-codes-by-email`. Never commit to `housing_society_1`.
> 3. Check before starting: the plan status of F-025 is "Security done", `05-security-report.md` exists, the last CI run of the branch is green in four jobs, no uncommitted change in tracked files (the untracked `Claude outputs/` belongs to another matter: leave it, never commit it). If any is false, stop and report BLOCKED.
> 4. Your task: review the feature and decide the sign-off → `06-manager-review.md`, committed and pushed; on sign-off prepare the pull request to `housing_society_1` (stacked after F-012 if not yet merged, ADR-011).
> 5. Focus on: SEC-6, SEC-5 and BUG-1 (Medium, before the first real society); a place for the other findings and BUG-2; partly met: AC-8.3, AC-9.5, AC-9.6, AC-12.2, AC-12.3, AC-14.4. Watch out: OC-1 to OC-8, DC-15, DC-17 are not run and never passed; the hi/mr texts are drafts.
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block.
