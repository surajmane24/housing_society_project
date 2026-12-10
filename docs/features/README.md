# Feature folders
One folder per feature: `F-XXX-<kebab-slug>/` (e.g. `F-004-maintenance-billing/`).

```
F-004-maintenance-billing/
├─ 01-requirements.md     business-analyst
├─ 02-design.md           architect
├─ 03-dev-notes.md        developer
├─ 04-test-report.md      tester
├─ 05-security-report.md  security-tester
├─ 06-manager-review.md   manager
└─ HANDOFF.md             every agent appends its handoff note
```
Templates: `docs/templates/`. Folders are created by `/feature F-XXX` or by the first agent that works on the feature.
