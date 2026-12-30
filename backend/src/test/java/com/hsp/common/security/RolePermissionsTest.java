package com.hsp.common.security;

import static com.hsp.common.security.Permission.BILLING_MANAGE;
import static com.hsp.common.security.Permission.BILLS_VIEW;
import static com.hsp.common.security.Permission.COMPLAINTS_MANAGE;
import static com.hsp.common.security.Permission.COMPLAINTS_OWN;
import static com.hsp.common.security.Permission.DUES_REMIND;
import static com.hsp.common.security.Permission.DUES_VIEW;
import static com.hsp.common.security.Permission.EXPENSES_APPROVE;
import static com.hsp.common.security.Permission.EXPENSES_MANAGE;
import static com.hsp.common.security.Permission.EXPENSES_VIEW;
import static com.hsp.common.security.Permission.EXPENSE_SETTINGS_MANAGE;
import static com.hsp.common.security.Permission.NOTICES_MANAGE;
import static com.hsp.common.security.Permission.NOTICES_VIEW;
import static com.hsp.common.security.Permission.NOTICES_VIEW_WITHOUT_FLAT;
import static com.hsp.common.security.Permission.NOTICE_READS_VIEW;
import static com.hsp.common.security.Permission.NOTIFICATIONS_OWN;
import static com.hsp.common.security.Permission.NOTIFICATION_LOG_VIEW;
import static com.hsp.common.security.Permission.NOTIFICATION_LOG_VIEW_ALL;
import static com.hsp.common.security.Permission.NOTIFICATION_SETTINGS_MANAGE;
import static com.hsp.common.security.Permission.MY_DUES;
import static com.hsp.common.security.Permission.PAYMENTS_MANAGE;
import static com.hsp.common.security.Permission.FLATS_EDIT;
import static com.hsp.common.security.Permission.FLATS_EXPORT;
import static com.hsp.common.security.Permission.FLATS_IMPORT;
import static com.hsp.common.security.Permission.FLATS_VIEW;
import static com.hsp.common.security.Permission.HOUSEHOLD_FAMILY;
import static com.hsp.common.security.Permission.MY_BILLS;
import static com.hsp.common.security.Permission.MY_FLAT;
import static com.hsp.common.security.Permission.PEOPLE_DEACTIVATE;
import static com.hsp.common.security.Permission.PEOPLE_EDIT;
import static com.hsp.common.security.Permission.PEOPLE_INVITE;
import static com.hsp.common.security.Permission.PEOPLE_LOGIN_EMAIL;
import static com.hsp.common.security.Permission.PEOPLE_VIEW;
import static com.hsp.common.security.Permission.PEOPLE_VIEW_MOBILE;
import static com.hsp.common.security.Permission.PROFILE_OWN;
import static com.hsp.common.security.Permission.RESIDENTS_MANAGE;
import static com.hsp.common.security.Permission.SESSION_OWN;
import static com.hsp.common.security.Permission.SOCIETY_EDIT;
import static com.hsp.common.security.Permission.SOCIETY_VIEW;
import static com.hsp.common.security.Permission.SOCIETY_VIEW_TAX;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.EnumSet;
import org.junit.jupiter.api.Test;

/** AC-3.3 (F-002 table of section 4a) and F-003 design 7.1, cell by cell. */
class RolePermissionsTest {

    @Test
    void societyAdmin() {
        assertThat(RolePermissions.of(Role.SOCIETY_ADMIN)).containsExactlyInAnyOrder(PROFILE_OWN, SESSION_OWN,
                PEOPLE_VIEW, PEOPLE_VIEW_MOBILE, PEOPLE_INVITE, PEOPLE_EDIT, PEOPLE_DEACTIVATE, PEOPLE_LOGIN_EMAIL,
                SOCIETY_VIEW, SOCIETY_VIEW_TAX, SOCIETY_EDIT, FLATS_VIEW, FLATS_EDIT, RESIDENTS_MANAGE, FLATS_IMPORT, FLATS_EXPORT, BILLING_MANAGE, BILLS_VIEW, PAYMENTS_MANAGE, DUES_VIEW,
                NOTIFICATIONS_OWN, NOTIFICATION_SETTINGS_MANAGE, NOTIFICATION_LOG_VIEW, NOTIFICATION_LOG_VIEW_ALL, DUES_REMIND,
                EXPENSES_VIEW, EXPENSES_MANAGE, EXPENSES_APPROVE, EXPENSE_SETTINGS_MANAGE,
                NOTICES_VIEW, NOTICES_VIEW_WITHOUT_FLAT, NOTICES_MANAGE, NOTICE_READS_VIEW, COMPLAINTS_MANAGE);
    }

