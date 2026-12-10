---
description: Run only the next pipeline stage for a feature, based on its HANDOFF.md.
argument-hint: F-XXX
---

For feature **$ARGUMENTS**:
1. Open `docs/features/$ARGUMENTS-*/HANDOFF.md` and read the latest note.
2. Run the agent named in its "→ <to-agent>" line using the Agent tool, telling it the feature ID, folder and to follow that note.
3. When it finishes, give me a 5-line summary and the `Next:` line. Do not run another stage.
