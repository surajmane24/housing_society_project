package com.hsp.complaint.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.common.time.BusinessTime;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.TimeZone;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** AC-13.2, AC-13.3: every example of the requirements, on a machine whose own zone is UTC. All times below are times in India. */
class ComplaintTargetTimesTest {

    private final TimeZone before = TimeZone.getDefault();

    @BeforeEach
    void aServerInUtc() {
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
    }

    @AfterEach
    void theZoneOfThisMachineAgain() {
        TimeZone.setDefault(before);
    }

    private static Instant india(String at) {
        return LocalDateTime.parse(at).atZone(BusinessTime.ASIA_KOLKATA).toInstant();
    }

    @ParameterizedTest(name = "raised {0}, {1} hours: {2}")
    @CsvSource({
        // the four examples of AC-13.2
        "2026-12-24T07:00, 4, 2026-12-24T12:00",
        "2026-12-24T19:00, 4, 2026-12-25T11:00",
        "2026-12-24T23:30, 4, 2026-12-25T12:00",
        "2026-12-24T10:00, 12, 2026-12-25T10:00",
        // the edges of the day
        "2026-12-24T08:00, 12, 2026-12-24T20:00",
        "2026-12-24T08:00:01, 12, 2026-12-25T08:00:01",
        "2026-12-24T16:00, 4, 2026-12-24T20:00",
        "2026-12-24T19:59:59, 4, 2026-12-25T11:59:59",
        "2026-12-24T20:00, 4, 2026-12-25T12:00",
        "2026-12-24T00:00, 4, 2026-12-24T12:00",
        "2026-12-25T00:10, 4, 2026-12-25T12:00",
        "2026-12-24T23:30, 12, 2026-12-25T20:00",
        // the end of a month, of a year, of February
        "2026-11-30T19:00, 4, 2026-12-01T11:00",
        "2026-12-31T19:00, 12, 2027-01-01T19:00",
        "2028-02-28T21:00, 4, 2028-02-29T12:00",
        "2027-02-28T21:00, 4, 2027-03-01T12:00"})
    void answerByCountsHoursOfTheHelpdesk(String raised, int hours, String expected) {
        assertThat(ComplaintTargetTimes.answerBy(india(raised), hours)).isEqualTo(india(expected));
    }

    /** A target is a whole second, so that the key of its reminder names it exactly. */
    @Test
    void aTargetHasNoPartsOfASecond() {
        assertThat(ComplaintTargetTimes.answerBy(india("2026-12-24T10:00:07.123456"), 4)).isEqualTo(india("2026-12-24T14:00:07"));
        assertThat(ComplaintTargetTimes.solveBy(india("2026-12-24T10:00:07.123456"), 2)).isEqualTo(india("2026-12-26T20:00"));
    }

    @Test
    void answerByIsAlwaysBetween8And20() {
        for (int minute = 0; minute < 24 * 60; minute += 7) {
            for (int hours : new int[] {4, 12}) {
                Instant raised = india("2026-12-24T00:00").plusSeconds(minute * 60L);
                Instant by = ComplaintTargetTimes.answerBy(raised, hours);
                assertThat(by.atZone(BusinessTime.ASIA_KOLKATA).toLocalTime()).as("%s + %s", raised, hours).isBetween(LocalTime.of(8, 0), LocalTime.of(20, 0));
                assertThat(by).isAfter(raised);
            }
        }
    }

    @ParameterizedTest(name = "from {0}, {1} days: {2}")
    @CsvSource({
        // the two examples of AC-13.3: 40 minutes apart, one day of difference
        "2026-12-24T23:30, 2, 2026-12-26T20:00",
        "2026-12-25T00:10, 2, 2026-12-27T20:00",
        "2026-12-24T20:00, 2, 2026-12-26T20:00",
        "2026-12-30T12:00, 3, 2027-01-02T20:00",
        "2027-02-20T12:00, 15, 2027-03-07T20:00",
        "2028-02-27T12:00, 2, 2028-02-29T20:00"})
    void solveByIs20OnTheNthDay(String from, int days, String expected) {
        assertThat(ComplaintTargetTimes.solveBy(india(from), days)).isEqualTo(india(expected));
    }

    @Test
    void theReminderOfTheDayBefore() {
        assertThat(ComplaintTargetTimes.dueTomorrowAt(india("2027-01-01T20:00"))).isEqualTo(india("2026-12-31T10:00"));
    }

    /** The bound of the query and the rule for one complaint say the same, minute by minute around every edge. */
    @Test
    void theBoundOfTheQueryIsTheSameRule() {
        for (int day = 0; day < 4; day++) {
            Instant solveBy = ComplaintTargetTimes.solveBy(india("2026-12-29T12:00"), day);
            for (int minute = 0; minute < 5 * 24 * 60; minute++) {
                Instant now = india("2026-12-28T00:00").plusSeconds(minute * 60L);
                assertThat(solveBy.isBefore(ComplaintTargetTimes.dueTomorrowBefore(now))).as("%s at %s", solveBy, now).isEqualTo(!ComplaintTargetTimes.dueTomorrowAt(solveBy).isAfter(now));
            }
        }
    }

    /** AC-15.5, Q29: closed on this day in India, then the photos are there on the first day and gone on the second. */
    @ParameterizedTest(name = "closed {0}: gone on {1}")
    @CsvSource({"2026-12-25T00:00, 2027-12-25", "2026-12-25T23:59, 2027-12-25", "2027-02-28T12:00, 2028-02-28", "2028-02-28T12:00, 2029-02-28", "2028-02-29T23:59, 2029-02-28", "2028-03-01T00:00, 2029-03-01"})
    void photosAreKept12Months(String closed, java.time.LocalDate gone) {
        assertThat(india(closed)).isBefore(ComplaintTargetTimes.photosGoneIfClosedBefore(india(gone + "T00:00")))
                .isAfterOrEqualTo(ComplaintTargetTimes.photosGoneIfClosedBefore(india(gone.minusDays(1) + "T23:59")));
    }
}
