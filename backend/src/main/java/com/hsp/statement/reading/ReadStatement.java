package com.hsp.statement.reading;

import com.hsp.statement.reading.ReadRow.Problem;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * A statement read with one layout: every row below the headings in the order of the file, and what is counted from them.
 *
 * @param from the first and {@code to} the last day of a dated row; null without one
 * @param balanceBreak the first row whose balance does not follow from the row beside it, or null (AC-3.4)
 * @param otherAccount a number above the headings looks like an account number and ends in other digits than the chosen account (AC-2.7)
 */
public record ReadStatement(List<ReadRow> rows, LocalDate from, LocalDate to, Integer balanceBreak, boolean otherAccount) {

    public List<ReadRow> moneyIn() {
        return rows.stream().filter(ReadRow::isMoneyIn).toList();
    }

    public List<ReadRow> moneyOut() {
        return rows.stream().filter(r -> r.problem() == null && r.moneyOut() != null).toList();
    }

    public BigDecimal moneyInSum() {
        return moneyIn().stream().map(ReadRow::moneyIn).reduce(BigDecimal.ZERO.setScale(2), BigDecimal::add);
    }

    public BigDecimal moneyOutSum() {
        return moneyOut().stream().map(ReadRow::moneyOut).reduce(BigDecimal.ZERO.setScale(2), BigDecimal::add);
    }

    /** The row numbers of the skipped rows by reason. */
    public Map<Problem, List<Integer>> skipped() {
        Map<Problem, List<Integer>> out = new EnumMap<>(Problem.class);
        for (ReadRow r : rows) {
            if (r.problem() != null) {
                out.computeIfAbsent(r.problem(), p -> new java.util.ArrayList<>()).add(r.rowNumber());
            }
        }
        return out;
    }

    @Override
    public String toString() {
        return "ReadStatement[" + rows.size() + " rows]";
    }
}
