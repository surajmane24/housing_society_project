package com.hsp.complaint.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.complaint.entity.ActorSide;
import com.hsp.complaint.entity.ClosedHow;
import com.hsp.complaint.entity.ComplaintStatus;
import com.hsp.complaint.service.ComplaintStatusPolicy.Action;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/** BR-6 and AC-8.6: every action, in every status, by every side. The table is written out from the requirements, not read from the code. */
class ComplaintStatusPolicyTest {

    /** Columns: Open, In progress, Resolved, Closed. In a cell: who may do it (R raiser, H handler, S HSP itself, - nobody). */
    private static final Map<Action, String[]> TABLE = Map.ofEntries(
            Map.entry(Action.ASSIGN, new String[] {"H", "H", "-", "-"}),
            Map.entry(Action.WORK_GIVEN_TO, new String[] {"H", "H", "H", "-"}),
            Map.entry(Action.CHANGE_CATEGORY, new String[] {"H", "H", "-", "-"}),
            Map.entry(Action.START, new String[] {"H", "-", "-", "-"}),
            Map.entry(Action.RESOLVE, new String[] {"H", "H", "-", "-"}),
            Map.entry(Action.REOPEN, new String[] {"-", "-", "H", "-"}),
            Map.entry(Action.NOT_SOLVED, new String[] {"-", "-", "R", "-"}),
            Map.entry(Action.CONFIRM, new String[] {"-", "-", "R", "-"}),
            Map.entry(Action.WITHDRAW, new String[] {"R", "R", "-", "-"}),
            Map.entry(Action.AUTO_CLOSE, new String[] {"-", "-", "S", "-"}),
            Map.entry(Action.COMMENT, new String[] {"RH", "RH", "RH", "-"}),
            Map.entry(Action.NOTE, new String[] {"H", "H", "H", "H"}),
            Map.entry(Action.REMOVE, new String[] {"H", "H", "H", "H"}),
            Map.entry(Action.REMOVE_OWN_PHOTO, new String[] {"RH", "RH", "RH", "-"}),
            Map.entry(Action.RATE, new String[] {"-", "-", "-", "R"}));

    static Stream<Arguments> cells() {
        return Arrays.stream(Action.values()).flatMap(a -> Arrays.stream(ComplaintStatus.values())
                .flatMap(s -> Arrays.stream(ActorSide.values()).map(by -> Arguments.of(a, s, by, TABLE.get(a)[s.ordinal()].indexOf(by.name().charAt(0)) >= 0))));
    }

    @ParameterizedTest(name = "{0} in {1} by {2}: {3}")
    @MethodSource("cells")
    void everyCell(Action action, ComplaintStatus status, ActorSide side, boolean expected) {
        assertThat(ComplaintStatusPolicy.allowed(action, status, side)).isEqualTo(expected);
    }

    @Test
    void whereAnActionLeads() {
        Map<Action, ComplaintStatus> expected = Map.of(Action.START, ComplaintStatus.IN_PROGRESS, Action.RESOLVE, ComplaintStatus.RESOLVED, Action.REOPEN, ComplaintStatus.IN_PROGRESS,
                Action.NOT_SOLVED, ComplaintStatus.IN_PROGRESS, Action.CONFIRM, ComplaintStatus.CLOSED, Action.WITHDRAW, ComplaintStatus.CLOSED, Action.AUTO_CLOSE, ComplaintStatus.CLOSED);
        for (Action a : Action.values()) {
            assertThat(ComplaintStatusPolicy.next(a).orElse(null)).as(a.name()).isEqualTo(expected.get(a));
        }
    }

    @Test
    void theRaiserReopensTwice() {
        assertThat(ComplaintStatusPolicy.mayReopen(ComplaintStatus.RESOLVED, 0)).isTrue();
        assertThat(ComplaintStatusPolicy.mayReopen(ComplaintStatus.RESOLVED, 1)).isTrue();
        assertThat(ComplaintStatusPolicy.mayReopen(ComplaintStatus.RESOLVED, 2)).isFalse();
        assertThat(ComplaintStatusPolicy.mayReopen(ComplaintStatus.IN_PROGRESS, 0)).isFalse();
    }

    @Test
    void ratingOnceWithin30DaysAndNotAfterAWithdrawal() {
        Instant closed = Instant.parse("2026-12-24T06:00:00Z");
        Instant last = closed.plus(Duration.ofDays(30));
        assertThat(ComplaintStatusPolicy.mayRate(ComplaintStatus.CLOSED, ClosedHow.CONFIRMED, closed, false, closed)).isTrue();
        assertThat(ComplaintStatusPolicy.mayRate(ComplaintStatus.CLOSED, ClosedHow.AUTO, closed, false, last)).isTrue();
        assertThat(ComplaintStatusPolicy.mayRate(ComplaintStatus.CLOSED, ClosedHow.AUTO, closed, false, last.plusMillis(1))).isFalse();
        assertThat(ComplaintStatusPolicy.mayRate(ComplaintStatus.CLOSED, ClosedHow.CONFIRMED, closed, true, closed)).isFalse();
        assertThat(ComplaintStatusPolicy.mayRate(ComplaintStatus.CLOSED, ClosedHow.WITHDRAWN, closed, false, closed)).isFalse();
        for (ComplaintStatus open : new ComplaintStatus[] {ComplaintStatus.OPEN, ComplaintStatus.IN_PROGRESS, ComplaintStatus.RESOLVED}) {
            assertThat(ComplaintStatusPolicy.mayRate(open, null, null, false, closed)).as(open.name()).isFalse();
        }
    }
}
