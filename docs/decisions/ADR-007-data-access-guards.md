# ADR-007: Guards for direct SQL, technical tables, and row-level security
**Status:** Accepted · **Date:** 2026-12-11 · **Author:** architect · **Feature:** F-002 · **Extends:** ADR-005 · **Closes:** SEC-1 (a, c), SEC-2, SEC-11 · **Amended:** 2026-12-11 (SEC-15), 2026-12-12 (SEC-22, SEC-24, F-003), 2026-12-17 (F-024: section 5 replaced by ADR-012)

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

## Amended 2026-12-12 (SEC-22, second fix round, developer)
The security tester's round 2 found 19 more ordinary ways (SEC-22). **All 19 are now caught by the build; none was moved to "Limits"** (the product owner chose the full fix; G11 and G12 were not given up). The additions below extend the table above; nothing was removed from it. Each rule has a bad example in `com.hsp.badexamples` (G14 in `com.hsp.people.badexamples`) with a test in `GuardRailBadExamplesTest` that expects the failure, and `GuardRailRulesTest` runs every rule on all production classes.

| Rule (production classes) | What is new | Allowed |
|---|---|---|
| **SQL in annotations** (also nested, in containers and composed) | Annotations are read **with everything inside them**: values (also in arrays, so `@NamedNativeQueries` and `@JoinColumnOrFormula` show their content) and the annotations of the annotation's own type (a composed annotation). `@Query(nativeQuery = true)` is found through a composed annotation too. New on the list: Hibernate `@NamedNativeQueries`, `@JoinColumnOrFormula`, `@JoinColumnsOrFormulas`, `@SQLDeleteAll`, `@SQLOrder`, `@View`, `@Filter`, `@Filters`, `@FilterDef`, `@FilterDefs`, `@FilterJoinTable`, `@FilterJoinTables`, `@SQLInserts`, `@SQLUpdates`, `@SQLDeletes`; Spring Data `@Procedure`; JPA `@NamedStoredProcedureQuery`, `@NamedStoredProcedureQueries` | Nobody (the six classes of the direct-SQL list are exempt, as before) |
| **Query texts** (`@Query`, JPA and Hibernate `@NamedQuery`, nested or composed; string literals and SpEL are ignored) | A text that mentions `Person` or `Society` is refused after `from`, `join`, `update`, `into` or a comma (with or without a space), and as a capitalised word anywhere. `join m.person p` is still fine | Their own repository |
| **Query texts, second rule** (`QUERY_TEXTS_ARE_PLAIN_ENTITY_QUERIES`) | (a) A name in front of a bracket must be a keyword or a standard function from a fixed list (`count`, `lower`, `coalesce`, `size` ...). So `function(`, `sql(` and any name that Hibernate may pass on to the database (`set_config(`) are refused. (b) After `from`, `join`, `update`, `into` or a comma the name must not be `Object`, `Serializable`, `java.*`, `jakarta.*`, `org.*` or a class that an entity extends or implements and that is not itself an entity (`AuditedEntity`, `BaseEntity`): this is implicit polymorphism (G12). The set of such classes is computed from the production classes. (c) `queryRewriter` other than the default, and any class that implements `QueryRewriter`, are refused (G11) | Nobody. A new function name needs a line in `GuardRails.QUERY_WORDS_BEFORE_BRACKET` and a review |
| **Repository of a platform-level entity** | The domain type is found the way Spring Data finds it (`ResolvableType.as(Repository.class)`), whatever the order and the depth of the type arguments (G14) | `SocietyRepository`, `PersonRepository` |
| **Other endpoint types:** `jakarta.servlet.Servlet`, `GenericServlet`, `HttpServlet`, `@WebServlet`, `org.springframework.web.servlet.mvc.Controller`, `org.springframework.web.HttpRequestHandler`, `ServletRegistrationBean` (G15 to G17) | New rule `NO_OTHER_ENDPOINT_TYPES`. Servlet filters (`OncePerRequestFilter`, `HttpServletRequest`) are not affected | Nobody |

