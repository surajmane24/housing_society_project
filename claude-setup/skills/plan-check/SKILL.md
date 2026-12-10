---
name: plan-check
description: Verify that the current work matches docs/PROJECT_PLAN.md (in scope, right phase, dependencies met) and update the feature status. Use at the start and end of every agent stage and whenever asked "are we on track".
---

# Plan check

1. Open `docs/PROJECT_PLAN.md`.
2. Find the feature row (`F-XXX`). Check:
   - The feature exists in the plan → if not: STOP, report "not in plan".
   - It belongs to the **current phase** (or the Manager approved pulling it forward).
   - Its **dependencies** (column "Depends on") are `Done` → if not, report which ones block it.
   - The work you did stayed inside the feature's scope (compare with `01-requirements.md` "Out of scope").
   - You are on the feature's branch `feature/F-XXX-<slug>` (CLAUDE.md section 3a). If not, switch or create it as section 3a says. Never work on `housing_society_1`.
3. Update the feature's **Status** column with one of:
   `Not started` · `Requirements done` · `Design done` · `Dev done` · `Testing done` · `Security done` · `Rework – <agent>` · `Blocked` · `Done` (Manager only)
4. Update **Owner/Stage** and **Last update** (date).
5. If you noticed a risk (slipping, scope creep, missing decision), add a line to the **Risks & issues** table.
6. Report in one line: `Plan check: F-XXX in scope ✅, deps ✅, branch feature/F-XXX-<slug> ✅, status → <status>`.
