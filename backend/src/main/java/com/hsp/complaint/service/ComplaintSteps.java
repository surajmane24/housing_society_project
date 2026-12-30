package com.hsp.complaint.service;

import com.hsp.common.error.ErrorCode;
import com.hsp.common.error.HspException;
import com.hsp.common.security.CurrentUser;
import com.hsp.common.security.Permission;
import com.hsp.common.time.DateText;
import com.hsp.common.web.RequestKeys;
import com.hsp.complaint.entity.ActorSide;
import com.hsp.complaint.entity.Complaint;
import com.hsp.complaint.entity.ComplaintEntry;
import com.hsp.complaint.entity.ComplaintStatus;
import com.hsp.complaint.entity.EntryKind;
import com.hsp.complaint.repository.ComplaintEntryRepository;
import com.hsp.complaint.service.ComplaintStatusPolicy.Action;
import com.hsp.complaint.service.ComplaintVisibility.View;
import com.hsp.people.service.CallerCheck;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;
import org.springframework.context.support.DefaultMessageSourceResolvable;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * The beginning of every write on an existing complaint, in the one right order (design 5.4.2): the row is locked, the caller may see it, a repeated request
 * is recognised, and the caller still has his permission. What follows, the version and the policy, is asked by the service of the step under the same lock, so of
 * two steps at the same moment the second one meets what the first one did.
 */
@Component
class ComplaintSteps {

    private static final Duration HOUR = Duration.ofHours(1);

    /** The header of a request and what it wants; {@code hash} knows the step, the complaint, the person and the content, but no version number (trap 19). */
    record Request(UUID key, String hash) {

        static Request of(String idempotencyKey, String step, UUID complaint, CurrentUser caller, Object... content) {
            return new Request(RequestKeys.parse(idempotencyKey), RequestKeys.sha256(Stream.concat(Stream.of(step, complaint, caller.memberId()), Arrays.stream(content)).toArray()));
        }
    }

    /**
     * @param repeated the same request was done before: answer with the complaint as it is and do nothing
     * @param now      the moment of the step
     */
    record Opened(Complaint complaint, boolean repeated, Instant now, CurrentUser caller, ActorSide side, Request request) {

        /** The line of the history of this step; made after the change, so that a reopening belongs to its new round. */
        ComplaintEntry entry(EntryKind kind) {
            return ComplaintEntry.by(complaint, kind, now, caller.memberId(), side);
        }
    }

    private final ComplaintVisibility visibility;
    private final ComplaintEntryRepository entries;
    private final CallerCheck callers;
    private final ComplaintNotifications notifications;
    private final Clock clock;

    ComplaintSteps(ComplaintVisibility visibility, ComplaintEntryRepository entries, CallerCheck callers, ComplaintNotifications notifications, Clock clock) {
        this.visibility = visibility;
        this.entries = entries;
        this.callers = callers;
        this.notifications = notifications;
        this.clock = clock;
    }

    /** Where the lock of the person is needed too, take it first (trap 7). */
    @Transactional(propagation = Propagation.MANDATORY)
    Opened open(CurrentUser caller, UUID id, View view, Request request) {
        Complaint c = visibility.findForUpdate(caller, id, view);
        boolean repeated = isRepeated(c, caller, request);
        if (!repeated) {
            callers.requireStillAllowed(caller, view == View.HANDLER ? Permission.COMPLAINTS_MANAGE : Permission.COMPLAINTS_OWN);
        }
        return new Opened(c, repeated, clock.instant().truncatedTo(ChronoUnit.MICROS), caller, view == View.HANDLER ? ActorSide.HANDLER : ActorSide.RAISER, request);
    }

    /** Stores the entry with the key of the request. Every step comes through here, so no step that sends a message gets past the limit (B-076). */
    @Transactional(propagation = Propagation.MANDATORY)
    void save(Opened step, ComplaintEntry entry) {
        requireMessageRoom(step, entry);
        entries.saveAndFlush(entry.request(step.request().key(), step.request().hash()));
    }

    /** B-076 (D-4, D-23), under the lock of the complaint: the steps of all handlers together. A refusal rolls the whole step back. */
    private void requireMessageRoom(Opened step, ComplaintEntry entry) {
        Complaint c = step.complaint();
        if (!notifications.sends(c, entry)) {
            return;
        }
        entries.stepsOfHandlers(c.getId(), ComplaintRules.NOTIFYING_HANDLER_KINDS, step.now().minus(HOUR)).stream().filter(e -> notifications.sends(c, e))
                .skip(ComplaintRules.MAX_NOTIFYING_PER_HOUR - 1L).findFirst().ifPresent(oldest -> {
                    Instant next = oldest.getHappenedAt().plus(HOUR);
                    throw new HspException(ErrorCode.COMPLAINT_UPDATE_RATE, "The limit of steps with a message in an hour is reached", List.of(), DateText.dateTime(next))
                            .with("retryAfterSeconds", Duration.between(step.now(), next).toSeconds() + 1);
                });
    }

    /** A second line of the same step; the key is on the first. */
    @Transactional(propagation = Propagation.MANDATORY)
    void saveMore(ComplaintEntry entry) {
        entries.saveAndFlush(entry);
    }

    /** B-075: a text that is kept on the complaint, not in the history, is gone; the requests that brought it are of these kinds. Under the lock of the complaint. */
    @Transactional(propagation = Propagation.MANDATORY)
    void forgetRequests(Complaint c, EntryKind... kinds) {
        entries.withRequest(c.getId(), List.of(kinds)).forEach(ComplaintEntry::forgetRequest);
    }

    /** The key is unique in the society: whatever else it was used for gives one answer that names nothing (A-3). */
    private boolean isRepeated(Complaint c, CurrentUser caller, Request request) {
        Optional<ComplaintEntry> known = entries.findByRequestKey(request.key());
        if (known.isEmpty()) {
            return false;
        }
        ComplaintEntry e = known.get();
        if (!e.getComplaintId().equals(c.getId()) || !caller.memberId().equals(e.getActorMemberId()) || !request.hash().equals(e.getRequestHash())) {
            throw new HspException(ErrorCode.COMPLAINT_ALREADY_SAVED, "The form key was used for something else");
        }
        return true;
    }

    /** AC-8.7: both numbers are compared under the lock. A handler sends {@code stateVersion}, the raiser {@code statusVersion} (trap 16). */
    static void requireVersion(long now, long sent) {
        if (now != sent) {
            throw new HspException(ErrorCode.COMPLAINT_CHANGED, "The complaint was changed after the caller opened it");
        }
    }

    /** AC-8.6. */
    static void requirePossible(Action action, Opened step) {
        ComplaintStatus status = step.complaint().getStatus();
        if (!ComplaintStatusPolicy.allowed(action, status, step.side())) {
            throw new HspException(ErrorCode.COMPLAINT_STEP_NOT_POSSIBLE, action + " is not possible when " + status, List.of(), new DefaultMessageSourceResolvable("complaint.status." + status))
                    .with("complaintStatus", status.name());
        }
    }
}
