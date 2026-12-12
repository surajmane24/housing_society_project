# ADR-002: CI platform: GitHub + GitHub Actions
**Status:** Accepted (product owner confirmed GitHub on 2026-12-10, F-001 Q1) · **Date:** 2026-12-10 · **Author:** architect

## Context
F-001 US-8 needs CI to build and test backend, shared, web and mobile on every push and pull request. Q1 in `F-001/01-requirements.md` (code hosting and CI) is unanswered. The proposed default is GitHub + GitHub Actions.

## Decision
- Code is hosted on GitHub. CI is GitHub Actions: `.github/workflows/ci.yml`.
- Runner: `ubuntu-latest`. Docker is available on it, so Testcontainers runs with no extra setup.
- Two parallel jobs: `backend` (Java 21, `mvn verify`, then the API-contract drift check) and `frontend` (pnpm install, lint, type-check and unit tests for shared, web and mobile). A `secrets` step runs gitleaks.
- Dependabot watches Maven, npm and the GitHub Actions versions, weekly.
- Merge gate: branch protection on `housing_society_1` requires both jobs to pass. This is a GitHub repository setting, so the **product owner** must enable it.
  - **Note, 2026-12-10 (Manager):** this gate is not active. The repository is private on the free plan, and GitHub applies branch rules there only with a paid plan. The product owner accepted this risk (F-001 PO-3, choice C; SEC-3) and merges only when both jobs are green on the pull request. The decision itself stays: turn the gate on when the plan allows it.
- No deployment and no production secrets in CI (Q5 default).

## Alternatives
| Option | Pros | Cons |
|---|---|---|
| **GitHub Actions (chosen)** | Free minutes for small private repos; Docker on runners; Dependabot and secret scanning in the same place | Ties CI to GitHub |
| GitLab CI | Strong pipelines, self-host option | Repo would need to live on GitLab |
| Jenkins / self-hosted | Full control | A server to run and patch; not worth it for a small team |

## Consequences
The workflow file is plain YAML with no GitHub-only build logic: every step calls a root `pnpm`/`mvnw` script. Moving to another CI later means rewriting one file.
