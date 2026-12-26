package com.hsp.complaint.service;

import static com.hsp.complaint.service.ComplaintNotificationTypes.*;

import com.hsp.complaint.entity.ActorSide;
import com.hsp.complaint.entity.Complaint;
import com.hsp.complaint.entity.ComplaintEntry;
import com.hsp.complaint.repository.ComplaintEntryRepository;
import com.hsp.complaint.repository.ComplaintRepository;
import com.hsp.complaint.service.ComplaintMessageKeys.Direction;
import com.hsp.notification.api.NotificationAudience;
import com.hsp.notification.api.Recipient;
import com.hsp.notification.api.Value;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Who gets a message about a complaint, decided when it is processed (AC-14.8): only people who may see the complaint at that moment, by the one rule of US-5, and
 * never the person who did it (AC-14.6).
 */
@Component
class ComplaintNotificationAudience implements NotificationAudience {

    private final ComplaintRepository complaints;
    private final ComplaintEntryRepository entries;
    private final ComplaintVisibility visibility;
    private final ComplaintRecipients recipients;

    ComplaintNotificationAudience(ComplaintRepository complaints, ComplaintEntryRepository entries, ComplaintVisibility visibility, ComplaintRecipients recipients) {
        this.complaints = complaints;
        this.entries = entries;
        this.visibility = visibility;
        this.recipients = recipients;
    }

    @Override
    public Set<String> types() {
        return Set.of(COMPLAINT_RAISED, COMPLAINT_ASSIGNED, COMPLAINT_STATUS_CHANGED, COMPLAINT_COMMENT_ADDED, COMPLAINT_SLA_DUE, COMPLAINT_OVERDUE_SUMMARY);
    }

    @Override
    public List<Recipient> refine(AudienceRequest request, List<Recipient> candidates) {
        if (request.type().equals(COMPLAINT_OVERDUE_SUMMARY)) {
            Map<UUID, Long> counts = recipients.pastTarget();
            return candidates.stream().filter(r -> counts.containsKey(r.memberId())).map(r -> r.withValues(Map.of(COUNT, Value.text(counts.get(r.memberId()).toString())))).toList();
        }
        Set<UUID> to = complaints.findById(request.source().id()).map(c -> who(request, c)).orElse(Set.of());
        return candidates.stream().filter(r -> to.contains(r.memberId())).toList();
    }

    private Set<UUID> who(AudienceRequest request, Complaint c) {
        return switch (request.type()) {
            case COMPLAINT_RAISED -> without(recipients.team().all(), ComplaintVisibility.raiserOf(c));
            case COMPLAINT_SLA_DUE -> ComplaintMessageKeys.readReminder(text(request, REMINDER)).filter(r -> recipients.stillDue(r, c))
                    .map(r -> ComplaintRecipients.reminded(r.kind(), c, recipients.team())).orElse(Set.of());
            default -> entries.findById(UUID.fromString(text(request, ENTRY))).map(e -> without(toldAbout(request, c, e), e.getActorMemberId())).orElse(Set.of());
        };
    }

    private Set<UUID> toldAbout(AudienceRequest request, Complaint c, ComplaintEntry e) {
        boolean byRaiser = e.getActorSide() == ActorSide.RAISER;
        return switch (request.type()) {
            // he may have been replaced since
            case COMPLAINT_ASSIGNED -> e.getAssigneeMemberId().equals(c.getAssigneeMemberId()) ? ComplaintRecipients.assignee(c, recipients.team()) : Set.of();
            case COMPLAINT_STATUS_CHANGED -> byRaiser ? inCharge(c) : raiser(c);
            case COMPLAINT_COMMENT_ADDED -> {
                if (text(request, TO).equals(Direction.TO_RAISER.name())) {
                    yield raiser(c);
                }
                // the answer of a handler is news for the assignee only, not for everybody (AC-14.5)
                yield byRaiser ? inCharge(c) : without(ComplaintRecipients.assignee(c, recipients.team()), ComplaintVisibility.raiserOf(c));
            }
            default -> throw new IllegalArgumentException("No complaint message " + request.type());
        };
    }

    private Set<UUID> inCharge(Complaint c) {
        return ComplaintRecipients.inCharge(c, recipients.team());
    }

    /** Only while he may see it: a raiser who left the flat gets nothing. */
    private Set<UUID> raiser(Complaint c) {
        return visibility.viewsOf(Set.of(ComplaintVisibility.raiserOf(c)), c).keySet();
    }

    private static Set<UUID> without(Set<UUID> people, UUID who) {
        Set<UUID> out = new HashSet<>(people);
        out.remove(who);
        return out;
    }

    private static String text(AudienceRequest request, String name) {
        return ((Value.Text) request.values().get(name)).text();
    }
}
