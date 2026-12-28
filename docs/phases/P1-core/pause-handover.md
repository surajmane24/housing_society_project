# Phase 1 fix round: hand-over for the pause
**Owner:** Manager · **Written:** 2026-12-28, after gate G-1 · **For:** the product owner, and a new Claude session on another computer that knows nothing of the first one

The product owner pauses the round here. Batches 5 to 11 are built on another computer. This file holds what was not written down anywhere else. The plan is [`fix-round-plan.md`](fix-round-plan.md), the design [`02-design.md`](02-design.md).

> **2026-12-28, product owner:** the round goes on on the first computer after all; nothing was built or pushed from the other one. Batch 5 is built. This file stays useful for a later move (its sections 1 and 7 show the state before batch 5).

## 1. Where the round stands
- **Branch:** `phase/P1-phase-end-fix-round`, pushed, one branch for the whole round. Nothing of the round is on `housing_society_1` yet.
- **Done:** steps 1 to 5. Batches 1 to 4 and gate G-1 are closed: 10 items. No Critical or High finding and no Critical or Major defect is open.
- **Open:** 40 items in batches 5 to 11, with 141 criteria. The requirements and the design for all of them are finished. The next free migration is **V37**.
- **Last full run on the product code:** CI 52245576974: 1,702 unit tests, 2,229 integration tests (2 skipped, both explained in the plan, 8.1), 135 browser tests, eight jobs green.

**The order up to the pull request**
1. Developer: **batch 5** (prompt in section 7), then batch 6
2. **Gate G-2:** tester, then security tester, over batches 5 and 6, with the points of plan section 7a
3. Developer: batches 7, 8, 9, 10, 11, one run for each
4. **Final run:** tester, then security tester (plan sections 7 and 7a)
5. Manager: review of the round, then **one** pull request to `housing_society_1`
6. The product owner merges it. The sign-off of Phase 1 also needs plan section 8.3

## 2. Set up the new computer
The README is the guide; this is the order and what it does not say.

1. **Computer.** 64-bit Windows, macOS or Linux. **16 GB of memory is the least, and tight; 32 GB is comfortable.** Keep about 30 GB of disk free (an estimate: images, Maven and pnpm downloads, builds and a second copy of the project). Give Docker about 8 GB of memory. Use mains power and switch sleep off for long runs.

   | Work | Free memory it needs |
   |---|---|
   | One or two backend test parts at a time | 3 GB, never more than two parts |
   | The server definition (`infra/server/smoke.sh`) | about 2.5 GB, nothing heavy next to it |
   | The load test of the final run | about 4 GB, nothing next to it |
   | The virus scan of batch 7, a container of its own | 2 GB planned, to be measured in T-7.1 |

2. **Is it a clean Windows computer that never had HSP, Docker, Java 21, Node 24 or pnpm?** Then this is the chance for the check nobody could run so far (B-036): read `docs/phases/P0-foundation/phase-end-checks.md` section 2 **before you install anything**. The tools of point 3 come first and are not timed; the time runs from the clone until the backend, the web app and the Expo server run, with the README only. If the computer is not clean, B-036 stays "not run".
3. **Tools** (README "Prerequisites"):

   | Tool | Version | Why |
   |---|---|---|
   | Git | 2.40 or later; on Windows with Git Bash | the scripts of the repository are bash scripts |
   | Docker Desktop, or Docker with Compose on Linux | recent, running | local services and every backend integration test |
   | Java, a full JDK | 21 | Maven is not needed, the wrapper brings it |
   | Node.js | **24** (`.nvmrc`) | also for every commit: the commit hook formats the files. With Node 22 it does not work |
   | pnpm | 10 (`package.json`: 10.0.0) | `corepack enable`, or `npm i -g pnpm@10` |
   | Google Chrome | installed | the browser tests use it and download none |
   | GitHub CLI `gh` | recent | CI runs, logs and the pull request |
   | Python 3 | any recent one | only for the load test of the final run |
   | Claude Code | recent | agents, skills and commands come with the clone (`.claude/`) |

4. **Sign in to GitHub:** `gh auth login` (GitHub.com, HTTPS, browser), with the account that may push to the repository; then `gh auth status`. Pushing a changed workflow needs the scope `workflow`: `gh auth refresh -s workflow`. Set `git config user.name` and `user.email`; both can be read by everybody, because the repository is public.
5. **Clone and switch:**
   ```
   git clone https://github.com/surajmane24/housing_society_project.git
   cd housing_society_project
   git switch phase/P1-phase-end-fix-round
   git status
   ```
