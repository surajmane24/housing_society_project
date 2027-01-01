package com.hsp.people.service;

import com.hsp.common.audit.AuditAction;
import com.hsp.common.audit.AuditLog;
import com.hsp.common.contact.EmailAddress;
import com.hsp.common.contact.MobileNumber;
import com.hsp.common.entity.ValuesPerCall;
import com.hsp.common.error.ErrorCode;
import com.hsp.common.error.HspException;
import com.hsp.common.error.NotFoundException;
import com.hsp.common.security.CurrentUser;
import com.hsp.common.security.Role;
import com.hsp.people.entity.Member;
import com.hsp.people.entity.MemberStatus;
import com.hsp.people.entity.Person;
import com.hsp.people.event.AccessEnded;
import com.hsp.people.mapper.PeopleMapper;
import com.hsp.people.repository.MemberRepository;
import com.hsp.people.repository.PersonRepository;
import com.hsp.people.store.AccessDirectory;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Collection;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * The one place that changes the roles and the status of a person because of flat links (ADR-009, BR-8, BR-11). The flat module
 * calls it from {@code LinkCommandService}, in the transaction of the link change and after the link is flushed. Nothing else may
 * call {@code Member.setRoles}, {@code setStatus} or {@code setRolesFollowLinks} outside {@code com.hsp.people.service} (build rule
 * G-F3-2). Gives the flat module names and masked numbers (it never touches a {@code Person}, build rule).
 *
 * <p>Roles stay stored in {@code society_member.roles}: the login check reads the same row as before. A person's roles are the
 * committee roles he has (set by hand) plus the resident roles of his current links.
 */
@Service
public class ResidentAccessService {

    private static final Set<Role> COMMITTEE = EnumSet.of(Role.SOCIETY_ADMIN, Role.TREASURER, Role.COMMITTEE_MEMBER);

    /** A member the flat module may link, with the name for messages. */
    public record MemberRef(UUID memberId, String name, boolean invited) {}

    /** What the flat screens show of a person; {@code mobile} is null unless the caller may see full numbers. */
    public record MemberSummary(UUID memberId, String name, String maskedMobile, String mobile, String status) {}

    /** A person with a resident role set by hand who is not yet governed by flat links (US-10); the number is masked. */
    public record UnlinkedResident(UUID memberId, long version, String name, String maskedMobile, List<String> roles, String legacyFlatLabel) {}

    private final MemberRepository members;
    private final PersonRepository persons;
    private final PeopleCommandService commands;
    private final AuditLog audit;
    private final ApplicationEventPublisher events;
    private final AccessDirectory directory;
    private final LoginAddresses addresses;
    private final PeopleAdminLimit limit;
    private final Clock clock;
    private final Duration inviteTtl;

    public ResidentAccessService(MemberRepository members, PersonRepository persons, PeopleCommandService commands, AuditLog audit,
            ApplicationEventPublisher events, AccessDirectory directory, LoginAddresses addresses, PeopleAdminLimit limit, Clock clock,
            @Value("${hsp.auth.invite-ttl}") Duration inviteTtl) {
        this.members = members;
        this.persons = persons;
        this.commands = commands;
        this.audit = audit;
        this.events = events;
        this.directory = directory;
        this.addresses = addresses;
        this.limit = limit;
        this.clock = clock;
        this.inviteTtl = inviteTtl;
    }

