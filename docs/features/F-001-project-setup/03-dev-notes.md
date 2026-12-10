# F-001 Project setup: Developer notes
**Author:** developer · **Date:** 2026-12-10 · **Round:** 1 · **State:** IN PROGRESS — T-1 to T-9 done, next is T-10. The T-3 environment blocker is gone: work moved to the product owner's PC (Java 21, Maven Central and Docker work there)

## 1. Task checklist
- [x] T-1 Repo scaffolding (commit `87c280c`)
- [x] T-2 Local services (commit `3f8eda3`), S3 image **unverified** (see §6)
- [x] T-3 Backend skeleton (commit `3fe0ce5`)
- [x] T-4 Backend test harness (commit `dd55e29`)
- [x] T-5 Request id and logging (commit `4c87048`)
- [x] T-6 Security baseline (commit `c96dc0b`)
- [x] T-7 Error model (commit `940cbdc`)
- [x] T-8 Pagination (commit `07078f3`)
- [x] T-9 Base entity, society scoping, audit, soft delete, locking (commit `F-001: dev — T-9 …`)
- [ ] T-10 OpenAPI + export — next
- [ ] T-11 packages/shared — needs T-10's `openapi.json`
- [ ] T-12 Lint/format/typecheck — not started
- [ ] T-13 Web skeleton — needs T-11
- [ ] T-14 Mobile skeleton — needs T-11 (+ a person with the iPhone)
- [ ] T-15 CI — not started (needs GitHub; push also failed from the sandbox)
- [ ] T-16 Onboarding pass — needs a person on Windows

## 2. Files changed
- Root: `.gitignore`, `.gitattributes`, `.editorconfig`, `.nvmrc`, `.npmrc`, `pnpm-workspace.yaml`, `package.json` (scripts `infra:up`, `infra:down` only so far), `.env.example`, `README.md`, `compose.yaml`
- Module folders with READMEs: `backend/`, `web/`, `mobile/`, `packages/shared/`
- Docs: `docs/decisions/ADR-004-…md` (S3 image update)
- Backend T-3 to T-8: see the commits in §1
- Backend T-9 main: `common/entity/*` (AuditedEntity, BaseEntity, HspRepository + Impl + FactoryBean, JpaConfig), `common/tenancy/*` (SocietyContext, SocietyTenantResolver, TenancyHibernateConfig)
- Backend T-9 test: `com.hsp.testrecord` (reference CRUD feature), `BaseEntityIT`, `SocietyIsolationIT`, `MutableClock`, `TestClockConfig`, `TestSocietyHeaderFilter`, one new rule in `ArchitectureRulesTest`
- Shared / web / mobile code: none yet

## 3. Reuse
- Reused: nothing existed.
- New reusable components: the `com.hsp.common` pieces from T-3 to T-9. Registry updated: yes.

## 4. How to run & test locally
Only the local services exist so far:
```
copy .env.example to .env
pnpm infra:up        # needs Docker Desktop; NOT yet run by anyone
```

## 5. Build & test results
**2026-12-10, after T-9:** `mvn clean verify` on Windows, Java 21, Docker: BUILD SUCCESS. 80 tests run, 0 failed (7 ArchUnit, 73 integration on PostgreSQL 16). The jar contains no test record, test support or test migration files.

Checks done on T-1/T-2: `package.json` parses; `compose.yaml` parses as YAML and the S3 identity JSON parses; `.gitignore` ignores `.env`, `.env.local`, `target/`, `.next/` and does not ignore `.env.example`.

