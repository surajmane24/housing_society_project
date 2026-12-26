package com.hsp.complaint.service;

import com.hsp.common.error.ErrorCode;
import com.hsp.common.error.ForbiddenException;
import com.hsp.common.error.HspException;
import com.hsp.common.error.NotFoundException;
import com.hsp.common.security.CurrentUser;
import com.hsp.common.security.Permission;
import com.hsp.common.security.RolePermissions;
import com.hsp.common.text.SearchText;
import com.hsp.complaint.entity.Complaint;
import com.hsp.complaint.entity.ComplaintAbout;
import com.hsp.complaint.entity.ComplaintStatus;
import com.hsp.complaint.repository.ComplaintRepository;
import com.hsp.flat.service.FlatRecipients;
import com.hsp.flat.service.FlatRecipients.FlatMember;
import com.hsp.people.service.NotificationContacts;
import com.hsp.people.service.NotificationContacts.ContactFacts;
import com.hsp.people.service.ResidenceLookup;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * <b>The one rule who sees which complaint</b> (F-009 C-1, US-5, BR-4). Every door asks here, at every request: both lists, the details, every step,
 * each photo, and later "Open" of the Inbox and the choice of who gets a message. Nothing is remembered between requests: the permissions are those the
 * database gives for this request (ADR-006) and the flats are read now, so an ended link or a lost role counts at once.
 *
 * <p>Nobody else of the raiser's flat sees his complaint: not a co-owner, not the owner of a rented flat, not the family (AC-5.3).
 */
@Component
public class ComplaintVisibility {

    /** How somebody sees a complaint. Which of the two is fixed by the address that was asked, never by the person alone (design R-5). */
    public enum View {
        HANDLER,
        RAISER
    }

    /**
     * What the rule needs to know about a person.
     *
     * @param currentFlats flats he has a current link to; for people who are not the caller only the flat that was asked about
     * @param hasFlat      he has a current link to any flat of the society
     */
    record PersonFacts(UUID memberId, boolean active, Set<Permission> permissions, Set<UUID> currentFlats, boolean hasFlat) {

        PersonFacts(UUID memberId, boolean active, Set<Permission> permissions, Set<UUID> currentFlats) {
            this(memberId, active, permissions, currentFlats, !currentFlats.isEmpty());
        }
    }

    private final ComplaintRepository complaints;
    private final FlatRecipients flats;
    private final NotificationContacts contacts;
    private final ResidenceLookup residences;

    public ComplaintVisibility(ComplaintRepository complaints, FlatRecipients flats, NotificationContacts contacts, ResidenceLookup residences) {
        this.complaints = complaints;
        this.flats = flats;
        this.contacts = contacts;
        this.residences = residences;
    }

    // ---- the rule ----

    /** AC-5.1. A handler who raised it himself is a handler (AC-5.9); whether he may do the steps of the raiser is asked with {@link #isRaiser}. */
    static Optional<View> viewOf(PersonFacts p, Complaint c) {
        if (isHandler(p)) {
            return Optional.of(View.HANDLER);
        }
        return isRaiser(p, c) ? Optional.of(View.RAISER) : Optional.empty();
    }

    static boolean isHandler(PersonFacts p) {
        return p.active() && p.permissions().contains(Permission.COMPLAINTS_MANAGE);
    }

    /** He raised it and still lives there: in the flat of the complaint, or anywhere in the society for a common area. */
    static boolean isRaiser(PersonFacts p, Complaint c) {
        return hasResidentAccess(p) && c.getRaisedByMemberId().equals(p.memberId())
                && (c.getAbout() == ComplaintAbout.COMMON_AREA || p.currentFlats().contains(c.getFlatId()));
    }

    /** May raise complaints and has a list of his own (AC-2.8). */
    static boolean hasResidentAccess(PersonFacts p) {
        return p.active() && p.permissions().contains(Permission.COMPLAINTS_OWN) && p.hasFlat();
    }

    // ---- the caller ----

    /**
     * The current flats of a caller of the resident family.
     *
     * @throws HspException {@code COMPLAINTS_NOT_LINKED}, before any complaint is looked at (R-6)
     */
    @Transactional(readOnly = true)
    public Set<UUID> requireResident(CurrentUser caller) {
        return resident(caller).currentFlats();
    }

    /**
     * May send photos to HSP (AC-3.13): whoever may raise a complaint, and every handler.
     *
     * @throws ForbiddenException neither permission
     * @throws HspException       {@code COMPLAINTS_NOT_LINKED}: a resident without a current flat
     */
    @Transactional(readOnly = true)
    public void requireMayUpload(CurrentUser caller) {
        requireEitherPermission(caller);
        if (!isHandler(callerFacts(caller))) {
            resident(caller);
        }
    }

    /** For the two addresses that both families use; the others name their permission at the endpoint. */
    void requireEitherPermission(CurrentUser caller) {
        if (!caller.can(Permission.COMPLAINTS_OWN) && !caller.can(Permission.COMPLAINTS_MANAGE)) {
            throw new ForbiddenException("The caller has nothing to do with complaints");
        }
    }

    /** @throws NotFoundException the one answer for an unknown complaint, one of another society, and one the caller may not see in this view */
    @Transactional(readOnly = true)
    public Complaint find(CurrentUser caller, UUID id, View view) {
        PersonFacts me = facts(caller, view);
        return visible(complaints.findById(id), me, view);
    }

