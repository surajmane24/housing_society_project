# Phase 1 phase-end fix round: Developer notes
**Author:** developer · **Plan:** `fix-round-plan.md` · One section for each batch.

# Batch 1: CI (B-099, B-015, B-025)
**Date:** 2026-12-28 · **Round:** 1 · No design needed (plan section 3)

## 1. Task checklist
- [x] B-099: `backend-integration` is two jobs (`c4b35d14`, balanced again in `0b992d38`)
- [x] B-015: traces of a failed `e2e` run are kept 7 days (`3fdd5663`)
- [x] B-025: the images of CI come from public mirrors, by digest (`2b11f112`)

**Names of the jobs for B-088 (required checks):** `backend`, `backend-integration-1`, `backend-integration-2`, `frontend`, `e2e`. The old name `backend-integration` no longer exists.

## 2. Files changed
- CI: `.github/workflows/ci.yml`, new `.github/scripts/ci-images.sh`
- Backend, tests only: new `backend/src/test/it-part-1.txt`, new `IntegrationPartsTest`, `TestImagesTest` (one check more), `TestImages` (comment)
- Documents: `README.md` (CI), `docs/FEATURE_REGISTRY.md`, `docs/PROJECT_PLAN.md`
- Product code, `backend/pom.xml`, `compose.yaml`, web, mobile, shared, migrations: not changed

## 3. How it works
- **B-099.** `it-part-1.txt` names packages (billing, complaint, expense, notice, report). Part 1 runs only these (`-Dfailsafe.includesFile`), part 2 everything except these (`-Dfailsafe.excludesFile`, the same file). So no class can be in both or in none, and a class of a new package goes into part 2 by itself. The contract step stays in part 2, where `OpenApiSpecExportIT` runs. Both jobs come from one definition (matrix); one red part does not stop the other. The limit is 30 minutes as before.
- **B-015.** `retention-days: 7` on `e2e-failure`. The backlog row speaks of two upload steps; the job has one.
- **B-025, default D-8 applied, product owner to review.** `ci-images.sh` asks for each image by its digest, first from `mirror.gcr.io`, then from a second source (`public.ecr.aws` for PostgreSQL, `ghcr.io` for the S3 server and Mailpit, Docker Hub for the small clean-up helper `ryuk`), 3 rounds with a pause, and gives it the usual name. No account, no secret. The containers of `e2e` start with `--pull never`, and the three Java test steps are followed by a check that is red if a test downloaded an image itself. The job `backend` needed it too: a few of its tests start a database.

## 4. Reuse
- Reused: `maven-download.sh`, `show-failed-backend-tests.sh`, the cache steps, `TestImages`.
- New (registry updated: yes): `ci-images.sh`, `it-part-1.txt` with `IntegrationPartsTest`.

## 5. Results
| CI run | Commit | backend | integration-1 | integration-2 | frontend | e2e | Integration tests |
|---|---|---|---|---|---|---|---|
| 52153391726, before | `53da07e9` | 3:34 | 14:50 (one job) | | 4:46 | 15:21 | 2,118 |
| 52156539945, first split | `c4b35d14` | 3:21 | **14:12** | 9:16 | 4:04 | 13:20 | 1,283 + 835 = 2,118 |
| 52158737276, first attempt | `0b992d38` | 3:24 | 11:46 | 10:22 | 3:52 | 16:15 | 1,088 + 1,030 = 2,118 |
| 52158737276, second attempt | `0b992d38` | 2:29 | 11:34 | 11:48 | 4:08 | 12:58 | 1,088 + 1,030 = 2,118 |

