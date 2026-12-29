package com.hsp.notification.service;

import com.hsp.common.audit.AuditAction;
import com.hsp.common.audit.AuditLog;
import com.hsp.common.db.AdvisoryLock;
import com.hsp.common.error.ErrorCode;
import com.hsp.common.error.HspException;
import com.hsp.common.limit.SocietyWaits;
import com.hsp.common.security.CurrentUser;
import com.hsp.common.security.Permission;
import com.hsp.common.tenancy.SocietyContext;
import com.hsp.notification.api.Channel;
import com.hsp.notification.delivery.ChannelSenders;
import com.hsp.notification.dto.SocietyNotificationSettingsUpdate;
import com.hsp.notification.dto.SocietyNotificationSettingsView;
import com.hsp.notification.dto.SocietyNotificationSettingsView.NotificationChannelStatus;
import com.hsp.notification.dto.SocietyNotificationSettingsView.SetupState;
import com.hsp.notification.entity.SocietyNotificationSettings;
import com.hsp.notification.repository.SocietyNotificationSettingsRepository;
import com.hsp.people.service.CallerCheck;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Glossary "Society notification settings" (design 5.12): the row of the society, or the defaults when there is none (AC-11.1).
 * The expansion reads the society switches; N13 and N14 (US-11) show and save the five settings with a version and one audit row per
 * changed field (AC-11.2).
 */
@Service
public class SocietyNotificationSettingsService {

    /** What the expansion needs; the defaults when the society never saved its settings. */
    public record Switches(boolean tenantsIncluded, boolean residentBillPayment) {
        public static final Switches DEFAULTS = new Switches(true, true);
    }

    private final SocietyNotificationSettingsRepository settings;
    private final ChannelSenders senders;
    private final AdvisoryLock lock;
    private final SocietyWaits waits;
    private final CallerCheck callers;
    private final AuditLog audit;

    public SocietyNotificationSettingsService(SocietyNotificationSettingsRepository settings, ChannelSenders senders, AdvisoryLock lock, SocietyWaits waits,
            CallerCheck callers, AuditLog audit) {
        this.settings = settings;
        this.senders = senders;
        this.lock = lock;
        this.waits = waits;
        this.callers = callers;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public Switches switches() {
        return settings.findAll().stream().findFirst()
                .map(SocietyNotificationSettingsService::switches).orElse(Switches.DEFAULTS);
    }

    private static Switches switches(SocietyNotificationSettings s) {
        return new Switches(s.isTenantsIncluded(), s.isResidentBillPayment());
    }

    /** N13: the row, or the defaults while the society never saved (AC-11.1). */
    @Transactional(readOnly = true)
    public SocietyNotificationSettingsView get() {
        return view(settings.findAll().stream().findFirst());
    }

    /**
     * N14: one save at a time per society; the caller is checked again after the lock; a version that is not the current one (or a
     * first save when a row exists, or a version for a row that is not there) is {@code CONCURRENT_MODIFICATION}; one audit row per
     * changed field (AC-11.2).
     */
    @Transactional
    public SocietyNotificationSettingsView save(CurrentUser caller, SocietyNotificationSettingsUpdate request) {
        UUID society = SocietyContext.require();
        String key = "notification-settings:" + society;
        waits.lock(society, () -> lock.tryLock(key), () -> lock.lock(key));
        callers.requireStillAllowed(caller, Permission.NOTIFICATION_SETTINGS_MANAGE);
        Optional<SocietyNotificationSettings> existing = settings.findAll().stream().findFirst();
        if (existing.isPresent() != (request.version() != null)) {
            throw new HspException(ErrorCode.CONCURRENT_MODIFICATION, "Settings changed or never saved");
        }
        existing.ifPresent(s -> s.requireVersion(request.version()));
        SocietyNotificationSettings s = existing.orElseGet(SocietyNotificationSettings::new);
        Map<String, Object[]> changes = new LinkedHashMap<>();
        change(changes, "autoDuesReminders", s.isAutoDuesReminders(), request.autoDuesReminders());
        change(changes, "dueSoonDays", (int) s.getDueSoonDays(), request.dueSoonDays());
        change(changes, "overdueRepeatDays", (int) s.getOverdueRepeatDays(), request.overdueRepeatDays());
        change(changes, "tenantsIncluded", s.isTenantsIncluded(), request.tenantsIncluded());
        change(changes, "residentBillPayment", s.isResidentBillPayment(), request.residentBillPayment());
        if (existing.isPresent() && changes.isEmpty()) {
            return view(existing);
        }
        s.setAutoDuesReminders(request.autoDuesReminders());
        s.setDueSoonDays(request.dueSoonDays().shortValue());
        s.setOverdueRepeatDays(request.overdueRepeatDays().shortValue());
        s.setTenantsIncluded(request.tenantsIncluded());
        s.setResidentBillPayment(request.residentBillPayment());
        s = settings.saveAndFlush(s);
        for (Map.Entry<String, Object[]> c : changes.entrySet()) {
            audit.record(AuditAction.NOTIFICATION_SETTINGS_CHANGED, s.getSocietyId(), new AuditLog.Target("notification_settings", s.getId()),
                    Map.of("field", c.getKey(), "from", c.getValue()[0], "to", c.getValue()[1]));
        }
        return view(Optional.of(s));
    }

    private static void change(Map<String, Object[]> changes, String field, Object from, Object to) {
        if (!from.equals(to)) {
            changes.put(field, new Object[] {from, to});
        }
    }

    private SocietyNotificationSettingsView view(Optional<SocietyNotificationSettings> row) {
        NotificationChannelStatus channels = new NotificationChannelStatus(setup(Channel.EMAIL), setup(Channel.PUSH));
        if (row.isEmpty()) {
            return new SocietyNotificationSettingsView(false, SocietyNotificationSettings.DEFAULT_DUE_SOON_DAYS,
                    SocietyNotificationSettings.DEFAULT_OVERDUE_REPEAT_DAYS, true, true, null, channels);
        }
        SocietyNotificationSettings s = row.get();
        return new SocietyNotificationSettingsView(s.isAutoDuesReminders(), s.getDueSoonDays(), s.getOverdueRepeatDays(), s.isTenantsIncluded(),
                s.isResidentBillPayment(), s.getVersion(), channels);
    }

    private SetupState setup(Channel channel) {
        return senders.of(channel).isPresent() ? SetupState.SET_UP : SetupState.NOT_SET_UP;
    }
}
