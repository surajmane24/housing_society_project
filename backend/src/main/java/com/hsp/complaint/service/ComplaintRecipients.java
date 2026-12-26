package com.hsp.complaint.service;

import com.hsp.complaint.entity.Complaint;
import com.hsp.complaint.entity.ComplaintStatus;
import com.hsp.complaint.entity.ReminderKind;
import com.hsp.complaint.repository.ComplaintRepository;
import com.hsp.complaint.repository.ComplaintRepository.OfAssignee;
import com.hsp.complaint.service.ComplaintHandlers.Team;
import com.hsp.complaint.service.ComplaintMessageKeys.Reminder;
import java.time.Clock;
import java.time.Instant;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/**
 * Which handlers a message about a complaint is for, now (design 8.2). Asked when the message is made and again just before a waiting push is sent, so that both
 * give the same answer. Whether the raiser may still see his complaint: {@link ComplaintVisibility}.
 */
@Component
class ComplaintRecipients {

    private final ComplaintHandlers handlers;
    private final ComplaintRepository complaints;
    private final Clock clock;

    ComplaintRecipients(ComplaintHandlers handlers, ComplaintRepository complaints, Clock clock) {
        this.handlers = handlers;
        this.complaints = complaints;
        this.clock = clock;
    }

    Team team() {
        return handlers.team();
    }

    /** The assignee, or every handler; an assignee who is no handler any more counts as none (AC-7.5). */
    static Set<UUID> inCharge(Complaint c, Team team) {
        return assignee(c, team).isEmpty() ? team.all() : assignee(c, team);
    }

    /** The assignee if there is one now, else nobody. */
    static Set<UUID> assignee(Complaint c, Team team) {
        UUID id = c.getAssigneeMemberId();
        return id != null && team.all().contains(id) ? Set.of(id) : Set.of();
    }

    /** AC-13.8 to AC-13.10. */
    static Set<UUID> reminded(ReminderKind kind, Complaint c, Team team) {
        if (kind != ReminderKind.PAST_TARGET) {
            return inCharge(c, team);
        }
        Set<UUID> out = new HashSet<>(team.admins());
        out.addAll(assignee(c, team));
        return out;
    }

    /**
     * The reason of the reminder still holds (AC-13.12). One about "Solve by" is about that target only: a new target has its own. "No answer yet" exists once per
     * complaint (AC-13.8), so it holds while nobody answered and the time, as it is now, is over.
     */
    boolean stillDue(Reminder r, Complaint c) {
        Instant now = clock.instant();
        if (c.getStatus() != ComplaintStatus.OPEN && c.getStatus() != ComplaintStatus.IN_PROGRESS) {
            return false;
        }
        boolean sameTarget = r.target().getEpochSecond() == c.getSolveBy().getEpochSecond();
        return switch (r.kind()) {
            case ANSWER_DUE -> c.getFirstAnswerAt() == null && c.getAnswerBy().isBefore(now);
            case DUE_TOMORROW -> sameTarget && c.getSolveBy().isAfter(now);
            case PAST_TARGET -> sameTarget && c.getSolveBy().isBefore(now);
        };
    }

    /** AC-13.11: how many complaints past their target each handler is told about: a Society Admin all of the society, another handler his own. Without the zeros. */
    Map<UUID, Long> pastTarget() {
        Team team = team();
        List<OfAssignee> rows = complaints.countPastTargetByAssignee(clock.instant());
        long all = rows.stream().mapToLong(OfAssignee::getCount).sum();
        Map<UUID, Long> own = rows.stream().filter(r -> r.getAssignee() != null).collect(Collectors.toMap(OfAssignee::getAssignee, OfAssignee::getCount));
        Map<UUID, Long> out = new HashMap<>();
        for (UUID handler : team.all()) {
            long count = team.admins().contains(handler) ? all : own.getOrDefault(handler, 0L);
            if (count > 0) {
                out.put(handler, count);
            }
        }
        return out;
    }
}