**Limits that remain (unchanged in kind):** reflection; a query text built at run time (a rewriter is refused, a string put together in a method is not seen); a function that Hibernate has registered under a standard name that is on the list; an annotation type that is not on the classpath of the build. The query-text rules read texts, they do not understand JPQL: a new construct that they refuse by mistake costs one line in the list and a review, a construct they let through is a gap to report. RLS (F-024) stays the second guard.

**Point for the security tester and the Manager to confirm:** the architect was not available in this round. The extension is the same kind of change as the fix round of SEC-15 (more groups forbidden, same lists of allowed classes, no new entry). The one decision that goes beyond the report's list is (a): refusing every name before a bracket that is not on a fixed list, instead of only `function(` and `sql(`, because Hibernate is documented to pass a function name that it does not know on to the database (I did not run this against our Hibernate 7; the rule is closed on the safe side).

## Amended 2026-12-12 (SEC-24, S24-1, developer)
The security tester's round 3 found 17 variants and two query files that passed the build rules (SEC-24, Medium). The product owner chose option A (a short fix as the first task of slice B, then no more hunting rounds). **16 of the 17 cases and both query files are now caught by the build, each with a bad example that fails and a test that expects the failure; the 17th (K12) is a named limit.** No new allowed class was added and no list entry was added to the direct-SQL, entity-manager or society lists: the rules only got stricter.

| Rule | What is new | Allowed |
|---|---|---|
| **Function list** (`QUERY_WORDS_BEFORE_BRACKET`) | Added Hibernate's standard functions: `year month day hour minute second week quarter epoch left right position truncate trunc greatest least array_contains array_length array_position id fk local_date local_datetime instant format collate`. `function`, `sql`, `column`, `native` and every unknown name stay refused. **Proof in the repo:** `goodexamples/GoodSliceBQueries` (the people list with search and role filter, and one query for each function the review asked for) passes every rule (`GuardRailGoodExamplesTest`) | A new name needs a line in the design and in the list |
| **`@Query` as Spring Data reads it** (K01, K02) | The merged annotation of each method (`AnnotatedElementUtils.findMergedAnnotation`), so `@AliasFor` on a composed annotation gives its text and its `nativeQuery` flag to the rules | Nobody |
| **More SQL annotations** (K03, K04) | `@HQLSelect` and `@GeneratedColumn` on the list; `@Generated` only with an empty `sql` | Nobody |
| **`@RepositoryDefinition`** (K13) | Counts as a repository: `PersonRepository` and `SocietyRepository` stay the only ones for their entity | Their own repository |
| **Endpoint types** (K14 to K16) | A class that **is** a `Servlet`, an old-style `Controller` or an `HttpRequestHandler` through any Spring base class (`AbstractController`, `HttpServletBean`, `DefaultServletHttpRequestHandler`) is refused (`isAssignableTo`, not only a direct use of the type) | Nobody |
| **Criteria API** (K11, K17) | Calls of `CriteriaBuilder.function`, `sql`, `functionAggregate` (also through `HibernateCriteriaBuilder`) are refused. A class that uses the Criteria API or `Specification` **and** `Person` or `Society` is refused (a `from(Person.class)` in a subquery); `PersonRepository` and `SocietyRepository` are exempt. Lists of people in a society are built from `Member` and read `person` through the join | Nobody. A real need (K17) needs a line in the design and an entry here |
| **Normalised query text** (K05 to K09) | One pass from left to right like the parser: `'...'` and `"..."` are literals (also with `#{`, `}` or the other quote inside); `/* ... */` becomes a space; back-ticks are dropped; SpEL is cut only after `:#{` or `?#{`, `#{#entityName}` becomes a name, **any other `#{` is refused**; a double-quoted word in front of a bracket counts as a name. The whole dotted name before a bracket must be on the list, so `pg_catalog.set_config(` is refused (only `new a.b.C(` is skipped) | Nobody |
| **StatementInspector** (K10) | A class that implements or uses `org.hibernate.resource.jdbc.spi.StatementInspector` is refused | Nobody |
| **Resource check** (R1, R2, K10) | `ResourceRulesTest` fails when `src/main/resources` holds `META-INF/orm.xml`, `*.orm.xml`, `*.hbm.xml`, `META-INF/jpa-named-queries.properties` or `META-INF/persistence.xml`, or when an `application*.yml/.yaml/.properties` sets `mapping-resources`, `statement_inspector`, `namedQueriesLocation`, `import_files` or `sql-load-script-source` (compared without case, dashes, dots and underscores). **Own failing example:** the same check runs on a temporary folder that holds each forbidden file and each setting and must find it | Nobody |

