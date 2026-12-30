package com.hsp.billing.service;

import com.hsp.billing.dto.BulkReminderFilter;
import com.hsp.billing.dto.BulkReminderPreview;
import com.hsp.billing.dto.BulkReminderResult;
import com.hsp.billing.dto.DuesFilter;
import com.hsp.billing.dto.DuesView;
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
import com.hsp.common.limit.SocietyWaits;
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
import java.time.LocalDate;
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
    private final SocietyWaits waits;
    private final CallerCheck callers;
    private final AuditLog audit;
    private final Clock clock;
    private final DuesListService duesList;
    private final com.hsp.billing.repository.FlatDueRepository flatDues;
    private final com.hsp.society.service.SocietyService societies;

    public DuesReminderService(FlatAccountService accounts, NotificationService notifications, DuesReminderText text, AdvisoryLock lock, SocietyWaits waits, CallerCheck callers,
            AuditLog audit, Clock clock, DuesListService duesList, com.hsp.society.service.SocietyService societies,
            com.hsp.billing.repository.FlatDueRepository flatDues) {
        this.accounts = accounts;
        this.notifications = notifications;
        this.text = text;
        this.lock = lock;
        this.waits = waits;
        this.callers = callers;
        this.audit = audit;
        this.clock = clock;
        this.duesList = duesList;
        this.flatDues = flatDues;
        this.societies = societies;
    }

    /** The lock of every Dues reminder of the society (E2, E4 and the job; trap 12: after the billing lock, never before it). */
    void lockReminders() {
        waits.lock(SocietyContext.require(), () -> lock.tryLock(reminderLock()), () -> lock.lock(reminderLock()));
    }

    private static String reminderLock() {
        return "dues-reminder:" + SocietyContext.require();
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


    // ---------------------------------------------------------------------------------------------------------- E3, E4

    /** AC-15.3: at most 500 flats per bulk action. */
    public static final int MAX_FLATS = 500;

    private Map<UUID, String> listed(BulkReminderFilter f) {
        Map<UUID, String> flats = duesList.flatIds(new DuesFilter(DuesView.DUES, f.wingId(), f.overdue(), f.band(), f.search()));
        if (flats.size() > MAX_FLATS) {
            throw new HspException(ErrorCode.TOO_MANY_FLATS, "More than " + MAX_FLATS + " flats in the list").with("max", MAX_FLATS);
        }
        return flats;
    }

    private String societyName() {
        return societies.letterhead(SocietyContext.require()).name();
    }

    @Transactional(readOnly = true)
    public BulkReminderPreview previewMany(BulkReminderFilter f) {
        Map<UUID, String> flats = listed(f);
        Map<UUID, Instant> next = nextAllowed(List.copyOf(flats.keySet()), clock.instant());
        String society = societyName();
        int recently = 0;
        int nobody = 0;
        int toRemind = 0;
        int people = 0;
        for (UUID flat : flats.keySet()) {
            if (next.containsKey(flat)) {
                recently++;
                continue;
            }
            int n = notifications.preview(reminder(flat, society, "preview").build()).size();
            if (n == 0) {
                nobody++;
            } else {
                toRemind++;
                people += n;
            }
        }
        return new BulkReminderPreview(flats.size(), toRemind, new BulkReminderPreview.ReminderSkips(recently, nobody), people);
    }

    /**
     * E4 (AC-15.2 to AC-15.5): every flat of the list that may get one is reminded, each once (key {@code flat:<id>:<formKey>} under the
     * lock); the same form again reminds nobody twice and writes no second audit row. While another
     * send of the society runs the answer is {@code REMINDERS_BUSY} at once (B-004).
     */
    @Transactional
    public BulkReminderResult sendMany(CurrentUser caller, BulkReminderFilter f) {
        if (f.requestKey() == null) {
            throw new com.hsp.common.error.ValidationFailedException("requestKey missing", List.of(new com.hsp.common.error.FieldViolation("requestKey", "validation.required")));
        }
        if (!lock.tryLock(reminderLock())) {
            throw new HspException(ErrorCode.REMINDERS_BUSY, "Dues reminders of the society are being sent"); // B-004: at once, without holding a connection
        }
        callers.requireStillAllowed(caller, Permission.DUES_REMIND);
        Map<UUID, String> flats = listed(f);
        Instant now = clock.instant();
        Map<UUID, Instant> next = nextAllowed(List.copyOf(flats.keySet()), now);
        String society = societyName();
        int reminded = 0;
        int people = 0;
        int made = 0;
        List<BulkReminderResult.SkippedReminder> skipped = new java.util.ArrayList<>();
        for (var e : flats.entrySet()) {
            UUID flat = e.getKey();
            String key = "flat:" + flat + ":" + f.requestKey();
            var same = notifications.find(BillingNotificationTypes.DUES_REMINDER, key);
            int n;
            if (same.isPresent()) {
                n = same.get().recipients(); // the same form again (AC-15.4)
            } else if (next.containsKey(flat)) {
                skipped.add(new BulkReminderResult.SkippedReminder(flat, e.getValue(), "REMINDED_RECENTLY"));
                continue;
            } else {
                n = notifications.requestNow(reminder(flat, society, key).requestedBy(caller.memberId()).build()).size();
                made++;
            }
            if (n == 0) {
                skipped.add(new BulkReminderResult.SkippedReminder(flat, e.getValue(), "NOBODY"));
                continue;
            }
            reminded++;
            people += n;
        }
        if (made > 0) {
            Map<String, Object> detail = new LinkedHashMap<>();
            detail.put("kind", "BULK");
            detail.put("flats", reminded);
            detail.put("recipients", people);
            audit.record(AuditAction.DUES_REMINDER_SENT, SocietyContext.require(), new AuditLog.Target("dues_list", null), detail);
        }
        return new BulkReminderResult(reminded, people, skipped);
    }

    // ---------------------------------------------------------------------------------------------------------- automatic (job)

    /**
     * Design 8.2, US-16: the automatic Dues reminders of one society for today, inside {@code runAs}; writes requests only (Recipients and
     * amounts at processing, AC-16.6). Overdue: every flat with live overdue dues, on its first overdue day and then every
     * {@code overdueRepeatDays} days (counted in days, so the time of the run does not shift the rhythm), never within 24 h of another
     * Dues reminder (R-3). Due soon: every unpaid bill due in {@code dueSoonDays} days, once per bill, unless the flat had a Dues
     * reminder in the last 24 h or got one in this run. Keys {@code flat:<id>:<date>} and {@code bill:<id>}: a second run the same day
     * writes nothing (AC-16.4). Returns the number of new requests.
     */
    @Transactional
    public int remindAutomatically(LocalDate today) {
        NotificationService.ReminderSettings settings = notifications.reminderSettings();
        if (!settings.autoDuesReminders()) {
            return 0; // AC-16.3: switched Off in the meantime
        }
        lockReminders();
        Instant now = clock.instant();
        String society = societyName();
        List<NotificationRequest> requests = new java.util.ArrayList<>();
        java.util.Set<UUID> remindedNow = new java.util.HashSet<>();

        List<UUID> overdue = List.copyOf(duesList.flatIds(DuesFilter.OVERDUE).keySet());
        Map<UUID, Instant> recent = nextAllowed(overdue, now);
        Instant repeatSince = today.minusDays(settings.overdueRepeatDays() - 1L).atStartOfDay(com.hsp.common.time.BusinessTime.ASIA_KOLKATA).toInstant();
        Map<UUID, Instant> lastOverdue = notifications.recentRequests(overdue, java.util.Set.of(BillingNotificationTypes.DUES_OVERDUE), repeatSince);
        for (UUID flat : overdue) {
            if (recent.containsKey(flat) || lastOverdue.containsKey(flat)) {
                continue;
            }
            requests.add(NotificationRequest.of(BillingNotificationTypes.DUES_OVERDUE).key("flat:" + flat + ":" + today).flat(flat)
                    .source(Source.of(SourceKinds.FLAT_DUES, flat)).recipients(RecipientRule.flatResidents(flat, LinkRelation.OWNER, LinkRelation.TENANT))
                    .value("society", Value.text(society)).build());
            remindedNow.add(flat);
        }

        LocalDate due = today.plusDays(settings.dueSoonDays());
        List<com.hsp.billing.entity.FlatDue> soon = flatDues.openBillDuesOn(com.hsp.billing.entity.DueKind.BILL, due);
        Map<UUID, Instant> recentSoon = nextAllowed(soon.stream().map(com.hsp.billing.entity.FlatDue::getFlatId).distinct().toList(), now);
        for (com.hsp.billing.entity.FlatDue d : soon) {
            if (recentSoon.containsKey(d.getFlatId()) || remindedNow.contains(d.getFlatId())) {
                continue;
            }
            requests.add(NotificationRequest.of(BillingNotificationTypes.DUES_DUE_SOON).key("bill:" + d.getBillId()).flat(d.getFlatId())
                    .source(Source.of(SourceKinds.BILL, d.getBillId())).recipients(RecipientRule.flatResidents(d.getFlatId(), LinkRelation.OWNER, LinkRelation.TENANT))
                    .value("dueDate", Value.date(d.getDueDate())).build());
            remindedNow.add(d.getFlatId());
        }
        return requests.isEmpty() ? 0 : notifications.requestAll(requests);
    }

    static HspException notAllowed(String reason) {
        return new HspException(ErrorCode.REMINDER_NOT_ALLOWED, "Dues reminder not allowed: " + reason).with("reason", reason);
    }

    static HspException recently(Instant next, Instant now) {
        return new HspException(ErrorCode.RATE_LIMITED, "Dues reminder sent in the last 24 hours").with("reason", "REMINDED_RECENTLY").with("retryAt", next.toString())
                .with("retryAfterSeconds", Math.max(1, Duration.between(now, next).toSeconds()));
    }
}
