package com.hsp.complaint.service;

import com.hsp.common.time.BusinessTime;
import com.hsp.complaint.entity.ActorSide;
import com.hsp.complaint.entity.ClosedHow;
import com.hsp.complaint.entity.Complaint;
import com.hsp.complaint.entity.ComplaintCategory;
import com.hsp.complaint.entity.ComplaintEntry;
import com.hsp.complaint.entity.EntryKind;
import com.hsp.complaint.entity.ReminderKind;
import com.hsp.complaint.repository.ComplaintEntryRepository;
import com.hsp.complaint.repository.ComplaintRepository;
import com.hsp.complaint.service.ComplaintClockJob.Batches;
import com.hsp.complaint.service.ComplaintStatusPolicy.Action;
import com.hsp.complaint.store.ComplaintStore;
import com.hsp.complaint.store.ComplaintStore.Due;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.ToIntFunction;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/** The parts of a run of {@link ComplaintClockJob} for the society of this moment. Each says how many complaints it did something for. */
@Component
class ComplaintClockWork {

    /** AC-13.11, in India. */
    private static final LocalTime SUMMARY_AT = LocalTime.of(10, 0);
    private static final Set<ComplaintCategory> REMINDED_THE_DAY_BEFORE = Arrays.stream(ComplaintCategory.values()).filter(ComplaintTargets::remindsDayBefore).collect(Collectors.toUnmodifiableSet());

    private final ComplaintStore store;
    private final ComplaintRepository complaints;
    private final ComplaintEntryRepository entries;
    private final ComplaintAudit audit;
    private final ComplaintNotifications notifications;
    private final ComplaintPhotos photos;
    private final TransactionTemplate tx;
    private final Clock clock;

    ComplaintClockWork(ComplaintStore store, ComplaintRepository complaints, ComplaintEntryRepository entries, ComplaintAudit audit, ComplaintNotifications notifications, ComplaintPhotos photos,
            TransactionTemplate tx, Clock clock) {
        this.store = store;
        this.complaints = complaints;
        this.entries = entries;
        this.audit = audit;
        this.notifications = notifications;
        this.photos = photos;
        this.tx = tx;
        this.clock = clock;
    }

    /** In this order; the name is for the log. */
    Map<String, ToIntFunction<Batches>> parts() {
        Map<String, ToIntFunction<Batches>> parts = new LinkedHashMap<>();
        parts.put("closed", this::close);
        for (ReminderKind kind : ReminderKind.values()) {
            parts.put("reminders " + kind, batches -> remind(kind, batches));
        }
        parts.put("weekly summaries", batches -> weeklySummary());
        parts.put("photos after 12 months", this::deletePhotos);
        return parts;
    }

    private Instant now() {
        return clock.instant().truncatedTo(ChronoUnit.MICROS);
    }

    /** AC-9.5: 7 times 24 hours after "Resolved", also when the raiser lives there no more. */
    private int close(Batches batches) {
        Instant now = now();
        return batches.each(ComplaintClockJob.BATCH, (after, limit) -> store.lockResolvedUntil(now.minus(ComplaintStatusPolicy.CONFIRM_WITHIN), after, limit), Function.identity(),
                ids -> complaints.findAllById(ids).forEach(c -> closeOne(c, now)));
    }

    private void closeOne(Complaint c, Instant now) {
        if (!ComplaintStatusPolicy.allowed(Action.AUTO_CLOSE, c.getStatus(), ActorSide.SYSTEM)) {
            throw new IllegalStateException("The claim gave a complaint that is " + c.getStatus());
        }
        c.close(ClosedHow.AUTO, now);
        ComplaintEntry e = entries.saveAndFlush(ComplaintEntry.by(c, EntryKind.AUTO_CLOSED, now, null, ActorSide.SYSTEM));
        audit.autoClosed(c);
        notifications.statusChanged(c, e);
    }

    /** AC-13.8 to AC-13.10. Who gets it is decided when the message is made; the row of the reminder is what makes it happen once. */
    private int remind(ReminderKind kind, Batches batches) {
        Instant now = now();
        return batches.each(ComplaintClockJob.BATCH, (after, limit) -> switch (kind) {
            case ANSWER_DUE -> store.lockUnanswered(now, after, limit);
            case DUE_TOMORROW -> store.lockDueTomorrow(REMINDED_THE_DAY_BEFORE, now, ComplaintTargetTimes.dueTomorrowBefore(now), after, limit);
            case PAST_TARGET -> store.lockPastTarget(now, after, limit);
        }, Due::complaint, due -> {
            Set<UUID> first = store.addReminders(kind, due.stream().map(Due::complaint).toList(), now);
            notifications.remind(kind, due.stream().filter(d -> first.contains(d.complaint())).toList());
        });
    }

    /** AC-15.5: one complaint per transaction, for each has files to let go. The bytes go with {@code FilePurgeJob}; no message, and the raiser sees the places only. */
    private int deletePhotos(Batches batches) {
        Instant now = now();
        Instant closedBefore = ComplaintTargetTimes.photosGoneIfClosedBefore(now);
        return batches.each(1, (after, limit) -> store.lockWithPhotosClosedBefore(closedBefore, after, limit), Function.identity(), ids -> complaints.findAllById(ids).forEach(c -> {
            int count = photos.expire(c, now);
            entries.saveAndFlush(ComplaintEntry.by(c, EntryKind.PHOTOS_EXPIRED, now, null, ActorSide.SYSTEM).removedPhotos(count));
            audit.photosExpired(c, count);
        }));
    }

    /** AC-13.11: on Monday from 10:00 on, about what was past its target at 10:00; every later run asks for the same message, which is one. */
    private int weeklySummary() {
        ZonedDateTime now = now().atZone(BusinessTime.ASIA_KOLKATA);
        LocalDate monday = now.toLocalDate();
        if (now.getDayOfWeek() != DayOfWeek.MONDAY || now.toLocalTime().isBefore(SUMMARY_AT)) {
            return 0;
        }
        return tx.execute(status -> {
            if (!complaints.existsPastTarget(monday.atTime(SUMMARY_AT).atZone(BusinessTime.ASIA_KOLKATA).toInstant())) {
                return 0;
            }
            notifications.overdueSummary(monday);
            return 1;
        });
    }
}
