package com.hsp;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.methods;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.hsp.common.security.Permission;
import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.JavaAccess;
import com.tngtech.archunit.core.domain.JavaAnnotation;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaCodeUnitAccess;
import com.tngtech.archunit.core.domain.JavaMember;
import com.tngtech.archunit.core.domain.JavaMethod;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.lang.ConditionEvents;
import com.tngtech.archunit.lang.SimpleConditionEvent;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.hibernate.annotations.SQLRestriction;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.data.jpa.repository.Query;
import org.springframework.core.ResolvableType;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.RepositoryDefinition;

/**
 * The build rules of F-002 (ADR-007 and its section "Amended", AC-3.6, AC-3.7, AC-6.8) as plain objects.
 * {@link GuardRailRulesTest} runs them on the production classes; {@link GuardRailBadExamplesTest} runs each one on a
 * small bad example in {@code com.hsp.badexamples} and expects it to fail, so a rule cannot go quiet without anyone
 * noticing. The rules forbid whole groups and allow only the named classes below. A new entry needs a line in the design
 * of its feature (ADR-007) and is a review item.
 */
final class GuardRails {

    private GuardRails() {}

    // ---- The lists of ADR-007 (amended). Nothing else is excluded from any rule. ----

    /** Direct SQL: the only production classes that may use JDBC types and the native or procedure calls. */
    static final List<String> DIRECT_SQL_ALLOWED = List.of(
            "com.hsp.people.store.AccessDirectory",
            "com.hsp.auth.store.LoginCodeStore",
            "com.hsp.auth.store.SessionStore",
            // F-025 (V33): the marks of known devices are no entities, like the sessions; one narrow function
            "com.hsp.auth.store.KnownDeviceStore",
            // B-089 (V37): operator_pass is not a JPA entity (keyed hashes, asked before the login), one narrow function
            "com.hsp.auth.store.OperatorPassStore",
            "com.hsp.common.audit.AuditLog",
            // B-096 (V38): the application cannot read audit_log; two narrow functions answer two questions about one member
            "com.hsp.common.audit.AuditTrail",
            "com.hsp.common.db.AdvisoryLock",
            "com.hsp.society.store.SocietyStore",
            "com.hsp.billing.store.BillingSocietyStore",
            // F-010 (ADR-007 amendment 2026-12-21): request insert ON CONFLICT, SKIP LOCKED claims, two narrow functions
            "com.hsp.notification.store.NotificationStore",
            // F-010 slice B: the masked address of a Delivery
            "com.hsp.notification.store.EmailStore",
            // F-025 (V29): the counters of the mail classes and of the target addresses are no entities (upsert and count), two narrow functions
            "com.hsp.notification.email.MailBudgetStore",
            // F-010 slice C: device_registration is not a JPA entity (rows really deleted on logout), one narrow function
            "com.hsp.notification.device.DeviceStore",
            // F-007 (ADR-017): one narrow function, the societies with files to delete
            "com.hsp.common.storage.internal.StoredFileStore",
            // F-009 (V25): the complaint counter is no entity, and a photo has the id of its stored file; from slice 4 on also the clock
            "com.hsp.complaint.store.ComplaintStore",
            // F-012.1 (V43): one narrow function
            "com.hsp.statement.store.StatementStore",
            // F-009 (B-063, ADR-017 amendment C): upload_attempt is not a JPA entity (insert and count only), one narrow function
            "com.hsp.common.storage.internal.UploadTries",
            // F-012 (ADR-018): export_attempt is not a JPA entity (insert and count only), one narrow function
            "com.hsp.common.export.ExportTries",
            // F-025 (V32): action_attempt is not a JPA entity (insert and count only), one narrow function
            "com.hsp.common.limit.ActionTries",
            // B-073 (V36): operator_warning is not a JPA entity (upserts of one statement), one narrow function
            "com.hsp.common.ops.OperatorWarningStore",
            // F-024 (ADR-012): the society binding and the role check use JDBC types on purpose
            "com.hsp.common.tenancy.DatabaseSocietyBinder",
            "com.hsp.common.tenancy.SocietyBindingJpaDialect",
            "com.hsp.common.tenancy.RowLevelSecurityConfig",
            "com.hsp.common.tenancy.DatabaseRoleCheck",
            // B-030 (ADR-019): migrates as the owner, or compares the version; the command hands it the connection pool
            "com.hsp.common.tenancy.DatabaseStart",
            "com.hsp.setup.MigrateCommand",
            "com.hsp.common.tenancy.DatabaseRefusal");

    /** The entity manager and the Hibernate session: only the two classes that build the repositories. */
    static final List<String> ENTITY_MANAGER_ALLOWED = List.of(
            "com.hsp.common.entity.HspRepositoryImpl",
            "com.hsp.common.entity.HspRepositoryFactoryBean",
            // F-024: the dialect gets the Hibernate session of the transaction to bind the society on its connection
            "com.hsp.common.tenancy.SocietyBindingJpaDialect");

    /** Changing the society: the whole tenancy package, and these classes with only these calls. */
    static final String TENANCY_PACKAGE = "com.hsp.common.tenancy";

    static final Map<String, Set<String>> SOCIETY_CONTEXT_ALLOWED = Map.ofEntries(
            Map.entry("com.hsp.common.security.SocietyContextFilter", Set.of("set", "clear")),
            Map.entry("com.hsp.setup.FirstSetupService", Set.of("runAs")),
            // B-004 (P1 fix round, SEC-25): a renewal has no login; the count of its audit rows is written for the society of its session, after its transaction
            Map.entry("com.hsp.auth.service.RenewedAgainAudit", Set.of("runAs")),
            // F-024: change-mobile finds the society of the person first, then works inside it
            Map.entry("com.hsp.setup.SetupCommand", Set.of("runAs")),
            // F-004: the automatic bill run works inside each society in turn (design 5.6)
            Map.entry("com.hsp.billing.service.BillingAutoRunJob", Set.of("runAs")),
            // F-010 (D-12, design 8.2): the automatic Dues reminders work inside each society with them On in turn
            Map.entry("com.hsp.billing.service.DuesReminderJob", Set.of("runAs")),
            // F-007 (ADR-017, design 5.1.6): the purge job works inside each society with files to delete in turn
            Map.entry("com.hsp.common.storage.internal.FilePurgeJob", Set.of("runAs")),
            // F-009 (design 8.1): the clock of the complaints works inside each society with work in turn
            Map.entry("com.hsp.complaint.service.ComplaintClockJob", Set.of("runAs")),
            // F-010 (ADR-007 amendment): the worker works inside each society with work in turn (design 5.3); the Delivery worker
            // gives its sender threads the society of the claimed Deliveries (design 5.4 step 3), outside a transaction
            Map.entry("com.hsp.notification.service.NotificationWorker", Set.of("runAs")),
            Map.entry("com.hsp.notification.delivery.DeliveryWorker", Set.of("runAs")),
            Map.entry("com.hsp.notification.delivery.NotificationDispatcher", Set.of("runAs")),
            // B-044 (design 5.7): the stored push tokens are encrypted inside each society with such rows in turn
            Map.entry("com.hsp.notification.device.PushTokenEncryption", Set.of("runAs")));

    // ---- F-024 (ADR-007 amendment, ADR-012): the society binding and the narrow cross-society paths ----

    /** B-061: the only class that reads an uploaded file. */
    static final String UPLOAD_READER = "com.hsp.common.web.UploadBytes";

    private static final String BINDER = "com.hsp.common.tenancy.DatabaseSocietyBinder";
    private static final String ACCESS_DIRECTORY = "com.hsp.people.store.AccessDirectory";
    private static final String SOCIETY_STORE = "com.hsp.society.store.SocietyStore";
    private static final String PEOPLE_COMMANDS = "com.hsp.people.service.PeopleCommandService";
    private static final String READ_ONLY_TX = "org.springframework.transaction.annotation.Transactional";
    private static final String HSP_REPOSITORY = "com.hsp.common.entity.HspRepository";

    /** G-F24-1: the calls that bind the society or load the key. Only the tenancy package may make them. */
    static final Set<String> BINDER_CALLS = Set.of("bindCurrentSociety", "loadKey", "storeKey", "useKey");