Each case is a class in `com.hsp.badexamples` (K13 and K17 in `com.hsp.people.badexamples`) with a test `sec24_*` in `GuardRailBadExamplesTest`. The known-gap files of the security tester were emptied: `knowngaps/Round3Examples` keeps only K12, `people/knowngaps` was deleted.

### Limits (SEC-24, accepted)
These forms are not caught by the build. Each stays a review item, and row-level security (F-024) is the second guard for the society.
1. **K12, `JpaSort.unsafe(text)`:** the text is a run-time value. It keeps its `knownGap_` test (`GuardRailRound3KnownGapsTest`), so a rule that catches it later turns that test red.
2. **Reflection** (`Class.forName`, `Method.invoke`) and **text put together at run time** (a string built in a method and passed to a query): the rules read compiled annotations and class dependencies, not what a method computes.
3. **A `StatementInspector` set in Java code** by a name, not by type (`properties.put("hibernate.session_factory.statement_inspector", "a.B")` in a `HibernatePropertiesCustomizer`): the class `B` is refused by type, the string is only found in the resource files. `TenancyHibernateConfig` is the one allowed customizer and is read in review.
4. **Criteria API reaching a platform entity without naming its class** (`query.from(entityManagerMetamodelEntity)`, a `Root` taken from a generic helper) and **the Criteria API in a class that does not mention `Person` or `Society`**: K17 is refused only when the class names the entity.
5. **Query files outside the folder checked**: only `src/main/resources` is read; a file added by a build plug-in or an extra resource folder is not.
6. **Functions on the list that Hibernate maps to something dangerous in a future version**: the list is a snapshot of Hibernate 7.4 (`HibernateQueryFactsIT`).
7. Anything the earlier limits already name (a wrong statement inside a listed class; a type that is not on the build classpath).

The rules still look at texts and compiled classes, they do not understand JPQL. No further hunting round for SEC-24 is planned; the normal security stage of slice B only checks that every case of `Round3Examples`, `Round3PeopleExamples`, R1 and R2 is a failing bad example or named above. The Manager checks this section at the F-002 sign-off.

## Amended 2026-12-12 (F-003 design, architect)
F-003 adds four rules and **no new allowed entry** in the direct-SQL, entity-manager, society-context or platform lists. F-003 needs no `runAsPlatform`, no direct SQL outside the listed classes (`AdvisoryLock` gets `tryLock`, `AuditLog` new actions) and no new function name in `QUERY_WORDS_BEFORE_BRACKET`. Details and the bad and good example of each rule: F-003 `02-design.md` section 7.3.

| Rule (production classes) | Allowed |
|---|---|
| G-F3-1: `SocietyRepository` as a type | `com.hsp.society.service` (as `PersonRepository` in `com.hsp.people.service`) |
| G-F3-2: calls of `Member.setRoles`, `Member.setStatus`, `Member.setRolesFollowLinks` | `com.hsp.people.service` (ADR-009) |
| G-F3-3: calls of the write methods (`save*`, `delete*`, `forceIncrementVersion`) of `FlatLinkRepository` and `TenancyRepository` | `com.hsp.flat.service.LinkCommandService` (ADR-009) |
| G-F3-4: types of `org.apache.poi..`; any use of `FormulaEvaluator`, `createFormulaEvaluator`, `evaluate*`, `setCellFormula` | POI types only in `com.hsp.common.spreadsheet`; formula evaluation and writing formulas: nobody (ADR-010) |

New tables `wing`, `flat`, `tenancy`, `flat_link` are society tables with composite foreign keys `(parent_id, society_id)`; F-024 covers them with the normal policy.

