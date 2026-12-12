package com.hsp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import org.junit.jupiter.api.Test;

/** SEC-22: the rules on query texts must not stop ordinary queries (joins over a path, counts, constructor expressions, text in quotes). */
class GuardRailGoodExamplesTest {

    private static final JavaClasses GOOD = new ClassFileImporter().importPackages("com.hsp.goodexamples");

    @Test
    void ordinaryQueriesPassTheQueryRules() {
        assertThat(GOOD).isNotEmpty();
        assertThatCode(() -> GuardRails.QUERY_TEXTS_ARE_PLAIN_ENTITY_QUERIES.check(GOOD)).doesNotThrowAnyException();
        assertThatCode(() -> GuardRails.NO_QUERY_FROM_A_PLATFORM_ENTITY_OUTSIDE_ITS_REPOSITORY.check(GOOD)).doesNotThrowAnyException();
        assertThatCode(() -> GuardRails.DIRECT_SQL_ONLY_IN_THE_APPROVED_LIST.check(GOOD)).doesNotThrowAnyException();
    }
}
