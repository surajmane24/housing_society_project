package com.hsp.complaint.service;

import com.hsp.common.paging.FlatLabelOrder;
import com.hsp.complaint.dto.HandlerActions;
import com.hsp.complaint.dto.HandlerComplaintListItem;
import com.hsp.complaint.dto.HandlerComplaintView;
import com.hsp.complaint.dto.HandlerEntry;
import com.hsp.complaint.dto.HandlerPerson;
import com.hsp.complaint.dto.HandlerRaiser;
import com.hsp.complaint.dto.HandlerRaiserFlat;
import com.hsp.complaint.entity.ActorSide;
import com.hsp.complaint.entity.Complaint;
import com.hsp.complaint.entity.ComplaintAbout;
import com.hsp.complaint.entity.ComplaintEntry;
import com.hsp.complaint.entity.ComplaintStatus;
import com.hsp.complaint.repository.ComplaintEntryRepository;
import com.hsp.complaint.repository.ComplaintPhotoRepository;
import com.hsp.complaint.service.ComplaintPhotos.Places;
import com.hsp.complaint.service.ComplaintStatusPolicy.Action;
import com.hsp.flat.entity.LinkRelation;
import com.hsp.flat.service.FlatRecipients;
import com.hsp.people.service.NotificationContacts;
import com.hsp.people.service.NotificationContacts.ContactFacts;
import java.time.Clock;
import java.time.Instant;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.stereotype.Component;

/** Builds what a handler gets (AC-6.1, AC-6.5): the whole timeline and the names. Never a mobile number or an e-mail address (AC-6.6). */
@Component
class HandlerComplaintViews {

    /** For a person whose record is gone; as in notices. */
    private static final String UNKNOWN = "Unknown";

    private final ComplaintEntryRepository entries;
    private final ComplaintPhotoRepository photoRows;
    private final ComplaintPhotos photos;
    private final ComplaintHandlers handlers;
    private final NotificationContacts contacts;
    private final FlatRecipients flats;
    private final Clock clock;

    HandlerComplaintViews(ComplaintEntryRepository entries, ComplaintPhotoRepository photoRows, ComplaintPhotos photos, ComplaintHandlers handlers, NotificationContacts contacts,
            FlatRecipients flats, Clock clock) {
        this.entries = entries;
        this.photoRows = photoRows;
        this.photos = photos;
        this.handlers = handlers;
        this.contacts = contacts;
        this.flats = flats;
        this.clock = clock;
    }

    /** In the order given; the same number of reads for one and for a hundred. */
    List<HandlerComplaintListItem> listItems(List<Complaint> page) {
        Set<UUID> now = handlers.current().keySet();
        Names names = names(page.stream().flatMap(c -> Stream.of(c.getRaisedByMemberId(), c.getAssigneeMemberId())));
        Map<UUID, String> labels = flats.labels(page.stream().map(Complaint::getFlatId).filter(Objects::nonNull).toList());
        Instant at = clock.instant();
        return page.stream().map(c -> new HandlerComplaintListItem(c.getId(), c.getNumber(), c.getCategory(), c.getTitle(), c.getAbout(), label(labels, c), c.getPlace(), c.getStatus(),
                c.getClosedHow(), c.getRaisedAt(), c.getLastPublicAt(), names.person(c.getRaisedByMemberId()), assignee(c, now, names), wasAssignedTo(c, now, names), c.getSolveBy(), pastTarget(c, at),
                c.getCommentCount(), c.getRatingStars())).toList();
    }

    /**
     * @param isRaiser the caller raised it himself and may do the steps of the raiser
     * @param me       who asks: only for "this photo is mine"
     */
    HandlerComplaintView view(Complaint c, boolean isRaiser, UUID me) {
        Places places = photos.places(photoRows.allPhotos(c.getId()), me);
        List<ComplaintEntry> timeline = entries.fullTimeline(c.getId());
        Set<UUID> now = handlers.current().keySet();
        Names names = names(Stream.concat(Stream.of(c.getRaisedByMemberId(), c.getAssigneeMemberId(), c.getAssignedByMemberId()),
                timeline.stream().flatMap(e -> Stream.of(e.getActorMemberId(), e.getAssigneeMemberId()).filter(Objects::nonNull))));
        boolean assigned = c.getAssigneeMemberId() != null && now.contains(c.getAssigneeMemberId());
        Instant at = clock.instant();
        return new HandlerComplaintView(c.getId(), c.getNumber(), c.getCategory(), c.getAbout(), c.getFlatId(), label(labels(c), c), c.getPlace(), c.getPlaceRemovedAt(), c.getTitle(), c.getTitleRemovedAt(),
                c.getDescription(), c.getDescriptionRemovedAt(), c.getStatus(), c.getClosedHow(), c.getClosedAt(), c.getRaisedAt(), c.getLastPublicAt(), c.getStateVersion(), ResidentComplaintViews.statusVersion(c),
                ResidentComplaintViews.reopenedTimes(c), ResidentComplaintViews.confirmUntil(c), places.ofComplaint(), ResidentComplaintViews.rating(c), raiser(c, names), assignee(c, now, names),
                wasAssignedTo(c, now, names), assigned ? names.person(c.getAssignedByMemberId()) : null, assigned ? c.getAssignedAt() : null, c.getWorkGivenTo(), c.getAnswerBy(), c.getFirstAnswerAt(),
                answerMet(c, at), c.getSolveBy(), pastTarget(c, at), isRaiser, c.getCommentCount(), c.getNoteCount(), timeline.stream().map(e -> entry(e, names, places)).toList(), actions(c.getStatus()),
                isRaiser ? ResidentComplaintViews.actions(c, at) : null);
    }