## Amended 2026-12-17 (F-024 design, architect)
Section 5 ("Row-level security") is **replaced by ADR-012**. Its expression `current_setting('hsp.society_id', true)::uuid` is not used: on a reused connection the setting is `''` and the cast raises an error, and any statement can switch it with `set_config` (checked on PostgreSQL 16.16). ADR-012 binds the society with a key-proved, transaction-bound value instead, and also protects `society` and `person` (R3.5 of the F-002 security report).

List changes (F-024 `02-design.md` section 9.5):
| List / rule | Change |
|---|---|
| `DIRECT_SQL_ALLOWED` | + `com.hsp.common.tenancy.DatabaseSocietyBinder`, `SocietyBindingJpaDialect`, `RowLevelSecurityConfig`, `DatabaseRoleCheck` |
| `ENTITY_MANAGER_ALLOWED` | + `com.hsp.common.tenancy.SocietyBindingJpaDialect` |
| `SOCIETY_CONTEXT_ALLOWED` | + `com.hsp.setup.SetupCommand` (`runAs` for change-mobile, X-7) |
| G-F24-1 | `DatabaseSocietyBinder.bindCurrentSociety` / `loadKey` only from `com.hsp.common.tenancy` |
| G-F24-2 | each narrow method of `AccessDirectory` / `SocietyStore` only from its named caller |
| G-F24-3 | every repository interface carries `@Transactional(readOnly = true)` |
| G-F24-4 | source-text rule: `set_config`, `bind_society`, `hsp.society_id` and each `hsp_rls` function name only in its one class |

Jobs (AC-7.6): a job or report on society data runs per society with `SocietyContext.runAs` outside a transaction; `runAsPlatform` sees no society row in the database. Listing all societies needs a named `hsp_rls` function (ADR-012 rules).

## Amended 2026-12-18 (F-004 design, architect)
List changes (F-004 `02-design.md` section 7.3); no other rule changes.
| List / rule | Change |
|---|---|
| `DIRECT_SQL_ALLOWED` | + `com.hsp.billing.store.BillingSocietyStore` |
| Narrow paths (G-F24-2) | + `BillingSocietyStore.societiesWithAutoBilling` only from `com.hsp.billing.service.BillingAutoRunJob` |
| `SOCIETY_CONTEXT_ALLOWED` | + `com.hsp.billing.service.BillingAutoRunJob`: `runAs` |
| `SqlNameRules.ONLY_IN` (G-F24-4) | + `societies_with_auto_billing` only in `BillingSocietyStore.java` |
New society tables `billing_settings`, `charge_head`, `charge_rate`, `charge_head_flat`, `bill_run`, `bill_run_skip`, `bill_sequence`, `bill`, `bill_line` (V15) have composite foreign keys `(parent_id, society_id)` and the standard RLS policy. `MyBillsService` uses a Spring Data `Specification` that names no platform entity (K17 rule unchanged).

## Amended 2026-12-20 (F-005 design, architect)
No new entry in any allowed list: F-005 uses no direct SQL, no entity manager and no society context of its own.
| Rule | Change |
|---|---|
| `PDFBOX_ONLY_IN_THE_PDF_COMPONENT` (new) | types of `org.apache.pdfbox..` and `org.apache.fontbox..` only in `com.hsp.common.pdf` (ADR-014) |
| `PDF_COMPONENT_HAS_NO_NETWORK` (new) | `com.hsp.common.pdf` uses no type of `java.net..` and no PDFBox action or link annotation |
| `ONE_WRITER_OF_THE_LEDGER` (new) | `save*` of `FlatDueRepository`, `FlatCreditRepository` and `MoneyAllocationRepository` only from `com.hsp.billing.service.DuesLedger` (ADR-015) |

New society tables (V16, V17) `payment`, `opening_balance_setup`, `opening_balance`, `flat_due`, `flat_credit`, `money_allocation`, `bill_late_fee`, `late_fee_waiver` have composite foreign keys `(parent_id, society_id)`, the standard RLS policy and no DELETE grant.

