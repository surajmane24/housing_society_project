package com.hsp;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.lang.ArchRule;
import org.junit.jupiter.api.Test;

/**
 * Each build rule must fail on a small bad example (design section 7). Without this a rule that silently matches
 * nothing would look like a rule that passes.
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
        fails(GuardRails.DIRECT_SQL_ONLY_IN_THE_APPROVED_LIST, "uses SocietyContext.PLATFORM");
    }

    @Test
    void anAuditedEntityWithoutTheSoftDeleteFilterIsRefused() {
        fails(GuardRails.EVERY_AUDITED_ENTITY_CARRIES_THE_SOFT_DELETE_FILTER, "BadPlatformEntity");
    }

    @Test
    void thePersonRepositoryOutsideThePeopleServiceIsRefused() {
        fails(GuardRails.PERSON_REPOSITORY_ONLY_IN_PEOPLE_SERVICE, "BadPersonRepositoryUser");
    }
}