    /**
     * G-F24-2: each narrow path (owner class + method) and the only classes that may call it (design 5.3). A caller that is not
     * on its line is a violation, so a new caller needs a line here and a line in ADR-007.
     */
    static final Map<String, Set<String>> NARROW_PATH_CALLERS = Map.ofEntries(
            // F-025 (V30, ADR-012 amendment 2026-12-27): the person behind a number with the address of his code, and the confirmation by a login
            Map.entry(ACCESS_DIRECTORY + ".findForLogin", Set.of("com.hsp.auth.service.LoginCodeResolver", "com.hsp.auth.service.LoginCodeService", "com.hsp.auth.service.OperatorPasses")),
            Map.entry(ACCESS_DIRECTORY + ".confirmLoginEmail", Set.of("com.hsp.auth.service.LoginCodeService")),
            Map.entry(ACCESS_DIRECTORY + ".recordLogin", Set.of("com.hsp.auth.service.LoginCodeService")),
            Map.entry(ACCESS_DIRECTORY + ".loadAccess", Set.of("com.hsp.auth.service.SessionService", "com.hsp.auth.service.SessionAuthenticator")),
            Map.entry(ACCESS_DIRECTORY + ".mobileInUse", Set.of(PEOPLE_COMMANDS)),
            Map.entry(ACCESS_DIRECTORY + ".societyOfMobile", Set.of(PEOPLE_COMMANDS)),
            Map.entry(ACCESS_DIRECTORY + ".loginEmailReport", Set.of("com.hsp.auth.service.LoginReadinessReport")),
            Map.entry(ACCESS_DIRECTORY + ".mobilesInUse", Set.of("com.hsp.people.service.ResidentAccessService")),
            Map.entry(SOCIETY_STORE + ".anyExists", Set.of("com.hsp.setup.FirstSetupService")),
            Map.entry(SOCIETY_STORE + ".insert", Set.of("com.hsp.setup.FirstSetupService")),
            Map.entry("com.hsp.billing.store.BillingSocietyStore.societiesWithAutoBilling", Set.of("com.hsp.billing.service.BillingAutoRunJob")),
            // F-010 (design 4.2, 8.2): the societies with automatic Dues reminders On
            Map.entry("com.hsp.billing.store.BillingSocietyStore.societiesWithAutoDuesReminders", Set.of("com.hsp.billing.service.DuesReminderJob")),
            Map.entry(PEOPLE_COMMANDS + ".societyOfMobile", Set.of("com.hsp.setup.SetupCommand")),
            // F-010 (design 4.2): the societies with notification work, and the retention
            Map.entry("com.hsp.notification.store.NotificationStore.societiesWithWork", Set.of("com.hsp.notification.service.NotificationWorker")),
            Map.entry("com.hsp.notification.store.NotificationStore.purgeOld", Set.of("com.hsp.notification.service.NotificationCleanupJob")),
            // F-025 (ADR-012 amendment 2026-12-27): the number of active societies, and the mail counters of all societies
            Map.entry("com.hsp.notification.email.MailBudgetStore.activeSocieties", Set.of("com.hsp.notification.email.MailBudget")),
            Map.entry("com.hsp.notification.email.MailBudgetStore.purge", Set.of("com.hsp.notification.service.NotificationCleanupJob")),
            // B-091 (V38): messages of all societies that found no place for 3 days; and the place of a code of a change, taken in its request
            Map.entry("com.hsp.notification.store.NotificationStore.purgeHeldMail", Set.of("com.hsp.notification.service.NotificationCleanupJob")),
            Map.entry("com.hsp.notification.email.MailBudget.takeInRequest", Set.of("com.hsp.notification.service.DefaultAddressProofs")),
            // B-096 (V38): what the record of actions says about one member
            Map.entry("com.hsp.common.audit.AuditTrail.hadRoleSince", Set.of("com.hsp.account.service.AddressChangeMessages")),
            Map.entry("com.hsp.common.audit.AuditTrail.loginChangesByOthers", Set.of("com.hsp.account.service.AddressChangeMessages")),
            // F-025 design 5.4: the mail places of a login code go only through the port LoginCodePlaces
            Map.entry("com.hsp.notification.email.MailBudget.takeForLoginCode", Set.of("com.hsp.notification.email.MailLoginCodePlaces")),
            // F-007 (ADR-012 X-10): the societies with files to delete
            Map.entry("com.hsp.common.storage.internal.StoredFileStore.societiesWithWork", Set.of("com.hsp.common.storage.internal.FilePurgeJob")),
            // F-009 (ADR-012 X-11): upload tries of all societies older than 24 hours
            Map.entry("com.hsp.common.storage.internal.UploadTries.purge", Set.of("com.hsp.common.storage.internal.FilePurgeJob")),
            // F-012 (ADR-012 amendment): export counts of all societies older than 24 hours
            // F-012.1 (V43, ADR-012 amendment): all societies, ages fixed in the function; the job comes with T-12
            Map.entry("com.hsp.statement.store.StatementStore.purge", Set.of("com.hsp.statement.service.StatementCleanupJob")),
            Map.entry("com.hsp.common.export.ExportTries.purge", Set.of("com.hsp.common.storage.internal.FilePurgeJob")),
            // F-025 (V32): counted actions of all societies older than 48 hours
            Map.entry("com.hsp.common.limit.ActionTries.purge", Set.of("com.hsp.auth.service.AuthCleanupJob")),
            // B-073 (V36): warnings to the operator that ended 30 days ago
            Map.entry("com.hsp.common.ops.OperatorWarningStore.purge", Set.of("com.hsp.auth.service.AuthCleanupJob")),
            // F-025 (V33): known devices of all societies without a login for 90 days
            Map.entry("com.hsp.auth.store.KnownDeviceStore.purge", Set.of("com.hsp.auth.service.AuthCleanupJob")),
            // B-089 (V37): passes of the operator that ended 24 hours ago; and only his command opens a number, no endpoint and no screen (D-5)
            Map.entry("com.hsp.auth.store.OperatorPassStore.purge", Set.of("com.hsp.auth.service.AuthCleanupJob")),
            Map.entry("com.hsp.auth.store.OperatorPassStore.insert", Set.of("com.hsp.auth.service.OperatorPasses")),
            Map.entry("com.hsp.auth.service.OperatorPasses.open", Set.of("com.hsp.setup.SetupCommand")),
            // F-025 design 5.8: a login address is replaced in one place, which has proved or confirmed it, holds the locks and tells both mailboxes;
            // nobody else takes the lock of the logins of a number, so its place in the order of locks stays the first
            Map.entry("com.hsp.people.entity.Person.setEmail", Set.of("com.hsp.people.entity.Person", "com.hsp.people.service.LoginAddresses")),
            Map.entry("com.hsp.people.service.LoginAddresses.replace", Set.of("com.hsp.account.service.AddressChanges")),
            Map.entry("com.hsp.auth.service.LoginGuard.lock", Set.of("com.hsp.account.service.AddressChanges")),
            Map.entry("com.hsp.auth.service.LoginGuard.afterAddressChange", Set.of("com.hsp.account.service.AddressChanges")),
            // F-009 (ADR-012 X-12): the societies with complaints that are not closed, or closed ones with photos
            Map.entry("com.hsp.complaint.store.ComplaintStore.societiesWithWork", Set.of("com.hsp.complaint.service.ComplaintClockJob")),
            // F-010 slice C (design 4.2): a phone that logs in to another society releases its token there
            Map.entry("com.hsp.notification.device.DeviceStore.releaseTokenElsewhere", Set.of("com.hsp.notification.device.DeviceRegistrationService")),
            // B-044 (V40): the keys of the stored tokens over all societies; and only the command of the operator changes them
            Map.entry("com.hsp.notification.device.DeviceStore.keysInUse", Set.of("com.hsp.notification.device.PushTokenEncryption")),
            Map.entry("com.hsp.notification.api.DeviceTokenKeys.renew", Set.of("com.hsp.setup.SetupCommand")));

    /** Platform-level entities: not tied to one society (ADR-005, ADR-007 point 4). Every other entity extends BaseEntity. */
    static final List<String> PLATFORM_ENTITIES = List.of("com.hsp.society.entity.Society", "com.hsp.people.entity.Person");

    /** One repository each for the platform-level entities. */
    static final Map<String, String> PLATFORM_REPOSITORIES = Map.of(
            "com.hsp.society.entity.Society", "com.hsp.society.repository.SocietyRepository",
            "com.hsp.people.entity.Person", "com.hsp.people.repository.PersonRepository");

    private static final String PERSON = "com.hsp.people.entity.Person";
    private static final String PERSON_REPOSITORY = "com.hsp.people.repository.PersonRepository";
    private static final String SOCIETY_REPOSITORY = "com.hsp.society.repository.SocietyRepository";

