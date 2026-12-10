package com.hsp;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.methods;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.core.domain.JavaAccess;
import com.tngtech.archunit.core.domain.JavaCall;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaMethod;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.lang.ConditionEvents;
import com.tngtech.archunit.lang.SimpleConditionEvent;
import java.util.List;
import java.util.Set;
import org.hibernate.annotations.SQLRestriction;

/**
 * The build rules of F-002 (ADR-007, AC-3.6, AC-3.7, AC-6.8) as plain objects. {@link GuardRailRulesTest} runs them
 * on the production classes; {@link GuardRailBadExamplesTest} runs each one on a small bad example in
 * {@code com.hsp.badexamples} and expects it to fail, so a rule cannot go quiet without anyone noticing.
 */
final class GuardRails {

    private GuardRails() {}

    /**
     * The only production classes (and packages, ending with a dot) that may use direct SQL or the platform society.
     * A new entry needs a line in the design of its feature (ADR-007). Adding one here is a review item.
     */
    static final List<String> DIRECT_SQL_ALLOWED = List.of(
            "com.hsp.people.store.AccessDirectory",
            "com.hsp.auth.store.LoginCodeStore",
            "com.hsp.auth.store.SessionStore",
            "com.hsp.common.audit.AuditLog",
            "com.hsp.common.db.AdvisoryLock",
            "com.hsp.society.store.SocietyStore",
            // the society itself: the tenant resolver and the context may name PLATFORM
            "com.hsp.common.tenancy.");

    private static final Set<String> SQL_TYPES = Set.of(
            "org.springframework.jdbc.core.JdbcTemplate",
            "org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate",
            "org.springframework.jdbc.core.simple.JdbcClient",
            "java.sql.Statement", "java.sql.PreparedStatement", "java.sql.CallableStatement",
            "java.sql.Connection", "javax.sql.DataSource");
    private static final Set<String> SQL_METHODS = Set.of("createNativeQuery", "createNativeMutationQuery",
            "doWork", "doReturningWork", "createStoredProcedureQuery", "createNamedStoredProcedureQuery",
            "runAsPlatform");
    private static final Set<String> SQL_ANNOTATIONS = Set.of(
            "org.springframework.data.jpa.repository.NativeQuery", "jakarta.persistence.NamedNativeQuery",
            "org.hibernate.annotations.NamedNativeQuery", "jakarta.persistence.NamedNativeQueries");

    /** AC-3.6: every handler method has a permission rule or is explicitly public. */
    static final ArchRule EVERY_HANDLER_HAS_A_PERMISSION_RULE = methods()
            .that(areHandlerMethods())
            .should(haveAPermissionRule())
            .allowEmptyShould(true);

    /** AC-3.7, ADR-007: direct SQL only in the approved list. */
    static final ArchRule DIRECT_SQL_ONLY_IN_THE_APPROVED_LIST = classes()
            .should(notUseDirectSqlOutsideTheList())
            .allowEmptyShould(true);

    /** AC-6.8, SEC-11: every entity with soft delete carries the filter, also the platform-level ones. */
    static final ArchRule EVERY_AUDITED_ENTITY_CARRIES_THE_SOFT_DELETE_FILTER = classes()
            .that().areAssignableTo("com.hsp.common.entity.AuditedEntity")
            .and().doNotHaveFullyQualifiedName("com.hsp.common.entity.AuditedEntity")
            .and().doNotHaveFullyQualifiedName("com.hsp.common.entity.BaseEntity")
            .should().beAnnotatedWith(SQLRestriction.class)
            .allowEmptyShould(true);

    /** ADR-007: the person repository is used only by the people services. */
    static final ArchRule PERSON_REPOSITORY_ONLY_IN_PEOPLE_SERVICE = noClasses()
            .that().resideOutsideOfPackage("com.hsp.people.service..")
            .and().doNotHaveFullyQualifiedName("com.hsp.people.repository.PersonRepository")
            .should().dependOnClassesThat().haveFullyQualifiedName("com.hsp.people.repository.PersonRepository")
            .allowEmptyShould(true);

    private static com.tngtech.archunit.base.DescribedPredicate<JavaMethod> areHandlerMethods() {
        return new com.tngtech.archunit.base.DescribedPredicate<>("are request handler methods") {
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
                boolean ok = has(m, "org.springframework.security.access.prepost.PreAuthorize")
                        || has(m, "com.hsp.common.security.PublicEndpoint")
                        || m.getOwner().isAnnotatedWith("org.springframework.security.access.prepost.PreAuthorize")
                        || m.getOwner().isAnnotatedWith("com.hsp.common.security.PublicEndpoint");
                if (!ok) {
                    events.add(SimpleConditionEvent.violated(m, m.getFullName() + " has no @PreAuthorize or @PublicEndpoint"));
                }
            }

            private boolean has(JavaMethod m, String annotation) {
                return m.isAnnotatedWith(annotation);
            }
        };
    }

    private static ArchCondition<JavaClass> notUseDirectSqlOutsideTheList() {
        return new ArchCondition<>("not use direct SQL outside the approved list") {
            @Override
            public void check(JavaClass c, ConditionEvents events) {
                if (DIRECT_SQL_ALLOWED.stream().anyMatch(a -> a.endsWith(".") ? c.getName().startsWith(a)
                        : c.getName().equals(a) || c.getName().startsWith(a + "$"))) {
                    return;
                }
                c.getDirectDependenciesFromSelf().forEach(d -> {
                    if (SQL_TYPES.contains(d.getTargetClass().getName())) {
                        events.add(SimpleConditionEvent.violated(c, c.getName() + " uses " + d.getTargetClass().getName()));
                    }
                });
                for (JavaAccess<?> access : c.getAccessesFromSelf()) {
                    if (access instanceof JavaCall<?> call && SQL_METHODS.contains(call.getTarget().getName())) {
                        events.add(SimpleConditionEvent.violated(c, c.getName() + " calls " + call.getTarget().getFullName()));
                    }
                    if (access.getTarget().getName().equals("PLATFORM")
                            && access.getTargetOwner().getName().equals("com.hsp.common.tenancy.SocietyContext")) {
                        events.add(SimpleConditionEvent.violated(c, c.getName() + " uses SocietyContext.PLATFORM"));
                    }
                }
                for (JavaMethod m : c.getMethods()) {
                    boolean nativeQuery = SQL_ANNOTATIONS.stream().anyMatch(m::isAnnotatedWith)
                            || m.tryGetAnnotationOfType(org.springframework.data.jpa.repository.Query.class)
                                    .map(org.springframework.data.jpa.repository.Query::nativeQuery).orElse(false);
                    if (nativeQuery) {
                        events.add(SimpleConditionEvent.violated(m, m.getFullName() + " has a native query"));
                    }
                }
                if (SQL_ANNOTATIONS.stream().anyMatch(c::isAnnotatedWith)) {
                    events.add(SimpleConditionEvent.violated(c, c.getName() + " has a native named query"));
                }
            }
        };
    }
}