6. **First start,** as the README says: copy `.env.example` to `.env`; `pnpm install`; `pnpm infra:up`; start the backend; `pnpm setup:first-society`; `pnpm dev:web`. The database starts empty.
7. **Check that the computer can do the work** before batch 5 starts:
   ```
   pnpm format:check && pnpm lint && pnpm typecheck && pnpm test
   cd backend
   ./mvnw verify -DskipITs                                               # unit tests; on Windows ./mvnw.cmd
   ./mvnw verify -DskipUnitTests=true -Dit.test=HealthAndFlywayIT        # one test with a database container
   ```
   Then `gh run list --branch phase/P1-phase-end-fix-round --limit 3`: the newest run is green in all eight jobs.

**What does not come with the clone**
- Files that git does not track: `.env` with the local settings, builds, downloads, and the folder `Claude outputs/`, which is not part of this round
- The local database with its data, the stored files and the caught mails. Nothing of the round needs them
- The local branch `feature/F-012.1-bank-statement-payments`: it was never pushed. F-012.1 is not planned and waits for a decision of the product owner. If he wants the branch on the other computer, he decides how it gets there; a push makes it public
- Settings and notes of Claude Code on the first computer, and its sign-ins. What mattered in them is in sections 3 and 4

## 3. How the product owner wants the round to run
- **Without stopping.** One session coordinates: it starts each agent itself and goes from stage to stage. He is not handed commands to run between stages.
- **Recommended defaults** instead of questions. Each is recorded as **"Default applied, product owner to review"**, never as approved, and all are listed at the end.
- **Stop only for:** a question without a safe default; a Critical or High finding that needs a decision; a third rework round at the same stage; a pull request to merge.
- **He merges,** nobody else. He owns the repository settings too.
- **Status reports:** in English, short and plain, a small table. "Where are we now?" means: look at git, CI and the running agents first, then answer. "Pause" means: stop the agent and say what is saved.
- The START NEXT AGENT block goes into every note. He sees it at the end of the round, or when the round stops for him.

## 4. Working rules of the round
They stood only in the prompts. They add to `CLAUDE.md`.

**Public repository**
- An open **Critical or High** finding stands in tracked files, test names and commit messages by its **effect only**. Its method and its test go to the coordinator outside the repository, and are pushed together with the repair.
- Every other weakness: by its effect as well. No personal data, no secret, no real domain or address anywhere.

**Tests**
- Never weaken, skip or simply repeat a failing test. Read the log, find the cause, repair it, say what it was. No limit is raised to make a test green.
- Never report a check that did not run as passed. A real server, a real domain, a public certificate, a real mailbox and the device checks are **not run**.
- Run **all** backend unit tests before the first push and read the end of the output: the rules for SQL and architecture are unit tests.
- At most **2 backend test parts at a time**, and only with **3 GB of memory free**. Leave the full suites to CI.
- Compare times and memory with a run on the same computer, never with figures of the first one.

**CI**
- A run takes about 10 to 13 minutes. **A push cancels the run in progress:** push when the last one is finished, or accept it.
- **No job above 13 minutes.** `backend-integration-1` has taken 12:55 already, and batches 9 and 10 add to it: move a package to another part (`backend/src/test/it-part-*.txt`) or add a part. New job names go to the product owner (B-088).
- CI is green before the next batch starts.

**The product owner's own installation**
- The local installation of section 2 (compose project `hsp` with its three containers, the ports of `.env.example`, 8080 and 3000, `backend/target`, `web/.next`) is his. Agents do not stop, change or use it.
- Agents work in a second copy outside the project folder, with their own container names, ports and databases, and stop only what they started.

**Git**
- One commit for each item, `P1: <stage> — B-0XX <what>`. Stage files by name, never `git add -A`. Do not bypass the commit hook.
- Never commit to `housing_society_1`, never force-push, never merge the pull request, never delete a branch, never change a repository setting.
- The business analyst has no shell: the coordinator commits his files.

## 5. Defaults applied, product owner to review
**None is approved.** The full question and the default stand at the place in the last column.

**Look first at D-25, with D-5 and D-17, before batch 5 starts.** The question: may the operator free a number in this way, by a call back and for one network address that the person reads out, for 30 minutes? The product owner was asked three times whether this way should change and has not answered. **Without an answer the default is built.** Then D-36 and D-37.

