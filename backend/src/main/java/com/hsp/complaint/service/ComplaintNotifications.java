package com.hsp.complaint.service;

import static com.hsp.complaint.service.ComplaintNotificationTypes.*;

import com.hsp.common.tenancy.SocietyContext;
import com.hsp.common.time.BusinessTime;
import com.hsp.complaint.entity.ActorSide;
import com.hsp.complaint.entity.Complaint;
import com.hsp.complaint.entity.ComplaintCategory;
import com.hsp.complaint.entity.ComplaintEntry;
import com.hsp.complaint.entity.EntryKind;
import com.hsp.complaint.entity.ReminderKind;
import com.hsp.complaint.service.ComplaintMessageKeys.Direction;
import com.hsp.complaint.store.ComplaintStore.Due;
import com.hsp.notification.api.NotificationRequest;
import com.hsp.notification.api.NotificationService;
import com.hsp.notification.api.RecipientRule;
import com.hsp.notification.api.Source;
import com.hsp.notification.api.Value;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Asks F-010 for the messages about complaints (F-009 US-14, design 8.2), in the transaction of the step: no step, no message. Who really gets one is decided
 * when the request is processed ({@link ComplaintNotificationAudience}), and once more just before a push goes out ({@link ComplaintSourceGate}).
 *
 * <p>A message holds the number, the category, the kind of event and at most the last day to answer. Nothing a person wrote, no name, no flat and no place is
 * handed over here (AC-14.7). An internal note, an unassignment, "Work given to", a change of category, a removal, a confirmation and a rating make none.
 */
@Component
class ComplaintNotifications {

    private final NotificationService notifications;
    private final ComplaintHandlers handlers;

    ComplaintNotifications(NotificationService notifications, ComplaintHandlers handlers) {
        this.notifications = notifications;
        this.handlers = handlers;
    }

    /** AC-14.2. */
    void raised(Complaint c) {
        send(about(COMPLAINT_RAISED, ComplaintMessageKeys.raised(c.getId()), c.getId(), c.getNumber()).recipients(toHandlers()).value(CATEGORY_NAME, name(c.getCategory()))
                .requestedBy(ComplaintVisibility.raiserOf(c)));
    }

    /** Whether this step of a handler has somebody to tell. The limit of such steps asks the same question (B-076). */
    boolean sends(Complaint c, ComplaintEntry e) {
        if (e.getActorSide() != ActorSide.HANDLER || !ComplaintRules.NOTIFYING_HANDLER_KINDS.contains(e.getKind())) {
            return false;
        }
        if (e.getKind() == EntryKind.ASSIGNED) {
            return !e.getAssigneeMemberId().equals(e.getActorMemberId()); // not to somebody who took it himself (AC-14.3)
        }
        boolean ownComplaint = ComplaintVisibility.raiserOf(c).equals(e.getActorMemberId());
        return !ownComplaint || e.getKind() == EntryKind.COMMENT && tellsAssignee(c, e);
    }

    /** The raiser as the assignee of his own complaint has the message to the raiser already (AC-14.6). */
    private boolean tellsAssignee(Complaint c, ComplaintEntry e) {
        UUID assignee = c.getAssigneeMemberId();
        return assignee != null && !assignee.equals(e.getActorMemberId()) && !assignee.equals(ComplaintVisibility.raiserOf(c)) && handlers.isHandler(assignee);
    }

    /** AC-14.3. */
    void assigned(Complaint c, ComplaintEntry e) {
        if (sends(c, e)) {
            send(of(COMPLAINT_ASSIGNED, c, e).recipients(RecipientRule.persons(e.getAssigneeMemberId())));
        }
    }

