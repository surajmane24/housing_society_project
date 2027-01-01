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
 * architect (a {@code @Query} that starts from Person next to Member). The "sec22_" cases are the 19 of the second round
 * of the security tester (the numbers G01 to G31 are his).
 */
class GuardRailBadExamplesTest {

    private static final JavaClasses BAD = new ClassFileImporter().importPackages("com.hsp.badexamples", "com.hsp.people.badexamples",
            "com.hsp.society.badexamples", "com.hsp.flat.badexamples", "com.hsp.billing.badexamples", "com.hsp.expense.badexamples",
            "com.hsp.notice.badexamples", "com.hsp.complaint.badexamples", "com.hsp.complaint.service.badexamples", "com.hsp.report.badexamples");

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

    /** F-024 G-F24-1 (AC-6.3). */
    @Test
    void f024_societyBindingOutsideTenancyIsRefused() {
        fails(GuardRails.SOCIETY_BINDING_ONLY_IN_TENANCY, "BadSocietyBinding uses DatabaseSocietyBinder.bindCurrentSociety");
    }

    /** F-024 G-F24-2 (AC-5.6). */
    @Test
    void f024_narrowPathOutsideItsCallerIsRefused() {
        fails(GuardRails.NARROW_PATHS_ONLY_FROM_THEIR_CALLERS, "BadNarrowPathCaller calls com.hsp.people.store.AccessDirectory.mobileInUse");
        fails(GuardRails.NARROW_PATHS_ONLY_FROM_THEIR_CALLERS, "BadNarrowPathCaller calls com.hsp.society.store.SocietyStore.anyExists");
    }

    /** F-024 G-F24-3 (AC-3.4). */
    @Test
    void f024_repositoryWithoutReadOnlyTransactionIsRefused() {
        fails(GuardRails.REPOSITORIES_RUN_IN_READ_ONLY_TRANSACTIONS, "BadRepositoryWithoutTransaction has no @Transactional(readOnly = true)");
    }

    @Test
    void anAuditedEntityWithoutTheSoftDeleteFilterIsRefused() {
        fails(GuardRails.EVERY_AUDITED_ENTITY_CARRIES_THE_SOFT_DELETE_FILTER, "BadPlatformEntity");
    }

    @Test
    void thePersonRepositoryOutsideThePeopleServiceIsRefused() {
        fails(GuardRails.PERSON_REPOSITORY_ONLY_IN_PEOPLE_SERVICE, "BadPersonRepositoryUser");
    }

    /** G-F3-1 (F-003): the society repository outside the society services. */
    @Test
    void theSocietyRepositoryOutsideTheSocietyServiceIsRefused() {
        fails(GuardRails.SOCIETY_REPOSITORY_ONLY_IN_SOCIETY_SERVICE, "BadSocietyRepositoryUser");
    }

    /** G-F3-2: roles and status of a member set from the flat module. */
    @Test
    void aRoleWrittenOutsideThePeopleServiceIsRefused() {
        fails(GuardRails.MEMBER_ROLES_AND_STATUS_ONLY_SET_IN_PEOPLE_SERVICE, "BadRoleWriter");
    }

    /** G-F3-3: a link saved by a class that is not the link command service. */
    @Test
    void aLinkWrittenOutsideTheLinkCommandServiceIsRefused() {
        fails(GuardRails.LINKS_WRITTEN_ONLY_BY_LINK_COMMAND_SERVICE, "BadLinkWriter");
    }

    /** F-005: the ledger is written only by DuesLedger. */
    @Test
    void aLedgerWriteOutsideDuesLedgerIsRefused() {
        fails(GuardRails.ONE_WRITER_OF_THE_LEDGER, "BadLedgerWriter");
    }

    /** ADR-014: PDFBox used outside the PDF component, and a link written into a PDF. */
    @Test
    void pdfboxOutsideThePdfComponentIsRefused() {
        fails(GuardRails.PDFBOX_ONLY_IN_THE_PDF_COMPONENT, "BadPdfOutsideComponent");
    }