    /** The same answer with the row locked, for a step. Needs the transaction of the step; the lock of the person, where needed, comes first (D-8). */
    @Transactional(propagation = Propagation.MANDATORY)
    public Complaint findForUpdate(CurrentUser caller, UUID id, View view) {
        // the row first: who the caller is must be true after the waiting, not before it
        Optional<Complaint> locked = complaints.findWithLockById(id);
        PersonFacts me = facts(caller, view);
        if (view == View.RAISER && isHandler(me) && locked.filter(c -> !isRaiser(me, c)).isPresent()) {
            throw new ForbiddenException("The step belongs to the raiser"); // a handler sees this complaint, so "not found" would be untrue (AC-9.8)
        }
        return visible(locked, me, view);
    }

    /** The caller's own complaints that he may see, newest first. @param search null: no search */
    @Transactional(readOnly = true)
    public Page<Complaint> mine(CurrentUser caller, Set<ComplaintStatus> statuses, String search, Pageable page) {
        return complaints.mine(caller.memberId(), requireResident(caller), statuses, search == null ? "%" : SearchText.contains(search), page);
    }

    /** For the limit of AC-15.2: a complaint he cannot see any more, about a flat he left, does not count (design 0.7, A-2, Q30). */
    @Transactional(readOnly = true)
    public long countMineNotClosed(CurrentUser caller) {
        return complaints.countMineNotIn(caller.memberId(), requireResident(caller), ComplaintStatus.CLOSED);
    }

    /** The complaints of the society that fit; the address asks for {@code COMPLAINTS_MANAGE}. */
    @Transactional(readOnly = true)
    public Page<Complaint> all(CurrentUser caller, Specification<Complaint> wanted, Pageable page) {
        if (!isHandler(callerFacts(caller))) {
            throw new ForbiddenException("The caller is no handler");
        }
        return complaints.findAll(wanted, page);
    }

    /** A handler can be the raiser too; then he may also do the steps of the raiser (AC-9.8, R-7). */
    @Transactional(readOnly = true)
    public boolean isRaiser(CurrentUser caller, Complaint complaint) {
        return isRaiser(callerFacts(caller), complaint);
    }

    private static Complaint visible(Optional<Complaint> found, PersonFacts me, View view) {
        return found.filter(c -> view == View.HANDLER ? viewOf(me, c).equals(Optional.of(View.HANDLER)) : isRaiser(me, c))
                .orElseThrow(() -> new NotFoundException("Complaint not found"));
    }

    private PersonFacts facts(CurrentUser caller, View view) {
        return view == View.RAISER ? resident(caller) : callerFacts(caller);
    }

    private PersonFacts resident(CurrentUser caller) {
        PersonFacts me = callerFacts(caller);
        if (!hasResidentAccess(me)) {
            throw new HspException(ErrorCode.COMPLAINTS_NOT_LINKED, "The caller has no current flat link");
        }
        return me;
    }

    /** A person who is not Active has no request at all (ADR-006). */
    private PersonFacts callerFacts(CurrentUser caller) {
        return new PersonFacts(caller.memberId(), true, caller.permissions(), caller.can(Permission.COMPLAINTS_OWN) ? flats.currentFlatIds(caller.memberId()) : Set.of());
    }

    // ---- people who are not the caller ----

    /** Whom a message to the raiser goes to. Whether he may still see the complaint is another question: {@link #viewsOf}. */
    static UUID raiserOf(Complaint c) {
        return c.getRaisedByMemberId();
    }

    /** One complaint and the people who are asked about. */
    record Asked(Complaint complaint, Set<UUID> memberIds) {}

    /** The same rule for these members, as they are now; who may not see the complaint is absent. */
    @Transactional(readOnly = true)
    public Map<UUID, View> viewsOf(Collection<UUID> memberIds, Complaint complaint) {
        return viewsOf(List.of(new Asked(complaint, Set.copyOf(memberIds)))).get(complaint.getId());
    }

    /** For several complaints, by complaint and member. Three reads for any number of complaints and people. */
    @Transactional(readOnly = true)
    Map<UUID, Map<UUID, View>> viewsOf(Collection<Asked> asked) {
        Set<UUID> inFlats = asked.stream().filter(a -> a.complaint().getAbout() == ComplaintAbout.FLAT).map(a -> a.complaint().getFlatId()).collect(Collectors.toSet());
        Set<UUID> people = asked.stream().flatMap(a -> a.memberIds().stream()).collect(Collectors.toSet());
        Set<UUID> ofCommonAreas = asked.stream().filter(a -> a.complaint().getAbout() == ComplaintAbout.COMMON_AREA).flatMap(a -> a.memberIds().stream()).collect(Collectors.toSet());
        Set<FlatMember> linked = flats.currentRelationsBetween(inFlats, people).keySet();
        Set<UUID> anywhere = ofCommonAreas.isEmpty() ? Set.of() : residences.currentFlatLabels(ofCommonAreas).keySet();
        Map<UUID, ContactFacts> members = contacts.contacts(people);
        Map<UUID, Map<UUID, View>> out = new HashMap<>();
        for (Asked a : asked) {
            Complaint c = a.complaint();
            Map<UUID, View> views = out.computeIfAbsent(c.getId(), k -> new HashMap<>());
            for (UUID id : a.memberIds()) {
                ContactFacts member = members.get(id);
                if (member != null) {
                    boolean inFlat = c.getAbout() == ComplaintAbout.FLAT && linked.contains(new FlatMember(c.getFlatId(), id));
                    boolean hasFlat = inFlat || c.getAbout() == ComplaintAbout.COMMON_AREA && anywhere.contains(id);
                    viewOf(new PersonFacts(id, member.isActive(), RolePermissions.of(member.roles()), inFlat ? Set.of(c.getFlatId()) : Set.of(), hasFlat), c).ifPresent(view -> views.put(id, view));
                }
            }
        }
        return out;
    }
}
