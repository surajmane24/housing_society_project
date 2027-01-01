package com.hsp.statement.service;

import com.hsp.statement.dto.StatementGap;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** AC-10.2, C-11: days between two statements of one bank account that neither covers. Statements that touch or overlap leave none. */
final class StatementGaps {

    /** The first and the last dated row of a statement. */
    record Period(UUID bankAccountId, LocalDate from, LocalDate to) {}

    private StatementGaps() {}

    /** By bank account in any order, then from the oldest gap to the newest. */
    static List<StatementGap> of(List<Period> periods) {
        Map<UUID, LocalDate> covered = new HashMap<>();
        List<StatementGap> out = new ArrayList<>();
        for (Period p : periods.stream().sorted(Comparator.comparing(Period::from)).toList()) {
            LocalDate last = covered.get(p.bankAccountId());
            if (last != null && p.from().isAfter(last.plusDays(1))) {
                out.add(new StatementGap(p.bankAccountId(), last.plusDays(1), p.from().minusDays(1)));
            }
            covered.merge(p.bankAccountId(), p.to(), (a, b) -> a.isAfter(b) ? a : b);
        }
        return out;
    }
}
