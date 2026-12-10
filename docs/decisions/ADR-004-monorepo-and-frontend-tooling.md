# ADR-004: Monorepo tooling, API client generation, i18n, and local services
**Status:** Accepted · **Date:** 2026-12-10 · **Author:** architect

## Context
F-001 must settle the tooling that every later feature uses: the JS package manager and workspaces, how the TypeScript client is generated from OpenAPI, the i18n library for web and mobile, the mobile unit-test runner, and the local mail and S3 services. Two facts force changes from the earlier docs:
- MinIO stopped publishing free Docker images in Oct 2025, and `docker pull minio/minio` no longer works. `ARCHITECTURE.md` and `CLAUDE.md` say "MinIO locally".
- MailHog, named in `ARCHITECTURE.md`, has not been maintained for years.

## Decision
| Concern | Choice | Why |
|---|---|---|
| Package manager / workspaces | **pnpm 10 workspaces** (`web`, `mobile`, `packages/shared`). `.npmrc`: `node-linker=hoisted` | Fast, strict lockfile, good monorepo support. Hoisted layout avoids React Native / Metro symlink trouble. No Turborepo/Nx yet: four packages do not need a task graph |
| Node | **Node 24 LTS** (`.nvmrc`, `engines`) | Active LTS in Dec 2026 |
| Shared package consumption | `@hsp/shared` is consumed **as TypeScript source**, with no build step (Next `transpilePackages`; Metro and jest-expo transform it) | One less build; type errors surface in each app's type-check |
| OpenAPI → TS | springdoc spec exported to `packages/shared/api/openapi.json` by a backend integration test. **openapi-typescript** generates `schema.d.ts`. Runtime client is **openapi-fetch** (tiny, fetch-based, works on web and React Native) | Types only, no generated runtime code to review; plain `fetch` runs everywhere |
| Data fetching | **TanStack Query** on web and mobile; shared hooks live in `packages/shared/api/hooks` (react-query as peer dependency) | The same hook serves both apps |
| Validation | **zod** in `packages/shared/validation` | As in the stack |
| i18n (front-end) | **i18next + react-i18next** on web and mobile; JSON resources in `packages/shared/i18n/locales/{en,hi,mr}.json`; `expo-localization` to detect the device language | One library and one set of files for both apps; English fallback is built in |
| i18n (backend) | Spring `MessageSource` with `messages.properties` / `_hi` / `_mr`; `Accept-Language` resolver limited to `en, hi, mr` | Standard Spring |
| Money / date display | Own pure functions in `packages/shared/format`, with **no `Intl` dependency** for INR grouping or for IST conversion (IST is a fixed +05:30 with no DST) | Hermes `Intl` support differs between platforms; pure functions give the same output everywhere and are easy to test |
| Unit tests | **Vitest** for `packages/shared` and `web`. **jest-expo + React Native Testing Library** for `mobile` | Vitest does not run the React Native transform reliably; jest-expo is Expo's supported runner. This is a small deviation from the "Vitest" line in `CLAUDE.md` |
| Lint / format | ESLint flat config at the root (`eslint-config-next`, `eslint-config-expo`, plus our own rules) and Prettier | One config; it blocks direct `fetch` outside `packages/shared/api` |
| Local mail | **Mailpit** (`axllent/mailpit`) | Maintained replacement for MailHog: same SMTP-catcher role, web UI on :8025 |
| Local S3 | S3-compatible image chosen in T-2 by these criteria: (1) pullable without login, (2) maintained, (3) a working container healthcheck for `docker compose up --wait`. Candidates in order: `cgr.dev/chainguard/minio:latest`, `rustfs/rustfs`, `chrislusf/seaweedfs` (`server -s3`) | Application code uses only the S3 API (AWS SDK v2 from F-007), so the local server can be swapped freely. The Developer records the image chosen here and in `03-dev-notes.md` |
| Mobile SDK | **Expo SDK 58** (current; Expo Go in the stores runs only the latest SDK) | Required for testing on real phones with Expo Go |

## Consequences
- `CLAUDE.md` stack lines "MinIO locally" and "Vitest" are updated to point here.
- Expo Go in the stores updates to each new SDK and drops the old one, so the mobile app must be upgraded within weeks of each Expo SDK release, or the team must switch to development builds (EAS) by M2. Logged as a plan risk.
- Adding a fifth workspace package later is a one-line change in `pnpm-workspace.yaml`.

## Update 2026-12-10 (F-001 T-2, developer): local S3 image chosen
**Choice: SeaweedFS (`chrislusf/seaweedfs`), started as `server -s3`; the image name is overridable with `S3_IMAGE` in `.env`.**
Reason: criterion 3 (a working container healthcheck). SeaweedFS is alpine-based, so `wget` against `/cluster/status` works inside the container. The first candidate, Chainguard MinIO, is a distroless image; it may have no shell or HTTP tool for a healthcheck, which would make `docker compose up --wait` fail.
**Not verified:** the developer sandbox had no Docker and no access to any image registry, so criteria 1 (pullable without login) and 3 were not tested. `pnpm infra:up` must be run once on a machine with Docker; if the `s3` service fails, set `S3_IMAGE` to another candidate and adjust its `command` / `healthcheck` in `compose.yaml`.