## Amended 2026-12-21 (F-010 design, architect)
List changes (F-010 `02-design.md` sections 4.2 and 9.1 T-A1); no other rule changes.
| List / rule | Change |
|---|---|
| `DIRECT_SQL_ALLOWED` | + `com.hsp.notification.store.NotificationStore` (request insert `ON CONFLICT DO NOTHING`, batch insert, `SKIP LOCKED` claims, `email_daily_count` upsert, two narrow functions), + `com.hsp.notification.device.DeviceStore` (`device_registration`: not a JPA entity, really deleted on logout) |
| Narrow paths (G-F24-2) | + `NotificationStore.societiesWithWork` only from `com.hsp.notification.service.NotificationWorker`; + `NotificationStore.purgeOld` only from `com.hsp.notification.service.NotificationCleanupJob`; + `DeviceStore.releaseTokenElsewhere` only from `com.hsp.notification.device.DeviceRegistrationService`; + `BillingSocietyStore.societiesWithAutoDuesReminders` only from `com.hsp.billing.service.DuesReminderJob` |
| `SOCIETY_CONTEXT_ALLOWED` | + `com.hsp.notification.service.NotificationWorker`: `runAs`; + `com.hsp.billing.service.DuesReminderJob`: `runAs`; + `com.hsp.notification.delivery.DeliveryWorker`: `runAs` (developer, T-A5: the sender pool threads run with the society of the claimed Deliveries, outside a transaction, so a sender can read its society data such as phones) |
| `SqlNameRules.ONLY_IN` (G-F24-4) | + `societies_with_notification_work`, `purge_old_notifications` only in `NotificationStore.java`; `release_push_token` only in `DeviceStore.java`; `societies_with_auto_dues_reminders` only in `BillingSocietyStore.java` |
| New ArchUnit rule `ONLY_THE_NOTIFICATION_API_IS_USED` | classes outside `com.hsp.notification..` use only `com.hsp.notification.api..` |
| K17 (platform entities) | unchanged: `com.hsp.notification` reads persons only through `com.hsp.people.service.NotificationContacts` |

New society tables (V18) `society_notification_settings`, `notification_request`, `notification`, `inbox_item`, `delivery`, `delivery_attempt`, `notification_preference`, `device_registration`, `email_confirmation` have composite foreign keys `(parent_id, society_id)` and the standard RLS policy; only `device_registration` has a DELETE grant. Technical table `email_daily_count` (class T, no society). ADR-016.

## Amended 2026-12-23 (F-007 design, architect)
List changes (F-007 `02-design.md` sections 8.2 and 9.3, ADR-017); no other rule changes.
| List / rule | Change |
|---|---|
| `DIRECT_SQL_ALLOWED` | + `com.hsp.common.storage.internal.StoredFileStore` (one narrow function) |
| Narrow paths (G-F24-2) | + `StoredFileStore.societiesWithWork` only from `com.hsp.common.storage.internal.FilePurgeJob` |
| `SOCIETY_CONTEXT_ALLOWED` | + `com.hsp.common.storage.internal.FilePurgeJob`: `runAs` (deletes removed and abandoned files society by society, outside a transaction) |
| `SqlNameRules.ONLY_IN` (G-F24-4) | + `societies_with_file_work` only in `StoredFileStore.java` |
| New ArchUnit rules | `S3_SDK_ONLY_IN_STORAGE`, `IMAGEIO_ONLY_IN_STORAGE` (`javax.imageio..`, `java.awt..`), `STORAGE_INTERNALS_STAY_INSIDE`, `EXPENSE_DOES_NOT_USE_BILLING` |

New society tables `stored_file` (V21), `expense`, `expense_settings` (V22): standard RLS policy, composite foreign keys to `society_member`, no DELETE grant, and a CHECK that forbids the soft delete (a file row is the proof of what happened to the bytes; an expense is cancelled, never deleted).