    private static final List<String> SQL_TYPE_PREFIXES = List.of("org.springframework.jdbc.", "java.sql.", "javax.sql.");
    private static final Set<String> SQL_METHODS = Set.of("createNativeQuery", "createNativeMutationQuery",
            "getNamedNativeQuery", "doWork", "doReturningWork", "createStoredProcedureQuery",
            "createNamedStoredProcedureQuery", "createStoredProcedureCall", "getNamedProcedureCall");
    private static final Set<String> SQL_ANNOTATIONS = Set.of(
            "org.springframework.data.jpa.repository.NativeQuery", "jakarta.persistence.NamedNativeQuery",
            "org.hibernate.annotations.NamedNativeQuery", "jakarta.persistence.NamedNativeQueries",
            "org.hibernate.annotations.Formula", "org.hibernate.annotations.JoinFormula",
            "org.hibernate.annotations.DiscriminatorFormula", "org.hibernate.annotations.Subselect",
            "org.hibernate.annotations.SQLSelect", "org.hibernate.annotations.SQLInsert",
            "org.hibernate.annotations.SQLUpdate", "org.hibernate.annotations.SQLDelete",
            "org.hibernate.annotations.ColumnTransformer", "org.hibernate.annotations.SQLJoinTableRestriction",
            // SEC-22: containers, and more annotations that carry SQL text or call a procedure
            "org.hibernate.annotations.NamedNativeQueries", "org.hibernate.annotations.JoinColumnOrFormula",
            "org.hibernate.annotations.JoinColumnsOrFormulas", "org.hibernate.annotations.SQLDeleteAll",
            "org.hibernate.annotations.SQLOrder", "org.hibernate.annotations.View", "org.hibernate.annotations.Filter",
            "org.hibernate.annotations.Filters", "org.hibernate.annotations.FilterDef",
            "org.hibernate.annotations.FilterDefs", "org.hibernate.annotations.FilterJoinTable",
            "org.hibernate.annotations.FilterJoinTables", "org.hibernate.annotations.SQLInserts",
            "org.hibernate.annotations.SQLUpdates", "org.hibernate.annotations.SQLDeletes",
            "org.springframework.data.jpa.repository.query.Procedure", "jakarta.persistence.NamedStoredProcedureQuery",
            "jakarta.persistence.NamedStoredProcedureQueries",
            // SEC-24: an HQL text on the entity that the query rules do not read, and a generated SQL column
            "org.hibernate.annotations.HQLSelect", "org.hibernate.annotations.GeneratedColumn");
    private static final String QUERY = "org.springframework.data.jpa.repository.Query";
    private static final String QUERY_REWRITER = "org.springframework.data.jpa.repository.QueryRewriter";
    private static final String IDENTITY_REWRITER = QUERY_REWRITER + "$IdentityQueryRewriter";
    /** Annotations with a query text, and the names of the properties that hold it. */
    private static final Map<String, List<String>> QUERY_TEXT_ANNOTATIONS = Map.of(
            QUERY, List.of("value", "countQuery"),
            "jakarta.persistence.NamedQuery", List.of("query"),
            "org.hibernate.annotations.NamedQuery", List.of("query"));
    /** SEC-22: types that make an endpoint without a permission rule (each still needs a login). */
    private static final Set<String> OTHER_ENDPOINT_TYPES = Set.of(
            "jakarta.servlet.Servlet", "jakarta.servlet.GenericServlet", "jakarta.servlet.http.HttpServlet",
            "jakarta.servlet.annotation.WebServlet", "org.springframework.web.servlet.mvc.Controller",
            "org.springframework.web.HttpRequestHandler", "org.springframework.boot.web.servlet.ServletRegistrationBean");
    /**
     * SEC-22: the functions and keywords that may stand in front of a bracket in a query text. Hibernate passes a name that
     * it does not know straight to the database, so every other name is refused (also function(...) and sql(...)).
     */
    private static final Set<String> QUERY_WORDS_BEFORE_BRACKET = Set.of(
            "and", "or", "not", "in", "exists", "all", "any", "some", "where", "on", "from", "join", "select", "set",
            "values", "when", "then", "else", "case", "like", "between", "is", "as", "distinct", "by", "having", "with",
            "union", "intersect", "except", "over", "limit", "offset", "into", "update", "insert", "delete", "using",
            "end", "escape", "of", "member", "new",
            "count", "sum", "avg", "min", "max", "lower", "upper", "coalesce", "nullif", "abs", "mod", "sqrt", "size",
            "length", "concat", "substring", "trim", "locate", "cast", "extract", "round", "ceiling", "floor", "exp",
            "ln", "power", "sign", "replace", "index", "key", "value", "entry", "type", "str",
            // SEC-24 (S24-1): Hibernate's other standard functions, each shown by a good example in com.hsp.goodexamples
            "year", "month", "day", "hour", "minute", "second", "week", "quarter", "epoch", "left", "right", "position",
            "truncate", "trunc", "greatest", "least", "array_contains", "array_length", "array_position", "id", "fk",
            "local_date", "local_datetime", "instant", "format", "collate",
            // B-098: also a standard function of Hibernate; it reads one text and one pattern, and the pattern is a constant of the code
            "regexp_like");
    private static final Pattern ENTITY_NAME_SPEL = Pattern.compile("#\\{\\s*#entityName\\s*}");
    /** SEC-24: the whole dotted name before a bracket, so {@code pg_catalog.set_config(} is seen and not skipped after the dot. */
    private static final Pattern NAME_BEFORE_BRACKET =
            Pattern.compile("(?<![\\w.$:])([A-Za-z_][\\w$]*(?:\\s*\\.\\s*[A-Za-z_][\\w$]*)*)\\s*\\(");
    /** SEC-24 (K11): Criteria API calls that put a database function or an SQL fragment into a query. */
    private static final Set<String> CRITERIA_SQL_CALLS = Set.of("function", "sql", "functionAggregate");
    private static final String CRITERIA_BUILDER = "jakarta.persistence.criteria.CriteriaBuilder";
    private static final String STATEMENT_INSPECTOR = "org.hibernate.resource.jdbc.spi.StatementInspector";
    private static final String REPOSITORY_DEFINITION = "org.springframework.data.repository.RepositoryDefinition";
    private static final Pattern NAME_AFTER_ENTITY_KEYWORD =
            Pattern.compile("(?:\\b(?:from|join|update|into)\\b|,)\\s*([\\w.$]+)", Pattern.CASE_INSENSITIVE);
    private static final Set<String> ENTITY_MANAGER_TYPES = Set.of(
            "jakarta.persistence.EntityManager", "jakarta.persistence.EntityManagerFactory", "org.hibernate.Session",
            "org.hibernate.StatelessSession", "org.hibernate.SessionFactory", "org.hibernate.SharedSessionContract",
            "org.hibernate.engine.spi.SharedSessionContractImplementor");
    private static final Set<String> SOCIETY_CONTEXT_MEMBERS = Set.of("set", "clear", "runAs", "runAsPlatform", "PLATFORM");
    private static final List<String> FUNCTIONAL_ENDPOINT_PREFIXES = List.of(
            "org.springframework.web.servlet.function.", "org.springframework.web.reactive.function.server.");
    private static final String SOCIETY_CONTEXT = "com.hsp.common.tenancy.SocietyContext";
    /** After from, join, update, into or a comma (with or without a space), or anywhere as a capitalised word. */
    private static final Pattern QUERY_FROM_PLATFORM_ENTITY = Pattern.compile(
            "(?:(?i:\\bfrom\\b|\\bjoin\\b|\\bupdate\\b|\\binto\\b)|,)\\s*(?:com\\.hsp\\.[\\w.]+\\.)?(?i:(person|society))\\b"
                    + "|\\b(Person|Society)\\b");
    private static final Pattern HAS_AUTHORITY = Pattern.compile("hasAuthority\\('([A-Z_]+)'\\)");

    // ---- The rules ----

    /** AC-3.6: every handler method has a permission rule or is explicitly public. */
    static final ArchRule EVERY_HANDLER_HAS_A_PERMISSION_RULE = methods()
            .that(areHandlerMethods())
            .should(haveAPermissionRule())
            .allowEmptyShould(true);

    /** AC-3.6, SEC-15: the rule is exactly {@code hasAuthority('X')} with X from {@link Permission}: no permitAll, no isAuthenticated. */
    static final ArchRule PRE_AUTHORIZE_IS_EXACTLY_A_PERMISSION = classes()
            .should(haveOnlyPermissionRules())
            .allowEmptyShould(true);

    /** AC-3.6, SEC-15: no functional endpoints (RouterFunction); they have no permission rule. */
    static final ArchRule NO_FUNCTIONAL_ENDPOINTS = classes()
            .should(notUseTypesWithPrefix(FUNCTIONAL_ENDPOINT_PREFIXES, "a functional endpoint type"))
            .allowEmptyShould(true);

    /** SEC-22: no servlet, old-style Controller or HttpRequestHandler: they have no permission rule. */
    static final ArchRule NO_OTHER_ENDPOINT_TYPES = classes()
            .should(notUseTypes(OTHER_ENDPOINT_TYPES, "a servlet, an old-style Controller or an HttpRequestHandler"))
            .allowEmptyShould(true);

    /** SEC-22: query texts call no function (function(), sql(), a name Hibernate passes on), name no supertype of an entity, use no query rewriter. */
    static final ArchRule QUERY_TEXTS_ARE_PLAIN_ENTITY_QUERIES = classes()
            .should(writeOnlyPlainQueries())
            .allowEmptyShould(true);

    /** AC-3.7, ADR-007: direct SQL (types, calls, method references, SQL in annotations) only in the approved list. */
    static final ArchRule DIRECT_SQL_ONLY_IN_THE_APPROVED_LIST = classes()
            .should(notUseDirectSqlOutsideTheList())
            .allowEmptyShould(true);

    /** AC-3.7, SEC-15: the entity manager and the Hibernate session only where the repositories are built (a JPQL text cannot be seen). */
    static final ArchRule ENTITY_MANAGER_ONLY_IN_THE_APPROVED_LIST = classes()
            .should(notUseEntityManagerOutsideTheList())
            .allowEmptyShould(true);

    /** SEC-15: the society is changed only by the approved classes with the approved calls (also method references). */
    static final ArchRule SOCIETY_CONTEXT_CHANGED_ONLY_IN_THE_APPROVED_LIST = classes()
            .should(notChangeTheSocietyOutsideTheList())
            .allowEmptyShould(true);

    /** F-024 G-F24-1, AC-6.3: the society binding (and the key) is touched only inside com.hsp.common.tenancy. */
    static final ArchRule SOCIETY_BINDING_ONLY_IN_TENANCY = classes()
            .should(notBindTheSocietyOutsideTenancy())
            .allowEmptyShould(true);

    /** F-024 G-F24-2, AC-5.6: every narrow cross-society path is called only by its listed class. */
    static final ArchRule NARROW_PATHS_ONLY_FROM_THEIR_CALLERS = classes()
            .should(notCallANarrowPathFromAnotherClass())
            .allowEmptyShould(true);

    /** F-024 G-F24-3, AC-3.4: every repository runs its query methods inside a read-only transaction (else it would see no row). */
    static final ArchRule REPOSITORIES_RUN_IN_READ_ONLY_TRANSACTIONS = classes()
            .that().areInterfaces().and().areAssignableTo(Repository.class)
            .and(DescribedPredicate.describe("are not HspRepository", c -> !c.getName().equals(HSP_REPOSITORY)))
            .should(beReadOnlyTransactional())
            .allowEmptyShould(true);

