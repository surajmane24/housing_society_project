package com.hsp.people.service;

import com.hsp.common.audit.AuditAction;
import com.hsp.common.audit.AuditLog;
import com.hsp.common.contact.MobileNumber;
import com.hsp.common.error.ErrorCode;
import com.hsp.common.error.FieldViolation;
import com.hsp.common.error.ForbiddenException;
import com.hsp.common.error.HspException;
import com.hsp.common.error.NotFoundException;
import com.hsp.common.error.ValidationFailedException;
import com.hsp.common.security.CurrentUser;
import com.hsp.common.security.Role;
import com.hsp.people.dto.ChangeMobileRequest;
import com.hsp.people.dto.InviteRequest;
import com.hsp.people.dto.PersonDetails;
import com.hsp.people.dto.UpdatePersonRequest;
import com.hsp.people.entity.Member;
import com.hsp.people.entity.MemberStatus;
import com.hsp.people.entity.Person;
import com.hsp.people.event.AccessEnded;
import com.hsp.people.repository.MemberRepository;
import com.hsp.people.repository.PersonRepository;
import com.hsp.society.service.SocietyService;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Changes to people: the set-up commands of slice A and the admin functions of slice B (design 3.3, 5.5). Every admin
 * function runs in this order: lock the society row, then load the acting admin and check that he is still an active
 * Society Admin, then the target, the version, the rules, the change, the audit row. So two admins who change each other
 * at the same moment are served one after the other (AC-6.5). With the profile service, one of the two classes that may
 * use the person repository (build rule).
 */
@Service
public class PeopleCommandService {

    private final PersonRepository persons;
    private final MemberRepository members;
    private final SocietyService societies;
    private final PeopleQueryService query;
    private final AuditLog audit;
    private final ApplicationEventPublisher events;
    private final Clock clock;
    private final Duration inviteTtl;

    public PeopleCommandService(PersonRepository persons, MemberRepository members, SocietyService societies,
            PeopleQueryService query, AuditLog audit, ApplicationEventPublisher events, Clock clock,
            @Value("${hsp.auth.invite-ttl}") Duration inviteTtl) {
        this.persons = persons;
        this.members = members;
        this.societies = societies;
        this.query = query;
        this.audit = audit;
        this.events = events;
        this.clock = clock;
        this.inviteTtl = inviteTtl;
    }

    // ---- set-up commands (slice A) ----

    /**
     * The first Society Admin of a new society (AC-4.1): status Invited, role Society Admin, no inviter (the operator's
     * set-up). The society context must already be the new society.
     */
    @Transactional
    public Member createFirstAdmin(String name, MobileNumber mobile) {
        Instant now = clock.instant();
        Person person = persons.save(new Person(name, mobile));
        return members.save(new Member(person, EnumSet.of(Role.SOCIETY_ADMIN), null, MemberStatus.INVITED, null,
                now, now.plus(inviteTtl)));
    }

    /**
     * Gives a person a new number (E-6, AC-6.6): the old number stops working, every session of the person ends. The
     * same rules serve the admin function. Refused when the person is unknown or the new number belongs to somebody else.
     */
    @Transactional
    public void changeMobile(MobileNumber oldMobile, MobileNumber newMobile) {
        Person person = persons.findByMobile(oldMobile.e164())
                .orElseThrow(() -> new HspException(ErrorCode.NOT_FOUND, "No person with the old number"));
        if (oldMobile.equals(newMobile)) {
            throw new HspException(ErrorCode.BAD_REQUEST, "The new number is the same as the old one");
        }
        if (persons.findByMobile(newMobile.e164()).isPresent()) {
            throw new HspException(ErrorCode.MOBILE_NOT_AVAILABLE, "The new number belongs to someone else");
        }
        moveNumber(person, oldMobile, newMobile, null);
    }

    private void moveNumber(Person person, MobileNumber oldMobile, MobileNumber newMobile, UUID societyId) {
        person.setMobile(newMobile);
        persons.saveAndFlush(person);
        audit.record(AuditAction.MOBILE_CHANGED, societyId, new AuditLog.Target("person", person.getId()),
                Map.of("old", oldMobile.masked(), "new", newMobile.masked()));
        events.publishEvent(new AccessEnded(person.getId(), "MOBILE_CHANGED"));
    }

    // ---- admin functions (slice B) ----

    /** AC-5.1 to 5.4: a new person with status Invited. */
    @Transactional
    public PersonDetails invite(CurrentUser caller, InviteRequest request) {
        String name = cleanName(request.name());
        String flat = cleanFlat(request.flatLabel(), request.roles());
        MobileNumber mobile = MobileNumber.of(request.mobile());
        Member admin = activeAdmin(caller);
        refuseNumberInUse(mobile, null);
        Instant now = clock.instant();
        Person person = persons.save(new Person(name, mobile));
        Member member = members.saveAndFlush(new Member(person, EnumSet.copyOf(request.roles()), flat, MemberStatus.INVITED,
                admin.getPersonId(), now, now.plus(inviteTtl)));
        audit.record(AuditAction.INVITE, member.getSocietyId(), target(member), Map.of("roles", roleNames(member.getRoles())));
        return query.details(caller, member);
    }

