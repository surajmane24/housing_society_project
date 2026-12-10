---
description: Run the full agent pipeline (BA → Architect → Developer → Tester → Security → Manager) for one feature, pausing for approval between stages.
argument-hint: F-XXX (feature ID from docs/PROJECT_PLAN.md)
---

Run the HSP delivery pipeline for feature **$ARGUMENTS**.

1. Read `docs/PROJECT_PLAN.md`. Confirm $ARGUMENTS exists and its dependencies are Done. If not, stop and explain.
2. Create `docs/features/$ARGUMENTS-<slug>/` if missing (slug = short kebab-case feature name) with an empty `HANDOFF.md`.
3. Find where the feature is from its plan status and the last `HANDOFF.md` note, then run the remaining stages **one at a time** with the Agent tool, in this order:
   1. `business-analyst`
   2. `architect`
   3. `developer`
   4. `tester`
   5. `security-tester`
   6. `manager` (final sign-off, mode C)
   Give each agent: the feature ID, the feature folder path, and "Follow the latest note in HANDOFF.md".
4. After **each** stage:
   - Show me a 5-line summary: result, key numbers, open questions, next agent.
   - If the stage is BLOCKED or has open questions for me, STOP and ask me.
   - If the Tester / Security Tester / Manager sent work back, run the agent it names (usually `developer`), then repeat the stage that failed. Stop after 3 rework loops on the same stage and ask me.
   - Otherwise ask me "Continue to <next agent>?" before going on (unless I said "run without stopping").
5. At the end, show the Manager's verdict and the updated plan row.
