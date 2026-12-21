package com.hsp.billing.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.hsp.billing.store.BillingSocietyStore;
import com.hsp.common.tenancy.SocietyContext;
import java.lang.reflect.Method;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.scheduling.support.CronExpression;

/** F-010 AC-10.5 and AC-16.5 (design 8.2, D-12): 10:00 India time by default; one failing society never stops the next. */
class DuesReminderJobTest {

    @Test
    void cronIsTenIst() throws Exception {
        Method m = DuesReminderJob.class.getMethod("scheduled");
        Scheduled s = m.getAnnotation(Scheduled.class);
        assertThat(s.zone()).isEqualTo("Asia/Kolkata");
        assertThat(s.cron()).isEqualTo("${hsp.billing.dues-reminder-cron:0 0 10 * * *}");
        var next = CronExpression.parse(DuesReminderJob.DEFAULT_CRON).next(LocalDate.of(2027, 1, 5).atTime(10, 0, 1));
        assertThat(next).isEqualTo(LocalDate.of(2027, 1, 6).atTime(10, 0));
    }

    @Test
    void oneSocietyFailingDoesNotStopTheNext() {
        UUID broken = UUID.randomUUID();
        UUID fine = UUID.randomUUID();
        BillingSocietyStore store = mock(BillingSocietyStore.class);
        when(store.societiesWithAutoDuesReminders()).thenReturn(List.of(broken, fine));
        DuesReminderService reminders = mock(DuesReminderService.class);
        when(reminders.remindAutomatically(any())).thenAnswer(inv -> {
            if (broken.equals(SocietyContext.require())) {
                throw new IllegalStateException("boom");
            }
            return 3;
        });
        Clock clock = Clock.fixed(Instant.parse("2027-01-05T04:30:00Z"), ZoneOffset.UTC);
        Map<UUID, Integer> out = new DuesReminderJob(store, reminders, clock, true).runOnce();
        assertThat(out).containsEntry(broken, -1).containsEntry(fine, 3);
    }
}
