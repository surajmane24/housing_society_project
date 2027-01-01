package com.hsp;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

/**
 * The F-002 build rules on the production classes only (no test classes). See {@link GuardRails}. No production class is
 * excluded from any rule except through the lists of ADR-007.
 */
@AnalyzeClasses(packages = "com.hsp", importOptions = {ImportOption.DoNotIncludeJars.class, ImportOption.DoNotIncludeTests.class})
class GuardRailRulesTest {

    @ArchTest
    static final ArchRule everyHandlerHasAPermissionRule = GuardRails.EVERY_HANDLER_HAS_A_PERMISSION_RULE;

    @ArchTest
    static final ArchRule preAuthorizeIsExactlyAPermission = GuardRails.PRE_AUTHORIZE_IS_EXACTLY_A_PERMISSION;

    @ArchTest
    static final ArchRule noFunctionalEndpoints = GuardRails.NO_FUNCTIONAL_ENDPOINTS;

    @ArchTest
    static final ArchRule directSqlOnlyInTheApprovedList = GuardRails.DIRECT_SQL_ONLY_IN_THE_APPROVED_LIST;

    @ArchTest
    static final ArchRule entityManagerOnlyInTheApprovedList = GuardRails.ENTITY_MANAGER_ONLY_IN_THE_APPROVED_LIST;

    @ArchTest
    static final ArchRule societyContextChangedOnlyInTheApprovedList = GuardRails.SOCIETY_CONTEXT_CHANGED_ONLY_IN_THE_APPROVED_LIST;

    @ArchTest
    static final ArchRule everyAuditedEntityCarriesTheSoftDeleteFilter = GuardRails.EVERY_AUDITED_ENTITY_CARRIES_THE_SOFT_DELETE_FILTER;

    @ArchTest
    static final ArchRule sqlRestrictionIsExactlyTheSoftDeleteText = GuardRails.SQL_RESTRICTION_IS_EXACTLY_THE_SOFT_DELETE_TEXT;

    @ArchTest
    static final ArchRule everyEntityExtendsBaseEntity = GuardRails.EVERY_ENTITY_EXTENDS_BASE_ENTITY;

    @ArchTest
    static final ArchRule platformEntitiesHaveOnlyTheirOwnRepository = GuardRails.PLATFORM_ENTITIES_HAVE_ONLY_THEIR_OWN_REPOSITORY;

    @ArchTest
    static final ArchRule personOnlyInThePeoplePackage = GuardRails.PERSON_ONLY_IN_THE_PEOPLE_PACKAGE;

    @ArchTest
    static final ArchRule personRepositoryOnlyInPeopleService = GuardRails.PERSON_REPOSITORY_ONLY_IN_PEOPLE_SERVICE;

    @ArchTest
    static final ArchRule societyRepositoryOnlyInSocietyService = GuardRails.SOCIETY_REPOSITORY_ONLY_IN_SOCIETY_SERVICE;

    @ArchTest
    static final ArchRule memberRolesAndStatusOnlySetInPeopleService = GuardRails.MEMBER_ROLES_AND_STATUS_ONLY_SET_IN_PEOPLE_SERVICE;

    @ArchTest
    static final ArchRule linksWrittenOnlyByLinkCommandService = GuardRails.LINKS_WRITTEN_ONLY_BY_LINK_COMMAND_SERVICE;

    @ArchTest
    static final ArchRule oneWriterOfTheLedger = GuardRails.ONE_WRITER_OF_THE_LEDGER;

    @ArchTest
    static final ArchRule poiOnlyInTheSpreadsheetComponent = GuardRails.POI_ONLY_IN_THE_SPREADSHEET_COMPONENT;

    @ArchTest
    static final ArchRule pdfboxOnlyInThePdfComponent = GuardRails.PDFBOX_ONLY_IN_THE_PDF_COMPONENT;

    @ArchTest
    static final ArchRule noPdfLinksActionsOrForms = GuardRails.NO_PDF_LINKS_ACTIONS_OR_FORMS;