## 6. Deviations from design (and why)
- **S3 image: SeaweedFS (`chrislusf/seaweedfs`), not the first candidate.** Chosen on criterion 3 (healthcheck). It was **not pulled or health-checked**: the sandbox has no Docker and cannot reach any image registry. Override with `S3_IMAGE`. Details in ADR-004.
- `S3_CONSOLE_PORT` now maps to the SeaweedFS master UI (no separate console exists).
- Git commits use a one-off author `Claude (developer agent) <noreply@anthropic.com>` (no git identity is configured in the sandbox, and I did not use the product owner's).

- **T-9 spike (ADR-005): passed.** `@TenantId` filters `findById` and `existsById` under Hibernate 7 (`SocietyIsolationIT.loadByIdOfAnotherSocietyReturnsNothing`). The `@Filter` fallback is not needed.
- **T-9: `HspRepositoryFactoryBean` instead of `repositoryBaseClass`.** The soft delete needs the Clock and the AuditorAware, and Spring Data cannot inject those into a plain base class.
- **T-9: additions that close gaps in the design:**
  - `SocietyContext.require()` also refuses the platform marker. Before this, a save inside `runAsPlatform` stored a fake society id.
  - `runAs` refuses to switch society inside an active transaction. Hibernate fixes the society when the session opens, so the switch was silently ignored.
  - ArchUnit rule against derived `deleteBy…` / `removeBy…` methods, and `delete(DeleteSpecification)` throws: both would physically delete rows (BR-2).

## 7. Known limitations / blockers
- **The Maven wrapper's first download is flaky on this PC:** moving the unpacked Maven into `~/.m2/wrapper` failed twice with "access denied" (once each with `mvnw` and `mvnw.cmd`), then a third try worked. Probable cause (not proven): antivirus locking the new files. T-9 was built with the installed Maven 3.10.2. Mention "run it again" in the README troubleshooting in T-16.
- A record deleted earlier in the **same transaction** is still returned by `findById` until that transaction ends (it is in the persistence context). Check `isDeleted()` in that case.
- Jobs that create records for several societies must call `runAs` per society, outside a transaction (matters for F-004 billing).

**Resolved, kept for history.** The earlier sandbox for this session cannot build the backend:
| Need | Found |
|---|---|
| Java 21 | device shell: Java 11 only; cloud container has Java 21 |
| Maven Central (`repo.maven.apache.org`) | HTTP 403 from the proxy in both device shell and cloud container ("session's network settings don't allow this host") |
| Docker (compose, Testcontainers) | not installed in either; no access to Docker Hub / cgr.dev |
| `git push` | SSH remote; fails from the sandbox. The 2 commits are local only |
Without Maven Central no dependency (Spring Boot, Hibernate, springdoc…) can be resolved, so nothing from T-3 to T-10 can be compiled or tested here. I did not write unverified backend code: the Boot 4 / Jackson 3 / Hibernate 7 APIs and the T-9 `findById` spike (ADR-005) can only be settled by running them.

## 8. Self-verification
| ID | Status | Evidence |
|---|---|---|
| T-1 | ✅ | commit `87c280c`; AC-1.1 folders + README ✅, AC-1.3 `.env.example` ✅ (no secrets; gitleaks arrives in T-15), AC-1.5 ignore rules checked in sandbox ✅ |
| T-2 | ⚠️ | commit `3f8eda3`; `compose.yaml` written, not started on Docker, so AC-1.2 is unproven |
| T-3 … T-8 | ✅ | commits in §1; ITs green in the full build (§5) |
| T-9 | ✅ | `BaseEntityIT` (15), `SocietyIsolationIT` (7), `ArchitectureRulesTest` (7) |
| AC-4.1 | ✅ | `BaseEntityIT.newRecordGetsIdSocietyAndAuditColumns` |
| AC-4.2 | ✅ | `BaseEntityIT.updateChangesOnlyTheUpdatedColumns` |
| AC-4.3 | ✅ | `BaseEntityIT.everyDeletePathKeepsTheRowAndHidesIt` (8 paths), `deleteThroughTheApiHidesTheRecord` |
| AC-4.4 | ✅ | `SocietyIsolationIT.withoutASocietyReadsAreEmptyAndSavesAreRefused`, `platformWork…` |
| AC-4.5 | ✅ | `SocietyIsolationIT`: load by id, list, page, count, derived, JPQL, API |
| AC-4.6 | ✅ | `BaseEntityIT.secondSaveOfTheSameVersionIsRejectedByTheApi` (409), `…StaleEntity…` |
| T-10 … T-16 | ❌ | not started |
| AC-1.4 (Windows) | ⚠️ | node-only scripts and `.gitattributes` are in place; no run on Windows yet |
| AC-2.x, 3.x, 5.x | ⚠️ | covered by the T-3 to T-8 ITs; per-AC evidence to be filled in at the end of the stage |
| AC-6.x … AC-8.x | ❌ | depend on T-10 onward |

## ▶ START NEXT AGENT
The stage is still running: continue with the **developer** at T-10 (`/next-step F-001`). The last note in `HANDOFF.md` (blocked at T-3) is out of date; the developer writes a new one when the stage ends.
