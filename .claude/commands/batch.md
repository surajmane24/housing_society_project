---
description: Run the agent pipeline for a whole batch of features, in dependency order, stacked branches, stopping only at product-owner gates (ADR-008, ADR-011).
argument-hint: F-XXX F-YYY [F-ZZZ ...] (the features of one batch)
---

Run the HSP delivery pipeline for the batch **$ARGUMENTS**.

1. Read `docs/PROJECT_PLAN.md`. Order the features by their "Depends on" column. Stop and explain if a feature is not in the current phase, or if a dependency is neither Done nor earlier in this batch.
2. For each feature in order, do the same steps as `/feature`:
   - Branch: if the feature depends on an earlier feature in this batch, branch from that feature's branch; otherwise branch from `origin/housing_society_1`. Never commit to `housing_society_1`.
   - Run the remaining stages without stopping: business-analyst, architect, developer, tester, security-tester, manager (mode C).
   - Rework: a Critical or High finding, or a Critical or Major defect, goes back to the developer. Stop after three rework loops on the same stage and ask me.
3. Stop only at product-owner gates: an open question for me, a pull request to merge, or a third rework loop.
4. After each feature, show a 5-line summary: result, key numbers, open questions, next agent.
5. At the end of the batch, show the plan rows of the batch features and the pull requests to merge, in merge order (parent first).
6. Do not run the phase-end checks here. They run once, at the end of the phase (ADR-008).
7. End with the latest ▶ START NEXT AGENT block.