    @ArchTest
    static final ArchRule noFormulaEvaluationOrWriting = GuardRails.NO_FORMULA_EVALUATION_OR_WRITING;

    @ArchTest
    static final ArchRule noQueryFromAPlatformEntityOutsideItsRepository = GuardRails.NO_QUERY_FROM_A_PLATFORM_ENTITY_OUTSIDE_ITS_REPOSITORY;

    @ArchTest
    static final ArchRule societyBindingOnlyInTenancy = GuardRails.SOCIETY_BINDING_ONLY_IN_TENANCY;

    @ArchTest
    static final ArchRule narrowPathsOnlyFromTheirCallers = GuardRails.NARROW_PATHS_ONLY_FROM_THEIR_CALLERS;

    @ArchTest
    static final ArchRule repositoriesRunInReadOnlyTransactions = GuardRails.REPOSITORIES_RUN_IN_READ_ONLY_TRANSACTIONS;

    @ArchTest
    static final ArchRule noOtherEndpointTypes = GuardRails.NO_OTHER_ENDPOINT_TYPES;

    @ArchTest
    static final ArchRule queryTextsArePlainEntityQueries = GuardRails.QUERY_TEXTS_ARE_PLAIN_ENTITY_QUERIES;

    @ArchTest
    static final ArchRule onlyTheNotificationApiIsUsed = GuardRails.ONLY_THE_NOTIFICATION_API_IS_USED;

    @ArchTest
    static final ArchRule notificationDoesNotUseBilling = GuardRails.NOTIFICATION_DOES_NOT_USE_BILLING;

    @ArchTest
    static final ArchRule s3SdkOnlyInStorage = GuardRails.S3_SDK_ONLY_IN_STORAGE;

    @ArchTest
    static final ArchRule imageioOnlyInStorage = GuardRails.IMAGEIO_ONLY_IN_STORAGE;

    @ArchTest
    static final ArchRule storageInternalsStayInside = GuardRails.STORAGE_INTERNALS_STAY_INSIDE;

    @ArchTest
    static final ArchRule uploadsAreReadOnlyByUploadBytes = GuardRails.UPLOADS_ARE_READ_ONLY_BY_UPLOAD_BYTES;

    @ArchTest
    static final ArchRule expenseDoesNotUseBilling = GuardRails.EXPENSE_DOES_NOT_USE_BILLING;

    @ArchTest
    static final ArchRule noticeStateOnlyInTheApprovedList = GuardRails.NOTICE_STATE_ONLY_IN_THE_APPROVED_LIST;

    @ArchTest
    static final ArchRule noticeNamesNoRole = GuardRails.NOTICE_NAMES_NO_ROLE;

    @ArchTest
    static final ArchRule complaintFullTimelineOnlyForHandlers = GuardRails.COMPLAINT_FULL_TIMELINE_ONLY_FOR_HANDLERS;

    @ArchTest
    static final ArchRule complaintPhotosToDeleteForNoView = GuardRails.COMPLAINT_PHOTOS_TO_DELETE_FOR_NO_VIEW;

    @ArchTest
    static final ArchRule complaintResidentViewKnowsNothingInternal = GuardRails.COMPLAINT_RESIDENT_VIEW_KNOWS_NOTHING_INTERNAL;

    @ArchTest
    static final ArchRule complaintWhoOnlyInTheApprovedList = GuardRails.COMPLAINT_WHO_ONLY_IN_THE_APPROVED_LIST;

    @ArchTest
    static final ArchRule reportAsksOnlyFigureServices = GuardRails.REPORT_ASKS_ONLY_FIGURE_SERVICES;

    @ArchTest
    static final ArchRule nobodyUsesReport = GuardRails.NOBODY_USES_REPORT;

    @ArchTest
    static final ArchRule nobodyUsesAccount = GuardRails.NOBODY_USES_ACCOUNT;

    @ArchTest
    static final ArchRule statementStaysAlone = GuardRails.STATEMENT_STAYS_ALONE;
}
