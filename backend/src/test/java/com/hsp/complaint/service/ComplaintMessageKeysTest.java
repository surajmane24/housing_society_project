package com.hsp.complaint.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.complaint.entity.ReminderKind;
import com.hsp.complaint.service.ComplaintMessageKeys.Direction;
import com.hsp.complaint.service.ComplaintMessageKeys.Reminder;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Design 8.2: the keys, built and read back. */
class ComplaintMessageKeysTest {

    private static final UUID ID = UUID.fromString("0f8fad5b-d9cb-469f-a165-70867728950e");
    private static final Instant AT = Instant.parse("2026-12-24T14:30:00Z");

    @Test
    void theKeysOfTheDesign() {
        UUID entry = UUID.fromString("7c9e6679-7425-40de-944b-e07fc1f90ae7");
        assertThat(ComplaintMessageKeys.raised(ID)).isEqualTo("c:" + ID + ":raised");
        assertThat(ComplaintMessageKeys.step(ID, entry)).isEqualTo("c:" + ID + ":e:" + entry);
        assertThat(ComplaintMessageKeys.reminder(ID, ReminderKind.PAST_TARGET, AT)).isEqualTo("c:" + ID + ":r:PAST_TARGET:1798122600");
        assertThat(ComplaintMessageKeys.summary(LocalDate.of(2026, 12, 28))).isEqualTo("summary:2026-12-28");
    }

    /** AC-14.5: windows of the clock, and each direction on its own. */
    @Test
    void oneCommentMessageInTenMinutes() {
        String first = ComplaintMessageKeys.comment(ID, Direction.TO_RAISER, AT);
        assertThat(first).isEqualTo("c:" + ID + ":cm:R:" + 1798122600L / 600);
        assertThat(ComplaintMessageKeys.comment(ID, Direction.TO_RAISER, AT.plusSeconds(599))).isEqualTo(first);
        assertThat(ComplaintMessageKeys.comment(ID, Direction.TO_RAISER, AT.plusSeconds(600))).isNotEqualTo(first);
        assertThat(ComplaintMessageKeys.comment(ID, Direction.TO_HANDLERS, AT)).isNotEqualTo(first);
    }

    @Test
    void aReminderIsReadBack() {
        for (ReminderKind kind : ReminderKind.values()) {
            assertThat(ComplaintMessageKeys.readReminder(ComplaintMessageKeys.reminder(ID, kind, AT))).contains(new Reminder(ID, kind, AT));
        }
    }

    @Test
    void everythingElseIsNoReminder() {
        String good = ComplaintMessageKeys.reminder(ID, ReminderKind.ANSWER_DUE, AT);
        for (String key : List.of("", "x", ComplaintMessageKeys.raised(ID), good + "0:1", good.replace("ANSWER_DUE", "OTHER"), " " + good, "c:" + "-".repeat(36) + ":r:ANSWER_DUE:1")) {
            assertThat(ComplaintMessageKeys.readReminder(key)).as(key).isEmpty();
        }
        assertThat(ComplaintMessageKeys.readReminder(null)).isEmpty();
    }

    /** The notification service accepts these keys (ck_notification_request_key, V18). */
    @Test
    void theKeysFitTheNotificationService() {
        for (String key : List.of(ComplaintMessageKeys.step(ID, ID), ComplaintMessageKeys.comment(ID, Direction.TO_HANDLERS, AT), ComplaintMessageKeys.reminder(ID, ReminderKind.DUE_TOMORROW, AT),
                ComplaintMessageKeys.summary(LocalDate.of(2026, 12, 28)))) {
            assertThat(key).matches("[A-Za-z0-9:._-]{1,120}");
        }
    }
}
