package com.hsp.people.service;

import com.hsp.common.audit.AuditAction;
import com.hsp.common.audit.AuditLog;
import com.hsp.common.contact.MobileNumber;
import com.hsp.common.error.ErrorCode;
import com.hsp.common.error.HspException;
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
import java.util.EnumSet;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Changes to people. Slice A has the two operations the set-up commands need; the invite, edit, deactivate and the
 * other admin functions of slice B come into this class. The only code (with the profile service) that may use the
 * person repository (build rule, ADR-007).
 */
@Service
public class PeopleCommandService {

    private final PersonRepository persons;
    private final MemberRepository members;
    private final AuditLog audit;
    private final ApplicationEventPublisher events;
    private final Clock clock;
    private final Duration inviteTtl;

    public PeopleCommandService(PersonRepository persons, MemberRepository members, AuditLog audit,
            ApplicationEventPublisher events, Clock clock, @Value("${hsp.auth.invite-ttl}") Duration inviteTtl) {
        this.persons = persons;
        this.members = members;
        this.audit = audit;
        this.events = events;
        this.clock = clock;
        this.inviteTtl = inviteTtl;
    }

    /**
     * The first Society Admin of a new society (AC-4.1): status Invited, role Society Admin, no inviter (the operator's
     * set-up). The society context must already be the new society.
     */
    @Transactional
    public Member createFirstAdmin(String name, MobileNumber mobile) {
        Instant now = clock.instant();
        Person person = persons.save(new Person(name, mobile));
        Member member = members.save(new Member(person, EnumSet.of(Role.SOCIETY_ADMIN), null, MemberStatus.INVITED, null,
                now, now.plus(inviteTtl)));
        return member;
    }

    /**
     * Gives a person a new number (E-6, AC-6.6): the old number stops working, every session of the person ends. The
     * same rules will serve the admin function of slice B. Refused when the person is unknown or the new number belongs
     * to somebody else.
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
        person.setMobile(newMobile);
        persons.saveAndFlush(person);
        audit.record(AuditAction.MOBILE_CHANGED, null, new AuditLog.Target("person", person.getId()),
                Map.of("old", oldMobile.masked(), "new", newMobile.masked()));
        events.publishEvent(new AccessEnded(person.getId(), "MOBILE_CHANGED"));
    }
}