## Amended 2026-12-25 (F-009 T-1, developer; decided in F-009 `02-design.md` 5.1 and ADR-012 X-11)
List changes only; no rule changes.
| List / rule | Change |
|---|---|
| `DIRECT_SQL_ALLOWED` | + `com.hsp.common.storage.internal.UploadTries` (inserts and counts the rows of `upload_attempt`, which is not an entity; one narrow function) |
| Narrow paths (G-F24-2) | + `UploadTries.purge` only from `com.hsp.common.storage.internal.FilePurgeJob` |
| `SqlNameRules.ONLY_IN` (G-F24-4) | + `purge_upload_attempts` only in `UploadTries.java` |

## Amended 2026-12-25 (F-009 T-7, developer; decided in F-009 `02-design.md` 5.5 and ADR-012 X-12)
| List / rule | Change |
|---|---|
| `SqlNameRules.ONLY_IN` (G-F24-4) | + `societies_with_complaint_work` only in `ComplaintStore.java` (called from slice 4 on) |
| New ArchUnit rule | `COMPLAINTS_STAY_ALONE`: `com.hsp.complaint..` uses nothing of `billing`, `expense` or `notice` |

New society tables `complaint`, `complaint_entry`, `complaint_photo`, `complaint_reminder`, `complaint_counter` (V25): standard RLS policy, no DELETE grant.

## Amended 2026-12-25 (F-009 T-9 and T-10, developer; decided in F-009 `02-design.md` 5.4 and 5.5)
| List / rule | Change |
|---|---|
| `DIRECT_SQL_ALLOWED` | + `com.hsp.complaint.store.ComplaintStore` (the counter of the complaint numbers, which is not an entity) |
| New ArchUnit rules | `COMPLAINT_FULL_TIMELINE_ONLY_FOR_HANDLERS`, `COMPLAINT_RESIDENT_VIEW_KNOWS_NOTHING_INTERNAL`, `COMPLAINT_WHO_ONLY_IN_THE_APPROVED_LIST` (list `COMPLAINT_WHO_ALLOWED`) |

## Amended 2026-12-25 (F-009 design review after slice 6, architect; F-009 `02-design.md` 0.8, A-4 and A-5)
List changes, and one named exception to the reading of the `@PreAuthorize` rule. **The rule itself does not change:** an annotation is exactly `hasAuthority('X')` with X a `Permission`; `hasAnyAuthority`, `permitAll` and `isAuthenticated` stay forbidden.

| List / rule | Change |
|---|---|
| `SOCIETY_CONTEXT_ALLOWED` | + `com.hsp.complaint.service.ComplaintClockJob`: `runAs` (the clock of the complaints works inside each society with work in turn, outside a transaction; F-009 design 8.1). In the guard rail since slice 4; this line was missing |
| Narrow paths (G-F24-2) | + `ComplaintStore.societiesWithWork` only from `ComplaintClockJob` (in the guard rail since slice 4) |
| `DIRECT_SQL_ALLOWED`, `com.hsp.complaint.store.ComplaintStore` | No new class; the text of 2026-12-25 (T-9 and T-10) named the counter only. The class holds all direct SQL of the module: the counter of the complaint numbers; the insert of a `complaint_photo` row, whose id must be the id of the stored file (`BaseEntity` always makes its own); the claims of the clock with `FOR UPDATE SKIP LOCKED`; the rows of `complaint_reminder` with `ON CONFLICT DO NOTHING`; the call of `societies_with_complaint_work`. Every statement runs inside the society of the request or of `runAs` and under row-level security |

**An address for the holders of either of two permissions.** The annotation can name one permission only. Where an address is for people with permission A **or** permission B, and no single permission describes them:
1. The annotation is `hasAuthority('PROFILE_OWN')`, which every login has. It means "a login is needed" and nothing more.
2. The **first statement of the service method** refuses everybody who has neither A nor B (403 `FORBIDDEN`), before any id, body or file is looked at, in the class that decides access for the module.
3. A test names the annotation of the address, and a test goes through every role and expects the refusal. Without both the address is not allowed.
4. The address is in the list below. A new entry needs a line in the design of its feature and here.