    /** AC-7.1: who can be assigned now. */
    List<HandlerPerson> assignable() {
        return handlers.current().entrySet().stream().map(h -> new HandlerPerson(h.getKey(), h.getValue())).toList();
    }

    /** Open or In progress, and the moment has passed (AC-6.4). */
    static boolean pastTarget(Complaint c, Instant now) {
        return (c.getStatus() == ComplaintStatus.OPEN || c.getStatus() == ComplaintStatus.IN_PROGRESS) && now.isAfter(c.getSolveBy());
    }

    /** Null while the time still runs, and when it was closed before the time was over without an answer. */
    static Boolean answerMet(Complaint c, Instant now) {
        if (c.getFirstAnswerAt() != null) {
            return !c.getFirstAnswerAt().isAfter(c.getAnswerBy());
        }
        Instant end = c.getClosedAt() == null ? now : c.getClosedAt();
        return end.isAfter(c.getAnswerBy()) ? false : null;
    }

    private HandlerRaiser raiser(Complaint c, Names names) {
        UUID id = c.getRaisedByMemberId();
        Map<UUID, Set<LinkRelation>> links = flats.currentRelations(id);
        Map<UUID, String> labels = flats.labels(links.keySet());
        List<HandlerRaiserFlat> lines = links.entrySet().stream().filter(l -> labels.containsKey(l.getKey()))
                .flatMap(l -> l.getValue().stream().map(r -> new HandlerRaiserFlat(labels.get(l.getKey()), r)))
                .sorted(Comparator.comparing(HandlerRaiserFlat::label, FlatLabelOrder.NATURAL).thenComparing(HandlerRaiserFlat::relation)).toList();
        return new HandlerRaiser(id, names.of(id), lines, mark(c, names.isActive(id), links.keySet()));
    }

    /** AC-5.6. */
    static HandlerRaiser.Mark mark(Complaint c, boolean active, Set<UUID> currentFlats) {
        if (!active || currentFlats.isEmpty()) {
            return HandlerRaiser.Mark.LEFT_SOCIETY;
        }
        return c.getAbout() == ComplaintAbout.FLAT && !currentFlats.contains(c.getFlatId()) ? HandlerRaiser.Mark.LEFT_FLAT : HandlerRaiser.Mark.NONE;
    }

    private static HandlerPerson assignee(Complaint c, Set<UUID> handlers, Names names) {
        return c.getAssigneeMemberId() != null && handlers.contains(c.getAssigneeMemberId()) ? names.person(c.getAssigneeMemberId()) : null;
    }

    private static String wasAssignedTo(Complaint c, Set<UUID> handlers, Names names) {
        return c.getAssigneeMemberId() == null || handlers.contains(c.getAssigneeMemberId()) ? null : names.of(c.getAssigneeMemberId());
    }

    private static HandlerEntry entry(ComplaintEntry e, Names names, Places places) {
        return new HandlerEntry(e.getId(), e.getKind(), e.getAudience(), e.getHappenedAt(), names.person(e.getActorMemberId()), e.getText(), e.getTextRemovedAt(), e.getRound(), e.getOldCategory(),
                e.getNewCategory(), names.person(e.getAssigneeMemberId()), e.getSolveBy(), e.getTargetMet(), e.getRemovedKind(), e.getRefEntryId(), e.getReason(), e.getRemovedCount(), places.of(e.getId()));
    }

    private static HandlerActions actions(ComplaintStatus status) {
        return new HandlerActions(may(Action.ASSIGN, status), may(Action.WORK_GIVEN_TO, status), may(Action.START, status), may(Action.RESOLVE, status), may(Action.REOPEN, status),
                may(Action.CHANGE_CATEGORY, status), may(Action.COMMENT, status), may(Action.NOTE, status), may(Action.REMOVE, status));
    }

    private static boolean may(Action action, ComplaintStatus status) {
        return ComplaintStatusPolicy.allowed(action, status, ActorSide.HANDLER);
    }

    private Map<UUID, String> labels(Complaint c) {
        return flats.labels(c.getFlatId() == null ? List.of() : List.of(c.getFlatId()));
    }

    private static String label(Map<UUID, String> labels, Complaint c) {
        return c.getFlatId() == null ? null : labels.get(c.getFlatId());
    }

    private Names names(Stream<UUID> members) {
        Collection<UUID> ids = members.filter(Objects::nonNull).collect(Collectors.toSet());
        return new Names(contacts.contacts(ids));
    }

    /** Only the name and "is Active" leave this class. */
    private record Names(Map<UUID, ContactFacts> found) {

        String of(UUID member) {
            ContactFacts m = found.get(member);
            return m == null ? UNKNOWN : m.name();
        }

        HandlerPerson person(UUID member) {
            return member == null ? null : new HandlerPerson(member, of(member));
        }

        boolean isActive(UUID member) {
            ContactFacts m = found.get(member);
            return m != null && m.isActive();
        }
    }
}