    /** F-010 (ADR-016): a feature that reaches past the notification api. */
    @Test
    void f010_notificationInternalsOutsideTheModuleAreRefused() {
        fails(GuardRails.ONLY_THE_NOTIFICATION_API_IS_USED, "BadNotificationInternals");
    }

    /** F-007 (ADR-017): three ways past the file store. */
    @Test
    void f007_goingPastTheFileStoreIsRefused() {
        fails(GuardRails.S3_SDK_ONLY_IN_STORAGE, "BadStorageUser.s3");
        fails(GuardRails.STORAGE_INTERNALS_STAY_INSIDE, "BadStorageUser.internals");
        fails(GuardRails.IMAGEIO_ONLY_IN_STORAGE, "BadStorageUser.decode");
    }

    /** B-061: the whole-file calls, a method reference and the servlet's own part. */
    @Test
    void f008_anUploadReadPastTheHelperIsRefused() {
        for (String way : new String[] {"whole", "stream", "copy", "reference", "part"}) {
            fails(GuardRails.UPLOADS_ARE_READ_ONLY_BY_UPLOAD_BYTES, "BadUploadReader." + way);
        }
    }

    /** F-007 (D-1). */
    @Test
    void f007_expenseUsingBillingIsRefused() {
        fails(GuardRails.EXPENSE_DOES_NOT_USE_BILLING, "BadBillingUser");
    }

    /** F-012 (ADR-018). */
    @Test
    void f012_aReportWithItsOwnReadAndAFeatureThatKnowsTheReportsAreRefused() {
        fails(GuardRails.REPORT_ASKS_ONLY_FIGURE_SERVICES, "BadRepositoryReport");
        fails(GuardRails.REPORT_ASKS_ONLY_FIGURE_SERVICES, "BadEntityReport");
        fails(GuardRails.NOBODY_USES_REPORT, "BadReportUser");
    }

    /** F-012.1 (D-1, AC-11.4): another module that reads the lines of a bank statement. */
    @Test
    void f0121_aModuleThatReadsBankStatementsIsRefused() {
        fails(GuardRails.STATEMENT_STAYS_ALONE, "BadStatementReader");
    }

    /** F-008 (C-1): somebody else decides who sees a notice, or names a role. */
    @Test
    void f008_aSecondVisibilityRuleIsRefused() {
        fails(GuardRails.NOTICE_STATE_ONLY_IN_THE_APPROVED_LIST, "BadNoticeReader");
        fails(GuardRails.NOTICE_NAMES_NO_ROLE, "BadNoticeReader");
    }

    /** F-009 (C-7). */
    @Test
    void f009_complaintsUsingNoticesIsRefused() {
        fails(GuardRails.COMPLAINTS_STAY_ALONE, "BadNoticeUser");
    }

    /** F-009 (AC-4.4, C-1). */
    @Test
    void f009_theViewOfTheRaiserKnowsNothingInternal() {
        fails(GuardRails.COMPLAINT_FULL_TIMELINE_ONLY_FOR_HANDLERS, "ResidentBadViews");
        fails(GuardRails.COMPLAINT_RESIDENT_VIEW_KNOWS_NOTHING_INTERNAL, "ResidentBadViews");
        fails(GuardRails.COMPLAINT_RESIDENT_VIEW_KNOWS_NOTHING_INTERNAL, "Complaint.getStateVersion()");
        fails(GuardRails.COMPLAINT_RESIDENT_VIEW_KNOWS_NOTHING_INTERNAL, "ComplaintPhotoRepository.anyPhoto(");
        fails(GuardRails.COMPLAINT_FULL_TIMELINE_ONLY_FOR_HANDLERS, "ComplaintPhotoRepository.allPhotos(");
        fails(GuardRails.COMPLAINT_PHOTOS_TO_DELETE_FOR_NO_VIEW, "ComplaintPhotoRepository.toDelete(");
        fails(GuardRails.COMPLAINT_WHO_ONLY_IN_THE_APPROVED_LIST, "ResidentBadViews");
    }