    /** AC-6.2: name, roles and flat label. */
    @Transactional
    public PersonDetails update(CurrentUser caller, UUID id, UpdatePersonRequest request) {
        String name = cleanName(request.name());
        String flat = cleanFlat(request.flatLabel(), request.roles());
        Member admin = activeAdmin(caller);
        Member target = load(id);
        target.requireVersion(request.version());
        Set<Role> newRoles = EnumSet.copyOf(request.roles());
        Set<Role> oldRoles = target.getRoles();
        boolean rolesChanged = !oldRoles.equals(newRoles);
        if (rolesChanged && target.getId().equals(admin.getId())) {
            throw new HspException(ErrorCode.OWN_ACCESS, "An admin cannot change his own roles");
        }
        if (rolesChanged && target.getStatus() == MemberStatus.ACTIVE && target.hasRole(Role.SOCIETY_ADMIN)
                && !newRoles.contains(Role.SOCIETY_ADMIN)) {
            requireAnotherAdmin(target);
        }
        Member m = target;
        members.forceIncrementVersion(m);
        boolean nameChanged = !m.getPerson().getName().equals(name);
        String oldFlat = m.getFlatLabel();
        boolean flatChanged = !java.util.Objects.equals(oldFlat, flat);
        m.getPerson().setName(name);
        m.setRoles(newRoles);
        m.setFlatLabel(flat);
        members.saveAndFlush(m);
        if (rolesChanged) {
            audit.record(AuditAction.ROLES_CHANGED, m.getSocietyId(), target(m),
                    Map.of("from", roleNames(oldRoles), "to", roleNames(newRoles)));
        }
        if (nameChanged) {
            audit.record(AuditAction.PERSON_CHANGED, m.getSocietyId(), target(m), Map.of("field", "name"));
        }
        if (flatChanged) {
            // SEC-27 (BR-16): a change of the flat label alone is recorded too; the labels are not numbers, null means "none"
            Map<String, Object> detail = new java.util.LinkedHashMap<>();
            detail.put("field", "flatLabel");
            detail.put("from", oldFlat);
            detail.put("to", flat);
            audit.record(AuditAction.PERSON_CHANGED, m.getSocietyId(), target(m), detail);
        }
        return query.details(caller, m);
    }

    /** AC-6.6: a new number; every session of the person ends. */
    @Transactional
    public PersonDetails changeMobile(CurrentUser caller, UUID id, ChangeMobileRequest request) {
        MobileNumber mobile = MobileNumber.of(request.mobile());
        Member admin = activeAdmin(caller);
        Member target = load(id);
        target.requireVersion(request.version());
        if (target.getId().equals(admin.getId())) {
            throw new HspException(ErrorCode.OWN_ACCESS, "An admin cannot change his own number");
        }
        MobileNumber old = target.getPerson().getMobile();
        if (old.equals(mobile)) {
            throw new ValidationFailedException("same number", List.of(new FieldViolation("mobile", "validation.invalid")));
        }
        refuseNumberInUse(mobile, target.getPersonId());
        Member m = target;
        members.forceIncrementVersion(m);
        moveNumber(m.getPerson(), old, mobile, m.getSocietyId());
        members.saveAndFlush(m);
        return query.details(caller, m);
    }

    /** AC-6.3 and 6.5: the next request of the person on any device is refused. */
    @Transactional
    public PersonDetails deactivate(CurrentUser caller, UUID id, long version) {
        Member admin = activeAdmin(caller);
        Member target = load(id);
        target.requireVersion(version);
        if (target.getId().equals(admin.getId())) {
            throw new HspException(ErrorCode.OWN_ACCESS, "An admin cannot deactivate himself");
        }
        requireState(target, MemberStatus.ACTIVE);
        if (target.hasRole(Role.SOCIETY_ADMIN)) {
            requireAnotherAdmin(target);
        }
        target.setStatus(MemberStatus.DEACTIVATED);
        members.saveAndFlush(target);
        audit.record(AuditAction.DEACTIVATED, target.getSocietyId(), target(target), Map.of());
        events.publishEvent(new AccessEnded(target.getPersonId(), "DEACTIVATED"));
        return query.details(caller, target);
    }

    /** AC-6.4: the same roles work again. */
    @Transactional
    public PersonDetails reactivate(CurrentUser caller, UUID id, long version) {
        activeAdmin(caller);
        Member target = load(id);
        target.requireVersion(version);
        requireState(target, MemberStatus.DEACTIVATED);
        target.setStatus(MemberStatus.ACTIVE);
        members.saveAndFlush(target);
        audit.record(AuditAction.REACTIVATED, target.getSocietyId(), target(target), Map.of());
        return query.details(caller, target);
    }

