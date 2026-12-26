package com.hsp.common.export;

import java.math.BigDecimal;
import java.util.Iterator;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * The rows of a long table, added up while they are written (F-012 design 5.2, 5.3): a file of 50,000 rows is read once, and its total row is the sum of exactly the
 * rows above it. Ask for {@link #sum} and {@link #count} in the {@code totals} of the table, that is after the last row.
 */
public final class RunningTotal<R> implements Iterable<R> {

    private final Iterable<R> rows;
    private final Predicate<R> counts;
    private final Function<R, BigDecimal> amount;
    private BigDecimal sum = new BigDecimal("0.00");
    private long count;

    /** @param counts false for a row that is listed but not in the total, such as a reversed payment */
    public RunningTotal(Iterable<R> rows, Predicate<R> counts, Function<R, BigDecimal> amount) {
        this.rows = rows;
        this.counts = counts;
        this.amount = amount;
    }

    /** Starts from zero again. */
    @Override
    public Iterator<R> iterator() {
        sum = new BigDecimal("0.00");
        count = 0;
        Iterator<R> from = rows.iterator();
        return new Iterator<>() {
            @Override
            public boolean hasNext() {
                return from.hasNext();
            }

            @Override
            public R next() {
                R row = from.next();
                if (counts.test(row)) {
                    sum = sum.add(amount.apply(row));
                    count++;
                }
                return row;
            }
        };
    }

    public BigDecimal sum() {
        return sum;
    }

    public long count() {
        return count;
    }
}
