# ADR-003: Backend on Spring Boot 4.x (not 3.x)
**Status:** Accepted · **Date:** 2026-12-10 · **Author:** architect · **Supersedes:** the "Spring Boot 3.x" line in ADR-001 and in the `CLAUDE.md` stack table

## Context
ADR-001 and `CLAUDE.md` lock "Spring Boot 3.x". Spring Boot 3.5 is the last 3.x line, and its free (OSS) support ended on 30 June 2026. 3.5.16 was the final OSS patch. Security fixes for 3.x now come only through paid commercial support. Starting a new product on a framework line that no longer gets free security patches goes against golden rule 8 ("security is not optional").
Current lines (checked 2026-12-10): Spring Boot 4.2.0 was released 19 Nov 2026, with OSS support to Dec 2027. 4.1.x has OSS support to Jul 2027. 4.0.x ends Dec 2026.

## Decision
- Backend uses **Spring Boot 4.2.x** (Spring Framework 7.1, Spring Security 7, Hibernate 7, Jackson 3), still **Java 21**, Maven, PostgreSQL 16, Flyway.
- API docs use **springdoc-openapi 3.x** (the line for Boot 4).
- Fallback: if at implementation time (F-001 T-3) springdoc 3.x does not yet run on Boot 4.2, use the newest **4.1.x**. Record the version used in `03-dev-notes.md`.
- Upgrade rule: stay on a Boot line that has OSS support. Upgrade the minor version within one month of a new release, or before the current line's OSS end date, whichever comes first.

## Alternatives
| Option | Pros | Cons |
|---|---|---|
| Spring Boot 3.5 (as locked) | More tutorials and examples | No free security patches since Jun 2026; forced migration soon anyway |
| **Spring Boot 4.2 (chosen)** | Supported to Dec 2027; Jakarta EE 11; API versioning; JSpecify null-safety | Jackson 3 package rename (`tools.jackson`); some libraries lag a few weeks |
| Spring Boot 4.1 | Supported to Jul 2027; a little more ecosystem time | Shorter runway; we would upgrade again in mid-2027 |

## Consequences
- `CLAUDE.md` stack table updated to "Spring Boot 4.x (ADR-003)".
- The Developer must use the Boot 4 APIs: Jackson 3 (`tools.jackson.*`), Testcontainers 2 with `@ServiceConnection`, and `RestClient`/`RestTestClient` (`RestTemplate` is deprecated in Framework 7.1).
- A twice-yearly upgrade task is needed. The Manager adds it to the plan's risks table.
