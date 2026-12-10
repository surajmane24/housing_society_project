# ADR-005: Data conventions: society scoping, soft delete, optimistic locking, money in JSON
**Status:** Accepted · **Date:** 2026-12-10 · **Author:** architect

## Context
`ARCHITECTURE.md` says society scoping is "enforced in the service layer + a Hibernate filter". F-001 must deliver that mechanism (AC-4.3 to AC-4.6) for every later table. A plain Hibernate `@Filter` has a known gap: it does **not** apply to load-by-id (`findById` / `EntityManager.find`), so a forgotten check leaks another society's record. Money also needs a JSON form that JavaScript cannot round off.

## Decision
1. **Society scoping uses Hibernate's built-in discriminator multi-tenancy (`@TenantId`)** on `BaseEntity.societyId`:
   - `SocietyContext` holds the current society for the request or job (ThreadLocal, cleared in `finally`). In F-001 tests set it explicitly. From F-002 the auth filter fills it from the JWT.
   - `SocietyTenantResolver implements CurrentTenantIdentifierResolver<UUID>`. It returns the context's society. With no context it returns `NO_SOCIETY` (nil UUID), so tenant queries return **nothing**: fail closed. `isRoot(ROOT_SOCIETY)` is true only inside `SocietyContext.runAsPlatform(...)`, for future cross-society jobs.
   - On insert, Hibernate fills `society_id` from the context. `BaseEntity.@PrePersist` refuses to save when there is no real society → `SOCIETY_CONTEXT_MISSING` (AC-4.4). The DB also enforces `NOT NULL` and `CHECK (society_id <> '00000000-0000-0000-0000-000000000000')`.
   - `spring.jpa.open-in-view=false`, so a session never outlives the request context.
   - **Spike in T-9:** prove with a test that `findById` of another society's record returns empty under Hibernate 7. If it does not, fall back to `@Filter` plus a `HspRepository.findById` override that adds the society check, and note it in `03-dev-notes.md`.
   - Platform-level tables (no society: e.g. a future `societies` or global `users` table) extend `AuditedEntity` instead. Each such table must be named in its feature's design.
2. **Soft delete:** `deleted_at` / `deleted_by` columns. A custom Spring Data base repository (`HspRepositoryImpl`) turns every `delete*` into an update that sets them. Every entity carries `@SQLRestriction("deleted_at IS NULL")`; an ArchUnit test fails the build if one is missing. Unique constraints on soft-deleted tables are partial: `... WHERE deleted_at IS NULL`.
3. **Optimistic locking (F-001 Q6 default "reject the second save"):** `@Version bigint version` on every entity. Update DTOs carry `version`. A stale save gives **409 `CONCURRENT_MODIFICATION`**.
4. **Money in JSON is a string:** `BigDecimal` is serialized as a plain decimal string (`"123456.50"`), and the OpenAPI schema says `type: string, format: decimal`. Front-ends never turn money into a JS `number`; `formatInr` takes the string.
5. **Time:** DB `timestamptz`, Java `Instant`, JSON ISO-8601 UTC (`...Z`). Business dates are `LocalDate` / `date`. Display is always Asia/Kolkata (`packages/shared/format`). JVM and DB session time zone are UTC.

## Alternatives
| Option | Why not |
|---|---|
| `@Filter` + manual checks everywhere | Load-by-id gap; easy to forget |
| Schema-per-society / DB-per-society | Heavy ops for many small societies; F-023 can revisit |
| Postgres Row-Level Security | Strong, but needs a per-connection `SET` that does not mix well with pooled connections. Kept as a possible defence-in-depth layer for F-023 |
| Hibernate `@SoftDelete` | Stores only a flag or timestamp, not **who** deleted (BR-2 needs who) |
| Money as JSON number | JS `number` is a float, so it can show `0.30000000000000004` or lose paise on large sums |

## Consequences
- Every feature table copies the standard column block (see `docs/features/F-001-project-setup/02-design.md` §4).
- Code that must work across societies (billing jobs, F-012 reports, F-023) has to say so explicitly with `runAsPlatform`. That is easy to spot in review.