    /**
     * A new person for a flat, invited as in F-002 (status Invited, 30 days, no message, BR-17) with the resident role of the link.
     * An existing number is refused: the admin gets the name of the person in his society (to use him instead), a resident
     * ({@code neutral}) and everybody for a number of another society get the neutral answer (F-003 D-1, E-4).
     * The number is looked at before the address (F-025 BR-11), so the answer about a number is the same as before.
     *
     * @param emailField where the address is in the request, for a refusal by the sharing rules
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public MemberRef inviteResident(CurrentUser caller, String name, MobileNumber mobile, EmailAddress email, String emailField, Role residentRole,
            boolean neutral) {
        if (!residentRole.isResident()) {
            throw new IllegalArgumentException("Not a resident role: " + residentRole);
        }
        if (!neutral) {
            limit.takeOnFlat(caller); // F-025 AC-12.7, B-116: every number that is looked at counts, whatever becomes of the request; a resident has his own limit (com.hsp.flat, FamilyAddLimit)
        }
        try {
            commands.refuseNumberInUse(mobile, null, neutral);
            addresses.check(email, null, Set.of(residentRole), emailField);
        } catch (HspException e) {
            if (!neutral) {
                limit.refusedOnFlat(caller, PeopleAdminLimit.Kind.INVITE, e);
            }
            throw e;
        }
        Instant now = clock.instant();
        Person person = persons.save(new Person(name.strip(), mobile, email));
        Member member = new Member(person, EnumSet.of(residentRole), null, MemberStatus.INVITED, caller.personId(), now, now.plus(inviteTtl));
        member.setRolesFollowLinks(true);
        member = members.saveAndFlush(member);
        audit.record(AuditAction.INVITE, member.getSocietyId(), new AuditLog.Target("member", member.getId()),
                Map.of("roles", List.of(residentRole.name()), "via", "flat", "path", neutral ? "FAMILY" : "ADMIN", "emailHash", addresses.hash(email)));
        return new MemberRef(member.getId(), person.getName(), true);
    }

    /** Why a resident may not add a family member with this number and address, not thrown (F-025 AC-12.8); in the order and with the neutral answers of {@link #inviteResident}. */
    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<HspException> familyRefusal(MobileNumber mobile, EmailAddress email, String emailField) {
        return commands.numberRefusal(mobile, null, true).or(() -> addresses.refused(email, null, Set.of(Role.FAMILY_MEMBER), emailField));
    }

    /**
     * For the import only (F-003 T-31): invites a person without the per-person check of the number and without a flush, so 5,000 people
     * are saved in batches. The caller has checked every number and address (LoginAddresses.uses) under the society lock and flushes once at the end.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public MemberRef inviteResidentUnchecked(CurrentUser caller, String name, MobileNumber mobile, EmailAddress email, Role residentRole) {
        Instant now = clock.instant();
        Person person = persons.save(new Person(name.strip(), mobile, email));
        Member member = new Member(person, EnumSet.of(residentRole), null, MemberStatus.INVITED, caller.personId(), now, now.plus(inviteTtl));
        member.setRolesFollowLinks(true);
        member = members.save(member);
        audit.record(AuditAction.INVITE, caller.societyId(), new AuditLog.Target("member", member.getId()),
                Map.of("roles", List.of(residentRole.name()), "via", "import", "path", "IMPORT", "emailHash", addresses.hash(email)));
        return new MemberRef(member.getId(), person.getName(), true);
    }

    /** The member of this society to link; a deactivated one needs the admin's confirmation (BR-11, Q7). 404 for any other id. */
    @Transactional(propagation = Propagation.MANDATORY)
    public MemberRef requireLinkable(UUID memberId, boolean reactivate) {
        Member member = members.findById(memberId).orElseThrow(() -> new NotFoundException("Person not found"));
        if (member.getStatus() == MemberStatus.DEACTIVATED && !reactivate) {
            throw new HspException(ErrorCode.REACTIVATION_NEEDED, "The person is deactivated", List.of(), member.getPerson().getName())
                    .with("existingName", member.getPerson().getName()).with("existingPersonId", member.getId());
        }
        return new MemberRef(member.getId(), member.getPerson().getName(), false);
    }