    @Test
    void aPdfLinkIsRefused() {
        fails(GuardRails.NO_PDF_LINKS_ACTIONS_OR_FORMS, "BadPdfLink");
    }

    /** G-F3-4: POI used outside the spreadsheet component, and a formula that is evaluated or written. */
    @Test
    void poiOutsideTheSpreadsheetComponentIsRefused() {
        fails(GuardRails.POI_ONLY_IN_THE_SPREADSHEET_COMPONENT, "BadPoiOutsideSpreadsheet");
    }

    @Test
    void aFormulaThatIsEvaluatedOrWrittenIsRefused() {
        fails(GuardRails.NO_FORMULA_EVALUATION_OR_WRITING, "BadFormulaEvaluation.evaluate");
        fails(GuardRails.NO_FORMULA_EVALUATION_OR_WRITING, "BadFormulaEvaluation.write");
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

    // ---- SEC-22 (round 2 of the security tester): 19 more ordinary ways ----

    private static void directSql(String example, String annotation) {
        fails(GuardRails.DIRECT_SQL_ONLY_IN_THE_APPROVED_LIST, example + " has SQL in @" + annotation);
    }

    @Test
    void sec22_g01_namedNativeQueriesInTheirContainerAreRefused() {
        directSql("BadHibernateNamedNativeQueries", "NamedNativeQuery");
        directSql("BadHibernateNamedNativeQueries", "NamedNativeQueries");
    }

    @Test
    void sec22_g02_joinFormulaInsideJoinColumnOrFormulaIsRefused() {
        directSql("BadJoinColumnOrFormula", "JoinFormula");
        directSql("BadJoinColumnOrFormula", "JoinColumnOrFormula");
    }

    @Test
    void sec22_g03_sqlDeleteAllIsRefused() {
        directSql("BadSqlDeleteAll", "SQLDeleteAll");
    }

    @Test
    void sec22_g04_viewIsRefused() {
        directSql("BadView", "View");
    }

    @Test
    void sec22_g05_filterAndFilterDefAreRefused() {
        directSql("BadFilter", "Filter");
        directSql("BadFilter", "FilterDef");
    }

    @Test
    void sec22_g06_sqlOrderIsRefused() {
        directSql("BadSqlOrder", "SQLOrder");
    }

    @Test
    void sec22_g07_procedureIsRefused() {
        directSql("BadProcedure", "Procedure");
    }

    @Test
    void sec22_g08_namedStoredProcedureQueryIsRefused() {
        directSql("BadNamedStoredProcedure", "NamedStoredProcedureQuery");
    }

    @Test
    void sec22_g09_aComposedNativeQueryIsRefused() {
        fails(GuardRails.DIRECT_SQL_ONLY_IN_THE_APPROVED_LIST, "BadComposedNativeQuery.everyMemberOfEverySociety() has a native query");
    }

    @Test
    void sec22_g11_aQueryRewriterIsRefused() {
        fails(GuardRails.QUERY_TEXTS_ARE_PLAIN_ENTITY_QUERIES, "BadQueryRewriter$Rewrite is a query rewriter");
        fails(GuardRails.QUERY_TEXTS_ARE_PLAIN_ENTITY_QUERIES, "BadQueryRewriter has @Query with queryRewriter com.hsp.badexamples.BadQueryRewriter$Rewrite");
    }

    @Test
    void sec22_g12_aQueryOverASuperclassOfEntitiesIsRefused() {
        fails(GuardRails.QUERY_TEXTS_ARE_PLAIN_ENTITY_QUERIES,
                "BadImplicitPolymorphism.everyAuditedRow() has a @Query over com.hsp.common.entity.AuditedEntity, which is not one entity");
    }

    @Test
    void sec22_g13_hqlFunctionsAndUnknownFunctionNamesAreRefused() {
        fails(GuardRails.QUERY_TEXTS_ARE_PLAIN_ENTITY_QUERIES, "BadHqlFunction.switchRlsSociety(java.lang.String) has a @Query that calls function(...)");
        fails(GuardRails.QUERY_TEXTS_ARE_PLAIN_ENTITY_QUERIES, "BadHqlFunction.callWithoutFunction(java.lang.String) has a @Query that calls set_config(...)");
        fails(GuardRails.QUERY_TEXTS_ARE_PLAIN_ENTITY_QUERIES, "BadHqlFunction.sqlFragment() has a @Query that calls sql(...)");
    }

    @Test
    void sec22_g14_aSecondPersonRepositoryWithSwappedTypeArgumentsIsRefused() {
        fails(GuardRails.PLATFORM_ENTITIES_HAVE_ONLY_THEIR_OWN_REPOSITORY,
                "BadSecondPersonRepository$SecondPersonRepository is a repository of com.hsp.people.entity.Person");
    }

    @Test
    void sec22_g21_aNamedQueryOnAClassIsReadLikeAQuery() {
        fails(GuardRails.NO_QUERY_FROM_A_PLATFORM_ENTITY_OUTSIDE_ITS_REPOSITORY, "BadNamedQueryOnEntity has a @NamedQuery from Person");
    }

    @Test
    void sec22_g28_aCommaWithoutASpaceIsRefused() {
        fails(GuardRails.NO_QUERY_FROM_A_PLATFORM_ENTITY_OUTSIDE_ITS_REPOSITORY, "BadCommaWithoutSpace.everyone() has a @Query from Person");
    }

    @Test
    void sec22_g31_insertIntoSocietyIsRefused() {
        fails(GuardRails.NO_QUERY_FROM_A_PLATFORM_ENTITY_OUTSIDE_ITS_REPOSITORY, "BadInsertInto.copy() has a @Query from Society");
    }

    @Test
    void sec22_g15_aServletIsRefused() {
        fails(GuardRails.NO_OTHER_ENDPOINT_TYPES, "BadServlet uses jakarta.servlet.http.HttpServlet");
        fails(GuardRails.NO_OTHER_ENDPOINT_TYPES, "BadServlet uses jakarta.servlet.annotation.WebServlet");
    }

    @Test
    void sec22_g16_anOldStyleControllerIsRefused() {
        fails(GuardRails.NO_OTHER_ENDPOINT_TYPES, "BadLegacyController uses org.springframework.web.servlet.mvc.Controller");
    }

    @Test
    void sec22_g17_anHttpRequestHandlerIsRefused() {
        fails(GuardRails.NO_OTHER_ENDPOINT_TYPES, "BadHttpRequestHandler uses org.springframework.web.HttpRequestHandler");
    }

    // ---- SEC-24 (S24-1): the cases of security round 3 (K numbers are his). K12 is a named limit (ADR-007). ----


    @Test
    void sec24_k01_aNativeFlagGivenThroughAliasForIsRefused() {
        fails(GuardRails.DIRECT_SQL_ONLY_IN_THE_APPROVED_LIST, "BadAliasForNative.everyPerson() has a native query");
    }

    @Test
    void sec24_k02_aQueryTextGivenThroughAliasForIsRead() {
        fails(GuardRails.QUERY_TEXTS_ARE_PLAIN_ENTITY_QUERIES, "BadAliasForText.switchRlsSociety() has a @Query that calls function(...)");
        fails(GuardRails.NO_QUERY_FROM_A_PLATFORM_ENTITY_OUTSIDE_ITS_REPOSITORY, "BadAliasForText.everyPersonName() has a @Query from Person");
    }

    @Test
    void sec24_k03_generatedWithSqlIsRefused() {
        directSql("BadGeneratedSql", "Generated");
    }

    @Test
    void sec24_k04_hqlSelectIsRefused() {
        directSql("BadHqlSelect", "HQLSelect");
    }

    @Test
    void sec24_k05_toK09_hiddenFunctionCallsAndHiddenPersonAreRefused() {
        fails(GuardRails.QUERY_TEXTS_ARE_PLAIN_ENTITY_QUERIES, "BadQueryTricks.qualified(java.lang.String) has a @Query that calls pg_catalog.set_config(...)");
        fails(GuardRails.QUERY_TEXTS_ARE_PLAIN_ENTITY_QUERIES, "BadQueryTricks.backticks(java.lang.String) has a @Query that calls set_config(...)");
        fails(GuardRails.QUERY_TEXTS_ARE_PLAIN_ENTITY_QUERIES, "BadQueryTricks.comment(java.lang.String) has a @Query that calls set_config(...)");
        fails(GuardRails.QUERY_TEXTS_ARE_PLAIN_ENTITY_QUERIES, "BadQueryTricks.spelCallInLiterals(java.lang.String) has a @Query that calls set_config(...)");
        fails(GuardRails.NO_QUERY_FROM_A_PLATFORM_ENTITY_OUTSIDE_ITS_REPOSITORY, "BadQueryTricks.spelPersonInLiterals() has a @Query from Person");
        fails(GuardRails.QUERY_TEXTS_ARE_PLAIN_ENTITY_QUERIES, "BadQueryTricks.doubleQuoted(java.lang.String) has a @Query that calls set_config(...)");
        fails(GuardRails.NO_QUERY_FROM_A_PLATFORM_ENTITY_OUTSIDE_ITS_REPOSITORY, "BadQueryTricks.doubleQuoted(java.lang.String) has a @Query from Person");
        fails(GuardRails.QUERY_TEXTS_ARE_PLAIN_ENTITY_QUERIES, "BadQueryTricks.doubleQuotedName(java.lang.String) has a @Query that calls set_config(...)");
        fails(GuardRails.QUERY_TEXTS_ARE_PLAIN_ENTITY_QUERIES, "BadQueryTricks.spelText() has a @Query with SpEL that is not");
    }

    @Test
    void sec24_k10_aStatementInspectorIsRefused() {
        fails(GuardRails.QUERY_TEXTS_ARE_PLAIN_ENTITY_QUERIES, "BadStatementInspector uses a Hibernate StatementInspector");
    }

    @Test
    void sec24_k11_aCriteriaFunctionIsRefused() {
        fails(GuardRails.QUERY_TEXTS_ARE_PLAIN_ENTITY_QUERIES, "BadCriteriaFunction calls CriteriaBuilder.function(...)");
    }

    @Test
    void sec24_k13_aRepositoryDefinitionOfPersonIsRefused() {
        fails(GuardRails.PLATFORM_ENTITIES_HAVE_ONLY_THEIR_OWN_REPOSITORY, "BadRepositoryDefinition is a repository of com.hsp.people.entity.Person");
    }

    @Test
    void sec24_k14_toK16_endpointsThroughSpringBaseClassesAreRefused() {
        fails(GuardRails.NO_OTHER_ENDPOINT_TYPES, "BadAbstractController is a org.springframework.web.servlet.mvc.Controller");
        fails(GuardRails.NO_OTHER_ENDPOINT_TYPES, "BadServletBean is a jakarta.servlet.");
        fails(GuardRails.NO_OTHER_ENDPOINT_TYPES, "BadRequestHandlerSubclass is a org.springframework.web.HttpRequestHandler");
    }

    @Test
    void sec24_k17_aSpecificationOverPersonIsRefused() {
        fails(GuardRails.QUERY_TEXTS_ARE_PLAIN_ENTITY_QUERIES,
                "BadSpecificationOverPerson builds a Criteria query or Specification and uses com.hsp.people.entity.Person");
    }

    @Test
    void sec24_normaliseReadsTextLikeTheQueryParser() {
        assertThat(GuardRails.normalise("a /* x */ b `c` 'it''s' \"q\" :#{[0]} #{#entityName}")).isEqualTo("a   b c '' ''  :spel  EntityName");
        assertThat(GuardRails.normalise("x '#{' y '}' z")).isEqualTo("x '' y '' z");
        assertThat(GuardRails.normalise("\"set_config\" ('a')")).isEqualTo("set_config ('')");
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
