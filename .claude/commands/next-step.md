---
description: Run only the next pipeline stage for a feature, based on its HANDOFF.md.
argument-hint: F-XXX
---

For feature **$ARGUMENTS**:
1. Open `docs/features/$ARGUMENTS-*/HANDOFF.md` and find the latest **▶ START NEXT AGENT** block. If an older note has no block, use its "→ <to-agent>" line.
2. If the block says **Ready: ❌** or the next agent is **You, the product owner**, do NOT run any agent. Show me what is waiting and on whom, then stop.
3. Check that the current branch is the one in the block (`feature/$ARGUMENTS-<slug>`). If not, switch to it when the working tree is clean, or stop and ask me.
4. Then run the named agent with the Agent tool, passing the block's **copy-paste prompt** word for word.
5. When it finishes, give me a 5-line summary, then show its ▶ START NEXT AGENT block unchanged as the last thing in your reply. Do not run another stage.
