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
import com.tngtech.archunit.core.domain.JavaParameterizedType;
import com.tngtech.archunit.core.domain.JavaType;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.lang.ConditionEvents;
import com.tngtech.archunit.lang.SimpleConditionEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import org.hibernate.annotations.SQLRestriction;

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
            "com.hsp.common.audit.AuditLog",
            "com.hsp.common.db.AdvisoryLock",
            "com.hsp.society.store.SocietyStore");

    /** The entity manager and the Hibernate session: only the two classes that build the repositories. */
    static final List<String> ENTITY_MANAGER_ALLOWED = List.of(
            "com.hsp.common.entity.HspRepositoryImpl",
            "com.hsp.common.entity.HspRepositoryFactoryBean");

    /** Changing the society: the whole tenancy package, and these classes with only these calls. */
    static final String TENANCY_PACKAGE = "com.hsp.common.tenancy";

    static final Map<String, Set<String>> SOCIETY_CONTEXT_ALLOWED = Map.of(
            "com.hsp.common.security.SocietyContextFilter", Set.of("set", "clear"),
            "com.hsp.setup.FirstSetupService", Set.of("runAs"));

    /** Platform-level entities: not tied to one society (ADR-005, ADR-007 point 4). Every other entity extends BaseEntity. */
    static final List<String> PLATFORM_ENTITIES = List.of("com.hsp.society.entity.Society", "com.hsp.people.entity.Person");

    /** One repository each for the platform-level entities. */
    static final Map<String, String> PLATFORM_REPOSITORIES = Map.of(
            "com.hsp.society.entity.Society", "com.hsp.society.repository.SocietyRepository",
            "com.hsp.people.entity.Person", "com.hsp.people.repository.PersonRepository");

    private static final String PERSON = "com.hsp.people.entity.Person";
    private static final String PERSON_REPOSITORY = "com.hsp.people.repository.PersonRepository";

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
            "org.hibernate.annotations.ColumnTransformer", "org.hibernate.annotations.SQLJoinTableRestriction");
    private static final Set<String> ENTITY_MANAGER_TYPES = Set.of(
            "jakarta.persistence.EntityManager", "jakarta.persistence.EntityManagerFactory", "org.hibernate.Session",
            "org.hibernate.StatelessSession", "org.hibernate.SessionFactory", "org.hibernate.SharedSessionContract",
            "org.hibernate.engine.spi.SharedSessionContractImplementor");
    private static final Set<String> SOCIETY_CONTEXT_MEMBERS = Set.of("set", "clear", "runAs", "runAsPlatform", "PLATFORM");
    private static final List<String> FUNCTIONAL_ENDPOINT_PREFIXES = List.of(
            "org.springframework.web.servlet.function.", "org.springframework.web.reactive.function.server.");
    private static final String SOCIETY_CONTEXT = "com.hsp.common.tenancy.SocietyContext";
    private static final Pattern QUERY_FROM_PLATFORM_ENTITY = Pattern.compile(
            "(?:(?i:\\bfrom|\\bjoin|\\bupdate)|,)\\s+(?:com\\.hsp\\.[\\w.]+\\.)?(Person|Society)\\b");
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

    /** SEC-15, case 19: a {@code @Query} that starts from Person or Society reads people or societies of all societies. */
    static final ArchRule NO_QUERY_FROM_A_PLATFORM_ENTITY_OUTSIDE_ITS_REPOSITORY = classes()
            .should(notQueryAPlatformEntityOutsideItsRepository())
            .allowEmptyShould(true);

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

    /** Annotations of the class, its fields, methods and constructors. */
    private static List<JavaAnnotation<?>> allAnnotations(JavaClass c) {
        List<JavaAnnotation<?>> out = new ArrayList<>(c.getAnnotations());
        for (JavaMember member : c.getMembers()) {
            out.addAll(member.getAnnotations());
        }
        return out;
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
                for (JavaMethod m : c.getMethods()) {
                    boolean nativeQuery = m.tryGetAnnotationOfType(org.springframework.data.jpa.repository.Query.class)
                            .map(org.springframework.data.jpa.repository.Query::nativeQuery).orElse(false);
                    if (nativeQuery) {
                        events.add(SimpleConditionEvent.violated(m, m.getFullName() + " has a native query"));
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
                if (!c.isAssignableTo("org.springframework.data.repository.Repository")) {
                    return;
                }
                for (JavaType type : c.getInterfaces()) {
                    if (type instanceof JavaParameterizedType parameterized && !parameterized.getActualTypeArguments().isEmpty()) {
                        String entity = parameterized.getActualTypeArguments().get(0).toErasure().getName();
                        String own = PLATFORM_REPOSITORIES.get(entity);
                        if (own != null && !own.equals(c.getName())) {
                            events.add(SimpleConditionEvent.violated(c, c.getName() + " is a repository of " + entity + ", only " + own + " may be"));
                        }
                    }
                }
            }
        };
    }

    private static ArchCondition<JavaClass> notQueryAPlatformEntityOutsideItsRepository() {
        return new ArchCondition<>("not start a @Query from Person or Society outside their repository") {
            @Override
            public void check(JavaClass c, ConditionEvents events) {
                if (PLATFORM_REPOSITORIES.containsValue(c.getName())) {
                    return;
                }
                for (JavaMethod m : c.getMethods()) {
                    m.tryGetAnnotationOfType(org.springframework.data.jpa.repository.Query.class).ifPresent(q -> {
                        var matcher = QUERY_FROM_PLATFORM_ENTITY.matcher(q.value());
                        if (matcher.find()) {
                            events.add(SimpleConditionEvent.violated(m, m.getFullName() + " has a @Query from " + matcher.group(1)));
                        }
                    });
                }
            }
        };
    }

    /** Classes of the lists must exist: a stale entry would silently allow a new class of the same name. */
    static List<String> allListedClasses() {
        List<String> all = new ArrayList<>(DIRECT_SQL_ALLOWED);
        all.addAll(ENTITY_MANAGER_ALLOWED);
        all.addAll(SOCIETY_CONTEXT_ALLOWED.keySet());
        all.addAll(PLATFORM_ENTITIES);
        all.addAll(PLATFORM_REPOSITORIES.values());
        return all;
    }
}
