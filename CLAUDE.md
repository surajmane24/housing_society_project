# HSP — Housing Society Management System

This file is read automatically by Claude Code at the start of every session in this folder.
Every agent (and the main session) MUST follow the rules below.

## 1. Product in one paragraph
A housing-society management platform with two roles — **Admin** (committee / secretary / treasurer)
and **Resident** (owner / tenant / family member). Delivered as a **web app** and **mobile apps (Android + iOS)**
backed by a **Java (Spring Boot)** API. Full scope and phases: `docs/PROJECT_PLAN.md`.

## 2. Tech stack (locked — change only through an ADR in `docs/decisions/`)
| Layer | Choice |
|---|---|
| Backend | Java 21, Spring Boot 4.x (ADR-003), Spring Security (JWT + refresh tokens), Spring Data JPA, Flyway, Maven |
| Database | PostgreSQL 16 (Redis later for cache / OTP if needed) |
| Web (admin + resident portal) | Next.js (React + TypeScript), Tailwind CSS, shadcn/ui, TanStack Query |
| Mobile (Android + iOS) | React Native with Expo (TypeScript) |
| Monorepo tooling | pnpm 10 workspaces, Node 24 LTS (ADR-004) |
| Shared front-end code | `packages/shared` — API client, types, validation (zod), constants — used by web AND mobile |
| Notifications | Firebase Cloud Messaging (push), email (SMTP), SMS/WhatsApp provider later |
| Payments | Razorpay (UPI / cards / netbanking) — Phase 2 |
| Files | S3-compatible storage (local S3 image per ADR-004; MinIO no longer publishes free images) |
| API contract | OpenAPI 3 (springdoc) — the contract is the single source of truth between backend and front-ends |
| Testing | JUnit 5, Mockito, Testcontainers, Spring MockMvc; Vitest + React Testing Library (web, shared); jest-expo + RN Testing Library (mobile unit, ADR-004); Playwright (web E2E); Maestro (mobile E2E) |

## 3. Repository layout
```
HSP/
├─ CLAUDE.md                ← these rules
├─ GUIDE.md                 ← how to use the agents
├─ .claude/agents/          ← the 6 agents
├─ .claude/skills/          ← reusable procedures the agents follow
├─ .claude/commands/        ← slash commands (/feature, /next-step, /status)
├─ docs/
│  ├─ PROJECT_PLAN.md       ← phases, features, status (Manager owns it)
│  ├─ FEATURE_REGISTRY.md   ← every reusable component that exists (check BEFORE writing code)
│  ├─ architecture/         ← architecture overview (Architect owns it)
│  ├─ decisions/            ← ADRs (architecture decision records)
│  ├─ templates/            ← templates every agent must use
│  └─ features/F-XXX-name/  ← one folder per feature with all stage outputs
├─ backend/                 ← Spring Boot (created in Phase 0)
├─ web/                     ← Next.js (created in Phase 0)
├─ mobile/                  ← Expo app (created in Phase 0)
└─ packages/shared/         ← shared TS code (created in Phase 0)
```

## 3a. Git repository & branches
| Item | Value |
|---|---|
| Repository | https://github.com/surajmane24/housing_society_project (remote `origin`) |
| Main branch | `housing_society_1`: always stable. **Nobody commits to it directly.** Changes reach it only by a pull request after the Manager's sign-off |
| Feature branch | `feature/F-XXX-<slug>`, one per feature, created from the latest `housing_society_1`. The slug matches the feature folder, e.g. `feature/F-001-project-setup` ↔ `docs/features/F-001-project-setup/` |
| Commit message | `F-XXX: <stage> — <what>`, e.g. `F-001: requirements — 01-requirements.md`, `F-004: dev — T-3 bill generation job` |

**Branch rules (all agents)**
1. Before starting work, check the branch: `git branch --show-current` must be the feature's branch. If not, switch to it with `git switch feature/F-XXX-<slug>` (only when the working tree is clean). If it does not exist yet, create it with `git switch -c feature/F-XXX-<slug> origin/housing_society_1` after `git fetch origin`. Inside a batch, a feature that depends on an earlier feature in the batch branches from that feature's branch instead (ADR-011). If there are uncommitted changes from someone else, STOP and report.
2. All stages of a feature (requirements, design, code, tests, reports, rework) are committed on the **same feature branch**.
3. Commit at the end of your stage (Developer: per task). Then push the feature branch: `git push -u origin feature/F-XXX-<slug>`.
4. Never commit or push to `housing_society_1`, never force-push, never rewrite pushed history, never delete branches.
5. After the Manager's final sign-off, the Manager prepares the pull request `feature/F-XXX-<slug>` → `housing_society_1`. The product owner reviews and merges it. Stacked pull requests are merged in dependency order, parent first (ADR-011).
6. Before starting the next feature, update from the main branch: `git fetch origin` and branch off the latest `origin/housing_society_1`. A stacked feature in a batch stays on its parent's branch and merges that branch before testing (ADR-011).
7. If `housing_society_1` moved on while a feature was in progress, merge it into the feature branch (`git merge origin/housing_society_1`) before testing, and re-run the tests.

