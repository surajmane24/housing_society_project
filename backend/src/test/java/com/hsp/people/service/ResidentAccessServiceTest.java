package com.hsp.people.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.hsp.common.audit.AuditAction;
import com.hsp.common.audit.AuditLog;
import com.hsp.common.contact.EmailAddress;
import com.hsp.common.contact.MobileNumber;
import com.hsp.common.security.Role;
import com.hsp.people.entity.Member;
import com.hsp.people.entity.MemberStatus;
import com.hsp.people.entity.Person;
import com.hsp.people.event.AccessEnded;
import com.hsp.people.repository.MemberRepository;
import com.hsp.people.repository.PersonRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;

/** BR-8 (roles follow the links, committee roles are kept), BR-11 (the last link ends access) and AC-10.4 (F-002 people keep their roles). */
class ResidentAccessServiceTest {

    private final MemberRepository members = mock(MemberRepository.class);
    private final PersonRepository persons = mock(PersonRepository.class);
    private final PeopleCommandService commands = mock(PeopleCommandService.class);
    private final AuditLog audit = mock(AuditLog.class);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    private final com.hsp.people.store.AccessDirectory directory = mock(com.hsp.people.store.AccessDirectory.class);
    private final Clock clock = Clock.fixed(Instant.parse("2026-12-13T10:00:00Z"), ZoneOffset.UTC);
    private ResidentAccessService service;

    @BeforeEach
    void setUp() {
        service = new ResidentAccessService(members, persons, commands, audit, events, directory, new LoginAddresses(members, text -> "0".repeat(64), 4), mock(PeopleAdminLimit.class), clock, Duration.ofDays(30));
    }

    private static Set<Role> roleSet(Role... roles) {
        Set<Role> set = EnumSet.noneOf(Role.class);
        set.addAll(List.of(roles));
        return set;
    }

    private Member member(MemberStatus status, boolean followsLinks, Role... roles) {
        Member m = new Member(new Person("Asha Patil", MobileNumber.of("9876543210"), EmailAddress.of("asha@example.in")), roleSet(roles), null, status, null, clock.instant(), null);
        m.setRolesFollowLinks(followsLinks);
        ReflectionTestUtils.setField(m, "id", UUID.randomUUID());
        ReflectionTestUtils.setField(m, "societyId", UUID.randomUUID());
        when(members.findById(m.getId())).thenReturn(Optional.of(m));
        return m;
    }

    @Test
    void aLinkGivesTheResidentRoleOfItsRelationAndKeepsTheCommitteeRoles() {
        Member m = member(MemberStatus.ACTIVE, false, Role.TREASURER, Role.OWNER);
        service.applyResidentRoles(m.getId(), Set.of(Role.TENANT, Role.FAMILY_MEMBER), false);
        assertThat(m.getRoles()).containsExactlyInAnyOrder(Role.TREASURER, Role.TENANT, Role.FAMILY_MEMBER);
        assertThat(m.isRolesFollowLinks()).isTrue();
        verify(audit).record(eq(AuditAction.ROLES_CHANGED), any(), any(), any(Map.class));
    }

    @Test
    void theLastLinkEndsTheAccessOfAPersonWithNoCommitteeRole() {
        Member m = member(MemberStatus.ACTIVE, true, Role.OWNER);
        service.applyResidentRoles(m.getId(), Set.of(), false);
        assertThat(m.getRoles()).isEmpty();
        assertThat(m.getStatus()).isEqualTo(MemberStatus.DEACTIVATED);
        verify(events).publishEvent(any(AccessEnded.class));
        verify(audit).record(eq(AuditAction.DEACTIVATED), any(), any(), eq(Map.of("reason", "LAST_LINK_ENDED")));
    }

    @Test
    void anAdminWhoMovesOutKeepsHisAccess() {
        Member m = member(MemberStatus.ACTIVE, true, Role.SOCIETY_ADMIN, Role.OWNER);
        service.applyResidentRoles(m.getId(), Set.of(), false);
        assertThat(m.getRoles()).containsExactly(Role.SOCIETY_ADMIN);
        assertThat(m.getStatus()).isEqualTo(MemberStatus.ACTIVE);
        verify(events, never()).publishEvent(any(Object.class));
    }

    @Test
    void anInvitedPersonWhoseOnlyLinkEndsIsDeactivatedToo() {
        Member m = member(MemberStatus.INVITED, true, Role.TENANT);
        service.applyResidentRoles(m.getId(), Set.of(), false);
        assertThat(m.getStatus()).isEqualTo(MemberStatus.DEACTIVATED);
    }

    @Test
    void aF002PersonKeepsHisRolesUntilTheFirstLinkAndThenFollowsTheLinks() {
        Member m = member(MemberStatus.ACTIVE, false, Role.OWNER);
        // same roles as the link gives: nothing changes but the flag, no roles audit row, still active
        service.applyResidentRoles(m.getId(), Set.of(Role.OWNER), false);
        assertThat(m.getRoles()).containsExactly(Role.OWNER);
        assertThat(m.getStatus()).isEqualTo(MemberStatus.ACTIVE);
        assertThat(m.isRolesFollowLinks()).isTrue();
        verify(audit, never()).record(eq(AuditAction.ROLES_CHANGED), any(), any(), any(Map.class));
    }

    @Test
    void aDeactivatedPersonIsActiveAgainOnlyWhenTheAdminConfirmed() {
        Member m = member(MemberStatus.DEACTIVATED, true);
        ReflectionTestUtils.setField(m, "activatedAt", Instant.parse("2026-01-01T00:00:00Z"));
        service.applyResidentRoles(m.getId(), Set.of(Role.OWNER), false);
        assertThat(m.getStatus()).isEqualTo(MemberStatus.DEACTIVATED);
        service.applyResidentRoles(m.getId(), Set.of(Role.OWNER), true);
        assertThat(m.getStatus()).isEqualTo(MemberStatus.ACTIVE);
        verify(audit).record(eq(AuditAction.REACTIVATED), any(), any(), any(Map.class));
    }

    @Test
    void aPersonWhoNeverFinishedTheWelcomeStepGoesBackToInvited() {
        Member m = member(MemberStatus.DEACTIVATED, true);
        service.applyResidentRoles(m.getId(), Set.of(Role.TENANT), true);
        assertThat(m.getStatus()).isEqualTo(MemberStatus.INVITED);
        assertThat(m.getInviteExpiresAt()).isEqualTo(clock.instant().plus(Duration.ofDays(30)));
    }

    @Test
    void theEndPreviewNamesExactlyThePeopleWhoWouldLoseAccess() {
        Member loses = member(MemberStatus.ACTIVE, true, Role.TENANT);
        Member keepsAsAdmin = member(MemberStatus.ACTIVE, true, Role.SOCIETY_ADMIN, Role.OWNER);
        Member keepsOtherLink = member(MemberStatus.ACTIVE, true, Role.OWNER);
        when(members.findAllById(any())).thenReturn(List.of(loses, keepsAsAdmin, keepsOtherLink));
        Set<UUID> result = service.wouldLoseAccess(Map.of(loses.getId(), Set.of(), keepsAsAdmin.getId(), Set.of(), keepsOtherLink.getId(), Set.of(Role.OWNER)));
        assertThat(result).containsExactly(loses.getId());
    }
}