    /** AC-5.7: another 30 days (the length is a setting) for an invite that is not used yet, also an expired one. */
    @Transactional
    public PersonDetails renewInvite(CurrentUser caller, UUID id, long version) {
        activeAdmin(caller);
        Member target = load(id);
        target.requireVersion(version);
        requireState(target, MemberStatus.INVITED);
        target.setInviteExpiresAt(clock.instant().plus(inviteTtl));
        members.saveAndFlush(target);
        audit.record(AuditAction.INVITE_RENEWED, target.getSocietyId(), target(target), Map.of());
        return query.details(caller, target);
    }

    /** AC-5.8: member and person are soft-deleted, so the number is free again. */
    @Transactional
    public void cancelInvite(CurrentUser caller, UUID id, long version) {
        activeAdmin(caller);
        Member target = load(id);
        target.requireVersion(version);
        requireState(target, MemberStatus.INVITED);
        Person person = target.getPerson();
        members.delete(target);
        persons.delete(person);
        members.flush();
        audit.record(AuditAction.INVITE_CANCELLED, target.getSocietyId(), target(target), Map.of());
        events.publishEvent(new AccessEnded(person.getId(), "INVITE_CANCELLED"));
    }

    // ---- helpers ----

    /**
     * Locks the society, then checks that the caller is still an active Society Admin (the request was authorised
     * before the lock was free, so the check is made again with fresh data, AC-6.5).
     */
    private Member activeAdmin(CurrentUser caller) {
        societies.lock(caller.societyId());
        Member me = members.findById(caller.memberId()).orElseThrow(() -> new ForbiddenException("The caller is gone"));
        if (me.getStatus() != MemberStatus.ACTIVE || !me.hasRole(Role.SOCIETY_ADMIN)) {
            throw new ForbiddenException("The caller is no longer an active Society Admin");
        }
        return me;
    }

    private Member load(UUID id) {
        return members.findById(id).orElseThrow(() -> new NotFoundException("Person not found"));
    }

    private void requireState(Member m, MemberStatus expected) {
        if (m.getStatus() != expected) {
            throw new HspException(ErrorCode.INVALID_STATE, "Member is " + m.getStatus() + ", expected " + expected);
        }
    }

    /** BR-11: after the change at least one other active Society Admin must remain. */
    private void requireAnotherAdmin(Member target) {
        if (members.countActiveWithRoleExcept(Role.SOCIETY_ADMIN.name(), target.getId()) == 0) {
            throw new HspException(ErrorCode.LAST_ADMIN, "No other active Society Admin");
        }
    }

    /** AC-5.4 and E-4: refused when the number belongs to someone. The own society gets the name, others a neutral text. */
    private void refuseNumberInUse(MobileNumber mobile, UUID exceptPersonId) {
        refuseNumberInUse(mobile, exceptPersonId, false);
    }

    /**
     * With {@code neutral} (a resident adds a family member, F-003 D-1) every existing number gets the same neutral answer, so
     * the caller learns nothing about who is in the society.
     */
    void refuseNumberInUse(MobileNumber mobile, UUID exceptPersonId, boolean neutral) {
        Optional<Person> existing = persons.findByMobile(mobile.e164());
        if (existing.isEmpty() || existing.get().getId().equals(exceptPersonId)) {
            return;
        }
        if (neutral) {
            throw new HspException(ErrorCode.MOBILE_NOT_AVAILABLE, "Number already in HSP (neutral answer)");
        }
        Optional<Member> inMySociety = members.findByPerson_Id(existing.get().getId());
        if (inMySociety.isPresent()) {
            throw new HspException(ErrorCode.MOBILE_IN_USE, "Number already in this society", List.of(), existing.get().getName())
                    .with("existingPersonId", inMySociety.get().getId()).with("existingName", existing.get().getName());
        }
        throw new HspException(ErrorCode.MOBILE_NOT_AVAILABLE, "Number belongs to a person of another society");
    }

    private static String cleanName(String raw) {
        String name = raw == null ? "" : raw.trim();
        if (name.length() < 2 || name.length() > 100) {
            throw new ValidationFailedException("bad name", List.of(new FieldViolation("name", "validation.size")));
        }
        return name;
    }

    /** AC-5.2: a resident role needs a flat label; for committee roles alone it is optional. */
    private static String cleanFlat(String raw, Set<Role> roles) {
        String flat = raw == null ? "" : raw.trim();
        if (flat.length() > 30) {
            throw new ValidationFailedException("flat too long", List.of(new FieldViolation("flatLabel", "validation.size")));
        }
        if (flat.isEmpty()) {
            if (roles.stream().anyMatch(Role::isResident)) {
                throw new ValidationFailedException("flat required", List.of(new FieldViolation("flatLabel", "validation.required")));
            }
            return null;
        }
        return flat;
    }

    private static AuditLog.Target target(Member m) {
        return new AuditLog.Target("member", m.getId());
    }

    private static List<String> roleNames(Set<Role> roles) {
        return roles.stream().map(Enum::name).sorted().collect(Collectors.toList());
    }
}
