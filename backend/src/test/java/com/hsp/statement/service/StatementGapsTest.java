package com.hsp.statement.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.statement.dto.StatementGap;
import com.hsp.statement.service.StatementGaps.Period;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** F-012.1 AC-10.2. */
class StatementGapsTest {

    private static final UUID A = new UUID(0, 1);
    private static final UUID B = new UUID(0, 2);

    private static Period p(UUID account, int from, int to) {
        return new Period(account, LocalDate.of(2026, 11, from), LocalDate.of(2026, 11, to));
    }

    private static StatementGap gap(UUID account, int from, int to) {
        return new StatementGap(account, LocalDate.of(2026, 11, from), LocalDate.of(2026, 11, to));
    }

    @Test
    void onlyDaysThatNoStatementCoversAreAGap() {
        assertThat(StatementGaps.of(List.of())).isEmpty();
        assertThat(StatementGaps.of(List.of(p(A, 1, 5)))).isEmpty();
        assertThat(StatementGaps.of(List.of(p(A, 6, 9), p(A, 1, 5)))).as("they touch").isEmpty();
        assertThat(StatementGaps.of(List.of(p(A, 1, 5), p(A, 4, 9)))).as("they overlap").isEmpty();
        assertThat(StatementGaps.of(List.of(p(A, 1, 5), p(A, 7, 9)))).as("one day").containsExactly(gap(A, 6, 6));
        assertThat(StatementGaps.of(List.of(p(A, 1, 20), p(A, 3, 5), p(A, 22, 25)))).as("a short one inside a long one").containsExactly(gap(A, 21, 21));
        assertThat(StatementGaps.of(List.of(p(A, 1, 5), p(B, 10, 12), p(A, 20, 21), p(B, 15, 16)))).as("each account by itself").containsExactlyInAnyOrder(gap(A, 6, 19), gap(B, 13, 14));
    }
}