- All runs green. Skipped: 2 in each run (`BillingAutoRunJobIT`, `PeopleTesterIT`), as before the split.
- **Every class once:** the test reports of both parts compared by name with the 353 classes of run 52153391726: none in both, none missing, none new, the same number of tests in each class.
- **Balance:** the first split was right in number but not in time (14:12 on a slow runner), so `flat` and `setup` went to part 2. The class times of eight earlier green runs (13.9 to 21.9 minutes of tests in one job) give 6.1 to 11.3 minutes for part 1 and 7.8 to 10.6 for part 2, plus about 1.5 minutes for the other steps. This is a calculation, not a measured run on the slowest runner.
- Unit tests in CI: 1,627 (1,624 + 3 new). Browser tests: 135.
- Locally: `IntegrationPartsTest` 3 and `TestImagesTest` 2 green, in a copy outside the project folder. No full local run: no migration, `com.hsp.common` product code, security or shared package was touched.
- **Digests:** the digest of each of the four images is the same at Docker Hub and at `mirror.gcr.io`; the second sources were compared too (`docker buildx imagetools inspect`).
- **`ci-images.sh` with a stand-in for docker:** first 3 downloads refused: goes on with the next source and round, exit 0; all refused: 3 rounds, exit 1; unknown name: exit 1. In CI every image came from the first source in round 1, so the second sources have not been used in a real run.

### B-015: what the traces hold
The repository is public, so anyone with a GitHub account can download them.
- All 31 stored traces were read by a script (6,096 files, also inside the zip files). Mail addresses: only test domains (`example.in`, `example.com`, `example.test`, `hsp.local`) and message numbers with the name of the CI machine. Phone numbers: the invented `9000000xxx` / `9000001xxx`, the example in the input field, and three numbers that `people-tester.spec.ts` makes up from the time. Servers: `localhost`, invented names and private addresses of the CI machine.
- Secrets: a search for the usual forms of GitHub, AWS, Google and Razorpay keys and private keys found none. The workflow uses no secret of the repository.
- They do hold login codes and access tokens of the throw-away stack. The tokens (781) last 10 minutes and are signed with the published local-only key, which `StartupSettingsGuard` refuses outside the profiles local, test and dev.
- Limit of this check: a search for patterns. Screenshots were not looked at one by one; they show the same invented data.
- The 7 days apply to new runs. **The 31 old traces keep their 90 days** (the last until 2027-03-27). I deleted none; the product owner may.

## 6. Deviations
- B-099 has two commits: the second balances the parts after the first measurement.
- B-025: Docker Hub is still the second source for `ryuk`, because no second public mirror was looked for.

## 7. Known limitations
- A raised image version needs its new digest in `ci-images.sh`. If it is forgotten, `TestImagesTest` or the check after the tests is red.
- `mirror.gcr.io` is a cache of Google without a promise for every image; that is why there is a second source.
- Seven days were read in `ci.yml`, not seen on a stored file: no `e2e` run has failed since.
- Later batches add tests. If one part comes near 15 minutes, move one line in `it-part-1.txt`.

## 8. Self-verification
| Item | Status | Evidence |
|---|---|---|
| B-099 every class in exactly one part | ✅ | comparison above; `IntegrationPartsTest` |
| B-099 a new class falls into one part by itself | ✅ | same file as list and as exception; not tried with an extra class |
| B-099 each part clearly below 15 minutes | ✅ | 11:46 and 10:22; 11:34 and 11:48 |
| B-099 limit 30 minutes, contract step works | ✅ | `ci.yml`; step green in part 2 |
| B-015 7 days, no real data, no secret | ✅ | `ci.yml`; search above, with its limit |
| B-025 same digests, no account, no secret | ✅ | log of 52158737276, "from mirror.gcr.io … (round 1)" in all four Java jobs |
| B-025 `compose.yaml` unchanged | ✅ | `git diff 6e303620 -- compose.yaml` is empty |

**Self-check list:** 1 viewers, 4 inputs, 5 screens: do not apply, no product code changed. 2 watch-out items: contract step, `compose.yaml`, job names, all above. 3 deviations: section 6. 6 nothing weakened: no test deleted, disabled or loosened. 7 clean push: run in the note of `HANDOFF.md`.

## ▶ START NEXT AGENT
See the end of the note "developer → business-analyst (batch 1)" in `HANDOFF.md`.