    /** AC-6.8, SEC-11: every entity with soft delete carries the filter, also the platform-level ones. */
    static final ArchRule EVERY_AUDITED_ENTITY_CARRIES_THE_SOFT_DELETE_FILTER = classes()
            .that().areAssignableTo("com.hsp.common.entity.AuditedEntity")
            .and().doNotHaveFullyQualifiedName("com.hsp.common.entity.AuditedEntity")
            .and().doNotHaveFullyQualifiedName("com.hsp.common.entity.BaseEntity")
            .should().beAnnotatedWith(SQLRestriction.class)
            .allowEmptyShould(true);

    /** AC-6.8, SEC-15: the filter text is exactly {@code deleted_at IS NULL}. */
    static final ArchRule SQL_RESTRICTION_IS_EXACTLY_THE_SOFT_DELETE_TEXT = classes()
            .should(haveOnlyTheSoftDeleteRestriction())
            .allowEmptyShould(true);

    /** AC-6.8, SEC-15: every entity extends BaseEntity (society filter), except the platform-level ones. */
    static final ArchRule EVERY_ENTITY_EXTENDS_BASE_ENTITY = classes()
            .that(areEntitiesOrAuditedEntities())
            .should(extendBaseEntityOrBePlatformLevel())
            .allowEmptyShould(true);

    /** SEC-15: one repository for each platform-level entity, and no other repository for it. */
    static final ArchRule PLATFORM_ENTITIES_HAVE_ONLY_THEIR_OWN_REPOSITORY = classes()
            .should(notBeAnotherRepositoryOfAPlatformEntity())
            .allowEmptyShould(true);

    /** SEC-15: {@code Person} (people of all societies) is used only in the package com.hsp.people. */
    static final ArchRule PERSON_ONLY_IN_THE_PEOPLE_PACKAGE = noClasses()
            .that().resideOutsideOfPackage("com.hsp.people..")
            .should().dependOnClassesThat().haveFullyQualifiedName(PERSON)
            .allowEmptyShould(true);

    /** ADR-007: the person repository is used only by the people services. */
    static final ArchRule PERSON_REPOSITORY_ONLY_IN_PEOPLE_SERVICE = noClasses()
            .that().resideOutsideOfPackage("com.hsp.people.service..")
            .and().doNotHaveFullyQualifiedName(PERSON_REPOSITORY)
            .should().dependOnClassesThat().haveFullyQualifiedName(PERSON_REPOSITORY)
            .allowEmptyShould(true);

    /** G-F3-1 (ADR-007, amended for F-003): the society repository is used only by the society services; other features call {@code SocietyService}. */
    static final ArchRule SOCIETY_REPOSITORY_ONLY_IN_SOCIETY_SERVICE = noClasses()
            .that().resideOutsideOfPackage("com.hsp.society.service..")
            .and().doNotHaveFullyQualifiedName(SOCIETY_REPOSITORY)
            .should().dependOnClassesThat().haveFullyQualifiedName(SOCIETY_REPOSITORY)
            .allowEmptyShould(true);

    /**
     * G-F3-2 (ADR-009): roles, status and the follow-links flag of a member change only inside {@code com.hsp.people.service}, so the
     * resident roles are written by {@code ResidentAccessService} and nowhere else.
     */
    static final ArchRule MEMBER_ROLES_AND_STATUS_ONLY_SET_IN_PEOPLE_SERVICE = noClasses()
            .that().resideOutsideOfPackage("com.hsp.people.service..")
            .and().doNotHaveFullyQualifiedName("com.hsp.people.entity.Member")
            .should().callMethodWhere(com.tngtech.archunit.core.domain.JavaCall.Predicates.target(
                    com.tngtech.archunit.core.domain.properties.HasOwner.Predicates.With.owner(
                            com.tngtech.archunit.core.domain.JavaClass.Predicates.equivalentTo(com.hsp.people.entity.Member.class)))
                    .and(com.tngtech.archunit.core.domain.JavaCall.Predicates.target(
                            com.tngtech.archunit.core.domain.properties.HasName.Predicates.nameMatching("setRoles|setStatus|setRolesFollowLinks"))))
            .allowEmptyShould(true);

    /**
     * G-F3-3 (ADR-009): the write methods of the link and tenancy repositories are called only by {@code LinkCommandService}, so the
     * role sync and the audit row of a link always run.
     */
    static final ArchRule LINKS_WRITTEN_ONLY_BY_LINK_COMMAND_SERVICE = noClasses()
            .that().doNotHaveFullyQualifiedName("com.hsp.flat.service.LinkCommandService")
            .should().callMethodWhere(com.tngtech.archunit.core.domain.JavaCall.Predicates.target(
                    com.tngtech.archunit.core.domain.properties.HasOwner.Predicates.With.owner(
                            com.tngtech.archunit.core.domain.JavaClass.Predicates.assignableTo("com.hsp.flat.repository.FlatLinkRepository")
                                    .or(com.tngtech.archunit.core.domain.JavaClass.Predicates.assignableTo("com.hsp.flat.repository.TenancyRepository"))))
                    .and(com.tngtech.archunit.core.domain.JavaCall.Predicates.target(
                            com.tngtech.archunit.core.domain.properties.HasName.Predicates.nameMatching("(save|delete|forceIncrementVersion).*"))))
            .allowEmptyShould(true);

    /**
     * F-005 (ADR-007 amendment 2026-12-20, ADR-015): the write methods of the three ledger repositories are called only by
     * {@code DuesLedger}, so every change of what is owed or settled runs the same settle step under the billing lock.
     */
    static final ArchRule ONE_WRITER_OF_THE_LEDGER = noClasses()
            .that().doNotHaveFullyQualifiedName("com.hsp.billing.service.DuesLedger")
            .should().callMethodWhere(com.tngtech.archunit.core.domain.JavaCall.Predicates.target(
                    com.tngtech.archunit.core.domain.properties.HasOwner.Predicates.With.owner(
                            com.tngtech.archunit.core.domain.JavaClass.Predicates.assignableTo("com.hsp.billing.repository.FlatDueRepository")
                                    .or(com.tngtech.archunit.core.domain.JavaClass.Predicates.assignableTo("com.hsp.billing.repository.FlatCreditRepository"))
                                    .or(com.tngtech.archunit.core.domain.JavaClass.Predicates.assignableTo("com.hsp.billing.repository.MoneyAllocationRepository"))))
                    .and(com.tngtech.archunit.core.domain.JavaCall.Predicates.target(
                            com.tngtech.archunit.core.domain.properties.HasName.Predicates.nameMatching("(save|delete|forceIncrementVersion).*"))))
            .allowEmptyShould(true);

    /** G-F3-4 (ADR-010): Apache POI is used only inside the spreadsheet component, which is the one place that treats formulas with care. */
    static final ArchRule POI_ONLY_IN_THE_SPREADSHEET_COMPONENT = noClasses()
            .that().resideOutsideOfPackage("com.hsp.common.spreadsheet..")
            .should().dependOnClassesThat().resideInAPackage("org.apache.poi..")
            .allowEmptyShould(true);

    /** ADR-014: Apache PDFBox (and its font reader) is used only inside the PDF component, which cleans every text before it is drawn. */
    static final ArchRule PDFBOX_ONLY_IN_THE_PDF_COMPONENT = noClasses()
            .that().resideOutsideOfPackage("com.hsp.common.pdf..")
            .should().dependOnClassesThat().resideInAnyPackage("org.apache.pdfbox..", "org.apache.fontbox..")
            .allowEmptyShould(true);

    /** ADR-014, F-005 AC-13.4: no PDF with a link, an action, a form or a script: nobody uses the interactive part of PDFBox. */
    static final ArchRule NO_PDF_LINKS_ACTIONS_OR_FORMS = noClasses()
            .should().dependOnClassesThat().resideInAPackage("org.apache.pdfbox.pdmodel.interactive..")
            .allowEmptyShould(true);

    /** G-F3-4: nobody evaluates a spreadsheet formula or writes one (a cell is read as a value or flagged, never run). */
    static final ArchRule NO_FORMULA_EVALUATION_OR_WRITING = noClasses()
            .should().callMethodWhere(com.tngtech.archunit.core.domain.JavaCall.Predicates.target(
                    com.tngtech.archunit.core.domain.properties.HasOwner.Predicates.With.owner(
                            com.tngtech.archunit.core.domain.JavaClass.Predicates.resideInAPackage("org.apache.poi.."))
                    ).and(com.tngtech.archunit.core.domain.JavaCall.Predicates.target(
                            com.tngtech.archunit.core.domain.properties.HasName.Predicates.nameMatching("createFormulaEvaluator|evaluate.*|setCellFormula|setFormula"))))
            .allowEmptyShould(true);

    /** SEC-15, case 19: a {@code @Query} that starts from Person or Society reads people or societies of all societies. */
    static final ArchRule NO_QUERY_FROM_A_PLATFORM_ENTITY_OUTSIDE_ITS_REPOSITORY = classes()
            .should(notQueryAPlatformEntityOutsideItsRepository())
            .allowEmptyShould(true);

    /** F-010 (ADR-007 amendment 2026-12-21, ADR-016): other modules use only {@code com.hsp.notification.api}. */
    static final ArchRule ONLY_THE_NOTIFICATION_API_IS_USED = noClasses()
            .that().resideOutsideOfPackage("com.hsp.notification..")
            .should().dependOnClassesThat(DescribedPredicate.describe("are inside com.hsp.notification but not in its api",
                    (JavaClass t) -> t.getPackageName().startsWith("com.hsp.notification")
                            && !t.getPackageName().equals("com.hsp.notification.api") && !t.getPackageName().startsWith("com.hsp.notification.api.")))
            .allowEmptyShould(true);

