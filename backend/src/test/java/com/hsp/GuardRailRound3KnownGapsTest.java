package com.hsp;

import static org.assertj.core.api.Assertions.assertThat;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.lang.ArchRule;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Security Tester, F-002 round 3 (SEC-24 of {@code 05-security-report.md}). Each example of
 * {@code com.hsp.knowngaps.Round3Examples} (K13 and K17 in {@code com.hsp.people.knowngaps.Round3PeopleExamples}) passes
 * every rule of {@link GuardRails} today. The test is named {@code knownGap_}: when a rule catches an example, this test
 * fails for it; then move the example to {@code com.hsp.badexamples}, add a case to {@code GuardRailBadExamplesTest}, and
 * remove it from the list below (or name it in ADR-007 "Limits" if the Manager accepts it as a limit).
 */
class GuardRailRound3KnownGapsTest {

    private static final JavaClasses EXAMPLES = new ClassFileImporter().importPackages("com.hsp.knowngaps", "com.hsp.people.knowngaps");

    @ParameterizedTest
    @ValueSource(strings = {"K01AliasForNative", "K02AliasForText", "K03GeneratedSql", "K04HqlSelect", "K05QualifiedFunction",
            "K06BacktickFunction", "K07CommentBeforeBracket", "K08SpelInLiterals", "K09DoubleQuotedLiteral",
            "K10StatementInspector", "K11CriteriaFunction", "K12UnsafeSort", "K13RepositoryDefinition", "K14AbstractController",
            "K15ServletBean", "K16RequestHandlerSubclass", "K17SpecificationOverPerson"})
    void knownGap_noRuleCatchesThisExample(String example) throws Exception {
        boolean people = example.startsWith("K13") || example.startsWith("K17");
        String name = (people ? "com.hsp.people.knowngaps.Round3PeopleExamples$" : "com.hsp.knowngaps.Round3Examples$") + example;
        JavaClasses only = EXAMPLES.that(new DescribedPredicate<JavaClass>("is " + example) {
            @Override
            public boolean test(JavaClass c) {
                return c.getName().equals(name) || c.getName().startsWith(name + "$");
            }
        });
        assertThat(only).as("example %s exists", example).isNotEmpty();
        List<String> caughtBy = new ArrayList<>();
        for (Field f : GuardRails.class.getDeclaredFields()) {
            if (Modifier.isStatic(f.getModifiers()) && ArchRule.class.isAssignableFrom(f.getType())) {
                f.setAccessible(true);
                try {
                    ((ArchRule) f.get(null)).check(only);
                } catch (AssertionError e) {
                    caughtBy.add(f.getName());
                }
            }
        }
        assertThat(caughtBy).as("SEC-24: %s is caught now; turn this case round", example).isEmpty();
    }
}
