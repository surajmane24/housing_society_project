package com.hsp.billing.service;

import com.hsp.notification.api.NotificationService;
import com.hsp.notification.api.Value;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;
import org.springframework.stereotype.Component;

/**
 * F-010 D-4: the dues reminder wording of F-005 US-17, one source. The lines {@code reminder.line1/overdue/oldest/closing} live in
 * {@code notifications*.properties} with the same keys and texts as {@code packages/shared/i18n/locales} (ReminderWordingParityTest);
 * this class and {@code buildReminderText} both reproduce {@code test-fixtures/reminder-text.json} (DuesReminderTextTest,
 * reminderText.test.ts). The text is rendered by the notification Templates, so the preview is exactly what a Recipient reads.
 */
@Component
public class DuesReminderText {

    private final NotificationService notifications;

    public DuesReminderText(NotificationService notifications) {
        this.notifications = notifications;
    }

    /**
     * The Values of one set of figures (a Recipient's own, or the committee's for the preview): the overdue line only above 0.00, the
     * date line only with a date (as {@code buildReminderText}). The society is added by the caller.
     */
    public static Map<String, Value> values(String flat, BigDecimal total, BigDecimal overdue, LocalDate oldestDueDate) {
        Map<String, Value> v = new HashMap<>();
        v.put("flat", Value.text(flat));
        v.put("total", Value.money(total));
        v.put("overdue", overdue != null && overdue.signum() > 0 ? Value.money(overdue) : Value.omit());
        v.put("date", oldestDueDate == null ? Value.omit() : Value.date(oldestDueDate));
        return v;
    }

    /** The reminder text in a language ({@code en}, {@code hi}, {@code mr}; an unapproved language gives English). */
    public String build(String language, String society, String flat, BigDecimal total, BigDecimal overdue, LocalDate oldestDueDate) {
        Map<String, Value> v = values(flat, total, overdue, oldestDueDate);
        v.put("society", Value.text(society));
        return notifications.previewText(BillingNotificationTypes.DUES_REMINDER, language, v);
    }
}
