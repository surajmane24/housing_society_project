# ADR-008: Deliver by phase: batches, blocking rule and phase-end checks
**Status:** Accepted · **Date:** 2026-12-12 · **Decided by:** product owner · **Written for:** Manager review · **Changes:** CLAUDE.md §4 and §5 rule 10, PROJECT_PLAN.md §3 and §7, manager agent (section D) · **Does not change:** stack, branches, commit rules, API or DB schema

## Context
- Every feature goes through six stages, and each review loop sends work back for small findings. F-001 needed four rework rounds, mostly for minor items. F-002 needed three security rounds, and each round found new bypass variants of the same guard rules (SEC-22, SEC-24).
- F-002 is estimated at about 32 developer days, almost twice F-001. Per-feature device and end-to-end checks are repeated for every feature.
- Medium security findings have been blocking sign-off, which holds up a feature for a finding that does not open a path to a serious leak.

## Decision
1. **The delivery unit is the phase.** A phase is one milestone (Phase 0 = M0, Phase 1 = M1, and so on). Each phase ends with one phase-end test run and one Manager sign-off.
2. **Batches inside a phase.** Features in a phase are built in batches of two to four. A feature joins a batch only when every feature it depends on is Done or sits in an earlier batch. The main session proposes the batch order, and the Manager records it in `docs/PROJECT_PLAN.md` §3.
3. **Each feature keeps its own stages, branch and commits.** The pipeline (CLAUDE.md §4), the branch rules (§3a) and the per-stage commit rule stay as they are. Per-feature unit and integration tests stay part of "done" (CLAUDE.md §5 rule 4 and §6).
4. **Blocking rule.** Only these block a feature's sign-off or a phase's sign-off:
   - Critical and High security findings (security tester: FAIL);
   - Critical or Major defects (tester: FAIL).
   Medium and Low security findings, and Minor defects, are logged in the backlog (PROJECT_PLAN.md §5) with a planned phase or batch.
5. **Phase-end checks.** Checks that are slow or need a device, and the browser end-to-end tests, run once per phase. They are listed under *Phase-end checks* in `docs/PROJECT_PLAN.md` §3. A failing check blocks the phase only if it is Critical or High; any other failure goes to the backlog with a date.
6. **Phase sign-off.** The Manager checks that every feature is Done (or Security done with no open Critical or High finding), checks the phase-end checks, records the result in the status log, and marks the phase closed. The product owner merges the pull requests.
7. **Dependency rule unchanged.** Row-level security (F-024) is Done before any money feature (F-004 and later), as in ADR-007.

## Consequences
- Fewer review loops and one test run per phase, so less time and fewer tokens per feature.
- A defect found late in a phase costs more to trace. Mitigations: per-feature tests, dependency-ordered batches, and the phase-end run.
- Medium security findings can stay open longer. Each one must have a backlog item with a planned phase; a backlog item without a date is not allowed.
- The rule about one feature at a time in CLAUDE.md §5 rule 10 becomes "one phase at a time, with dependency-ordered batches inside it".

## Not changed
- The six agents and their roles. The security tester and tester already fail on Critical and High, and Critical or Major, so only the Manager's sign-off wording changes (section D).
- The rule that only the Manager marks a feature Done (CLAUDE.md §2 and §5 rule 6).
- Phase 0 keeps F-024 (row-level security) before F-004.

## Applied to Phase 0 (F-002 still open)
- F-002 signs off with Critical and High items closed. SEC-24 (Medium) and SEC-25 (Low) do not block; they are logged as B-011 for a batch slot, with the recommended fix before slice B.
- Phase 0 sign-off waits for the phase-end checks listed in PROJECT_PLAN.md §3.
