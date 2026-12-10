# ADR-001: Technology stack
**Status:** Accepted · **Date:** 2026-12-09

## Context
We need one backend (Java was chosen by the product owner), a web app for admins and residents, and Android + iOS apps, built by a small team. The work is driven by AI agents, so the code should be as shared and consistent as possible.

## Decision
- Backend: Java 21 + Spring Boot 3, PostgreSQL, Flyway, JWT security, OpenAPI.
- Web: Next.js + TypeScript + Tailwind + shadcn/ui.
- Mobile: React Native (Expo) + TypeScript.
- Shared TS package for API client, types and validation.

## Alternatives
| Option | Pros | Cons |
|---|---|---|
| Flutter for web + mobile | One UI codebase | Flutter web is weak for admin dashboards; Dart is a separate skill set |
| Angular web + native apps | Enterprise-familiar | 3 codebases, no sharing |
| **Next.js + React Native (chosen)** | Shared TS code, one skill set, mature ecosystem | Two UI layers (web components ≠ native components) |

## Consequences
UI components are written twice (web vs native), but logic, types, API and validation are shared. Any change needs a new ADR.
