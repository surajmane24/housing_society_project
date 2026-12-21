package com.hsp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.lang.ArchRule;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * SEC-22, SEC-24: the rules on query texts must not stop ordinary queries (joins over a path, counts, constructor
 * expressions, text in quotes, and every standard function of the allowed list used by the people list and its reports).
 */
class GuardRailGoodExamplesTest {

    private static final JavaClasses GOOD = new ClassFileImporter().importPackages("com.hsp.goodexamples", "com.hsp.billing.goodexamples");

    @Test
    void ordinaryQueriesPassTheQueryRules() {
        assertThat(GOOD).isNotEmpty();
        assertThatCode(() -> GuardRails.QUERY_TEXTS_ARE_PLAIN_ENTITY_QUERIES.check(GOOD)).doesNotThrowAnyException();
        assertThatCode(() -> GuardRails.NO_QUERY_FROM_A_PLATFORM_ENTITY_OUTSIDE_ITS_REPOSITORY.check(GOOD)).doesNotThrowAnyException();
        assertThatCode(() -> GuardRails.DIRECT_SQL_ONLY_IN_THE_APPROVED_LIST.check(GOOD)).doesNotThrowAnyException();
    }

    /** S24-1: the good examples pass every rule, not only the three above, and they use each function the review asked for. */
    @Test
    void ordinaryQueriesPassEveryRule() throws Exception {
        List<String> failed = new ArrayList<>();
        for (Field f : GuardRails.class.getDeclaredFields()) {
            if (Modifier.isStatic(f.getModifiers()) && ArchRule.class.isAssignableFrom(f.getType())) {
                f.setAccessible(true);
                try {
                    ((ArchRule) f.get(null)).check(GOOD);
                } catch (AssertionError e) {
                    failed.add(f.getName() + ": " + e.getMessage());
                }
            }
        }
        assertThat(failed).isEmpty();
    }

    @Test
    void theGoodExamplesUseTheFunctionsOfTheReview() {
        String all = GOOD.stream().flatMap(c -> c.getMethods().stream()).flatMap(m -> m.getAnnotations().stream())
                .map(a -> String.valueOf(a.get("value").orElse(""))).reduce("", String::concat);
        for (String function : List.of("year(", "month(", "day(", "left(", "position(", "truncate(", "greatest(", "array_contains(",
                "array_length(", "id(")) {
            assertThat(all).as("a good example uses %s", function).contains(function);
        }
    }
}
