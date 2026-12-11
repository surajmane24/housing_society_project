package com.hsp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.lang.ArchRule;
import org.junit.jupiter.api.Test;

/**
 * Each build rule must fail on a small bad example (design section 7, 14.5). Without this a rule that silently matches
 * nothing would look like a rule that passes. The 19 cases are the 18 of security report 3.4 and case 19 of the
 * architect (a {@code @Query} that starts from Person next to Member).
 */
class GuardRailBadExamplesTest {

    private static final JavaClasses BAD = new ClassFileImporter().importPackages("com.hsp.badexamples", "com.hsp.people.badexamples");

    private static void fails(ArchRule rule, String mention) {
        assertThatThrownBy(() -> rule.check(BAD)).isInstanceOf(AssertionError.class).hasMessageContaining(mention);
    }

    @Test
    void aHandlerWithoutAPermissionRuleIsRefused() {
        fails(GuardRails.EVERY_HANDLER_HAS_A_PERMISSION_RULE, "BadController.open");
    }

    @Test
    void directSqlOutsideTheListIsRefused() {
        fails(GuardRails.DIRECT_SQL_ONLY_IN_THE_APPROVED_LIST, "BadDirectSql uses org.springframework.jdbc.core.JdbcTemplate");
        fails(GuardRails.DIRECT_SQL_ONLY_IN_THE_APPROVED_LIST, "createNativeQuery");
        fails(GuardRails.DIRECT_SQL_ONLY_IN_THE_APPROVED_LIST, "BadNativeRepository.byNative() has a native query");
        fails(GuardRails.SOCIETY_CONTEXT_CHANGED_ONLY_IN_THE_APPROVED_LIST, "BadDirectSql uses SocietyContext.PLATFORM");
    }

    @Test
    void anAuditedEntityWithoutTheSoftDeleteFilterIsRefused() {
        fails(GuardRails.EVERY_AUDITED_ENTITY_CARRIES_THE_SOFT_DELETE_FILTER, "BadPlatformEntity");
    }

    @Test
    void thePersonRepositoryOutsideThePeopleServiceIsRefused() {
        fails(GuardRails.PERSON_REPOSITORY_ONLY_IN_PEOPLE_SERVICE, "BadPersonRepositoryUser");
    }

    // ---- Direct SQL (cases 1 to 7) ----

    @Test
    void case01_jdbcOperationsIsRefused() {
        fails(GuardRails.DIRECT_SQL_ONLY_IN_THE_APPROVED_LIST, "BadJdbcOperations uses org.springframework.jdbc.core.JdbcOperations");
    }

    @Test
    void case02_namedParameterJdbcOperationsIsRefused() {
        fails(GuardRails.DIRECT_SQL_ONLY_IN_THE_APPROVED_LIST, "BadNamedJdbcOperations uses org.springframework.jdbc.core.namedparam.NamedParameterJdbcOperations");
    }

    @Test
    void case03_simpleJdbcInsertIsRefused() {
        fails(GuardRails.DIRECT_SQL_ONLY_IN_THE_APPROVED_LIST, "BadSimpleJdbcInsert uses org.springframework.jdbc.core.simple.SimpleJdbcInsert");
    }

    @Test
    void case04_jdbcDaoSupportIsRefused() {
        fails(GuardRails.DIRECT_SQL_ONLY_IN_THE_APPROVED_LIST, "BadJdbcDao uses org.springframework.jdbc.core.support.JdbcDaoSupport");
    }

    @Test
    void case05_createStoredProcedureCallIsRefused() {
        fails(GuardRails.DIRECT_SQL_ONLY_IN_THE_APPROVED_LIST, "BadStoredProcedureCall calls org.hibernate.Session.createStoredProcedureCall");
    }

    @Test
    void case06_aMethodReferenceToCreateNativeQueryIsRefused() {
        fails(GuardRails.DIRECT_SQL_ONLY_IN_THE_APPROVED_LIST, "BadMethodReference calls jakarta.persistence.EntityManager.createNativeQuery");
    }

    @Test
    void case07_sqlInAFormulaIsRefused() {
        fails(GuardRails.DIRECT_SQL_ONLY_IN_THE_APPROVED_LIST, "BadFormulaEntity has SQL in @Formula");
    }