    /** F-010 (design 5.1): the notification module never uses billing (no cycle; billing contributes its types and SPIs as beans). */
    static final ArchRule NOTIFICATION_DOES_NOT_USE_BILLING = noClasses()
            .that().resideInAPackage("com.hsp.notification..")
            .should().dependOnClassesThat().resideInAPackage("com.hsp.billing..")
            .allowEmptyShould(true);

    /** F-007 (ADR-017 rule 1): only the file store talks to S3. A feature uses {@code FileStorageService}. */
    static final ArchRule S3_SDK_ONLY_IN_STORAGE = noClasses()
            .that().resideOutsideOfPackage("com.hsp.common.storage.internal..")
            .should().dependOnClassesThat().resideInAPackage("software.amazon.awssdk..")
            .allowEmptyShould(true);

    /** F-007 (design 5.1.3): a picture of a stranger is decoded in one place, which looks at its size first and chooses the reader itself. */
    static final ArchRule IMAGEIO_ONLY_IN_STORAGE = noClasses()
            .that().resideOutsideOfPackage("com.hsp.common.storage.internal..")
            .should().dependOnClassesThat().resideInAnyPackage("javax.imageio..", "java.awt..")
            .allowEmptyShould(true);

    /** F-007 (design 5.1): nobody goes past the checks of {@code FileStorageService}. */
    static final ArchRule STORAGE_INTERNALS_STAY_INSIDE = noClasses()
            .that().resideOutsideOfPackage("com.hsp.common.storage..")
            .should().dependOnClassesThat().resideInAPackage("com.hsp.common.storage.internal..")
            .allowEmptyShould(true);

    /** B-061: an upload is read in small pieces, in one place; the whole-file calls leave a buffer as large as the file in every request thread. */
    static final ArchRule UPLOADS_ARE_READ_ONLY_BY_UPLOAD_BYTES = noClasses()
            .that().doNotHaveFullyQualifiedName(UPLOAD_READER)
            .should().accessTargetWhere(DescribedPredicate.describe("the target reads an uploaded file",
                    (JavaAccess<?> access) -> (access.getTargetOwner().isAssignableTo("org.springframework.web.multipart.MultipartFile")
                            || access.getTargetOwner().isAssignableTo("jakarta.servlet.http.Part"))
                            && Set.of("getBytes", "getInputStream", "getResource", "transferTo", "write").contains(access.getTarget().getName())))
            .allowEmptyShould(true);

    /** F-007 (D-1): expenses are the society's own money, billing is the residents'; what both need is in {@code com.hsp.common}. */
    static final ArchRule EXPENSE_DOES_NOT_USE_BILLING = noClasses()
            .that().resideInAPackage("com.hsp.expense..")
            .should().dependOnClassesThat().resideInAPackage("com.hsp.billing..")
            .allowEmptyShould(true);

    /** F-008 (C-1, design 5.5): the classes that may look at the status or the last day of a notice. {@code NoticeViews} only shows the state to a manager. */
    static final Set<String> NOTICE_STATE_ALLOWED = Set.of("com.hsp.notice.entity.Notice", "com.hsp.notice.service.NoticeVisibility", "com.hsp.notice.service.NoticeReaders",
            "com.hsp.notice.service.NoticeCommandService", "com.hsp.notice.service.NoticeViews");

    static final ArchRule NOTICE_STATE_ONLY_IN_THE_APPROVED_LIST = noClasses()
            .that(DescribedPredicate.describe("are not in NOTICE_STATE_ALLOWED", (JavaClass c) -> !NOTICE_STATE_ALLOWED.contains(c.getName())))
            .should().callCodeUnitWhere(DescribedPredicate.describe("the target reads the status or the last day of a Notice",
                    (JavaCodeUnitAccess<?> call) -> call.getTargetOwner().getName().equals("com.hsp.notice.entity.Notice")
                            && Set.of("getStatus", "getShowUntil", "stateOn", "isPinnedOn").contains(call.getTarget().getName())))
            .allowEmptyShould(true);

    /** F-008 (C-1): permissions decide about notices; a role is never named, so a new role needs one line in {@code RolePermissions} and none here. */
    static final ArchRule NOTICE_NAMES_NO_ROLE = noClasses()
            .that().resideInAPackage("com.hsp.notice..")
            .should().accessFieldWhere(DescribedPredicate.describe("the target is a constant of Role",
                    (com.tngtech.archunit.core.domain.JavaFieldAccess access) -> access.getTargetOwner().getName().equals("com.hsp.common.security.Role")))
            .allowEmptyShould(true);

    /** F-009 (C-7, AC-16.9). */
    static final ArchRule COMPLAINTS_STAY_ALONE = noClasses()
            .that().resideInAPackage("com.hsp.complaint..")
            .should().dependOnClassesThat().resideInAnyPackage("com.hsp.billing..", "com.hsp.expense..", "com.hsp.notice..")
            .allowEmptyShould(true);

    /** F-012 (ADR-018, design 5.7): the reports ask services for figures; they have no repository, no entity and so no sum of their own. The kinds and states are entity enums. */
    static final ArchRule REPORT_ASKS_ONLY_FIGURE_SERVICES = noClasses()
            .that().resideInAPackage("com.hsp.report..")
            .should().dependOnClassesThat(DescribedPredicate.describe("are repositories or entities of HSP, no enums",
                    (JavaClass c) -> c.getPackageName().startsWith("com.hsp.") && (c.getPackageName().contains(".repository") || c.getPackageName().contains(".entity")) && !c.isEnum()))
            .allowEmptyShould(true);

    /** F-012 (ADR-018): the reports sit above the features; no feature knows them. */
    static final ArchRule NOBODY_USES_REPORT = noClasses()
            .that().resideInAPackage("com.hsp..").and().resideOutsideOfPackage("com.hsp.report..")
            .should().dependOnClassesThat().resideInAPackage("com.hsp.report..")
            .allowEmptyShould(true);

    /** F-025 design 5.8: only the operator command uses {@code account}, so no feature can reach the change of an address past its rules. */
    static final ArchRule NOBODY_USES_ACCOUNT = noClasses()
            .that().resideOutsideOfPackages("com.hsp.account..", "com.hsp.setup..")
            .should().dependOnClassesThat().resideInAPackage("com.hsp.account..")
            .allowEmptyShould(true);

    /** F-012.1 (D-1, AC-11.4): bank texts, payers and UPI IDs leave this module only through its own addresses; billing tells it about a reversal with an event. */
    static final ArchRule STATEMENT_STAYS_ALONE = noClasses()
            .that().resideInAPackage("com.hsp..").and().resideOutsideOfPackage("com.hsp.statement..")
            .should().dependOnClassesThat().resideInAPackage("com.hsp.statement..")
            .allowEmptyShould(true);

    /** F-009 (trap 5, AC-4.4): the reads that hold internal notes and steps of the committee are for the handler view only. */
    static final ArchRule COMPLAINT_FULL_TIMELINE_ONLY_FOR_HANDLERS = noClasses()
            .that(DescribedPredicate.describe("are not HandlerComplaintViews", (JavaClass c) -> !c.getName().equals("com.hsp.complaint.service.HandlerComplaintViews")))
            .should().accessTargetWhere(complaintMember("com.hsp.complaint.repository.ComplaintEntryRepository", Set.of("fullTimeline"))
                    .or(complaintMember("com.hsp.complaint.repository.ComplaintPhotoRepository", Set.of("allPhotos"))))
            .allowEmptyShould(true);

    /** F-009 (AC-15.5): the read for the deletion holds the photos of notes too, so no view may use it. */
    static final ArchRule COMPLAINT_PHOTOS_TO_DELETE_FOR_NO_VIEW = noClasses()
            .that(DescribedPredicate.describe("are not ComplaintPhotos", (JavaClass c) -> !c.getName().equals("com.hsp.complaint.service.ComplaintPhotos")))
            .should().accessTargetWhere(complaintMember("com.hsp.complaint.repository.ComplaintPhotoRepository", Set.of("toDelete")))
            .allowEmptyShould(true);

    /** F-009 (AC-4.4): the class that builds the answer of the raiser cannot even read what he must not see. */
    static final ArchRule COMPLAINT_RESIDENT_VIEW_KNOWS_NOTHING_INTERNAL = noClasses()
            .that().haveSimpleNameStartingWith("Resident").and().resideInAPackage("com.hsp.complaint.service..")
            .should().accessTargetWhere(complaintMember("com.hsp.complaint.entity.Complaint", Set.of("getStateVersion", "getAssigneeMemberId", "getAssignedByMemberId", "getAssignedAt", "getWorkGivenTo", "getAnswerBy",
                    "getFirstAnswerAt", "getSolveFrom", "getSolveBy", "getCommentCount", "getNoteCount", "getPhotoCount"))
                    .or(complaintMember("com.hsp.complaint.entity.ComplaintEntry", Set.of("getActorMemberId", "getOldCategory", "getNewCategory", "getAssigneeMemberId", "getSolveBy", "getTargetMet",
                            "getRemovedKind", "getRefEntryId", "getReason", "getRemovedCount")))
                    .or(complaintMember("com.hsp.complaint.entity.ComplaintPhoto", Set.of("getAudience", "getUploadedByMemberId", "getRemovedHow")))
                    .or(complaintMember("com.hsp.complaint.repository.ComplaintPhotoRepository", Set.of("allPhotos", "anyPhoto"))))
            .orShould().dependOnClassesThat().haveSimpleNameStartingWith("Handler")
            .orShould().dependOnClassesThat().haveSimpleName("ComplaintHandlers")
            .orShould().dependOnClassesThat().haveSimpleName("NotificationContacts")
            .allowEmptyShould(true);

