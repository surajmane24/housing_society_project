---
name: handoff
description: Write the standard HSP handoff note at the end of an agent stage so the next agent knows exactly what to do. Use at the end of every Business Analyst, Architect, Developer, Tester, Security Tester and Manager stage.
---

# Handoff note

Append (never overwrite) a note at the bottom of `docs/features/F-XXX-<slug>/HANDOFF.md` using exactly this format.
Create the file with a `# Handoff log — F-XXX <name>` heading if it does not exist.

```markdown
---
## <YYYY-MM-DD HH:MM> — <from-agent> → <to-agent>
**Feature:** F-XXX <name>  **Stage result:** DONE | DONE WITH ISSUES | BLOCKED | SENT BACK
**Plan status set to:** <status written in PROJECT_PLAN.md>
**Branch:** `feature/F-XXX-<slug>`  **Last commit:** `<short hash> <message>`  **Pushed:** yes / no (why)

### What I did
- 3–6 bullets, concrete (files, counts: "12 stories, 31 ACs", "9/9 tasks", "48 tests, all green")

### Self-verification
- Input items covered: X / Y  (link to the table in my stage file)
- Anything ⚠️ partial or ❌ not done: list IDs and why

### Instructions for <to-agent>
1. Read: <files, in order>
2. Do: <numbered, specific actions — e.g. "Fix BUG-2 and BUG-4 only", "Design endpoints for US-1..US-5">
3. Reuse: <components to reuse>
4. Watch out for: <traps, risky areas, assumptions I made>

### Open questions / blockers
- <question> → for <user | manager | agent>
```

## ▶ START NEXT AGENT block (mandatory, always last)
Put this block at the **very end of your reply** and at the **end of your HANDOFF.md note**. Nothing comes after it.

```markdown
## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `<agent-name>` (or **You, the product owner**) |
| **Feature** | F-XXX <name>, folder `docs/features/F-XXX-<slug>/` |
| **Branch** | `feature/F-XXX-<slug>` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: <the input it needs exists, e.g. "01-requirements.md done, status Requirements done"> / ❌ No: waiting on <what, from whom> |
| **Command** | `/next-step F-XXX` |
| **Waiting on you** | none / <question IDs, and whether the defaults are OK to use> |

**Copy-paste prompt:**
> Use the **<agent-name>** agent for **F-XXX <name>** (`docs/features/F-XXX-<slug>/`).
> 1. Read first: `CLAUDE.md` → <input files, in order> → the latest note in `HANDOFF.md` (<from> → <to>, <date time>).
> 2. Work on branch `feature/F-XXX-<slug>` (`git switch feature/F-XXX-<slug>`). Never commit to `housing_society_1`.
> 3. Check before starting: <preconditions, e.g. "02-design.md exists and status is Design done">. If any is false, stop and report BLOCKED.
> 4. Your task: <one sentence goal> → deliver `<output file>`, committed and pushed on the feature branch.
> 5. Focus on: <IDs to cover or fix, e.g. "US-1..US-6" or "BUG-2, BUG-4 only">. Reuse: <components>. Watch out: <top traps>.
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block.
```

### Filling it in
- **Ready to start?** must be true at the moment you write it. If your own stage is BLOCKED, the input for the next agent is missing, or rework is needed, write ❌ and name who must act first.
- **Next agent is the product owner** (open questions, decisions, git commit, credentials): put **You, the product owner** as the next agent, list exactly what to answer or do, and add the line `After that, run: /next-step F-XXX (→ <agent-name>)`.
- **Rework**: the prompt must list the defect / finding IDs to fix, and the stage that must re-run afterwards.
- **Feature finished (Manager sign-off)**: the next agent is the BA (or Manager) for the next feature in the plan, with its command `/feature F-YYY`.
- The prompt must work in a brand-new session: no "as discussed", no references to this conversation.

## Rules
- The "Instructions" section must be actionable without reading this conversation.
- If BLOCKED or SENT BACK, the to-agent is whoever must act (user, manager, or the earlier agent).
- End your reply with the ▶ START NEXT AGENT block (see above). The orchestrator and the product owner start the next agent from it.