| Address | The real rule | Decided in | Tests |
|---|---|---|---|
| `POST /api/v1/complaint-photos` | `COMPLAINTS_OWN` with a current flat, or `COMPLAINTS_MANAGE` | `ComplaintVisibility.requireMayUpload` | `ComplaintApiShapeTest.thePermissionOfEachPhotoAddress`, `ComplaintPermissionMatrixIT`, `ComplaintPhotoUploadIT.whoMayUpload` |
| `DELETE /api/v1/complaint-photos/{fileId}` | `COMPLAINTS_OWN` or `COMPLAINTS_MANAGE`, and the file is the caller's own and unattached | `ComplaintVisibility.requireEitherPermission`, then the file store | the same |

**Why not the alternatives.** `hasAnyAuthority` in the annotation: the SEC-15 rule would have two patterns in every module, and "one address, one permission" is what makes the permission table readable. A third permission for the upload: it would have to be given to exactly the roles that hold one of the two others, a copy that somebody must keep equal in `RolePermissions` (and in B-006 later). **What this costs:** the API description shows `PROFILE_OWN` for these two addresses, so the permission table of the code no longer tells the whole rule for them; this list does. A later change that drops the check in the service is caught by the tests of point 3, not by the build rule.

## Amended 2026-12-26 (F-012 design, architect; F-012 `02-design.md` 5.5, 5.7 and 7.2)
**1. A second permission may narrow an answer.** The annotation of an address still names exactly one permission, and that permission alone decides who gets an answer. A service may ask for a second permission only to **leave a figure out**: `caller.can(X) ? figures.something() : null`; the figure service is not called without it. Used by `GET /dashboard/collections` and `GET /reports/collections-expenses` (Billed needs `BILLS_VIEW`; the spent columns of the report need `EXPENSES_VIEW`) and by `GET /dashboard/income-expenses` (Received needs `DUES_VIEW`). No address gives a figure that the list behind it would refuse. This is the opposite direction of the two upload addresses in the list above, which widen through the service and therefore carry `PROFILE_OWN`; narrowing needs no entry there. Tests: `DashboardServiceTest` (a permission set without the second permission gets `null` and the figure service is not called), `ReportPermissionMatrixIT`.

**2. Lists and rules extended with the code (F-012 T-9 and T-18, all done 2026-12-26):**
| List or rule | Change |
|---|---|
| `DIRECT_SQL_ALLOWED` | + `com.hsp.common.export.ExportTries` (counts and inserts the rows of `export_attempt`, which is not an entity; one narrow function) |
| Narrow paths (G-F24-2) | + `ExportTries.purge` only from `com.hsp.common.storage.internal.FilePurgeJob` |
| `SqlNameRules.ONLY_IN` (G-F24-4) | + `purge_export_attempts` only in `ExportTries.java` |
| New rule `REPORT_ASKS_ONLY_FIGURE_SERVICES` | `com.hsp.report..` uses no `..repository..` class and no entity (enums excepted); with a bad example |
| New rule `NOBODY_USES_REPORT` | no other `com.hsp` module depends on `com.hsp.report..`; with a bad example |
The entity manager stays where it is: the new `HspRepository.inChunks` is implemented in `HspRepositoryImpl`, which is on the list already.

## Amended 2026-12-27 (F-025 design, architect; F-025 `02-design.md` sections 4, 5 and 7.3)
- **Direct SQL allowed (new):** `com.hsp.notification.email.MailBudgetStore` (`mail_daily_count`, `mail_address_attempt`), `com.hsp.common.limit.ActionTries` (`action_attempt`), `com.hsp.auth.store.KnownDeviceStore` (`known_device`). `LoginCodeStore` keeps `login_code`. `EmailStore.takeDailySlot` is removed.
- **Narrow callers (changed):** `AccessDirectory.findByMobile` is removed; `findForLogin` ← `LoginCodeResolver`, `LoginCodeService`; `confirmLoginEmail` ← `LoginCodeService`; `loginEmailReport` ← `LoginReadinessReport`; `PeopleCommandService.societyOfMobile` ← `SetupCommand` (also for `change-email` and `renew-invite`); `MailBudgetStore.activeSocieties` ← `MailBudget`; the three purge functions ← `NotificationCleanupJob` and `AuthCleanupJob`.
- **New rule:** only `LoginCodeService` and `com.hsp.auth.service.LoginGuard` take the advisory lock `otp-mobile:…`, and `LoginGuard.lock` is called only by `com.hsp.account.service.LoginEmailChangeService`, before the society lock (lock order in ARCHITECTURE.md). A build rule lists these callers.
- **New rule:** `PersonRepository` stays inside `com.hsp.people.service`; `LoginAddresses` is the only class that writes `person.email` for an existing person. `ProfileService.update` no longer writes it.
- **New rule:** no class depends on `com.hsp.account` except `com.hsp.setup`.
- **Safe start:** `StartupSettingsGuard` also checks, in strict mode and not for operator commands, the settings for real e-mail delivery of login codes (F-025 design 5.10). `LoginCodeSenderGuard` is removed. **The guard checks settings only; it is not a permission to start a server** (README list "Before any server").

