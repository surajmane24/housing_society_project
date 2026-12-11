# ADR-007: Guards for direct SQL, technical tables, and row-level security
**Status:** Accepted · **Date:** 2026-12-11 · **Author:** architect · **Feature:** F-002 · **Extends:** ADR-005 · **Closes:** SEC-1 (a, c), SEC-2, SEC-11 · **Amended:** 2026-12-11, fix round of slice A, SEC-15 (last section)

## Context
The society filter works only for queries that go through Hibernate entities (SEC-1). F-002 itself needs direct SQL: the login happens before a society is known, and codes and tokens need atomic updates and real deletion. ADR-005 says every entity is audited and soft-deleted, which is wrong for codes and tokens.

## Decision
1. **Direct SQL only in an approved list.** An ArchUnit rule on production classes forbids these outside the list in `GuardRails.DIRECT_SQL_ALLOWED` (`src/test`): `JdbcTemplate`, `NamedParameterJdbcTemplate`, `JdbcClient`, `java.sql` statements and connections, `DataSource`, `createNativeQuery`, `createNativeMutationQuery`, `doWork`, stored procedures, `@NativeQuery`, `@NamedNativeQuery`, `@Query(nativeQuery = true)`. `SocietyContext.runAsPlatform` and `PLATFORM` follow the same list. F-002 list: `AccessDirectory`, `LoginCodeStore`, `SessionStore`, `AuditLog`, `AdvisoryLock`, `SocietyStore`. A new entry needs a line in the feature's design.
2. **Technical tables.** Short-lived security records (`login_code`, `login_failure`, `login_session`, `refresh_token`) and the append-only `audit_log` are not JPA entities. They have no soft delete, no version and no audit columns, and only their store class touches them. All except `audit_log` are really deleted after their retention time.
3. **Soft-delete rule** covers every `@Entity` that extends `AuditedEntity`, not only `BaseEntity` (SEC-11). Direct SQL must write `deleted_at IS NULL` itself.
4. **Platform-level entities** (ADR-005 asks to name them): `Society`, `Person`. `PersonRepository` is used only inside `com.hsp.people.service`.
5. **Row-level security (RLS): yes, before F-004, not in F-002.** It is a separate work item between F-003 and F-004, about 2 days:
   - The app connects with its own database role that does not own the tables; Flyway keeps the owner role.
   - Policy on every society table: `society_id = current_setting('hsp.society_id', true)::uuid`.
   - The value is set per transaction with `set_config(..., true)`. It ends with the transaction, so it is safe with pooled connections. This answers the concern in ADR-005.
   - The `knownGap_` tests of `NativeSqlTenancyIT` are then turned round.
6. **Safe start (SEC-2).** The jar has no default profile. Everything except `local`, `test` and `dev` counts as strict, also "no profile". In strict mode the server does not start with a missing or weak setting or without a real code sender.

## Why not RLS now
F-002 has one society table (`society_member`), and login must read it before the society is known, so the policy would need an exception on its first day. F-003 brings the tables that show what the policy must cover. Money starts with F-004: the second guard must be there by then.

## Consequences
- Reports and jobs with direct SQL need a list entry, so they are seen in review.
- Until the RLS item is done, a listed class with a forgotten `society_id` can still leak. The list is short on purpose.
- The Manager must add the RLS item to the plan and make it an entry condition of F-004.

## Amended 2026-12-11 (fix round, SEC-15)
The first rules missed 18 ordinary ways to write the same mistake. The rules now forbid whole groups and allow only named classes. **These lists replace the texts in points 1 and 4 where they differ.** A new entry needs a line in the design of its feature.

| Rule (production classes) | Allowed |
|---|---|
| **Direct SQL:** any type of `org.springframework.jdbc..`, `java.sql..`, `javax.sql..`; the methods `createNativeQuery`, `createNativeMutationQuery`, `getNamedNativeQuery`, `doWork`, `doReturningWork`, `createStoredProcedureQuery`, `createNamedStoredProcedureQuery`, `createStoredProcedureCall`, `getNamedProcedureCall`, called or as a method reference | `AccessDirectory`, `LoginCodeStore` (also for `login_failure`), `SessionStore`, `AuditLog`, `AdvisoryLock`, `SocietyStore` |
| **SQL in annotations:** native queries as today, and `@Formula`, `@JoinFormula`, `@DiscriminatorFormula`, `@Subselect`, `@SQLSelect`, `@SQLInsert`, `@SQLUpdate`, `@SQLDelete`, `@ColumnTransformer`, `@SQLJoinTableRestriction` | Nobody |
| **Entity manager:** `EntityManager`, `EntityManagerFactory`, Hibernate `Session`, `StatelessSession`, `SessionFactory`, `SharedSessionContract` | `HspRepositoryImpl`, `HspRepositoryFactoryBean` |
| **Changing the society:** `SocietyContext.set`, `clear`, `runAs`, `runAsPlatform`, `PLATFORM`, called or as a method reference | The package `com.hsp.common.tenancy` itself; `SocietyContextFilter`: `set`, `clear`; `FirstSetupService`: `runAs`. Nobody has `runAsPlatform` yet. Jobs of F-004 add their entry |
| **Every `@Entity` extends `BaseEntity`**, except platform-level entities | `Society`, `Person` |
| **Repository of a platform-level entity** | `SocietyRepository`, `PersonRepository`, one each |
| **`Person` as a type** | Package `com.hsp.people`. `PersonRepository` only in `com.hsp.people.service`, as today |
| **`@Query` that starts from `Person` or `Society`** (`from Person`, `, Person p`) | Their own repository. `join m.person p` is fine: `Member` carries the society filter |
| **`@SQLRestriction`** | Exactly `deleted_at IS NULL` |
| **`@PreAuthorize`** | Exactly `hasAuthority('X')`, where X is a `Permission` |
| **Functional endpoints:** types of `org.springframework.web.servlet.function..` and `org.springframework.web.reactive.function.server..` | Nobody |

Tried in a copy of the backend on 2026-12-11 (ArchUnit 1.5.1): all 18 cases and one new case are caught, and the production classes of slice A pass with exactly these lists.

**Limits of these rules:** they look at compiled classes, not at texts inside methods, and reflection gets around them. A wrong statement inside a listed class is not found. Row-level security (point 5, F-024) covers that.
