# F-001 Project setup: Developer notes
**Author:** developer · **Date:** 2026-12-10 · **Round:** 1 · **State:** PARTIAL — T-1 and T-2 done, T-3…T-16 not started (environment blocker, see §7)

## 1. Task checklist
- [x] T-1 Repo scaffolding (commit `87c280c`)
- [x] T-2 Local services (commit `3f8eda3`), S3 image **unverified** (see §6)
- [ ] T-3 Backend skeleton — blocked
- [ ] T-4 … T-10 (backend) — blocked behind T-3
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
- Backend / shared / web / mobile code: none yet

## 3. Reuse
- Reused: nothing existed.
- New reusable components: none yet. Registry not updated (the first registrable pieces arrive in T-3 onward).

## 4. How to run & test locally
Only the local services exist so far:
```
copy .env.example to .env
pnpm infra:up        # needs Docker Desktop; NOT yet run by anyone
```

## 5. Build & test results
No build or tests have run. Checks done on T-1/T-2: `package.json` parses; `compose.yaml` parses as YAML and the S3 identity JSON parses; `.gitignore` ignores `.env`, `.env.local`, `target/`, `.next/` and does not ignore `.env.example`.

## 6. Deviations from design (and why)
- **S3 image: SeaweedFS (`chrislusf/seaweedfs`), not the first candidate.** Chosen on criterion 3 (healthcheck). It was **not pulled or health-checked**: the sandbox has no Docker and cannot reach any image registry. Override with `S3_IMAGE`. Details in ADR-004.
- `S3_CONSOLE_PORT` now maps to the SeaweedFS master UI (no separate console exists).
- Git commits use a one-off author `Claude (developer agent) <noreply@anthropic.com>` (no git identity is configured in the sandbox, and I did not use the product owner's).

## 7. Known limitations / blockers
The sandbox for this session cannot build the backend:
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
| T-3 … T-16 | ❌ | not started, see §7 |
| AC-1.4 (Windows) | ⚠️ | node-only scripts and `.gitattributes` are in place; no run on Windows yet |
| All other ACs (AC-2.x … AC-8.x) | ❌ | depend on T-3 onward |

## ▶ START NEXT AGENT
See the last note in `HANDOFF.md` (developer → product owner, 2026-12-10).
