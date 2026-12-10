# F-001 Project setup: Manager review
**Author:** manager · **Date:** 2026-12-10 16:05 IST · **Mode:** B (stage verification), task-level: **T-9 only** (the Developer stage is still running, 9/16 tasks)

## Verdict (T-9): APPROVED, on one condition
**Condition C-1:** T-9 must be committed (one commit, `F-001: dev — T-9 …`) and pushed before T-10 starts. At review time the 19 T-9 files were uncommitted, although `03-dev-notes.md` §1 says they were committed.
This is **not** feature sign-off (mode C). F-001 cannot be marked Done until T-10…T-16, Tester and Security stages are complete.

## 1. Instruction compliance (T-9)
| Item | Expected (02-design.md §9 T-9, §4) | Found | Result |
|---|---|---|---|
| AuditedEntity / BaseEntity | UUID id, audit cols, soft delete, `@Version`; `@TenantId` society; `@PrePersist` guard | All present; created_* `updatable=false`; `isDeleted()` derived from `deleted_at` (as §4 says) | ✅ |
| SocietyContext + resolver | ThreadLocal context, fail-closed resolver, `runAs`, `runAsPlatform` | Present; NO_SOCIETY matches no row and is forbidden by the DB CHECK; context restored in `finally` | ✅ |
| HspRepository / Impl | Every delete path is a soft delete | 9 delete methods overridden; `delete(DeleteSpecification)` throws | ✅ |
| JpaConfig | Auditing with Clock, auditor `system` until F-002 | Present | ✅ |
| ADR-005 spike first | `findById` across societies | `SocietyIsolationIT.loadByIdOfAnotherSocietyReturnsNothing`; fallback not needed (dev notes §6) | ✅ |
| TestRecord reference CRUD in `src/test` | entity/repo/service/mapper/controller | All 7 classes under `src/test/java/com/hsp/testrecord`; `V9000__test_record.sql` in `src/test/resources`, Flyway test location only in `application-test.yml` | ✅ |
| Standard column block | §4 table incl. CHECK and partial unique index | `V9000` matches exactly | ✅ |
| ArchUnit | entities extend base, `@SQLRestriction`, no derived/bulk deletes | Rules present in `ArchitectureRulesTest` | ✅ |
| Registry updated (golden rule 9) | T-9 components listed | `FEATURE_REGISTRY.md` has BaseEntity/AuditedEntity, HspRepository, SocietyContext, reference CRUD | ✅ (uncommitted) |
| Self-verification table | per AC with evidence | `03-dev-notes.md` §8 | ✅ |
| Deviations explained | — | FactoryBean instead of `repositoryBaseClass`; 3 extra safety guards; all with reasons (§6) | ✅ accepted |
| Commit per task (golden rule 10) | committed | **Not committed** | ❌ → C-1 |

## 2. AC coverage (T-9)
| AC | Code | Test | Result |
|---|---|---|---|
| AC-4.1 | `AuditedEntity`, `JpaConfig` | `BaseEntityIT.newRecordGetsIdSocietyAndAuditColumns` | ✅ |
| AC-4.2 | `updatable=false` | `BaseEntityIT.updateChangesOnlyTheUpdatedColumns` | ✅ |
| AC-4.3 / BR-2 | `HspRepositoryImpl`, `@SQLRestriction`, partial unique | `everyDeletePathKeepsTheRowAndHidesIt` (8 paths, checks raw row, all query types, name reusable), `deleteThroughTheApiHidesTheRecord` | ✅ |
| AC-4.4 | `@PrePersist` → `SocietyContext.require()`, DB NOT NULL + CHECK | `withoutASocietyReadsAreEmptyAndSavesAreRefused`, `platformWork…CannotCreateSocietyRecords` | ✅ |
| AC-4.5 | `@TenantId` + resolver | `loadByIdOfAnotherSocietyReturnsNothing`, `everyKindOfQueryIsLimitedToTheSociety`, `anotherSocietysRecordCannotBeDeleted`, `apiAnswers404ForAnotherSocietysRecord` | ✅ |
| AC-4.6 | `@Version`, `requireVersion` → 409 | `secondSaveOfTheSameVersionIsRejectedByTheApi`, `…StaleEntity…`, `updateWithoutAVersionIsABadRequest` | ✅ |
| BR-3 | auditor `system` | `deleted_by = system` asserted | ✅ |

## 3. Evidence I checked myself
- Files opened: all 7 files in `common/entity` and `common/tenancy`; `SocietyIsolationIT`, `BaseEntityIT` (delete paths, isolation tests); `ArchitectureRulesTest` rule list; `V9000__test_record.sql`; `application.yml` / `application-test.yml` Flyway locations.
- **Tests run: not by me.** This session cannot build (no Maven, no Docker, Maven Central unreachable). I rely on the Developer's run: `mvn clean verify` on the PC, 80 tests, 0 failures (`03-dev-notes.md` §5). The Tester stage must re-run the full build.

## 4. Open items
| ID | Type | Finding | Decision |
|---|---|---|---|
| M-1 | minor | Native SQL queries (`@Query(nativeQuery = true)`, `JdbcTemplate`) bypass `@TenantId`. No ArchUnit rule or registry warning exists | Backlog for F-002 design: add an ArchUnit rule (native queries only in allow-listed classes) + a line in `FEATURE_REGISTRY.md` |
| M-2 | minor | Cross-society test covers `deleteById` only, not `delete(entity)` / `save(entity)` with a detached entity carrying another society's id | Tester adds the case in the Tester stage |
| M-3 | minor | `03-dev-notes.md` §1 says T-9 is committed; it is not. `HANDOFF.md` last note (15:40, BLOCKED 2/16) is out of date | Developer fixes both with C-1 / at stage end |

## 5. Fix list
1. C-1: commit and push T-9 (all 19 files: `common/entity/*`, `common/tenancy/*`, the tests, `ArchitectureRulesTest`, registry, plan, dev notes).

## 6. Plan update
Status unchanged: Design done / Developer in progress (T-9 ✅ approved, next T-10). Risks added: none. Next: Developer T-10 on the PC.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `developer` |
| **Feature** | F-001 Project setup, folder `docs/features/F-001-project-setup/` |
| **Branch** | `feature/F-001-project-setup` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes, once T-9 is committed (C-1). Must run on the product owner's PC (Java 21, Maven Central, Docker) |
| **Command** | `/next-step F-001` |
| **Waiting on you** | Commit + push T-9 |

**Copy-paste prompt:**
> Use the **developer** agent for **F-001 Project setup** (`docs/features/F-001-project-setup/`).
> 1. Read first: `CLAUDE.md` → `02-design.md` §5, §9 (T-10…T-16) → `ADR-004` → `03-dev-notes.md` → `06-manager-review.md` (T-9 review, 2026-12-10).
> 2. Work on branch `feature/F-001-project-setup`. Never commit to `housing_society_1`.
> 3. Check before starting: `git status` is clean and the last commit is T-9; `java -version` shows 21; `mvn` reaches Maven Central; `docker ps` works. If T-9 is uncommitted, commit it first as `F-001: dev — T-9 base entity, tenancy, soft delete, locking`. Otherwise stop and report BLOCKED.
> 4. Your task: implement T-10 onward of `02-design.md` §9, one commit per task, pushed; update `03-dev-notes.md` (fix M-3).
> 5. Focus on: AC-6.1…6.6 first (T-10, T-11). Watch out: keep `/api/v1/_test/**` out of the exported spec; money stays a string schema; `api-sync` must pick `mvnw.cmd` on Windows.
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block.