    // ---- Another society (cases 8 to 11) ----

    @Test
    void case08_runAsOutsideTheListIsRefused() {
        fails(GuardRails.SOCIETY_CONTEXT_CHANGED_ONLY_IN_THE_APPROVED_LIST, "BadRunAs uses SocietyContext.runAs");
    }

    @Test
    void case09_setOutsideTheListIsRefused() {
        fails(GuardRails.SOCIETY_CONTEXT_CHANGED_ONLY_IN_THE_APPROVED_LIST, "BadSet uses SocietyContext.set");
    }

    @Test
    void case10_aPlatformIdWrittenByHandIsRefusedWhereItIsUsed() {
        fails(GuardRails.SOCIETY_CONTEXT_CHANGED_ONLY_IN_THE_APPROVED_LIST, "BadHandWrittenPlatformId uses SocietyContext.set");
    }

    @Test
    void case11_aReferenceToRunAsPlatformIsRefused() {
        fails(GuardRails.SOCIETY_CONTEXT_CHANGED_ONLY_IN_THE_APPROVED_LIST, "BadRunAsPlatformReference uses SocietyContext.runAsPlatform");
    }

    // ---- People of all societies (cases 12, 13, 19) ----

    @Test
    void case12_aJpqlQueryOnPersonThroughTheEntityManagerIsRefused() {
        fails(GuardRails.ENTITY_MANAGER_ONLY_IN_THE_APPROVED_LIST, "BadJpqlOnPerson uses jakarta.persistence.EntityManager");
    }

    @Test
    void case13_anOwnRepositoryForPersonIsRefused() {
        fails(GuardRails.PLATFORM_ENTITIES_HAVE_ONLY_THEIR_OWN_REPOSITORY, "BadPersonRepository is a repository of com.hsp.people.entity.Person");
        fails(GuardRails.PERSON_ONLY_IN_THE_PEOPLE_PACKAGE, "BadPersonRepository");
    }

    @Test
    void case19_aQueryThatStartsFromPersonNextToMemberIsRefused() {
        fails(GuardRails.NO_QUERY_FROM_A_PLATFORM_ENTITY_OUTSIDE_ITS_REPOSITORY, "BadQueryRoot.allPeople() has a @Query from Person");
    }

    // ---- Entities (cases 14, 15) ----

    @Test
    void case14_aSocietyTableThatExtendsAuditedEntityIsRefused() {
        fails(GuardRails.EVERY_ENTITY_EXTENDS_BASE_ENTITY, "BadPlatformEntity is an entity that does not extend BaseEntity");
    }

    @Test
    void case15_aSqlRestrictionWithAnotherTextIsRefused() {
        fails(GuardRails.SQL_RESTRICTION_IS_EXACTLY_THE_SOFT_DELETE_TEXT, "BadSqlRestrictionText has @SQLRestriction(\"deleted_at IS NULL OR 1 = 1\")");
    }

    // ---- Permissions (cases 16 to 18) ----

    @Test
    void case16_permitAllIsRefused() {
        fails(GuardRails.PRE_AUTHORIZE_IS_EXACTLY_A_PERMISSION, "BadPermitAll has @PreAuthorize(\"permitAll()\")");
    }

    @Test
    void case17_isAuthenticatedIsRefused() {
        fails(GuardRails.PRE_AUTHORIZE_IS_EXACTLY_A_PERMISSION, "BadIsAuthenticated has @PreAuthorize(\"isAuthenticated()\")");
    }

    @Test
    void case18_aFunctionalEndpointIsRefused() {
        fails(GuardRails.NO_FUNCTIONAL_ENDPOINTS, "BadRouterFunction uses org.springframework.web.servlet.function.RouterFunction");
    }

    /** A list entry that names no class would allow a future class of that name without anybody looking. */
    @Test
    void everyListedClassExists() {
        JavaClasses production = new ClassFileImporter().importPackages("com.hsp");
        for (String name : GuardRails.allListedClasses()) {
            assertThat(production.contain(name)).as("listed class %s exists", name).isTrue();
        }
    }
}