    /** F-009 (C-1, design 5.5): the classes that may ask who raised a complaint, about which flat it is, or for whom an entry is. */
    static final Set<String> COMPLAINT_WHO_ALLOWED = Set.of("com.hsp.complaint.entity.Complaint", "com.hsp.complaint.entity.ComplaintEntry", "com.hsp.complaint.service.ComplaintVisibility",
            "com.hsp.complaint.service.ResidentComplaintViews", "com.hsp.complaint.service.HandlerComplaintViews");

    static final ArchRule COMPLAINT_WHO_ONLY_IN_THE_APPROVED_LIST = noClasses()
            .that(DescribedPredicate.describe("are not in COMPLAINT_WHO_ALLOWED", (JavaClass c) -> !COMPLAINT_WHO_ALLOWED.contains(c.getName())))
            .should().accessTargetWhere(complaintMember("com.hsp.complaint.entity.Complaint", Set.of("getRaisedByMemberId", "getFlatId"))
                    .or(complaintMember("com.hsp.complaint.entity.ComplaintEntry", Set.of("getAudience"))))
            .allowEmptyShould(true);

    /** A call or a method reference to one of these methods. */
    private static DescribedPredicate<JavaAccess<?>> complaintMember(String owner, Set<String> names) {
        return DescribedPredicate.describe("the target is one of " + names + " of " + owner, access -> access.getTargetOwner().getName().equals(owner) && names.contains(access.getTarget().getName()));
    }

    // ---- Conditions ----

    private static boolean allowedClass(JavaClass c, List<String> allowed) {
        return allowed.stream().anyMatch(a -> c.getName().equals(a) || c.getName().startsWith(a + "$"));
    }

    private static DescribedPredicate<JavaMethod> areHandlerMethods() {
        return new DescribedPredicate<>("are request handler methods") {
            @Override
            public boolean test(JavaMethod m) {
                return m.getAnnotations().stream().anyMatch(a -> isMapping(a.getRawType()));
            }
        };
    }

    private static boolean isMapping(JavaClass type) {
        return type.getName().equals("org.springframework.web.bind.annotation.RequestMapping")
                || type.isMetaAnnotatedWith("org.springframework.web.bind.annotation.RequestMapping");
    }

    private static ArchCondition<JavaMethod> haveAPermissionRule() {
        return new ArchCondition<>("have @PreAuthorize or @PublicEndpoint") {
            @Override
            public void check(JavaMethod m, ConditionEvents events) {
                boolean ok = m.isAnnotatedWith("org.springframework.security.access.prepost.PreAuthorize")
                        || m.isAnnotatedWith("com.hsp.common.security.PublicEndpoint")
                        || m.getOwner().isAnnotatedWith("org.springframework.security.access.prepost.PreAuthorize")
                        || m.getOwner().isAnnotatedWith("com.hsp.common.security.PublicEndpoint");
                if (!ok) {
                    events.add(SimpleConditionEvent.violated(m, m.getFullName() + " has no @PreAuthorize or @PublicEndpoint"));
                }
            }
        };
    }

    private static ArchCondition<JavaClass> haveOnlyPermissionRules() {
        return new ArchCondition<>("use @PreAuthorize only as hasAuthority('<a Permission>')") {
            @Override
            public void check(JavaClass c, ConditionEvents events) {
                List<JavaAnnotation<?>> found = new ArrayList<>();
                c.tryGetAnnotationOfType("org.springframework.security.access.prepost.PreAuthorize").ifPresent(found::add);
                for (JavaMethod m : c.getMethods()) {
                    m.tryGetAnnotationOfType("org.springframework.security.access.prepost.PreAuthorize").ifPresent(found::add);
                }
                for (JavaAnnotation<?> a : found) {
                    Object value = a.get("value").orElse("");
                    var matcher = HAS_AUTHORITY.matcher(String.valueOf(value));
                    if (!matcher.matches() || !isPermission(matcher.group(1))) {
                        events.add(SimpleConditionEvent.violated(c, c.getName() + " has @PreAuthorize(\"" + value
                                + "\"), which is not hasAuthority of a Permission"));
                    }
                }
            }
        };
    }

