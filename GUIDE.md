# How to use the HSP agent team: step-by-step guide

## Part 1: The pieces and what each one is
| Piece | Where | What it is | How it is used |
|---|---|---|---|
| **CLAUDE.md** | project root | The project rules: stack, golden rules, pipeline, conventions | Loaded automatically in every Claude Code session in this folder, so every agent follows it |
| **Agents** (subagents) | `.claude/agents/*.md` | A specialist with its own instructions, tools and model: BA, Architect, Developer, Tester, Security Tester, Manager | Claude Code runs them in their own context. You call one by name, or a command runs it for you |
| **Skills** | `.claude/skills/*/SKILL.md` | Reusable procedures: `reuse-check`, `handoff`, `plan-check` | The agents use them when their instructions say so, and you can also ask for one by name |
| **Slash commands** | `.claude/commands/*.md` | Shortcuts you type: `/feature`, `/next-step`, `/status`, `/verify` | Type them in the Claude Code prompt |
| **Docs** | `docs/` | The plan, the registry, the templates, and one folder per feature | The agents read and write here; this is the project's memory |

> **Important:** agents do not call each other directly. The **main Claude Code session** is the orchestrator: it runs one agent, reads its handoff note, then runs the next. The `/feature` command automates this. The `HANDOFF.md` file in each feature folder carries the "instructions for the next agent".

