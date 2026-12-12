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
 * Security Tester, F-002 slice A fix round, round 2 (SEC-22 of {@code 05-security-report.md}). Each example of
 * {@code com.hsp.knowngaps.Round2Examples} (and G14 in {@code com.hsp.people.knowngaps}) passes every rule of {@link GuardRails} today. The test is named
 * {@code knownGap_}: when a rule catches an example, this test fails for it; then move the example to
 * {@code com.hsp.badexamples}, add a case to {@code GuardRailBadExamplesTest}, and remove it from the list below.
 */
class GuardRailKnownGapsTest {

    private static final JavaClasses EXAMPLES = new ClassFileImporter().importPackages("com.hsp.knowngaps", "com.hsp.people.knowngaps");

    @ParameterizedTest
    @ValueSource(strings = {"G01HibernateNamedNativeQueries", "G02JoinColumnOrFormula", "G03SqlDeleteAll", "G04View",
            "G05Filter", "G06SqlOrder", "G07Procedure", "G08NamedStoredProcedure", "G09ComposedNativeQuery",
            "G11QueryRewriter", "G12ImplicitPolymorphism", "G13HqlFunction", "G14SecondPersonRepository",
            "G21NamedQueryOnEntity", "G28CommaWithoutSpace", "G31InsertInto", "G15Servlet",
            "G16LegacyController", "G17HttpRequestHandler"})
    void knownGap_noRuleCatchesThisExample(String example) throws Exception {
        String name = (example.startsWith("G14") ? "com.hsp.people.knowngaps.Round2PeopleExamples$" : "com.hsp.knowngaps.Round2Examples$") + example;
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
        assertThat(caughtBy).as("SEC-22: %s is caught now; turn this case round", example).isEmpty();
    }
}