    /**
     * Sets the resident roles of a person to those of his current links, keeping the committee roles (BR-8). Runs in the
     * transaction of the link change, after the link was flushed. An empty result for an Active or Invited person ends his access
     * (BR-11): status Deactivated, an audit row and {@link AccessEnded}, so his sessions end with the next request. A Deactivated
     * person who gets a role back is Active again (Invited again with a new period when he never finished the welcome step) when
     * {@code reactivate} says the admin confirmed it.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void applyResidentRoles(UUID memberId, Set<Role> residentRoles, boolean reactivate) {
        Member m = members.findById(memberId).orElseThrow(() -> new NotFoundException("Person not found"));
        Set<Role> oldRoles = m.getRoles();
        Set<Role> newRoles = EnumSet.noneOf(Role.class);
        oldRoles.stream().filter(COMMITTEE::contains).forEach(newRoles::add);
        newRoles.addAll(residentRoles);
        boolean changed = !oldRoles.equals(newRoles) || !m.isRolesFollowLinks();
        if (!changed && !(reactivate && m.getStatus() == MemberStatus.DEACTIVATED && !newRoles.isEmpty())) {
            return;
        }
        m.setRoles(newRoles);
        m.setRolesFollowLinks(true);
        MemberStatus before = m.getStatus();
        boolean ended = false;
        boolean reactivated = false;
        if (newRoles.isEmpty() && (before == MemberStatus.ACTIVE || before == MemberStatus.INVITED)) {
            m.setStatus(MemberStatus.DEACTIVATED);
            ended = true;
        } else if (before == MemberStatus.DEACTIVATED && !newRoles.isEmpty() && reactivate) {
            reactivated = true;
            addresses.checkStored(m, newRoles); // F-025 N-8: others may use his address now
            if (m.getActivatedAt() == null) {
                m.setStatus(MemberStatus.INVITED);
                m.setInviteExpiresAt(clock.instant().plus(inviteTtl));
            } else {
                m.setStatus(MemberStatus.ACTIVE);
            }
        }
        members.saveAndFlush(m);
        AuditLog.Target target = new AuditLog.Target("member", m.getId());
        if (!oldRoles.equals(newRoles)) {
            audit.record(AuditAction.ROLES_CHANGED, m.getSocietyId(), target,
                    Map.of("from", roleNames(oldRoles), "to", roleNames(newRoles), "via", "flat links"));
        }
        if (ended) {
            audit.record(AuditAction.DEACTIVATED, m.getSocietyId(), target, Map.of("reason", "LAST_LINK_ENDED"));
            events.publishEvent(new AccessEnded(m.getPersonId(), "LAST_LINK_ENDED"));
        }
        if (reactivated) {
            audit.record(AuditAction.REACTIVATED, m.getSocietyId(), target, Map.of("reason", "LINKED_AGAIN"));
        }
    }

    /** The people who would lose access if their resident roles became these (the same rule as {@link #applyResidentRoles}, no change). */
    @Transactional(readOnly = true)
    public Set<UUID> wouldLoseAccess(Map<UUID, Set<Role>> residentRolesAfter) {
        Set<UUID> losing = new HashSet<>();
        for (Member m : members.findAllById(residentRolesAfter.keySet())) {
            boolean hasCommittee = m.getRoles().stream().anyMatch(COMMITTEE::contains);
            boolean live = m.getStatus() == MemberStatus.ACTIVE || m.getStatus() == MemberStatus.INVITED;
            if (live && !hasCommittee && residentRolesAfter.get(m.getId()).isEmpty()) {
                losing.add(m.getId());
            }
        }
        return losing;
    }

    /** Name, numbers and status of people for the flat screens, in one query for each 1,000 of them. A person of another society is simply absent. */
    @Transactional(readOnly = true)
    public Map<UUID, MemberSummary> summaries(Collection<UUID> memberIds, boolean mayViewMobile) {
        Map<UUID, MemberSummary> out = new LinkedHashMap<>();
        if (memberIds.isEmpty()) {
            return out;
        }
        Instant now = clock.instant();
        List<UUID> ids = List.copyOf(new HashSet<>(memberIds));
        for (int from = 0; from < ids.size(); from += ValuesPerCall.MOST) {
            for (Member m : members.findWithPersonByIdIn(ids.subList(from, Math.min(ids.size(), from + ValuesPerCall.MOST)))) {
                MobileNumber mobile = m.getPerson().getMobile();
                out.put(m.getId(), new MemberSummary(m.getId(), m.getPerson().getName(), mobile.masked(), mayViewMobile ? mobile.e164() : null,
                        PeopleMapper.status(m, now)));
            }
        }
        return out;
    }

    /** What the import learns about a number: a member of this society (with his status), or {@code memberId == null} for a person of another society. */
    public record KnownNumber(UUID memberId, String name, String status) {}