    private static boolean isPermission(String name) {
        try {
            Permission.valueOf(name);
            return true;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    private static ArchCondition<JavaClass> notUseTypesWithPrefix(List<String> prefixes, String what) {
        return new ArchCondition<>("not use " + what) {
            @Override
            public void check(JavaClass c, ConditionEvents events) {
                c.getDirectDependenciesFromSelf().forEach(d -> {
                    String target = d.getTargetClass().getName();
                    if (prefixes.stream().anyMatch(target::startsWith)) {
                        events.add(SimpleConditionEvent.violated(c, c.getName() + " uses " + target));
                    }
                });
            }
        };
    }

    private static ArchCondition<JavaClass> notUseTypes(Set<String> types, String what) {
        return new ArchCondition<>("not use " + what) {
            @Override
            public void check(JavaClass c, ConditionEvents events) {
                // SEC-24 (K14 to K16): a class that is one of these types through a Spring base class (AbstractController, HttpServletBean ...)
                types.stream().filter(t -> c.isAssignableTo(t) && !c.getName().equals(t)).findFirst().ifPresent(t ->
                        events.add(SimpleConditionEvent.violated(c, c.getName() + " is a " + t)));
                c.getDirectDependenciesFromSelf().forEach(d -> {
                    if (types.contains(d.getTargetClass().getName())) {
                        events.add(SimpleConditionEvent.violated(c, c.getName() + " uses " + d.getTargetClass().getName()));
                    }
                });
            }
        };
    }

    /** Annotations of the class, its fields, methods and constructors, each with what is inside (see {@link #expand}). */
    private static List<JavaAnnotation<?>> allAnnotations(JavaClass c) {
        List<JavaAnnotation<?>> out = new ArrayList<>(expandAll(c.getAnnotations()));
        for (JavaMember member : c.getMembers()) {
            out.addAll(expandAll(member.getAnnotations()));
        }
        return out;
    }

    private static List<JavaAnnotation<?>> expandAll(Iterable<? extends JavaAnnotation<?>> annotations) {
        List<JavaAnnotation<?>> out = new ArrayList<>();
        Set<String> visited = new HashSet<>();
        for (JavaAnnotation<?> a : annotations) {
            expand(a, out, visited);
        }
        return out;
    }

    /**
     * SEC-22: an annotation and everything it carries: the annotations nested in its values (also in arrays, so a container
     * such as {@code @NamedNativeQueries} shows its content) and the annotations on its own type (a composed annotation).
     */
    private static void expand(JavaAnnotation<?> a, List<JavaAnnotation<?>> out, Set<String> visitedTypes) {
        out.add(a);
        JavaClass type = a.getRawType();
        if (!type.getName().startsWith("java.lang.annotation.") && visitedTypes.add(type.getName())) {
            for (JavaAnnotation<?> meta : type.getAnnotations()) {
                expand(meta, out, visitedTypes);
            }
        }
        for (Object value : a.getProperties().values()) {
            expandValue(value, out, visitedTypes);
        }
    }

    private static void expandValue(Object value, List<JavaAnnotation<?>> out, Set<String> visitedTypes) {
        if (value instanceof JavaAnnotation<?> nested) {
            expand(nested, out, visitedTypes);
        } else if (value instanceof Object[] array) {
            for (Object element : array) {
                expandValue(element, out, visitedTypes);
            }
        }
    }

    private static ArchCondition<JavaClass> notUseDirectSqlOutsideTheList() {
        return new ArchCondition<>("not use direct SQL outside the approved list") {
            @Override
            public void check(JavaClass c, ConditionEvents events) {
                if (allowedClass(c, DIRECT_SQL_ALLOWED)) {
                    return;
                }
                c.getDirectDependenciesFromSelf().forEach(d -> {
                    String target = d.getTargetClass().getName();
                    if (SQL_TYPE_PREFIXES.stream().anyMatch(target::startsWith)) {
                        events.add(SimpleConditionEvent.violated(c, c.getName() + " uses " + target));
                    }
                });
                // calls and method references: both are code unit accesses
                for (JavaAccess<?> access : c.getAccessesFromSelf()) {
                    if (access instanceof JavaCodeUnitAccess<?> call && SQL_METHODS.contains(call.getTarget().getName())) {
                        events.add(SimpleConditionEvent.violated(c, c.getName() + " calls " + call.getTarget().getFullName()));
                    }
                }
                for (JavaAnnotation<?> a : allAnnotations(c)) {
                    if (SQL_ANNOTATIONS.contains(a.getRawType().getName())) {
                        events.add(SimpleConditionEvent.violated(c, c.getName() + " has SQL in @" + a.getRawType().getSimpleName()));
                    }
                }
                // SEC-24 (K03): @Generated(sql = "...") puts an SQL expression into the insert statement
                for (JavaAnnotation<?> a : allAnnotations(c)) {
                    if (a.getRawType().getName().equals("org.hibernate.annotations.Generated")
                            && a.get("sql").filter(v -> v instanceof String s && !s.isBlank()).isPresent()) {
                        events.add(SimpleConditionEvent.violated(c, c.getName() + " has SQL in @Generated"));
                    }
                }
                for (JavaMember m : c.getMembers()) {
                    // also a composed annotation that carries @Query(nativeQuery = true) (Spring Data reads it as a merged annotation)
                    boolean nativeQuery = expandAll(m.getAnnotations()).stream()
                            .anyMatch(a -> a.getRawType().getName().equals(QUERY) && Boolean.TRUE.equals(a.get("nativeQuery").orElse(false)));
                    if (nativeQuery) {
                        events.add(SimpleConditionEvent.violated(m, m.getFullName() + " has a native query"));
                    }
                }
                // SEC-24 (K01): the flag may be set through @AliasFor where the composed annotation is used; read it as Spring Data does
                for (Map.Entry<Method, Query> e : mergedQueries(c).entrySet()) {
                    if (e.getValue().nativeQuery()) {
                        events.add(SimpleConditionEvent.violated(c, c.getName() + "." + e.getKey().getName() + "() has a native query"));
                    }
                }
            }
        };
    }

    private static ArchCondition<JavaClass> notUseEntityManagerOutsideTheList() {
        return new ArchCondition<>("not use the entity manager or the Hibernate session outside the approved list") {
            @Override
            public void check(JavaClass c, ConditionEvents events) {
                if (allowedClass(c, ENTITY_MANAGER_ALLOWED)) {
                    return;
                }
                c.getDirectDependenciesFromSelf().forEach(d -> {
                    if (ENTITY_MANAGER_TYPES.contains(d.getTargetClass().getName())) {
                        events.add(SimpleConditionEvent.violated(c, c.getName() + " uses " + d.getTargetClass().getName()));
                    }
                });
            }
        };
    }

    private static ArchCondition<JavaClass> notBindTheSocietyOutsideTenancy() {
        return new ArchCondition<>("not bind the society or load the binding key outside com.hsp.common.tenancy") {
            @Override
            public void check(JavaClass c, ConditionEvents events) {
                if (c.getName().equals(TENANCY_PACKAGE) || c.getName().startsWith(TENANCY_PACKAGE + ".")) {
                    return;
                }
                for (JavaAccess<?> access : c.getAccessesFromSelf()) {
                    if (access.getTargetOwner().getName().equals(BINDER) && BINDER_CALLS.contains(access.getTarget().getName())) {
                        events.add(SimpleConditionEvent.violated(c, c.getName() + " uses DatabaseSocietyBinder." + access.getTarget().getName()));
                    }
                }
            }
        };
    }

    private static ArchCondition<JavaClass> notCallANarrowPathFromAnotherClass() {
        return new ArchCondition<>("call a narrow cross-society path only from its listed class") {
            @Override
            public void check(JavaClass c, ConditionEvents events) {
                for (JavaAccess<?> access : c.getAccessesFromSelf()) {
                    String path = access.getTargetOwner().getName() + "." + access.getTarget().getName();
                    Set<String> callers = NARROW_PATH_CALLERS.get(path);
                    if (callers == null || c.getName().equals(access.getTargetOwner().getName())) {
                        continue;
                    }
                    String top = c.getName().contains("$") ? c.getName().substring(0, c.getName().indexOf('$')) : c.getName();
                    if (!callers.contains(top)) {
                        events.add(SimpleConditionEvent.violated(c, c.getName() + " calls " + path + ", which only " + callers + " may call"));
                    }
                }
            }
        };
    }

    private static ArchCondition<JavaClass> beReadOnlyTransactional() {
        return new ArchCondition<>("be annotated with @Transactional(readOnly = true)") {
            @Override
            public void check(JavaClass c, ConditionEvents events) {
                boolean ok = c.tryGetAnnotationOfType(READ_ONLY_TX)
                        .map(a -> Boolean.TRUE.equals(a.get("readOnly").orElse(Boolean.FALSE))).orElse(false);
                if (!ok) {
                    events.add(SimpleConditionEvent.violated(c, c.getName() + " has no @Transactional(readOnly = true)"));
                }
            }
        };
    }

    private static ArchCondition<JavaClass> notChangeTheSocietyOutsideTheList() {
        return new ArchCondition<>("not change the society outside the approved list") {
            @Override
            public void check(JavaClass c, ConditionEvents events) {
                if (c.getName().equals(TENANCY_PACKAGE) || c.getName().startsWith(TENANCY_PACKAGE + ".")) {
                    return;
                }
                Set<String> allowedCalls = SOCIETY_CONTEXT_ALLOWED.entrySet().stream()
                        .filter(e -> c.getName().equals(e.getKey()) || c.getName().startsWith(e.getKey() + "$"))
                        .flatMap(e -> e.getValue().stream()).collect(java.util.stream.Collectors.toSet());
                for (JavaAccess<?> access : c.getAccessesFromSelf()) {
                    String member = access.getTarget().getName();
                    if (access.getTargetOwner().getName().equals(SOCIETY_CONTEXT) && SOCIETY_CONTEXT_MEMBERS.contains(member)
                            && !allowedCalls.contains(member)) {
                        events.add(SimpleConditionEvent.violated(c, c.getName() + " uses SocietyContext." + member));
                    }
                }
            }
        };
    }

    private static ArchCondition<JavaClass> haveOnlyTheSoftDeleteRestriction() {
        return new ArchCondition<>("use @SQLRestriction only as \"deleted_at IS NULL\"") {
            @Override
            public void check(JavaClass c, ConditionEvents events) {
                for (JavaAnnotation<?> a : allAnnotations(c)) {
                    if (a.getRawType().getName().equals(SQLRestriction.class.getName())
                            && !"deleted_at IS NULL".equals(a.get("value").orElse(null))) {
                        events.add(SimpleConditionEvent.violated(c, c.getName() + " has @SQLRestriction(\"" + a.get("value").orElse("") + "\")"));
                    }
                }
            }
        };
    }

    private static DescribedPredicate<JavaClass> areEntitiesOrAuditedEntities() {
        return new DescribedPredicate<>("are entities or audited entities") {
            @Override
            public boolean test(JavaClass c) {
                boolean base = c.getName().equals("com.hsp.common.entity.AuditedEntity") || c.getName().equals("com.hsp.common.entity.BaseEntity");
                return !base && (c.isAnnotatedWith("jakarta.persistence.Entity") || c.isAssignableTo("com.hsp.common.entity.AuditedEntity"));
            }
        };
    }

    private static ArchCondition<JavaClass> extendBaseEntityOrBePlatformLevel() {
        return new ArchCondition<>("extend BaseEntity or be a platform-level entity") {
            @Override
            public void check(JavaClass c, ConditionEvents events) {
                if (!c.isAssignableTo("com.hsp.common.entity.BaseEntity") && !PLATFORM_ENTITIES.contains(c.getName())) {
                    events.add(SimpleConditionEvent.violated(c, c.getName() + " is an entity that does not extend BaseEntity"));
                }
            }
        };
    }

    private static ArchCondition<JavaClass> notBeAnotherRepositoryOfAPlatformEntity() {
        return new ArchCondition<>("be the one repository of a platform-level entity, and no other") {
            @Override
            public void check(JavaClass c, ConditionEvents events) {
                // SEC-24 (K13): @RepositoryDefinition makes a repository without extending Repository
                RepositoryDefinition definition = c.isAnnotatedWith(REPOSITORY_DEFINITION)
                        ? c.reflect().getAnnotation(RepositoryDefinition.class) : null;
                if (!c.isAssignableTo("org.springframework.data.repository.Repository") && definition == null) {
                    return;
                }
                // SEC-22: the domain type as Spring Data finds it, whatever the order or the depth of the type arguments
                Class<?> domain = definition != null ? definition.domainClass()
                        : ResolvableType.forClass(c.reflect()).as(Repository.class).getGeneric(0).resolve();
                if (domain == null) {
                    return;
                }
                String entity = domain.getName();
                String own = PLATFORM_REPOSITORIES.get(entity);
                if (own != null && !own.equals(c.getName())) {
                    events.add(SimpleConditionEvent.violated(c, c.getName() + " is a repository of " + entity + ", only " + own + " may be"));
                }
            }
        };
    }

    /** A query text found on an annotation, and where. */
    private record QueryText(Object owner, String ownerName, String annotation, String text) {}

    /** All query texts of the class and its members: @Query, @NamedQuery (both kinds), nested, in containers and composed. */
    private static List<QueryText> queryTexts(JavaClass c) {
        List<QueryText> out = new ArrayList<>();
        collectQueryTexts(c, c.getName(), c.getAnnotations(), out);
        for (JavaMember m : c.getMembers()) {
            collectQueryTexts(m, m.getFullName(), m.getAnnotations(), out);
        }
        // SEC-24 (K01, K02): a @Query given through @AliasFor of a composed annotation; Spring Data reads the merged annotation
        for (Map.Entry<Method, Query> e : mergedQueries(c).entrySet()) {
            if (!e.getKey().isAnnotationPresent(Query.class)) {
                String owner = c.getName() + "." + e.getKey().getName() + "()";
                for (String text : List.of(e.getValue().value(), e.getValue().countQuery())) {
                    if (!text.isBlank()) {
                        out.add(new QueryText(c, owner, "Query", text));
                    }
                }
            }
        }
        return out;
    }

    /** The {@code @Query} of each method as Spring Data reads it: merged, with {@code @AliasFor} and composed annotations. */
    private static Map<Method, Query> mergedQueries(JavaClass c) {
        Map<Method, Query> out = new java.util.LinkedHashMap<>();
        for (Method m : c.reflect().getDeclaredMethods()) {
            Query q = AnnotatedElementUtils.findMergedAnnotation(m, Query.class);
            if (q != null) {
                out.put(m, q);
            }
        }
        return out;
    }

    private static void collectQueryTexts(Object owner, String ownerName, Iterable<? extends JavaAnnotation<?>> annotations, List<QueryText> out) {
        for (JavaAnnotation<?> a : expandAll(annotations)) {
            for (String property : QUERY_TEXT_ANNOTATIONS.getOrDefault(a.getRawType().getName(), List.of())) {
                a.get(property).filter(v -> v instanceof String).map(String.class::cast).filter(t -> !t.isBlank())
                        .ifPresent(t -> out.add(new QueryText(owner, ownerName, a.getRawType().getSimpleName(), t)));
            }
        }
    }

    /**
     * SEC-24: the text as the checks read it, in one pass from left to right like the query parser: string literals
     * ('...' and "...") become {@code ''} (what is inside quotes is data, also a '#{' or a quote of the other kind); a
     * {@code /* ... *}{@code /} comment becomes a space; back-ticks are dropped; SpEL is cut only after {@code :#{} or
     * {@code ?#{}, and {@code #{#entityName}} becomes a name. Any other {@code #{} stays in the text, where the rule refuses it.
     * A double-quoted word in front of a bracket is kept as a name, so {@code "set_config"(} is seen.
     */
    static String normalise(String text) {
        StringBuilder out = new StringBuilder();
        int i = 0;
        int n = text.length();
        while (i < n) {
            char ch = text.charAt(i);
            if (ch == '\'' || ch == '"') {
                int end = i + 1;
                while (end < n) {
                    if (text.charAt(end) == ch) {
                        if (ch == '\'' && end + 1 < n && text.charAt(end + 1) == '\'') {
                            end += 2;
                            continue;
                        }
                        break;
                    }
                    end++;
                }
                int after = Math.min(end + 1, n);
                int next = after;
                while (next < n && Character.isWhitespace(text.charAt(next))) {
                    next++;
                }
                if (ch == '"' && end < n && next < n && text.charAt(next) == '(') {
                    out.append(text, i + 1, end);
                } else {
                    out.append("''");
                }
                i = after;
            } else if (ch == '/' && i + 1 < n && text.charAt(i + 1) == '*' && text.indexOf("*/", i + 2) >= 0) {
                out.append(' ');
                i = text.indexOf("*/", i + 2) + 2;
            } else if (ch == '`') {
                i++;
            } else if ((ch == ':' || ch == '?') && text.startsWith("#{", i + 1)) {
                int depth = 0;
                int end = i + 2;
                for (; end < n; end++) {
                    if (text.charAt(end) == '{') {
                        depth++;
                    } else if (text.charAt(end) == '}' && --depth == 0) {
                        break;
                    }
                }
                out.append(" :spel ");
                i = Math.min(end + 1, n);
            } else {
                Matcher entity = ENTITY_NAME_SPEL.matcher(text).region(i, n);
                if (ch == '#' && entity.lookingAt()) {
                    out.append("EntityName");
                    i = entity.end();
                } else {
                    out.append(ch);
                    i++;
                }
            }
        }
        return out.toString();
    }

    private static ArchCondition<JavaClass> notQueryAPlatformEntityOutsideItsRepository() {
        return new ArchCondition<>("not start a query from Person or Society outside their repository") {
            @Override
            public void check(JavaClass c, ConditionEvents events) {
                if (PLATFORM_REPOSITORIES.containsValue(c.getName())) {
                    return;
                }
                for (QueryText q : queryTexts(c)) {
                    Matcher matcher = QUERY_FROM_PLATFORM_ENTITY.matcher(normalise(q.text()));
                    if (matcher.find()) {
                        String entity = matcher.group(1) != null ? matcher.group(1) : matcher.group(2);
                        events.add(SimpleConditionEvent.violated(q.owner(), q.ownerName() + " has a @" + q.annotation() + " from "
                                + Character.toUpperCase(entity.charAt(0)) + entity.substring(1).toLowerCase()));
                    }
                }
            }
        };
    }

    private static ArchCondition<JavaClass> writeOnlyPlainQueries() {
        return new ArchCondition<>("write query texts that call no function, name no supertype of an entity and use no query rewriter") {
            @Override
            public void check(JavaClass c, ConditionEvents events) {
                if (c.isAssignableTo(QUERY_REWRITER) && !c.getName().equals(QUERY_REWRITER) && !c.getName().equals(IDENTITY_REWRITER)) {
                    events.add(SimpleConditionEvent.violated(c, c.getName() + " is a query rewriter"));
                }
                // SEC-24 (K10): a statement inspector rewrites every SQL statement after the build has looked at it
                if (c.isAssignableTo(STATEMENT_INSPECTOR)
                        || c.getDirectDependenciesFromSelf().stream().anyMatch(d -> d.getTargetClass().getName().equals(STATEMENT_INSPECTOR))) {
                    events.add(SimpleConditionEvent.violated(c, c.getName() + " uses a Hibernate StatementInspector"));
                }
                // SEC-24 (K11): a database function or an SQL fragment through the Criteria API
                for (JavaAccess<?> access : c.getAccessesFromSelf()) {
                    if (access instanceof JavaCodeUnitAccess<?> call && CRITERIA_SQL_CALLS.contains(call.getTarget().getName())
                            && call.getTargetOwner().isAssignableTo(CRITERIA_BUILDER)) {
                        events.add(SimpleConditionEvent.violated(c, c.getName() + " calls CriteriaBuilder." + call.getTarget().getName()
                                + "(...), a database function in a query"));
                    }
                }
                // SEC-24 (K17): a Criteria query or Specification that reaches a platform-level entity (people or societies of all societies)
                if (!PLATFORM_REPOSITORIES.containsValue(c.getName())
                        && c.getDirectDependenciesFromSelf().stream().anyMatch(d -> d.getTargetClass().getName().startsWith("jakarta.persistence.criteria.")
                                || d.getTargetClass().getName().equals("org.springframework.data.jpa.domain.Specification"))) {
                    c.getDirectDependenciesFromSelf().stream().map(d -> d.getTargetClass().getName()).filter(PLATFORM_ENTITIES::contains)
                            .distinct().forEach(entity -> events.add(SimpleConditionEvent.violated(c,
                                    c.getName() + " builds a Criteria query or Specification and uses " + entity)));
                }
                for (QueryText q : queryTexts(c)) {
                    String text = normalise(q.text());
                    if (text.contains("#{")) {
                        events.add(SimpleConditionEvent.violated(q.owner(), q.ownerName() + " has a @" + q.annotation()
                                + " with SpEL that is not :#{...}, ?#{...} or #{#entityName}"));
                    }
                    Matcher call = NAME_BEFORE_BRACKET.matcher(text.replaceAll("(?i)\\bnew\\s+[\\w.$]+\\s*\\(", " new ("));
                    while (call.find()) {
                        if (!QUERY_WORDS_BEFORE_BRACKET.contains(call.group(1).toLowerCase())) {
                            events.add(SimpleConditionEvent.violated(q.owner(), q.ownerName() + " has a @" + q.annotation()
                                    + " that calls " + call.group(1) + "(...)"));
                        }
                    }
                    Set<String> supertypes = entitySupertypes();
                    Matcher name = NAME_AFTER_ENTITY_KEYWORD.matcher(text);
                    while (name.find()) {
                        String id = name.group(1);
                        String last = id.substring(id.lastIndexOf('.') + 1);
                        if (supertypes.contains(id) || supertypes.contains(last) || id.startsWith("java.") || id.startsWith("jakarta.")
                                || id.startsWith("javax.") || id.startsWith("org.")) {
                            events.add(SimpleConditionEvent.violated(q.owner(), q.ownerName() + " has a @" + q.annotation()
                                    + " over " + id + ", which is not one entity"));
                        }
                    }
                }
                // a rewriter changes the text after the build has looked at it
                for (JavaAnnotation<?> a : allAnnotations(c)) {
                    if (a.getRawType().getName().equals(QUERY)) {
                        a.get("queryRewriter").filter(v -> v instanceof JavaClass).map(JavaClass.class::cast)
                                .filter(r -> !r.getName().equals(IDENTITY_REWRITER))
                                .ifPresent(r -> events.add(SimpleConditionEvent.violated(c, c.getName() + " has @Query with queryRewriter " + r.getName())));
                    }
                }
            }
        };
    }

    private static Set<String> entitySupertypesCache;

    /**
     * Names (simple and full) of what an entity extends or implements and is not an entity itself: a query over one of them
     * reads every entity below it (implicit polymorphism). Computed from the production classes.
     */
    private static synchronized Set<String> entitySupertypes() {
        if (entitySupertypesCache == null) {
            Set<String> names = new HashSet<>(Set.of("Object", "java.lang.Object", "Serializable", "java.io.Serializable"));
            new ClassFileImporter().withImportOption(new ImportOption.DoNotIncludeTests()).importPackages("com.hsp").stream()
                    .filter(c -> c.isAnnotatedWith("jakarta.persistence.Entity"))
                    .forEach(entity -> {
                        List<JavaClass> supers = new ArrayList<>(entity.getAllRawSuperclasses());
                        supers.addAll(entity.getAllRawInterfaces());
                        for (JavaClass s : supers) {
                            if (!s.isAnnotatedWith("jakarta.persistence.Entity")) {
                                names.add(s.getName());
                                names.add(s.getSimpleName());
                            }
                        }
                    });
            entitySupertypesCache = names;
        }
        return entitySupertypesCache;
    }

    /** Classes of the lists must exist: a stale entry would silently allow a new class of the same name. */
    static List<String> allListedClasses() {
        List<String> all = new ArrayList<>(DIRECT_SQL_ALLOWED);
        all.addAll(ENTITY_MANAGER_ALLOWED);
        all.addAll(SOCIETY_CONTEXT_ALLOWED.keySet());
        all.addAll(PLATFORM_ENTITIES);
        all.addAll(PLATFORM_REPOSITORIES.values());
        all.addAll(NOTICE_STATE_ALLOWED);
        all.addAll(COMPLAINT_WHO_ALLOWED);
        all.add(UPLOAD_READER);
        return all;
    }
}
