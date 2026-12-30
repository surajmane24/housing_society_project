package com.hsp.people.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.hsp.common.audit.AuditLog;
import com.hsp.common.contact.EmailAddress;
import com.hsp.common.contact.MobileNumber;
import com.hsp.common.error.ErrorCode;
import com.hsp.common.error.HspException;
import com.hsp.common.security.CurrentUser;
import com.hsp.common.security.Permission;
import com.hsp.common.security.Role;
import com.hsp.people.dto.UpdatePersonRequest;
import com.hsp.people.entity.Member;
import com.hsp.people.entity.MemberStatus;
import com.hsp.people.entity.Person;
import com.hsp.people.repository.MemberRepository;
import com.hsp.people.repository.PersonRepository;
import com.hsp.society.service.SocietyService;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.EnumSet;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * Rules of the people services that the database tests cannot reach: BR-11 (a society keeps one active Society Admin) is
 * a second guard behind "an admin cannot change himself", so with a normal caller it cannot be triggered through the API.
 */
class PeopleCommandServiceTest {

    private final PersonRepository persons = mock(PersonRepository.class);
    private final MemberRepository members = mock(MemberRepository.class);
    private final SocietyService societies = mock(SocietyService.class);
    private final PeopleQueryService query = mock(PeopleQueryService.class);
    private final AuditLog audit = mock(AuditLog.class);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    private final com.hsp.people.store.AccessDirectory directory = mock(com.hsp.people.store.AccessDirectory.class);
    private final Clock clock = Clock.fixed(Instant.parse("2026-12-12T10:00:00Z"), ZoneOffset.UTC);
    private PeopleCommandService service;
    private final UUID societyId = UUID.randomUUID();
    private Member caller;
    private Member target;
    private CurrentUser user;

    private Member member(Role role, MemberStatus status) {
        Member m = new Member(new Person("Name Here", MobileNumber.of("9876543210"), EmailAddress.of("name@example.in")), EnumSet.of(role), null, status, null, clock.instant(), null);
        ReflectionTestUtils.setField(m, "id", UUID.randomUUID());
        return m;
    }

    @BeforeEach
    void setUp() {
        service = new PeopleCommandService(persons, members, societies, query, audit, events, directory, new LoginAddresses(members, text -> "0".repeat(64), 4), mock(PeopleAdminLimit.class), clock, Duration.ofDays(30));
        caller = member(Role.SOCIETY_ADMIN, MemberStatus.ACTIVE);
        target = member(Role.SOCIETY_ADMIN, MemberStatus.ACTIVE);
        user = new CurrentUser(UUID.randomUUID(), caller.getId(), societyId, UUID.randomUUID(), Set.of(Permission.PEOPLE_DEACTIVATE, Permission.PEOPLE_EDIT));
        when(members.findById(caller.getId())).thenReturn(Optional.of(caller));
        when(members.findById(target.getId())).thenReturn(Optional.of(target));
    }

    @Test
    void theLastActiveAdminCannotBeDeactivated() {
        when(members.countActiveWithRoleExcept(Role.SOCIETY_ADMIN.name(), target.getId())).thenReturn(0L);
        assertThatThrownBy(() -> service.deactivate(user, target.getId(), 0L)).isInstanceOfSatisfying(HspException.class,
                e -> assertThat(e.code()).isEqualTo(ErrorCode.LAST_ADMIN));
        verify(events, never()).publishEvent(any(Object.class));
    }

    @Test
    void theAdminRoleCannotBeTakenFromTheLastActiveAdmin() {
        when(members.countActiveWithRoleExcept(Role.SOCIETY_ADMIN.name(), target.getId())).thenReturn(0L);
        var request = new UpdatePersonRequest("Name Here", Set.of(Role.TREASURER), 0L);
        assertThatThrownBy(() -> service.update(user, target.getId(), request)).isInstanceOfSatisfying(HspException.class,
                e -> assertThat(e.code()).isEqualTo(ErrorCode.LAST_ADMIN));
    }

    @Test
    void aCallerWhoIsNoLongerAnActiveAdminIsRefusedAfterTheLock() {
        caller.setStatus(MemberStatus.DEACTIVATED);
        assertThatThrownBy(() -> service.deactivate(user, target.getId(), 0L)).isInstanceOfSatisfying(HspException.class,
                e -> assertThat(e.code()).isEqualTo(ErrorCode.FORBIDDEN));
        verify(societies).lock(societyId);
    }

    @Test
    void theSocietyIsLockedBeforeAnythingIsRead() {
        when(members.countActiveWithRoleExcept(any(), any())).thenReturn(1L);
        var order = org.mockito.Mockito.inOrder(societies, members);
        service.deactivate(user, target.getId(), 0L);
        order.verify(societies).lock(societyId);
        order.verify(members).findById(caller.getId());
    }
}