    @Test
    void treasurerSeesFullNumbersTaxNumbersAndExportsButChangesNothing() {
        assertThat(RolePermissions.of(Role.TREASURER)).containsExactlyInAnyOrder(PROFILE_OWN, SESSION_OWN,
                PEOPLE_VIEW, PEOPLE_VIEW_MOBILE, SOCIETY_VIEW, SOCIETY_VIEW_TAX, FLATS_VIEW, FLATS_EXPORT, BILLING_MANAGE, BILLS_VIEW, PAYMENTS_MANAGE, DUES_VIEW,
                NOTIFICATIONS_OWN, NOTIFICATION_SETTINGS_MANAGE, NOTIFICATION_LOG_VIEW, DUES_REMIND, EXPENSES_VIEW, EXPENSES_MANAGE, EXPENSES_APPROVE,
                NOTICES_VIEW, NOTICES_VIEW_WITHOUT_FLAT);
    }

    @Test
    void committeeMemberSeesPeopleAndFlatsWithMaskedNumbersAndNoTaxNumbers() {
        assertThat(RolePermissions.of(Role.COMMITTEE_MEMBER)).containsExactlyInAnyOrder(PROFILE_OWN, SESSION_OWN, PEOPLE_VIEW,
                SOCIETY_VIEW, FLATS_VIEW, NOTIFICATIONS_OWN, NOTICES_VIEW, NOTICES_VIEW_WITHOUT_FLAT, NOTICES_MANAGE, NOTICE_READS_VIEW, COMPLAINTS_MANAGE);
    }

    @Test
    void ownerAndTenantSeeTheirFlatAndManageTheirHousehold() {
        for (Role r : new Role[] {Role.OWNER, Role.TENANT}) {
            assertThat(RolePermissions.of(r)).containsExactlyInAnyOrder(PROFILE_OWN, SESSION_OWN, SOCIETY_VIEW, MY_FLAT, HOUSEHOLD_FAMILY, MY_BILLS, MY_DUES, NOTIFICATIONS_OWN, NOTICES_VIEW, COMPLAINTS_OWN);
        }
    }

    @Test
    void aFamilyMemberSeesTheFlatButManagesNobody() {
        assertThat(RolePermissions.of(Role.FAMILY_MEMBER)).containsExactlyInAnyOrder(PROFILE_OWN, SESSION_OWN, SOCIETY_VIEW, MY_FLAT, NOTIFICATIONS_OWN, NOTICES_VIEW, COMPLAINTS_OWN);
    }

    @Test
    void severalRolesGiveTheUnion() {
        assertThat(RolePermissions.of(EnumSet.of(Role.OWNER, Role.TREASURER))).containsExactlyInAnyOrder(PROFILE_OWN, SESSION_OWN,
                PEOPLE_VIEW, PEOPLE_VIEW_MOBILE, SOCIETY_VIEW, SOCIETY_VIEW_TAX, FLATS_VIEW, FLATS_EXPORT, BILLING_MANAGE, BILLS_VIEW, PAYMENTS_MANAGE, DUES_VIEW, MY_BILLS, MY_DUES, MY_FLAT, HOUSEHOLD_FAMILY,
                NOTIFICATIONS_OWN, NOTIFICATION_SETTINGS_MANAGE, NOTIFICATION_LOG_VIEW, DUES_REMIND, EXPENSES_VIEW, EXPENSES_MANAGE, EXPENSES_APPROVE,
                NOTICES_VIEW, NOTICES_VIEW_WITHOUT_FLAT, COMPLAINTS_OWN);
    }

    @Test
    void anAdminWhoOwnsAFlatAlsoSeesMyFlat() {
        assertThat(RolePermissions.of(EnumSet.of(Role.SOCIETY_ADMIN, Role.OWNER))).contains(MY_FLAT, HOUSEHOLD_FAMILY, RESIDENTS_MANAGE);
    }

