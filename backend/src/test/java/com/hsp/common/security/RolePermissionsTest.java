package com.hsp.common.security;

import static com.hsp.common.security.Permission.PEOPLE_DEACTIVATE;
import static com.hsp.common.security.Permission.PEOPLE_EDIT;
import static com.hsp.common.security.Permission.PEOPLE_INVITE;
import static com.hsp.common.security.Permission.PEOPLE_VIEW;
import static com.hsp.common.security.Permission.PEOPLE_VIEW_MOBILE;
import static com.hsp.common.security.Permission.PROFILE_OWN;
import static com.hsp.common.security.Permission.SESSION_OWN;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.EnumSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** AC-3.3 and the table of requirements section 4a, cell by cell. */
class RolePermissionsTest {

    @Test
    void societyAdmin() {
        assertThat(RolePermissions.of(Role.SOCIETY_ADMIN)).containsExactlyInAnyOrder(PROFILE_OWN, SESSION_OWN,
                PEOPLE_VIEW, PEOPLE_VIEW_MOBILE, PEOPLE_INVITE, PEOPLE_EDIT, PEOPLE_DEACTIVATE);
    }

    @Test
    void treasurerSeesFullNumbersButChangesNothing() {
        assertThat(RolePermissions.of(Role.TREASURER)).containsExactlyInAnyOrder(PROFILE_OWN, SESSION_OWN,
                PEOPLE_VIEW, PEOPLE_VIEW_MOBILE);
    }

    @Test
    void committeeMemberSeesThePeopleListWithMaskedNumbers() {
        assertThat(RolePermissions.of(Role.COMMITTEE_MEMBER)).containsExactlyInAnyOrder(PROFILE_OWN, SESSION_OWN, PEOPLE_VIEW);
    }

    @Test
    void residentRolesHaveOnlyTheirOwnProfileAndSessions() {
        for (Role r : Set.of(Role.OWNER, Role.TENANT, Role.FAMILY_MEMBER)) {
            assertThat(RolePermissions.of(r)).containsExactlyInAnyOrder(PROFILE_OWN, SESSION_OWN);
        }
    }

    @Test
    void severalRolesGiveTheUnion() {
        assertThat(RolePermissions.of(EnumSet.of(Role.OWNER, Role.TREASURER)))
                .containsExactlyInAnyOrder(PROFILE_OWN, SESSION_OWN, PEOPLE_VIEW, PEOPLE_VIEW_MOBILE);
    }

    @Test
    void noRoleGivesNothingAndBeforeWelcomeGivesProfileAndLogoutOnly() {
        assertThat(RolePermissions.of(EnumSet.noneOf(Role.class))).isEmpty();
        assertThat(RolePermissions.beforeWelcome()).containsExactlyInAnyOrder(PROFILE_OWN, SESSION_OWN);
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
