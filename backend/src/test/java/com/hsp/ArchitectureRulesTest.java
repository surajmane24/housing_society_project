package com.hsp;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noFields;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noMethods;
import static org.assertj.core.api.Assertions.assertThat;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.Dependency;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.domain.JavaMethod;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.lang.ConditionEvents;
import com.tngtech.archunit.lang.SimpleConditionEvent;
import jakarta.persistence.Entity;
import jakarta.persistence.MappedSuperclass;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.hibernate.annotations.SQLRestriction;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

/** Architecture rules (AC-2.3, AC-4.3, BR-4, BR-5). They also see test classes, so the test entity is checked too. */
@AnalyzeClasses(packages = "com.hsp", importOptions = ImportOption.DoNotIncludeJars.class)
class ArchitectureRulesTest {

    private static final String AUDITED = "com.hsp.common.entity.AuditedEntity";
    private static final String BASE = "com.hsp.common.entity.BaseEntity";
    private static final String REPOSITORY = "com.hsp.common.entity.HspRepository";

    @ArchTest
    static final ArchRule entitiesExtendAuditedEntity = classes()
            .that().areAnnotatedWith(Entity.class)
            .should().beAssignableTo(AUDITED)
            .allowEmptyShould(true);

    @ArchTest
    static final ArchRule societyEntitiesCarryTheSoftDeleteRestriction = classes()
            .that().areAssignableTo(BASE).and().doNotHaveFullyQualifiedName(BASE)
            .and().areAnnotatedWith(Entity.class)
            .should().beAnnotatedWith(SQLRestriction.class)
            .allowEmptyShould(true);

    @ArchTest
    static final ArchRule controllersDoNotUseRepositories = noClasses()
            .that().resideInAPackage("..controller..")
            .should().dependOnClassesThat().resideInAPackage("..repository..")
            .allowEmptyShould(true);

    @ArchTest
    static final ArchRule noMoneyOrNumbersAsFloatingPointInEntities = noFields()
            .that().areDeclaredInClassesThat().areAnnotatedWith(Entity.class)
            .or().areDeclaredInClassesThat().areAnnotatedWith(MappedSuperclass.class)
            .should().haveRawType(double.class).orShould().haveRawType(float.class)
            .orShould().haveRawType(Double.class).orShould().haveRawType(Float.class)
            .allowEmptyShould(true);

    @ArchTest
    static final ArchRule noBulkDeleteQueries = noMethods()
            .that().areAnnotatedWith(Modifying.class)
            .should(haveDeleteQuery())
            .allowEmptyShould(true);

    /** Spring Data derives a physical delete from such a name, bypassing the soft delete (BR-2). */
    @ArchTest
    static final ArchRule noDerivedDeleteQueries = noMethods()
            .that().areDeclaredInClassesThat().areAssignableTo(REPOSITORY)
            .and().areDeclaredInClassesThat().resideOutsideOfPackage("com.hsp.common.entity")
            .should().haveNameMatching("(delete|remove).*")
            .allowEmptyShould(true);

    /** A feature package may not use another feature's repository package; it calls the other feature's service. */
    @ArchTest
    static final ArchRule featuresDoNotTouchEachOthersRepositories = classes()
            .should(notUseOtherFeatureRepository())
            .allowEmptyShould(true);

    /** F-009 (C-7, AC-16.9): complaints use nothing of money or notices, so also none of their locks. The bad example breaks the rule on purpose. */
    @ArchTest
    static void complaintsStayAlone(JavaClasses classes) {
        GuardRails.COMPLAINTS_STAY_ALONE.check(classes.that(DescribedPredicate.not(JavaClass.Predicates.resideInAPackage("..badexamples.."))));
    }

    /** F-009 (AC-1.18): every address that takes a file, by name, and each reads it with {@code UploadBytes}. A new one is added here on purpose. */
    @ArchTest
    static void everyUploadAddressIsKnownAndReadsWithUploadBytes(JavaClasses classes) {
        Map<String, Boolean> found = new TreeMap<>();
        for (JavaClass c : classes.that(JavaClass.Predicates.resideInAPackage("..controller.."))) {
            for (JavaMethod m : c.getMethods()) {
                if (m.getRawParameterTypes().stream().anyMatch(p -> p.isAssignableTo("org.springframework.web.multipart.MultipartFile"))) {
                    found.put(c.getSimpleName() + "." + m.getName(), m.getMethodCallsFromSelf().stream().anyMatch(call -> call.getTargetOwner().getName().equals(GuardRails.UPLOAD_READER)));
                }
            }
        }
        assertThat(found).isEqualTo(Map.of("ExpenseFileController.upload", true, "NoticeFileController.upload", true, "ComplaintPhotoController.uploadPhoto", true,
                "FlatImportController.preview", true, "FlatImportController.errorFile", true, "FlatImportController.run", true, "StatementController.preview", true,
                "StatementController.save", true));
    }

    private static final Pattern FEATURE = Pattern.compile("^com\\.hsp\\.([a-z0-9]+)\\.");
    private static final Pattern REPO = Pattern.compile("^com\\.hsp\\.([a-z0-9]+)\\.repository(\\.|$)");

    private static ArchCondition<JavaClass> notUseOtherFeatureRepository() {
        return new ArchCondition<>("not use the repository package of another feature") {
            @Override
            public void check(JavaClass item, ConditionEvents events) {
                Matcher own = FEATURE.matcher(item.getPackageName() + ".");
                if (!own.find() || own.group(1).equals("common")) {
                    return;
                }
                for (Dependency d : item.getDirectDependenciesFromSelf()) {
                    Matcher target = REPO.matcher(d.getTargetClass().getPackageName());
                    if (target.find() && !target.group(1).equals(own.group(1))) {
                        events.add(SimpleConditionEvent.violated(d, d.getDescription()));
                    }
                }
            }
        };
    }

    private static ArchCondition<JavaMethod> haveDeleteQuery() {
        return new ArchCondition<>("have a query that starts with delete") {
            @Override
            public void check(JavaMethod method, ConditionEvents events) {
                method.tryGetAnnotationOfType(Query.class).ifPresent(q -> {
                    if (q.value().stripLeading().toLowerCase().startsWith("delete")) {
                        events.add(SimpleConditionEvent.satisfied(method, method.getFullName() + " has a bulk delete query"));
                    }
                });
            }
        };
    }
}