    /**
     * The numbers (E.164) of the list that are in HSP: the key is the number. A member of this society has his id, name and status; a
     * number of another society has no id and no name, so the import can refuse it with the neutral text (F-002 E-4). Numbers of nobody
     * are not in the answer. At most 1,000 numbers go in each query.
     */
    @Transactional(readOnly = true)
    public Map<String, KnownNumber> knownNumbers(Collection<String> e164Numbers) {
        Map<String, KnownNumber> out = new HashMap<>();
        List<String> all = new java.util.ArrayList<>(new java.util.LinkedHashSet<>(e164Numbers));
        Instant now = clock.instant();
        for (int from = 0; from < all.size(); from += 1000) {
            List<String> chunk = all.subList(from, Math.min(all.size(), from + 1000));
            List<Person> people = persons.findByMobileIn(chunk);
            Map<UUID, Member> byPerson = new HashMap<>();
            if (!people.isEmpty()) {
                members.findByPerson_IdIn(people.stream().map(Person::getId).toList()).forEach(m -> byPerson.put(m.getPerson().getId(), m));
            }
            for (Person p : people) {
                Member m = byPerson.get(p.getId());
                out.put(p.getMobile().e164(), m == null ? new KnownNumber(null, null, null) : new KnownNumber(m.getId(), p.getName(), PeopleMapper.status(m, now)));
            }
            // F-024: the people of this society are all that row-level security shows; the rest of the chunk is asked through the
            // narrow function, which answers only which numbers are taken (the import refuses them with the neutral text)
            List<String> rest = chunk.stream().filter(n -> !out.containsKey(n)).toList();
            if (!rest.isEmpty()) {
                directory.mobilesInUse(rest).forEach(n -> out.put(n, new KnownNumber(null, null, null)));
            }
        }
        return out;
    }

    /** The member of this society with this number, if any (a person of another society is not found). */
    @Transactional(readOnly = true)
    public java.util.Optional<UUID> findMemberIdByMobile(MobileNumber mobile) {
        return persons.findByMobile(mobile.e164()).flatMap(p -> members.findByPerson_Id(p.getId())).map(Member::getId);
    }

    /** True when the person has a resident role set by hand and is not yet governed by links (the "Not linked" set, AC-10.5). */
    @Transactional(readOnly = true)
    public Map<UUID, Boolean> followsLinks(Collection<UUID> memberIds) {
        Map<UUID, Boolean> out = new HashMap<>();
        for (Member m : members.findAllById(new HashSet<>(memberIds))) {
            out.put(m.getId(), m.isRolesFollowLinks());
        }
        return out;
    }

    /** AC-10.1, 10.5: the people with a resident role and no link yet, by name. The paging and the sort come from the caller. */
    @Transactional(readOnly = true)
    public com.hsp.common.paging.PageResponse<UnlinkedResident> unlinkedResidents(com.hsp.common.paging.PageQuery page) {
        var pageable = page.toPageable(Map.of("name", "person.name"), org.springframework.data.domain.Sort.by("person.name"), "id");
        var found = members.search("", 2, 0, clock.instant(), "", "", EmailAddress.SQL_FORMAT, "", "", "", pageable);
        return com.hsp.common.paging.PageResponse.of(found, ResidentAccessService::unlinked);
    }

    /** One person for the confirmation: 404 when unknown, 409 when his version changed or he is linked already (nothing is saved then). */
    @Transactional(readOnly = true)
    public UnlinkedResident requireUnlinked(UUID memberId, long version) {
        Member m = members.findById(memberId).orElseThrow(() -> new NotFoundException("Person not found"));
        m.requireVersion(version);
        if (m.isRolesFollowLinks()) {
            throw new HspException(ErrorCode.ALREADY_LINKED, "The person is already linked to a flat");
        }
        return unlinked(m);
    }

    private static UnlinkedResident unlinked(Member m) {
        List<String> roles = m.getRoles().stream().filter(Role::isResident).map(Enum::name).sorted().collect(Collectors.toList());
        return new UnlinkedResident(m.getId(), m.getVersion(), m.getPerson().getName(), m.getPerson().getMobile().masked(), roles, m.getFlatLabel());
    }

    private static List<String> roleNames(Set<Role> roles) {
        return roles.stream().map(Enum::name).sorted().collect(Collectors.toList());
    }
}
