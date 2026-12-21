package com.hsp.billing.service;

import com.hsp.billing.dto.FlatAccount;
import com.hsp.billing.dto.FlatReminderPreview;
import com.hsp.billing.dto.FlatReminderPreview.ChannelWill;
import com.hsp.billing.dto.FlatReminderPreview.ReminderRecipient;
import com.hsp.billing.dto.ReminderSent;
import com.hsp.common.audit.AuditAction;
import com.hsp.common.audit.AuditLog;
import com.hsp.common.db.AdvisoryLock;
import com.hsp.common.error.ErrorCode;
import com.hsp.common.error.HspException;
import com.hsp.common.security.CurrentUser;
import com.hsp.common.security.Permission;
import com.hsp.common.tenancy.SocietyContext;
import com.hsp.flat.entity.LinkRelation;
import com.hsp.notification.api.Channel;
import com.hsp.notification.api.NotificationRequest;
import com.hsp.notification.api.NotificationService;
import com.hsp.notification.api.NotificationService.ChannelPreview;
import com.hsp.notification.api.NotificationService.PreviewRecipient;
import com.hsp.notification.api.Recipient;
import com.hsp.notification.api.RecipientRule;
import com.hsp.notification.api.Source;
import com.hsp.notification.api.SourceKinds;
import com.hsp.notification.api.Value;
import com.hsp.people.service.CallerCheck;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * F-010 US-14 (E1, E2, design 5.8, 5.9): the committee sends the F-005 dues reminder to one flat through HSP. Every Recipient gets his
 * own figures (the audience, AC-14.4, AC-14.5); the preview shows the committee's figures in English (R-11). At most one Dues reminder of
 * any kind per flat per 24 h, counted under the lock {@code dues-reminder:<society>} (BR-13); the same form key again gives the same
 * answer (E-12). One audit row without any text (AC-14.8).
 */
@Service
public class DuesReminderService {

    /** BR-13: one Dues reminder of any kind per flat per 24 h. */
    public static final Duration WINDOW = Duration.ofHours(24);

    private final FlatAccountService accounts;
    private final NotificationService notifications;
    private final DuesReminderText text;
    private final AdvisoryLock lock;
    private final CallerCheck callers;
    private final AuditLog audit;
    private final Clock clock;

    public DuesReminderService(FlatAccountService accounts, NotificationService notifications, DuesReminderText text, AdvisoryLock lock, CallerCheck callers,
            AuditLog audit, Clock clock) {
        this.accounts = accounts;
        this.notifications = notifications;
        this.text = text;
        this.lock = lock;
        this.callers = callers;
        this.audit = audit;
        this.clock = clock;
    }

    /** The lock of every Dues reminder of the society (E2, E4 and the job; trap 12: after the billing lock, never before it). */
    void lockReminders() {
        lock.lock("dues-reminder:" + SocietyContext.require());
    }

    /** The request of a manual reminder to one flat: its Owners and Tenants, each with his own figures (audience). */
    static NotificationRequest.Builder reminder(UUID flatId, String society, String key) {
        return NotificationRequest.of(BillingNotificationTypes.DUES_REMINDER).key(key).flat(flatId).source(Source.of(SourceKinds.FLAT_DUES, flatId))
                .recipients(RecipientRule.flatResidents(flatId, LinkRelation.OWNER, LinkRelation.TENANT)).value("society", Value.text(society));
    }

    /** When a Dues reminder may go to these flats again: the newest counted request + 24 h, per flat (absent = now). */
    Map<UUID, Instant> nextAllowed(List<UUID> flatIds, Instant now) {
        Map<UUID, Instant> out = new LinkedHashMap<>();
        notifications.recentRequests(flatIds, BillingNotificationTypes.DUES_TYPES, now.minus(WINDOW)).forEach((flat, at) -> out.put(flat, at.plus(WINDOW)));
        return out;
    }

    // ---------------------------------------------------------------------------------------------------------- E1

    @Transactional(readOnly = true)
    public FlatReminderPreview preview(UUID flatId) {
        FlatAccount a = accounts.get(flatId);
        Instant now = clock.instant();
        boolean dues = a.totalDues().signum() > 0;
        String textEn = text.build("en", a.societyName(), a.flatLabel(), a.totalDues(), a.overdueAmount(), a.oldestDueDate());
        List<PreviewRecipient> people = dues ? notifications.preview(reminder(flatId, a.societyName(), "preview").build()) : List.of();
        Instant next = nextAllowed(List.of(flatId), now).get(flatId);
        String blocked = !dues ? "NO_DUES" : people.isEmpty() ? "NOBODY" : next != null ? "REMINDED_RECENTLY" : null;
        return new FlatReminderPreview(flatId, a.flatLabel(), a.totalDues(), a.overdueAmount(), a.oldestDueDate(), textEn,
                people.stream().map(DuesReminderService::recipient).toList(), a.lastReminder(), blocked == null, blocked, next);
    }

    private static ReminderRecipient recipient(PreviewRecipient p) {
        String relation = p.relations().contains(LinkRelation.OWNER) ? "OWNER" : "TENANT";
        return new ReminderRecipient(p.name(), relation, true, will(p.channels().get(Channel.PUSH)), will(p.channels().get(Channel.EMAIL)));
    }

    private static ChannelWill will(ChannelPreview c) {
        return c == null ? new ChannelWill(false, "NOT_SET_UP") : new ChannelWill(c.willSend(), c.willSend() ? null : c.reason());
    }

    // ---------------------------------------------------------------------------------------------------------- E2

    @Transactional
    public ReminderSent sendOne(CurrentUser caller, UUID flatId, UUID formKey) {
        lockReminders();
        callers.requireStillAllowed(caller, Permission.DUES_REMIND);
        String key = "flat:" + flatId + ":" + formKey;
        var same = notifications.find(BillingNotificationTypes.DUES_REMINDER, key);
        if (same.isPresent()) {
            return new ReminderSent(same.get().recipients(), same.get().at()); // E-12: the same form again, the same answer
        }
        FlatAccount a = accounts.get(flatId);
        if (a.totalDues().signum() <= 0) {
            throw notAllowed("NO_DUES");
        }
        Instant now = clock.instant();
        Instant next = nextAllowed(List.of(flatId), now).get(flatId);
        if (next != null) {
            throw recently(next, now);
        }
        List<Recipient> reached = notifications.requestNow(reminder(flatId, a.societyName(), key).requestedBy(caller.memberId()).build());
        if (reached.isEmpty()) {
            throw notAllowed("NOBODY"); // rolls the request back: nothing counts against the 24 h
        }
        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("kind", "ONE");
        detail.put("flats", 1);
        detail.put("recipients", reached.size());
        audit.record(AuditAction.DUES_REMINDER_SENT, SocietyContext.require(), new AuditLog.Target("flat", flatId), detail);
        // the stored time (the database keeps microseconds), so the same form again gives exactly the same answer
        return new ReminderSent(reached.size(), notifications.find(BillingNotificationTypes.DUES_REMINDER, key).map(NotificationService.LastRequest::at).orElse(now));
    }

    static HspException notAllowed(String reason) {
        return new HspException(ErrorCode.REMINDER_NOT_ALLOWED, "Dues reminder not allowed: " + reason).with("reason", reason);
    }

    static HspException recently(Instant next, Instant now) {
        return new HspException(ErrorCode.RATE_LIMITED, "Dues reminder sent in the last 24 hours").with("reason", "REMINDED_RECENTLY").with("retryAt", next.toString())
                .with("retryAfterSeconds", Math.max(1, Duration.between(now, next).toSeconds()));
    }
}
