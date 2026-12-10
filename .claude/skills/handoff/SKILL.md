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

## Rules
- The "Instructions" section must be actionable without reading this conversation.
- If BLOCKED or SENT BACK, the to-agent is whoever must act (user, manager, or the earlier agent).
- End your reply to the main session with one line: `Next: <agent> for F-XXX` so the orchestrator knows what to run.