## 4. The pipeline (every feature goes through it, in order)
```
Business Analyst → Architect/TL → Developer → Tester → Security Tester → Manager (review & sign-off)
       ▲                                                                         │
       └──────────────── Manager sends work back to any stage if it fails ◄──────┘
```
The Manager may also be called **at any point** to check status or verify a single stage.

**Delivery unit: the phase (ADR-008).** Features are built in batches of two to four inside one phase, in dependency order (a feature joins a batch only when the features it depends on are Done or in an earlier batch). Each feature still runs every stage above on its own branch, with its own commits. Each phase ends with one phase-end test run and one Manager sign-off, listed under *Phase-end checks* in `docs/PROJECT_PLAN.md` §3. **Blocking rule:** only Critical and High security findings, and Critical or Major defects, block a sign-off. Medium and Low findings go to the backlog with a planned phase.

Stage outputs live in `docs/features/F-XXX-<slug>/`:
| File | Written by |
|---|---|
| `01-requirements.md` | Business Analyst |
| `02-design.md` | Architect / TL |
| `03-dev-notes.md` | Developer |
| `04-test-report.md` | Tester |
| `05-security-report.md` | Security Tester |
| `06-manager-review.md` | Manager |
| `HANDOFF.md` | every agent appends its handoff note (newest at the bottom) |

## 5. Golden rules (ALL agents)
1. **Plan first, always.** Before working, read `docs/PROJECT_PLAN.md` and the feature folder. Confirm the work is in the plan. If it is not, STOP and say so — do not invent scope.
2. **Reuse before you write.** Before creating any class, component, endpoint, table or util, run the `reuse-check` skill: search `docs/FEATURE_REGISTRY.md` and the codebase. Extend existing code if it fits; create new only when nothing fits, and say why.
3. **Generic over specific.** Prefer one parameterised component over several near-copies (e.g. one `ChargeService` for maintenance / penalty / extra charge, one `ListPage` with filters, one `NotificationService` for every channel). No copy-paste of more than ~10 lines.
4. **Verify against the input.** Before finishing, go through every requirement / acceptance criterion you received and mark it ✅ done / ❌ not done / ⚠️ partial with evidence (file, test, screenshot). Never claim done without evidence.
5. **Hand off properly.** End every stage with the `handoff` skill: append a note to `HANDOFF.md` that tells the next agent exactly what to do, what to read, and what is open.
6. **Stay on track.** Run the `plan-check` skill at the end of each stage. Update the feature's status in `docs/PROJECT_PLAN.md` (only the Manager marks a feature **Done**).
7. **Never silently change a decision.** Stack, API contract, DB schema or scope changes need an ADR (`docs/decisions/`) or a note to the Manager.
8. **Security is not optional.** Every endpoint is authenticated and role-checked unless the design explicitly says public. Residents only see their own flat's data. No secrets in code.
9. **Keep the registry current.** Whoever creates a reusable piece (Developer mostly) adds it to `docs/FEATURE_REGISTRY.md` in the same stage.
10. **Small, reviewable steps.** One phase at a time, with features in dependency-ordered batches inside it (ADR-008); one stage at a time; commit per stage on the feature branch with a clear message (`F-003: dev — maintenance billing service`). See section 3a.

11. **End every output with the start instructions for the next agent.** The last thing in every agent's reply is the `▶ START NEXT AGENT` block from the `handoff` skill. It gives the next agent's name, whether it is ready to start, the exact command, a copy-paste prompt, what to read first, and anything waiting on the product owner. The same block goes at the end of the agent's `HANDOFF.md` note. If the next step is the product owner's (a question or a decision), the block says so and names the agent to run afterwards. Never start an agent whose block says **Ready: ❌**.

## 6. Coding conventions
- Backend packages by feature: `com.hsp.<feature>` with `controller / service / repository / dto / entity / mapper`. Shared items in `com.hsp.common` (base entity, audit, error handling, pagination, security utils).
- Every entity extends `BaseEntity` (id UUID, societyId, createdAt/By, updatedAt/By, soft delete). Everything is scoped by `societyId` (multi-society ready).
- Money: `BigDecimal` in Java, `numeric(12,2)` in DB, never floating point. Currency INR.
- Errors: one global `@ControllerAdvice`, RFC 7807 problem+json responses.
- DB changes only through Flyway migrations (`V<n>__<desc>.sql`), never edit an applied migration.
- Front-end: all API calls through `packages/shared/api`; no fetch calls scattered in screens.
- Tests are part of "done": service-layer unit tests + one integration test per endpoint at minimum.
