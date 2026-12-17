# ADR-011: Faster delivery: no stop between stages, stacked batches, lighter per-feature checks, model split
**Status:** Accepted · **Date:** 2026-12-13 · **Decided by:** product owner · **Builds on:** ADR-008 · **Changes:** CLAUDE.md §3a rules 1, 5 and 6; `.claude/commands/feature.md`; `.claude/commands/batch.md` (new); `.claude/agents/security-tester.md`, `manager.md`, `tester.md`; GUIDE.md models line

## Context
ADR-008 moved to phase-by-phase delivery. The pipeline still stops for approval after every stage, runs the full checklist for each feature, and re-runs the whole test suite for each sign-off. Batches need features to build on each other, and the branch rule did not allow that.

## Decision
1. **No stop between stages.** `/feature` runs all stages in one go. It stops only at product-owner gates: an open question for the product owner, a pull request to merge, a Critical or High finding, or a third rework loop on the same stage.
2. **Batches run as one command.** `/batch F-YYY F-ZZZ ...` runs the features of one batch in dependency order, each with the same stage order as `/feature`.
3. **Stacked branches inside a batch (CLAUDE.md §3a).** A feature that depends on an earlier feature in its batch branches from that feature's branch, not from `origin/housing_society_1`, and merges that branch before testing. Other features still branch from the latest `housing_society_1`.
4. **One pull request per feature.** The product owner merges them in dependency order (the parent first). Each pull request keeps its own traceability table and test results. This keeps the review per feature, as in CLAUDE.md §3a.
5. **Lighter per-feature checks.**
   - Security tester: checks the code the feature changes and the access rules it touches. The full checklist runs at phase end over the whole phase.
   - Manager: re-runs only the feature's own tests. The full suite runs at phase end.
   - Tester: Playwright end-to-end and Maestro flows run at phase end, unless the design asks for a flow in the feature itself.
6. **Model split.** BA, Architect and Manager stay on `opus`, for decisions. Developer, Tester and Security Tester use `sonnet`. The Security Tester was on `opus`; this changes it.

## Consequences
- Less waiting: stages no longer wait for approval.
- Risk: a finding that is not on the feature's own code can be missed until phase end. The phase-end full checklist is the safety net; a Critical or High finding found there blocks the phase (ADR-008).
- Security judgment moves to `sonnet`. If security findings get weaker, move the Security Tester back to `opus` in its agent file (one line).
- Stacked branches must be merged in order; a change to a parent branch means the child branch merges it again before testing (CLAUDE.md §3a rule 7).

## Not changed
- The pipeline order, the handoff notes and the blocking rule of ADR-008.
- The rule that only the Manager marks a feature Done, and the rework limit of three loops.