    /** AC-14.4: what the raiser did goes to the handlers, everything else to the raiser. */
    void statusChanged(Complaint c, ComplaintEntry e) {
        UUID raiser = ComplaintVisibility.raiserOf(c);
        boolean byRaiser = e.getActorSide() == ActorSide.RAISER;
        if (e.getActorSide() == ActorSide.HANDLER && !sends(c, e)) {
            return; // a handler with his own complaint
        }
        Value lastDay = e.getKind() == EntryKind.RESOLVED ? Value.date(LocalDate.ofInstant(c.getResolvedAt().plus(ComplaintStatusPolicy.CONFIRM_WITHIN), BusinessTime.ASIA_KOLKATA)) : Value.omit();
        send(of(COMPLAINT_STATUS_CHANGED, c, e).recipients(byRaiser ? toHandlers() : RecipientRule.persons(raiser)).value(WHAT, Value.label("complaintEvent." + e.getKind())).value(LAST_DAY, lastDay));
    }

    /**
     * AC-14.5: one message per direction in ten minutes; the first comment asks for it. So nothing is asked for when nobody would get it: it would use up the
     * window of the next comment.
     */
    void commented(Complaint c, ComplaintEntry e) {
        UUID raiser = ComplaintVisibility.raiserOf(c);
        if (e.getActorSide() == ActorSide.RAISER) {
            comment(c, e, Direction.TO_HANDLERS, toHandlers());
            return;
        }
        if (!raiser.equals(e.getActorMemberId())) {
            comment(c, e, Direction.TO_RAISER, RecipientRule.persons(raiser));
        }
        if (tellsAssignee(c, e)) {
            comment(c, e, Direction.TO_HANDLERS, RecipientRule.persons(c.getAssigneeMemberId()));
        }
    }

    private void comment(Complaint c, ComplaintEntry e, Direction to, RecipientRule recipients) {
        send(NotificationRequest.of(COMPLAINT_COMMENT_ADDED).key(ComplaintMessageKeys.comment(c.getId(), to, e.getHappenedAt())).source(Source.of(COMPLAINT, c.getId())).recipients(recipients)
                .value(NUMBER, number(c.getNumber())).value(ENTRY, Value.text(e.getId().toString())).value(TO, Value.text(to.name())).requestedBy(e.getActorMemberId()));
    }

    /** AC-13.8 to AC-13.10, for reminders that were marked as made in this transaction (trap 12). */
    void remind(ReminderKind kind, List<Due> due) {
        notifications.requestAll(due.stream().map(d -> {
            String key = ComplaintMessageKeys.reminder(d.complaint(), kind, d.target());
            return about(COMPLAINT_SLA_DUE, key, d.complaint(), d.number()).recipients(toHandlers()).value(CATEGORY_NAME, name(d.category())).value(WHAT, Value.label("complaintReminder." + kind))
                    .value(REMINDER, Value.text(key)).build();
        }).toList());
    }

    /** AC-13.11: one request for the society; each person gets his own number from the audience. */
    void overdueSummary(LocalDate monday) {
        send(NotificationRequest.of(COMPLAINT_OVERDUE_SUMMARY).key(ComplaintMessageKeys.summary(monday)).source(Source.of(COMPLAINT_LIST, SocietyContext.require())).recipients(toHandlers()));
    }

    /** About one entry; the key is the entry, so the same step is one message. */
    private static NotificationRequest.Builder of(String type, Complaint c, ComplaintEntry e) {
        return about(type, ComplaintMessageKeys.step(c.getId(), e.getId()), c.getId(), c.getNumber()).value(ENTRY, Value.text(e.getId().toString())).requestedBy(e.getActorMemberId());
    }

    private static NotificationRequest.Builder about(String type, String key, UUID complaint, long number) {
        return NotificationRequest.of(type).key(key).source(Source.of(COMPLAINT, complaint)).value(NUMBER, number(number));
    }

    private static Value number(long number) {
        return Value.text(ComplaintNumbers.text(number));
    }

    /** In the language of each reader (AC-14.11). */
    private static Value name(ComplaintCategory category) {
        return Value.label("complaintCategory." + category);
    }

    private static RecipientRule toHandlers() {
        return new RecipientRule.SocietyRoles(ComplaintHandlers.ROLES);
    }

    private void send(NotificationRequest.Builder request) {
        notifications.request(request.build());
    }
}
