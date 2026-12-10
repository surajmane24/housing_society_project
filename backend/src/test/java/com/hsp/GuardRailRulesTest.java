package com.hsp;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

/** The F-002 build rules on the production classes only (no test classes). See {@link GuardRails}. */
@AnalyzeClasses(packages = "com.hsp", importOptions = {ImportOption.DoNotIncludeJars.class, ImportOption.DoNotIncludeTests.class})
class GuardRailRulesTest {

    @ArchTest
    static final ArchRule everyHandlerHasAPermissionRule = GuardRails.EVERY_HANDLER_HAS_A_PERMISSION_RULE;

    @ArchTest
    static final ArchRule directSqlOnlyInTheApprovedList = GuardRails.DIRECT_SQL_ONLY_IN_THE_APPROVED_LIST;

    @ArchTest
    static final ArchRule everyAuditedEntityCarriesTheSoftDeleteFilter = GuardRails.EVERY_AUDITED_ENTITY_CARRIES_THE_SOFT_DELETE_FILTER;

    @ArchTest
    static final ArchRule personRepositoryOnlyInPeopleService = GuardRails.PERSON_REPOSITORY_ONLY_IN_PEOPLE_SERVICE;
}