## Amended 2026-12-28 (P1 fix round, batch 5; ADR-006)
- **Direct SQL allowed (new):** `com.hsp.auth.store.OperatorPassStore` (`operator_pass`).
- **Narrow callers:** `AccessDirectory.findForLogin` also from `OperatorPasses`; `OperatorPassStore.purge` ← `AuthCleanupJob`; `OperatorPassStore.insert` ← `OperatorPasses`; **`OperatorPasses.open` ← `SetupCommand` only**, so no endpoint can free a number (D-5).
- **The lock `otp-mobile:…`** is also taken by `OperatorPasses.open`, first and alone.

## Amended 2026-12-28 (P1 fix round, batch 6; ADR-012, ADR-016)
- **Direct SQL allowed (new):** `com.hsp.common.audit.AuditTrail` (two narrow functions). `NotificationStore` also reads and writes `held_mail`.
- **Narrow callers:** `AuditTrail.*` ← `AddressChangeMessages`; `NotificationStore.purgeHeldMail` ← `NotificationCleanupJob`; `MailBudget.takeInRequest` ← `DefaultAddressProofs`.
- **Function list** (`QUERY_WORDS_BEFORE_BRACKET`): `regexp_like` added (B-098), a standard function of Hibernate that reads one text and a constant pattern; shown in `goodexamples/GoodSliceBQueries`. The design asked for the format check in the query, so that the count and the list behind it use one condition.

## Ratified 2026-12-28 (architect, before gate G-2 of the P1 fix round)
The two amendments of batches 5 and 6 above are ratified as written (`docs/phases/P1-core/02-design.md` 14.3), with these rules:
- **`regexp_like`:** the pattern is a constant in the code and never a value of a request, and the text it reads is a stored column with a length limit. A pattern that a person can send is a new decision.
- **`AuditTrail`** stays at its two functions and its one caller. A further question to the record of actions is a new narrow function with its own line here and in ADR-012; the application gets no right to read `audit_log`.
- `MailBudget.takeInRequest` has one caller (`DefaultAddressProofs`); a second one needs a line here.
- *2026-12-29, B-113:* `MailBudget.bookInRequest` (the place of a message to a former mailbox, on one of three days, in the transaction of the change) has one caller: `DefaultNotificationService.bookFormerAddressMail`, asked by `AddressChangeMessages`. A day that is refused is undone with a savepoint (`MailBudgetStore.allOrNone`), because the application may not lower a counter.

## Amended 2027-01-01 (F-012.1, T-1; F-012.1 `02-design.md` 5.1 and 10)
- **Direct SQL allowed (new):** `com.hsp.statement.store.StatementStore` (one narrow function, nothing else).
- **Narrow callers:** `StatementStore.purge` ← `com.hsp.statement.service.StatementCleanupJob` only (the job comes with T-12 of F-012.1).
- **`SqlNameRules.ONLY_IN`:** + `purge_statement_texts` only in `StatementStore.java`.
- **New rule `STATEMENT_STAYS_ALONE`:** no other `com.hsp` module depends on `com.hsp.statement..`; with a bad example. Beside it `SqlNameRules.statementTablesOutside`: no source outside the module names one of its six tables, so no SQL text of another module can read a bank text (AC-11.4).
