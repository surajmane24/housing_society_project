package com.hsp.notice.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.common.security.Permission;
import com.hsp.common.security.Role;
import com.hsp.common.security.RolePermissions;
import java.util.EnumSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** F-008 BR-3, BR-4, AC-10.1: the two conditions, for every role with and without a flat. */
class NoticeVisibilityTest {

    @Test
    void aFlatOrAPermissionThatNeedsNone() {
        Set<Role> committee = EnumSet.of(Role.SOCIETY_ADMIN, Role.TREASURER, Role.COMMITTEE_MEMBER);
        for (Role role : Role.values()) {
            Set<Permission> p = RolePermissions.of(Set.of(role));
            assertThat(NoticeVisibility.isReader(p, true)).as("%s with a flat", role).isTrue();
            assertThat(NoticeVisibility.isReader(p, false)).as("%s without a flat", role).isEqualTo(committee.contains(role));
        }
    }

    @Test
    void withoutThePermissionToReadAFlatIsNotEnough() {
        assertThat(NoticeVisibility.isReader(Set.of(), true)).isFalse();
        assertThat(NoticeVisibility.isReader(Set.of(Permission.NOTICES_VIEW_WITHOUT_FLAT), true)).isFalse();
    }
}
