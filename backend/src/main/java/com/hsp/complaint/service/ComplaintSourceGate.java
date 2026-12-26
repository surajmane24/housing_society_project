package com.hsp.complaint.service;

import static com.hsp.complaint.service.ComplaintNotificationTypes.*;

import com.hsp.complaint.entity.Complaint;
import com.hsp.complaint.repository.ComplaintRepository;
import com.hsp.complaint.service.ComplaintHandlers.Team;
import com.hsp.complaint.service.ComplaintVisibility.Asked;
import com.hsp.complaint.service.ComplaintVisibility.View;
import com.hsp.notification.api.NotificationSourceGate;
import java.util.Collection;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Just before a waiting push about a complaint is sent (D-3, AC-14.9, AC-13.12, B-064): may <b>this person</b> still see it, and is what the message says still
 * true for him? A complaint is private, so the question is asked for each person, in a few reads for the whole batch.
 */
@Component
class ComplaintSourceGate implements NotificationSourceGate {

    private final ComplaintRepository complaints;
    private final ComplaintVisibility visibility;
    private final ComplaintRecipients recipients;

    ComplaintSourceGate(ComplaintRepository complaints, ComplaintVisibility visibility, ComplaintRecipients recipients) {
        this.complaints = complaints;
        this.visibility = visibility;
        this.recipients = recipients;
    }

    @Override
    public Set<String> sourceKinds() {
        return Set.of(COMPLAINT, COMPLAINT_LIST);
    }

    /** About a complaint alone this says little; {@link #closedFor} is what the service asks. */
    @Override
    @Transactional(readOnly = true)
    public Set<UUID> closed(String sourceKind, Collection<UUID> sourceIds) {
        Set<UUID> unknown = new HashSet<>(sourceIds);
        if (sourceKind.equals(COMPLAINT)) {
            complaints.findAllById(sourceIds).forEach(c -> unknown.remove(c.getId()));
        } else {
            unknown.clear();
        }
        return unknown;
    }

    @Override
    @Transactional(readOnly = true)
    public Set<Waiting> closedFor(String sourceKind, Collection<Waiting> waiting) {
        if (sourceKind.equals(COMPLAINT_LIST)) {
            Set<UUID> told = recipients.pastTarget().keySet();
            return waiting.stream().filter(w -> !told.contains(w.memberId())).collect(Collectors.toSet());
        }
        Map<UUID, Complaint> found = complaints.findAllById(waiting.stream().map(Waiting::sourceId).collect(Collectors.toSet())).stream().collect(Collectors.toMap(Complaint::getId, c -> c));
        Map<UUID, Map<UUID, View>> views = visibility.viewsOf(waiting.stream().filter(w -> found.containsKey(w.sourceId()))
                .collect(Collectors.groupingBy(Waiting::sourceId, Collectors.mapping(Waiting::memberId, Collectors.toSet()))).entrySet().stream()
                .map(e -> new Asked(found.get(e.getKey()), e.getValue())).toList());
        Team team = recipients.team();
        return waiting.stream().filter(w -> !found.containsKey(w.sourceId()) || !isOpen(w, found.get(w.sourceId()), views.get(w.sourceId()).get(w.memberId()), team)).collect(Collectors.toSet());
    }

    /** @param view how he sees the complaint now, null: not at all */
    private boolean isOpen(Waiting w, Complaint c, View view, Team team) {
        if (view == null) {
            return false;
        }
        return switch (w.type()) {
            case COMPLAINT_RAISED -> view == View.HANDLER;
            case COMPLAINT_ASSIGNED -> ComplaintRecipients.assignee(c, team).contains(w.memberId());
            case COMPLAINT_SLA_DUE -> ComplaintMessageKeys.readReminder(w.requestKey())
                    .filter(r -> recipients.stillDue(r, c) && ComplaintRecipients.reminded(r.kind(), c, team).contains(w.memberId())).isPresent();
            default -> true;
        };
    }
}