| # | Subject | Text |
|---|---|---|
| **D-5**, **D-17**, **D-25** | B-089: a command for the operator with a call back; whom he may free; for one network address and 30 minutes | plan 5; requirements 5; design 0.3 |
| **D-36**, **D-37** | B-107: 3 uploads and 8 downloads at a time for one person; the rest of AC-B004.9 is accepted | design 13.8 |
| D-1 | B-052: one row "Earlier dues of the flat" | plan 5 |
| D-2 | B-060: message when the approval of expenses is switched | plan 5 |
| D-3 | B-067: 20 normal notices in 24 hours | plan 5 |
| D-4 | B-076: 10 steps with a message in an hour | plan 5 |
| D-6 | B-065: PDFs only with a virus scan | plan 5 |
| D-7 | B-091: the old mailbox is always told | plan 5 |
| D-8 | B-025: images from public mirrors (built) | plan 5 |
| D-9 | B-074: the place of a complaint can be taken away | plan 5 |
| D-10 | B-073: a mail to the operator (built) | plan 5 |
| D-11 | B-097: no name until the address is confirmed | plan 5 |
| D-12 | B-006 and B-013 move to Phase 2 | plan 5 |
| D-13 | B-044 is built in this round | plan 5 |
| D-14 | New Hindi and Marathi texts are drafts | plan 5 |
| D-15 | B-090: a device remembers 5 people | requirements 5 |
| D-16 | B-095: 2 of 10 mail places for known devices | requirements 5 |
| D-18 | B-094: refused actions count in the same limit | requirements 5 |
| D-19 | B-073: a warning once in 24 hours (built) | requirements 5 |
| D-20 | B-065: older PDFs are not scanned | requirements 5 |
| D-21 | B-097: two people with one mailbox | requirements 5 |
| D-22 | B-067: Urgent notices have their own limit | requirements 5 |
| D-23 | B-076: all handlers count together | requirements 5 |
| D-24 | B-052: who gets the row | requirements 5 |
| D-26 | B-092: which criterion gives way. **Said exactly 2026-12-28:** the proof of a change lives at most 30 minutes after step one; a whole change takes at most 45 minutes from its first code, in three steps of 15. "Up to 30 minutes in all" was not exact | design 0.3 and 14.4 |
| D-27 | B-091: kept places, the old address for 3 days at most | design 0.3 |
| D-28 | B-096: a role counts 7 days back and after | design 0.3 |
| D-29 | B-073: when the operator is warned (built) | design 0.3 |
| D-30 | B-004: figures of the request limits (built) | design 0.3 and 5.2 |
| D-31 | B-065: a server without the scan service | design 0.3 |
| D-32 | B-050: how a joined emoji is counted | design 0.3 |
| D-33 | B-097: the name of the society stays in the mails | design 0.3 |
| D-34 | B-104: what "System status" asks (planned, batch 11) | design 13.8 |
| D-35 | B-105: the limit text names the real time (planned, batch 9) | design 13.8 |
| D-38 | B-111: two codes of one number may be less than 60 seconds apart when one is from the reserve of a known device (built) | design 14.8 |
| D-39 | B-097: the text of the code mail to a present address that is not confirmed (a draft of the developer, built) | design 14.8 |
| D-40 | B-112: the former address is stored for every message to a former mailbox until it is sent, 3 days at most; it changes D-27 (built) | design 14.8 |
| **D-41** | B-113: a login address is changed only when the message to the former mailbox has its place, today or on one of the next two days; otherwise nothing is changed and the person reads when to try again; the operator's command needs no place. It changes D-7 and D-27 (planned, step 7c) | design 15.9 |
| D-42 | B-114: the message to a former mailbox is tried for 3 days from the change, 9 times; a place of the day belongs to a message, not to a try (planned, step 7c) | design 15.9 |
| D-43 | B-115: a stop of the server waits up to 15 seconds for e-mails that are being sent; the container gets 60 seconds instead of 40 (planned, step 7c) | design 15.9 |
| D-44 | B-116: on the flat screens one action of a Society Admin counts for each new person; it changes D-18 (planned, step 7c) | design 15.9 |
| D-45 | B-117: the lines of `change-email` (planned, step 7c) | design 15.9 |

plan 5 = `fix-round-plan.md` section 5 · requirements 5 = `01-requirements.md` section 5 · design = `02-design.md`

## 6. What only the product owner can do
**Before batch 5:** set up the computer (section 2); answer D-25 with D-5 and D-17, or say nothing and the default is used.

**During the round:** nothing. Better not merge anything else into `housing_society_1`, also no Dependabot pull request.

**At the end:** merge the pull request of the round.