    @Test
    void noRoleGivesNothingAndBeforeWelcomeGivesProfileAndLogoutOnly() {
        assertThat(RolePermissions.of(EnumSet.noneOf(Role.class))).isEmpty();
        assertThat(RolePermissions.beforeWelcome()).containsExactlyInAnyOrder(PROFILE_OWN, SESSION_OWN);
    }

    @Test
    void onlyAdminsMayEditAndNobodyButTheAdminImportsOrManagesResidents() {
        for (Role r : Role.values()) {
            boolean admin = r == Role.SOCIETY_ADMIN;
            assertThat(RolePermissions.of(r).contains(SOCIETY_EDIT)).as("SOCIETY_EDIT of %s", r).isEqualTo(admin);
            assertThat(RolePermissions.of(r).contains(FLATS_EDIT)).as("FLATS_EDIT of %s", r).isEqualTo(admin);
            assertThat(RolePermissions.of(r).contains(FLATS_IMPORT)).as("FLATS_IMPORT of %s", r).isEqualTo(admin);
            assertThat(RolePermissions.of(r).contains(RESIDENTS_MANAGE)).as("RESIDENTS_MANAGE of %s", r).isEqualTo(admin);
            assertThat(RolePermissions.of(r).contains(SOCIETY_VIEW)).as("every role sees the society profile: %s", r).isTrue();
        }
    }

    /** F-010 design 7.1 (AC-18.1): every role has its own inbox; settings, log and reminders only for the listed roles. */
    @Test
    void notificationPermissionsFollowTheF010Table() {
        for (Role r : Role.values()) {
            boolean adminOrTreasurer = r == Role.SOCIETY_ADMIN || r == Role.TREASURER;
            assertThat(RolePermissions.of(r)).as("NOTIFICATIONS_OWN of %s", r).contains(NOTIFICATIONS_OWN);
            assertThat(RolePermissions.of(r).contains(NOTIFICATION_SETTINGS_MANAGE)).as("settings of %s", r).isEqualTo(adminOrTreasurer);
            assertThat(RolePermissions.of(r).contains(NOTIFICATION_LOG_VIEW)).as("log of %s", r).isEqualTo(adminOrTreasurer);
            assertThat(RolePermissions.of(r).contains(DUES_REMIND)).as("reminders of %s", r).isEqualTo(adminOrTreasurer);
            assertThat(RolePermissions.of(r).contains(NOTIFICATION_LOG_VIEW_ALL)).as("whole log of %s", r).isEqualTo(r == Role.SOCIETY_ADMIN);
        }
        assertThat(RolePermissions.beforeWelcome()).doesNotContain(NOTIFICATIONS_OWN);
        assertThat(Role.COMMITTEE).containsExactlyInAnyOrder(Role.SOCIETY_ADMIN, Role.TREASURER, Role.COMMITTEE_MEMBER);
    }

    /** F-007 requirements 4a (AC-9.4): Admin and Treasurer only; the approval setting is the Admin's alone. */
    @Test
    void expensePermissionsFollowTheF007Table() {
        for (Role r : Role.values()) {
            boolean adminOrTreasurer = r == Role.SOCIETY_ADMIN || r == Role.TREASURER;
            for (Permission p : new Permission[] {EXPENSES_VIEW, EXPENSES_MANAGE, EXPENSES_APPROVE}) {
                assertThat(RolePermissions.of(r).contains(p)).as("%s of %s", p, r).isEqualTo(adminOrTreasurer);
            }
            assertThat(RolePermissions.of(r).contains(EXPENSE_SETTINGS_MANAGE)).as("setting of %s", r).isEqualTo(r == Role.SOCIETY_ADMIN);
        }
    }

    @Test
    void everyRoleIsInTheTableAndOnlyResidentRolesNeedAFlat() {
        for (Role r : Role.values()) {
            assertThat(RolePermissions.of(r)).isNotEmpty();
        }
        assertThat(EnumSet.allOf(Role.class).stream().filter(Role::isResident))
                .containsExactlyInAnyOrder(Role.OWNER, Role.TENANT, Role.FAMILY_MEMBER);
    }
}