## Part 2: One-time setup
1. **Install the tools on your machine.** You need Git, Java 21 (JDK), Maven, Node.js 20+, Docker Desktop (for Postgres/MinIO), Android Studio (Android emulator) and, for iOS builds, a Mac with Xcode or Expo EAS cloud builds.
2. **Install Claude Code.** Follow the official instructions at https://docs.claude.com (Claude Code → Getting started) and sign in.
3. **Activate the agents (one time).** Double-click `install-agents.bat` in `D:\PROJECTS\HSP`. It copies `claude-setup\` (agents, skills, commands) into the hidden `.claude\` folder where Claude Code looks for them. Edit agents in `.claude\` from then on. You can delete `claude-setup\` afterwards, or keep it as a backup.
4. **Open the project.** The folder is linked to https://github.com/surajmane24/housing_society_project. On a new computer, clone it first:
   ```
   git clone git@github.com:surajmane24/housing_society_project.git D:\PROJECTS\HSP
   cd D:\PROJECTS\HSP
   git switch housing_society_1
   claude
   ```
5. **Check that the agents are loaded.** In Claude Code, type `/agents`. You should see business-analyst, architect, developer, tester, security-tester and manager. You can also view and edit them from that menu.
6. **Check the commands.** Type `/` and you should see `/feature`, `/next-step`, `/status` and `/verify`.
7. **Commit the setup:** `git add . && git commit -m "Agent team setup"`.
8. **Protect the main branch (recommended).** On GitHub, go to Settings → Branches and add a rule for `housing_society_1` that requires a pull request before merging. Then no one, agent or human, can push to it directly.

## Part 3: Your first run (Phase 0)
1. **Agree the plan with the Manager.**
   `/status`
   The Manager reads `docs/PROJECT_PLAN.md` and tells you what comes next (F-001 Project setup). If you want to change features, priorities or dates, say so, e.g. *"Use the manager agent: move F-011 Advertisements to Phase 2 and set M1 target to 31 March 2027."*
2. **Run the first feature through the pipeline.**
   `/feature F-001`
   - The **BA** writes `docs/features/F-001-project-setup/01-requirements.md`. Answer its open questions.
   - The **Architect** writes `02-design.md` (repo structure, base classes, CI).
   - The **Developer** builds the skeleton and runs the build.
   - The **Tester** checks that the build, tests and local run work.
   - The **Security Tester** checks the baseline (security config, secrets, dependencies).
   - The **Manager** signs off and marks F-001 **Done**.
   After each stage you get a short summary and the prompt "Continue to <next agent>?". Reply `yes`, or give corrections.
3. Repeat with `/feature F-002`, then `/feature F-003`, and continue down the plan.

## Part 4: Everyday commands
| You want to… | Type |
|---|---|
| See status, check you are on track, get the next actions | `/status` |
| Run a full feature end-to-end, pausing between stages | `/feature F-004` |
| Run only the next stage (more control) | `/next-step F-004` |
| Have the Manager verify the stage that just ran | `/verify F-004` |
| Call one agent directly | `Use the architect agent to review the API design of F-005 for reuse with F-006` |
| Add a new idea or change request | `Use the manager agent: add a backlog item for WhatsApp reminders, priority high` |
| Run a skill yourself | `Run the reuse-check skill for "upload photos in complaints"` |
| Run a feature without pausing | `/feature F-007 run without stopping` (it still stops on blockers or questions) |

## Part 5: How the rules you asked for are enforced
| Your rule | Where it is enforced |
|---|---|
| Check existing features and reuse code | `reuse-check` skill, which the BA, Architect and Developer must run; `FEATURE_REGISTRY.md`; the Manager checks it was done |
| Generic coding | Golden rule 3 in CLAUDE.md; the "Generic opportunities" section in the design; the Developer extracts instead of copying |
| After development, verify everything against the input | The self-verification table in every stage (✅/⚠️/❌ with evidence); the Tester tests against the requirements, not the dev notes |
| Give proper instructions to the next agent | `handoff` skill, with a fixed format appended to `HANDOFF.md` |
| End every output with start instructions for the next agent | Golden rule 11. Every agent's reply ends with a **▶ START NEXT AGENT** block: the next agent, whether it is ready, the command, and a copy-paste prompt. `/next-step` refuses to start an agent whose block says Ready ❌ |
| Work on feature branches, never directly on the main branch | CLAUDE.md section 3a; `plan-check` checks the branch; `/feature` creates `feature/F-XXX-<slug>`; the Manager prepares the PR and you merge it |
| Keep a project plan and check you stay on track | `docs/PROJECT_PLAN.md`; the `plan-check` skill at every stage; `/status` |
| The Manager verifies every agent followed its instructions | Manager mode B (`/verify`) after any stage, and mode C (final sign-off) for each feature |

## Part 6: When things go wrong
- **The Tester or Security Tester reports FAIL:** `/feature` automatically sends the work back to the Developer with the bug IDs, then re-tests. After 3 loops it stops and asks you.
- **An agent is blocked by a business question:** answer it in the chat. The BA records the answer in the requirements, and the pipeline continues.
- **An agent did something outside the plan:** run `/verify F-XXX`. The Manager sends it back.
- **You want to change the stack or a big decision:** ask the Architect to write an ADR in `docs/decisions/`, then the Manager updates the plan.
- **An agent's behaviour isn't what you want:** edit its file in `.claude/agents/`, which is plain markdown. A new Claude Code session picks up the change.

## Part 7: Tips
- Work on **one feature at a time**, on its own branch `feature/F-XXX-<slug>` created from `housing_society_1`. Commit after each stage (`F-004: design`). Git history then shows the pipeline.
- **Git flow per feature:** `/feature F-XXX` creates or switches to the branch → each agent commits and pushes its stage → the Manager signs off and prepares the PR → **you** review and merge it into `housing_society_1` → the next feature starts from the updated main branch.
- Keep requirements small. If the BA writes more than about 8 stories, ask it to split the feature.
- Read the `HANDOFF.md` notes. They are the fastest way to see what happened.
- Look at the **▶ START NEXT AGENT** block at the end of every reply. If it says **Ready ✅**, run the command it gives (or paste the prompt). If it says **Ready ❌** or names you, do what it lists first.
- Models: the agents that need deeper reasoning (BA, Architect, Manager) use `opus`, and Developer, Tester and Security Tester use `sonnet` (ADR-011). Change the `model:` line in an agent file if you prefer.
- Once F-001 exists, ask the Architect to keep the "How to run locally" section in `docs/architecture/ARCHITECTURE.md` up to date.
