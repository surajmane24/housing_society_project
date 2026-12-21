package com.hsp.notification.service;

import com.hsp.notification.entity.SocietyNotificationSettings;
import com.hsp.notification.repository.SocietyNotificationSettingsRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Glossary "Society notification settings" (design 5.12): the row of the society, or the defaults when there is none (AC-11.1).
 * Slice A reads them for the society switches of the expansion; the endpoints N13, N14 come with T-D2.
 */
@Service
public class SocietyNotificationSettingsService {

    /** What the expansion needs; the defaults when the society never saved its settings. */
    public record Switches(boolean tenantsIncluded, boolean residentBillPayment) {
        public static final Switches DEFAULTS = new Switches(true, true);
    }

    private final SocietyNotificationSettingsRepository settings;

    public SocietyNotificationSettingsService(SocietyNotificationSettingsRepository settings) {
        this.settings = settings;
    }

    @Transactional(readOnly = true)
    public Switches switches() {
        return settings.findAll().stream().findFirst()
                .map(SocietyNotificationSettingsService::switches).orElse(Switches.DEFAULTS);
    }

    private static Switches switches(SocietyNotificationSettings s) {
        return new Switches(s.isTenantsIncluded(), s.isResidentBillPayment());
    }
}
