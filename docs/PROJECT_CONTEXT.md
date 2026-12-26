# Project context: HSP (Housing Society Platform)

## What we are building
A single platform where a housing society's committee manages money, communication
and day-to-day operations, and where residents pay dues, raise issues and get updates.
It runs on web, Android and iOS. The target is Indian housing societies (UPI/NEFT,
Razorpay, sq.ft-based maintenance, NOCs, Tally-friendly exports, English/Hindi/Marathi).

## Tech stack
- Backend: Java 21, Spring Boot, PostgreSQL, Flyway migrations, MinIO for files, Maven
- Web: Next.js
- Mobile: Expo (React Native) for Android and iOS
- Shared: OpenAPI spec → generated TypeScript client in packages/shared
- Local dev: Docker (Postgres, MinIO). CI runs the build and the tests.
- Monorepo: /backend, /web, /mobile, /packages/shared
- Common backend module: com.hsp.common (BaseEntity, audit, errors, pagination)
- Notifications: FCM push, email, in-app inbox (one generic service)
- Auth: mobile-number OTP, JWT + refresh token, roles and permissions

## Roles
Super Admin (platform, Phase 3) · Society Admin (secretary/chairman) · Treasurer ·
Committee member (configurable permissions) · Resident Owner · Resident Tenant
(limited, configurable) · Family member · Security guard (Phase 2, visitor screens only)

## Feature roadmap
Phase 0, Foundation: F-001 Project setup · F-002 Auth & roles · F-003 Society structure & residents
Phase 1, MVP: F-004 Maintenance billing · F-005 Payments & dues · F-006 One-time charges ·
  F-007 Expenses · F-008 Notices & news · F-009 Complaints/helpdesk ·
  F-010 Notification service · F-012 Admin dashboard & reports · F-025 Login codes by e-mail
Phase 2, Engagement: F-013 Online payments (Razorpay) · F-014 Visitor management ·
  F-015 Amenity booking · F-016 Polls · F-017 Document repository · F-018 Events ·
  F-019 Directory & SOS · F-011 Advertisements (moved from Phase 1, 2026-12-26) ·
  F-026 SMS delivery of login codes
Phase 3, Operations: F-020 Parking · F-021 Staff & vendors · F-022 Accounting & ledger ·
  F-023 Multi-society SaaS
Backlog: B-001 WhatsApp notifications · B-002 Multi-language (plan i18n in F-001)

Milestones: M0 Foundation (F-001–F-003) → M1 MVP on web → M2 MVP on mobile →
M3 Engagement → M4 Operations

## Agent team (Claude Code subagents in .claude/agents/)
- Business Analyst (opus): writes 01-requirements.md, asks business questions
- Architect (opus): writes 02-design.md and ADRs in docs/decisions/
- Developer (sonnet): implements and runs the build
- Tester (sonnet): tests against the requirements, not against the dev notes
- Security Tester (opus): security config, secrets, dependencies, auth/tenancy checks
- Manager (opus): owns the plan, verifies every stage, gives final sign-off,
  and is the only agent that can mark a feature Done
The main Claude Code session orchestrates. Agents never call each other directly.

Pipeline for each feature: BA → Architect → Developer → Tester → Security → Manager sign-off.
On a FAIL, the work goes back to the Developer with bug IDs. After 3 loops, it stops and asks the product owner.

## Rules every agent follows
1. Reuse first: run the reuse-check skill and consult docs/FEATURE_REGISTRY.md
   before writing anything new.
2. Write generic code: extract shared logic instead of copying it. Every design
   includes a "Generic opportunities" section.
3. Self-verify each stage against its input with a ✅/⚠️/❌ table and evidence.
4. Hand off with the handoff skill, appending to the feature's HANDOFF.md
   in a fixed format.
5. Stay on plan: run the plan-check skill at every stage, and keep
   docs/PROJECT_PLAN.md as the source of truth.
6. One feature at a time, on its own feature/F-XXX-<slug> branch. Commit after each stage (e.g. "F-004: design").
7. Keep requirements small. If a feature has more than about 8 stories, split it.
8. End every output with a ▶ START NEXT AGENT block (handoff skill): next agent,
   Ready ✅/❌, command, copy-paste prompt, and anything waiting on the product owner.
   Never start an agent whose block says Ready ❌.

## Git
Repo: https://github.com/surajmane24/housing_society_project (remote origin)
Main branch: housing_society_1. No direct commits; changes arrive only through a PR after the Manager's sign-off.
Feature branches: feature/F-XXX-<slug>, from the latest housing_society_1 (e.g. feature/F-001-project-setup).
Commits: "F-XXX: <stage> — <what>", one per stage (Developer: one per task), pushed to the feature branch.
The product owner merges the PRs. Agents never merge, force-push or delete branches.

## Repo docs
docs/PROJECT_PLAN.md · docs/FEATURE_REGISTRY.md · docs/architecture/ARCHITECTURE.md ·
docs/decisions/ (ADRs) · docs/features/F-XXX-name/ (01-requirements, 02-design, HANDOFF.md…)

## Commands
/status · /feature F-XXX · /next-step F-XXX · /verify F-XXX

## Current status (2026-12-10)
F-001 Project setup is Done and merged into housing_society_1 (pull request #1).
F-002 Auth & roles is next, on branch feature/F-002-authentication-roles. The Business Analyst starts with 01-requirements.md.
Three F-001 checks were deferred to F-002 and are not tested: AC-1.6, AC-7.3 and the phone part of AC-7.5.
The repository is private on the free GitHub plan, so GitHub does not protect housing_society_1. Merge only when CI is green on the pull request.
Milestone dates are not set yet.

## Who decides what
The product owner (you) makes business decisions and sets scope. Status changes and
phase dates go through the Manager. Big technical changes need an ADR from the Architect.
