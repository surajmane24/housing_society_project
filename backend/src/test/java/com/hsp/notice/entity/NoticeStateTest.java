package com.hsp.notice.entity;

import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.common.time.BusinessTime;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** F-008 D-5, AC-5.5, 5.6, 5.8: the state follows the day in India at the moment of asking. The clock is fixed, to the last nanosecond. */
class NoticeStateTest {

    /** 26-Dec-2026 23:59:59.999999999 and 27-Dec-2026 00:00:00 in India. */
    private static final Instant BEFORE = Instant.parse("2026-12-26T18:29:59.999999999Z");
    private static final Instant MIDNIGHT = Instant.parse("2026-12-26T18:30:00Z");

    private static LocalDate dayAt(Instant at) {
        return BusinessTime.today(Clock.fixed(at, ZoneOffset.UTC));
    }

    private static Notice notice(LocalDate showUntil) {
        Notice n = new Notice(UUID.randomUUID(), UUID.randomUUID(), "0".repeat(64));
        n.setFields("Water supply", NoticeCategory.GENERAL, "No water", showUntil);
        return n;
    }

    private static Notice published(LocalDate showUntil) {
        Notice n = notice(showUntil);
        n.publish(false, UUID.randomUUID(), Instant.parse("2026-12-20T10:00:00Z"));
        return n;
    }

    @Test
    void aNoticeIsLiveToTheLastMomentOfItsLastDayInIndia() {
        Notice n = published(LocalDate.of(2026, 12, 26));
        assertThat(n.stateOn(dayAt(BEFORE))).isEqualTo(NoticeState.PUBLISHED);
        assertThat(n.stateOn(dayAt(MIDNIGHT))).isEqualTo(NoticeState.EXPIRED);
    }

    @Test
    void withoutALastDayItNeverExpires() {
        assertThat(published(null).stateOn(LocalDate.of(2099, 1, 1))).isEqualTo(NoticeState.PUBLISHED);
    }

    @Test
    void theLastDayChangesNothingForADraftOrAWithdrawnNotice() {
        LocalDate past = LocalDate.of(2026, 1, 1);
        assertThat(notice(past).stateOn(dayAt(MIDNIGHT))).isEqualTo(NoticeState.DRAFT);
        Notice withdrawn = published(past);
        withdrawn.withdraw("Wrong date", UUID.randomUUID(), MIDNIGHT);
        assertThat(withdrawn.stateOn(dayAt(MIDNIGHT))).isEqualTo(NoticeState.WITHDRAWN);
    }

    @Test
    void aPinEndsWithTheNotice() {
        Notice n = published(LocalDate.of(2026, 12, 26));
        assertThat(n.isPinnedOn(dayAt(BEFORE))).isFalse();
        n.pin(Instant.parse("2026-12-21T10:00:00Z"));
        assertThat(n.isPinnedOn(dayAt(BEFORE))).isTrue();
        assertThat(n.isPinnedOn(dayAt(MIDNIGHT))).isFalse();
        n.withdraw("Wrong date", UUID.randomUUID(), MIDNIGHT);
        assertThat(n.getPinnedAt()).isNull();
    }

    /** AC-13.4, AC-11.10: what ends up in a log line by accident. */
    @Test
    void theTextFormsSayNothing() {
        Notice n = published(null);
        n.withdraw("Secret reason", UUID.randomUUID(), MIDNIGHT);
        assertThat(n).hasToString("Notice[null]");
        UUID reader = UUID.randomUUID();
        assertThat(new NoticeRead(UUID.randomUUID(), reader, 0, MIDNIGHT).toString()).doesNotContain(reader.toString());
    }
}