**Any time, at the latest where plan section 8.3 says:**
- Make the eight CI jobs required (B-088): `backend`, `backend-integration-1`, `backend-integration-2`, `backend-integration-3`, `frontend`, `e2e-1`, `e2e-2`, `server`
- Decide whether the repository stays public
- Decide whether F-012.1 is planned
- Choose the mail provider and the sender domain (Q18); then the checks with a real mailbox
- A server with a domain and a certificate; the phone checks; B-036
- Read and approve the Hindi and Marathi texts; review the defaults

## 7. Start on the other computer
**First message for the new Claude session** (opened in the project folder, after section 2):
> Go on with the Phase 1 phase-end fix round. Read `CLAUDE.md`, then `docs/phases/P1-core/pause-handover.md` completely, then sections 2, 3, 5, 7 and 7a of `docs/phases/P1-core/fix-round-plan.md`. You are the coordinator: run the round without stopping, as section 3 of the hand-over says. Check first: branch `phase/P1-phase-end-fix-round`, no uncommitted change, the newest CI run green, the checks of section 2 point 7 passed. Then start the **developer** for batch 5 with the prompt of section 7.

**Prompt for the developer of batch 5:**

> You are the **developer** for the **Phase 1 phase-end fix round, step 6, batch 5: nobody can be kept out (B-089, B-090, B-095)** (`docs/phases/P1-core/`).
>
> 1. Read first: `CLAUDE.md` → `docs/phases/P1-core/pause-handover.md` (sections 1, 3, 4, 5) → `docs/phases/P1-core/fix-round-plan.md` (sections 2, 3 and 5) → `docs/phases/P1-core/01-requirements.md` ("Batch 5": AC-B089.1 to .7, AC-B090.1 to .4, AC-B095.1 to .3) → `docs/phases/P1-core/02-design.md` (0.1 A-7, 0.2 point 3, 0.3 D-25, 3, 4, **5.4**, 5.9, 6, 7, 9 "Batch 5", 10, 11.2 R-1 and R-2, **13.7** rows 1, 4, 6, 7 and 11) → `docs/decisions/ADR-006-*.md` ("Amended 2026-12-28") → F-025 AC-12.1 to 12.6 in `docs/features/F-025-login-codes-by-email/01-requirements.md` → `docs/phases/P1-core/03-dev-notes.md` (batches 2 and 4: failures and causes) → the latest note in `docs/phases/P1-core/HANDOFF.md`.
> 2. Work on branch `phase/P1-phase-end-fix-round`. Never commit to `housing_society_1`, never force-push, never merge, never delete a branch, never bypass a hook, never change a repository setting.
> 3. Check before starting: the branch is checked out and equal to `origin`, step 5 in `fix-round-plan.md` says Done, no uncommitted change in tracked files, the newest CI run of the branch is green in all eight jobs, `housing_society_1` has nothing the branch does not have (if it has, merge it into the branch and run the tests first). Java 21, Node 24, pnpm 10 and Docker answer. Ask the coordinator whether the product owner has answered D-25 with D-5 and D-17. No answer: build the default. Another answer: stop, because the architect changes the design first. If CI is red, read the log and find the cause first.
> 4. Your task: build **T-5.1 to T-5.5** in this order: **B-090** (T-5.1), **B-095** (T-5.2), **B-089** (T-5.3 to T-5.5). Deliver the code, the migration `V37__known_requests.sql` (table `operator_pass`, column `mail_address_attempt.known`), the operator command `free-number`, the tests named in the design, the fourth case in the README part "The only Society Admin cannot log in", and a section "Batch 5" in `03-dev-notes.md` with all 14 criteria marked done, not done or partly, each with its evidence. Commits `P1: dev — B-0XX <what>`, at least one for each item. CI green before you finish, with the times of every job written down (a job above 13 minutes is brought down in this batch).
> 5. Reuse: `KnownDevices`, `KnownDeviceStore`, `DeviceCookie`, `LoginCodeService` (its method `turn` and the reserve), `MailBudget.takeForLoginCode` with `MailLoginCodePlaces`, `HmacHasher` (`mobileHash`, `addressKey`), `SetupCommand` with `change-email` and `renew-invite` as the pattern of a command, `scripts/setup-command.mjs`, `AuthCleanupJob` and the definer functions of `hsp_rls` for the clean-up, `CommandRunner`, `OwnerJdbc.together` and `MutableClock` in tests, `deviceMarkStore` on the phone. Run `reuse-check` before anything new. The contract changes (`deviceMark`, up to 219 characters): run `pnpm api:sync` and commit the result with the code.
> 6. What exists and what is new: `LoginEmailTesterIT.knownGap_bug1_onASharedBrowserOnlyTheLastPersonKeepsTheReserve` is turned round and loses `knownGap_`. `KnownDeviceIT`, `KnownDeviceForgottenIT`, `SameAnswerIT`, `AnswerTimeIT`, `MailAddressLimitIT`, `MailBudgetIT`, `OperatorCommandIT` and `mobile/src/lib/secureTokenStore.test.ts` exist: extend them. `KeptOutIT` and `MailLoginPlacesIT` are new. Where the design says `KnownDevicesIT`, use the existing `KnownDeviceIT`.
> 7. Watch out:
>    - **Nothing is told.** The answer of `/auth/otp`, its time and the number of statements are the same for a registered and an unknown number, with and without marks, with and without an open pass, before and at the limit. Both look-ups always run, the one for marks always with exactly 5 hashes.
>    - No figure of F-025 AC-12.1 to 12.6 changes: the reserve stays 3 in 24 hours over devices and passes together, the mails of one mailbox stay 10 an hour. A request that is not known never gets the 9th or 10th place.
>    - The marks belong to the server: a client never reads or changes the text. A device with one old mark keeps working. A damaged text or one with more than 5 parts counts as no mark and never stops a login. The cookie stays `HttpOnly`. Forgetting one person leaves the marks of the others.
>    - `free-number`: the existing commands take their values from `HSP_SETUP_...` variables and not as arguments, so that a number does not end up in the list of processes. Do the same (design and ADR-006 write `--mobile --address`), add it to `scripts/setup-command.mjs` and `package.json`, and note the deviation. On a server it runs as README "Server" says for `setup`; the running server must accept the pass that this other process wrote, so both use the same keys. Output masked, record without number and address, `NOT DONE` with an error code for an unknown number or a missing or invalid value, and nothing changed. No endpoint, no screen, no button.
>    - The network address is the real one of the caller, also behind the proxy; the server definition is IPv4 only. IPv6 counts as its /64 network, as today.
>    - **V37** is run by an owner without superuser rights and needs its rights for the application role (`${approle}`), like V33 and V36. Update every list that names the newest version or every table: `HealthAndFlywayIT`, `RlsInventoryIT`, `PlatformTablesRlsIT`, `GuardRails`, `SqlNameRules`. Never edit an applied migration. The CI job `server` must be green.
>    - A person and his membership are written in one transaction, also in tests. Test classes leave nothing behind for the classes after them; run yours once in the opposite order too (`-Dfailsafe.runOrder=reversealphabetical`).
>    - The defaults D-5, D-15, D-16, D-17 and D-25 are **not approved**: write "Default applied, product owner to review".
>    - The repository is public: no personal data, no secret, invented numbers and addresses only, weaknesses by their effect only, also in test names and commit messages.
> 8. Leave the product owner's own local installation alone: the compose project `hsp` with its containers and the ports of `.env.example`, 8080 and 3000, and the folders `backend/target` and `web/.next`. Work in a second copy outside the project folder with your own container names, ports and databases, and stop only what you started. At most 2 backend test parts at a time, and only with 3 GB of memory free; `infra/server/smoke.sh` needs about 2.5 GB and never runs next to them. Run all backend unit tests once before the first push and read the end of the output. Leave the full suites to CI; a push cancels the run in progress. Node 24 for pnpm and for commits. Stage files by name, no `git add -A`; if a folder `Claude outputs/` is there, never commit it.
> 9. Never weaken, skip or simply repeat a failing test: read the log, find the cause, repair it, and say what it was. Never report a check that did not run as passed. Not run, by nobody: a real server, a real domain, a public certificate, a real mailbox, the device checks.
> 10. Set step 6 in `fix-round-plan.md` to "batch 5 Built", update the three rows in `docs/PROJECT_PLAN.md`, `docs/FEATURE_REGISTRY.md` for every new reusable piece, and the README list "Before any server". Append your note to `HANDOFF.md`, commit, push, wait for CI. The round runs without stopping: the next agent is the **developer** again for batch 6 (design 5.5, 9 "Batch 6", 13.7 row 5: five names in the mail check, V38), then the tester for gate G-2. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block with a full copy-paste prompt for batch 6.
>
> Report back: result for each task with evidence, criteria met / partly / not met, how you showed that nothing is told, CI run numbers and job times, failures on the way and their causes, deviations from the design, new defaults or open questions, and the block.
