---
description: Run the full agent pipeline (BA → Architect → Developer → Tester → Security → Manager) for one feature, stopping only at product-owner gates (ADR-011).
argument-hint: F-XXX (feature ID from docs/PROJECT_PLAN.md)
---

Run the HSP delivery pipeline for feature **$ARGUMENTS**.

1. Read `docs/PROJECT_PLAN.md`. Confirm $ARGUMENTS exists and its dependencies are Done. If not, stop and explain.
2. Create `docs/features/$ARGUMENTS-<slug>/` if missing (slug = short kebab-case feature name) with an empty `HANDOFF.md`.
   Make sure the work happens on branch `feature/$ARGUMENTS-<slug>`. If it does not exist: `git fetch origin` then `git switch -c feature/$ARGUMENTS-<slug> origin/housing_society_1`. If it exists: `git switch` to it. If the working tree has uncommitted changes, stop and ask me. Never run the pipeline on `housing_society_1`.
3. Find where the feature is from its plan status and the last `HANDOFF.md` note, then run the remaining stages **one at a time** with the Agent tool, in this order:
   1. `business-analyst`
   2. `architect`
   3. `developer`
   4. `tester`
   5. `security-tester`
   6. `manager` (final sign-off, mode C)
   Start each agent with the **copy-paste prompt** from the previous agent's ▶ START NEXT AGENT block. For the first stage, use the feature ID, the folder, and "Follow the latest note in HANDOFF.md".
   Never start an agent whose block says **Ready: ❌**. Resolve what it is waiting on first.
4. After **each** stage:
   - Show me a 5-line summary: result, key numbers, open questions, next agent.
   - If the stage is BLOCKED or has open questions for me, STOP and ask me.
   - If the Tester / Security Tester / Manager sent work back, run the agent it names (usually `developer`), then repeat the stage that failed. Stop after 3 rework loops on the same stage and ask me.
   - Otherwise go on to the next stage without asking (ADR-011). Stop only at product-owner gates: an open question for me, a pull request to merge, a Critical or High finding, or a third rework loop.
5. At the end, show the Manager's verdict and the updated plan row.
6. Always end your reply with the latest ▶ START NEXT AGENT block, including when you stop to ask me something.
