package com.hsp.statement.reading;

import com.hsp.common.money.MoneyText;
import com.hsp.common.money.MoneyText.Amount;
import com.hsp.common.money.MoneyText.Side;
import com.hsp.common.spreadsheet.CellValue;
import com.hsp.common.spreadsheet.RowData;
import com.hsp.common.text.TextRules;
import com.hsp.common.time.DayFirstDate;
import com.hsp.statement.reading.ReadRow.Problem;
import com.hsp.statement.reading.StatementLayout.AmountForm;
import com.hsp.statement.reading.StatementLayout.Columns;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Turns the cells below the headings into rows with a date, a text and money (design 5.2; AC-3.1 to AC-3.5). Nothing is guessed: a row that is not exactly readable is
 * skipped with its reason and shown.
 */
public final class StatementRows {

    /** What fits {@code numeric(12,2)}. */
    private static final BigDecimal TOO_LARGE = new BigDecimal("10000000000");
    private static final Pattern ACCOUNT = Pattern.compile("(?<![A-Za-z0-9*])[0-9Xx*][0-9Xx* -]{4,30}[0-9]{4}(?![A-Za-z0-9])");

    private StatementRows() {}

    /**
     * @param maxRows below the headings; one more refuses the file
     * @param accountLast4 the last digits of the chosen bank account, or null to leave that check out
     */
    public static ReadStatement read(List<RowData> grid, StatementLayout layout, int maxRows, String accountLast4) {
        List<ReadRow> rows = new ArrayList<>();
        BigDecimal in = BigDecimal.ZERO;
        BigDecimal out = BigDecimal.ZERO;
        for (RowData raw : grid) {
            if (raw.rowNumber() <= layout.headingRow()) {
                continue;
            }
            if (rows.size() == maxRows) {
                throw StatementFiles.refused(StatementFiles.Refusal.TOO_MANY_ROWS);
            }
            ReadRow row = row(raw, layout);
            if (row.problem() == Problem.NO_DATE && isTotal(row, in, out)) {
                row = with(row, Problem.TOTAL_ROW);
            }
            if (row.problem() == null) {
                in = row.moneyIn() == null ? in : in.add(row.moneyIn());
                out = row.moneyOut() == null ? out : out.add(row.moneyOut());
            }
            rows.add(row);
        }
        List<LocalDate> dates = rows.stream().map(ReadRow::date).filter(Objects::nonNull).sorted().toList();
        return new ReadStatement(List.copyOf(rows), dates.isEmpty() ? null : dates.getFirst(), dates.isEmpty() ? null : dates.getLast(), balanceBreak(rows, layout),
                accountLast4 != null && otherAccount(grid, layout, accountLast4));
    }

    /** One row by itself; whether an undated row is a total is known only in {@link #read}. */
    public static ReadRow row(RowData raw, StatementLayout layout) {
        Columns c = layout.columns();
        LocalDate date = date(StatementLayouts.cell(raw, c.date()));
        String text = text(StatementLayouts.cell(raw, c.text()));
        if (raw.cells().stream().anyMatch(CellValue::formula)) {
            return new ReadRow(raw.rowNumber(), date, text, null, null, null, null, Problem.FORMULA);
        }
        Money money = money(raw, layout);
        String reference = blankToNull(StatementLayouts.cell(raw, c.reference()));
        BigDecimal balance = balance(StatementLayouts.cell(raw, c.balance()));
        Problem problem = null;
        if (date == null) {
            problem = Problem.NO_DATE;
        } else if (money == null || reference != null && looksLikeFormula(reference)) {
            problem = Problem.NOT_READABLE;
        } else if (money.in() == null && money.out() == null) {
            problem = Problem.NO_AMOUNT;
        }
        return new ReadRow(raw.rowNumber(), date, text, money == null ? null : money.in(), money == null ? null : money.out(), text(reference), balance, problem);
    }

    /** At most one of them is set, greater than zero. */
    private record Money(BigDecimal in, BigDecimal out) {
        static final Money NONE = new Money(null, null);
    }

    /** Null when the row is not readable. */
    private static Money money(RowData raw, StatementLayout layout) {
        Columns c = layout.columns();
        if (layout.amountForm() == AmountForm.TWO_COLUMNS) {
            return twoColumns(blankToNull(StatementLayouts.cell(raw, c.moneyIn())), blankToNull(StatementLayouts.cell(raw, c.moneyOut())));
        }
        String cell = blankToNull(StatementLayouts.cell(raw, c.amount()));
        if (cell == null) {
            return Money.NONE;
        }
        Optional<Amount> read = MoneyText.parse(cell);
        Side side = read.map(Amount::side).orElse(null);
        if (layout.amountForm() == AmountForm.ONE_COLUMN_DRCR_COLUMN) {
            side = side == null ? side(blankToNull(StatementLayouts.cell(raw, c.drCr()))) : null;
        }
        if (side == null || read.get().amount().signum() <= 0 || read.get().amount().compareTo(TOO_LARGE) >= 0) {
            return null;
        }
        return side == Side.CREDIT ? new Money(read.get().amount(), null) : new Money(null, read.get().amount());
    }

    private static Money twoColumns(String inCell, String outCell) {
        Optional<Amount> in = MoneyText.parse(inCell);
        Optional<Amount> out = MoneyText.parse(outCell);
        if (inCell != null && !isPlain(in) || outCell != null && !isPlain(out)) {
            return null;
        }
        boolean hasIn = in.isPresent() && in.get().amount().signum() > 0;
        boolean hasOut = out.isPresent() && out.get().amount().signum() > 0;
        if (hasIn && hasOut || in.isPresent() && !hasIn && outCell == null) { // both, or a zero alone in the column for money in (AC-3.2)
            return null;
        }
        return hasIn ? new Money(in.get().amount(), null) : hasOut ? new Money(null, out.get().amount()) : Money.NONE; // many statements write 0.00 in the other column
    }

    private static boolean isPlain(Optional<Amount> a) {
        return a.isPresent() && a.get().side() == null && a.get().amount().signum() >= 0 && a.get().amount().compareTo(TOO_LARGE) < 0;
    }

    private static Side side(String cell) {
        String word = cell == null ? "" : StatementLayouts.normalise(cell);
        return StatementWords.ALL.credit().contains(word) ? Side.CREDIT : StatementWords.ALL.debit().contains(word) ? Side.DEBIT : null;
    }

    private static LocalDate date(CellValue cell) {
        if (cell.date() != null) {
            return DayFirstDate.isPossible(cell.date()) ? cell.date() : null;
        }
        return DayFirstDate.parse(cell.text()).orElse(null);
    }

    private static BigDecimal balance(CellValue cell) {
        return MoneyText.parse(blankToNull(cell)).map(a -> a.side() == Side.DEBIT ? a.amount().negate() : a.amount()).orElse(null);
    }

    /** The text of a cell; null for an empty one and for dashes, which many statements write into an empty cell. */
    private static String blankToNull(CellValue cell) {
        String t = TextRules.strip(cell.text());
        return t == null || t.isEmpty() || t.chars().allMatch(ch -> ch == '-') ? null : t;
    }

    /** One line, single spaces, nothing that cannot be seen. */
    private static String text(CellValue cell) {
        return text(cell.text());
    }

    private static String text(String raw) {
        if (raw == null) {
            return null;
        }
        String t = TextRules.neutralise(raw.replaceAll("[\\s\u00a0\u0085\u2028\u2029]+", " "), false).text().strip();
        return t.isEmpty() ? null : t;
    }

    private static boolean looksLikeFormula(String t) {
        return "=+-@".indexOf(t.charAt(0)) >= 0 && MoneyText.parse(t).isEmpty();
    }

    private static boolean isTotal(ReadRow row, BigDecimal in, BigDecimal out) {
        String text = row.text() == null ? "" : row.text().toLowerCase(Locale.ROOT);
        if (StatementWords.ALL.total().stream().anyMatch(text::startsWith)) {
            return true;
        }
        boolean any = row.moneyIn() != null || row.moneyOut() != null;
        return any && (row.moneyIn() == null || row.moneyIn().compareTo(in) == 0) && (row.moneyOut() == null || row.moneyOut().compareTo(out) == 0);
    }

    private static ReadRow with(ReadRow r, Problem problem) {
        return new ReadRow(r.rowNumber(), r.date(), r.text(), r.moneyIn(), r.moneyOut(), r.reference(), r.balance(), problem);
    }

    /** AC-3.4, with the oldest row first or the newest. Only with a balance and both directions of money, else a break would say nothing. */
    private static Integer balanceBreak(List<ReadRow> rows, StatementLayout layout) {
        if (layout.amountForm() == AmountForm.TWO_COLUMNS && layout.columns().moneyOut() == null) {
            return null;
        }
        List<ReadRow> r = rows.stream().filter(x -> x.problem() == null || x.problem() == Problem.NO_AMOUNT).toList();
        List<Integer> oldestFirst = new ArrayList<>();
        List<Integer> newestFirst = new ArrayList<>();
        Integer neither = null;
        ReadRow above = null; // the last row with a balance; some statements give one only for each day
        BigDecimal between = BigDecimal.ZERO; // the money of the rows after it that have none
        for (ReadRow here : r) {
            if (here.balance() == null) {
                between = between.add(change(here));
                continue;
            }
            boolean down = above == null || here.balance().compareTo(above.balance().add(between).add(change(here))) == 0;
            boolean up = above == null || above.balance().compareTo(here.balance().add(between).add(change(above))) == 0;
            above = here;
            between = BigDecimal.ZERO;
            if (!down) {
                oldestFirst.add(here.rowNumber());
            }
            if (!up) {
                newestFirst.add(here.rowNumber());
            }
            neither = neither == null && !down && !up ? Integer.valueOf(here.rowNumber()) : neither;
        }
        if (oldestFirst.isEmpty() || newestFirst.isEmpty()) {
            return null;
        }
        List<Integer> order = oldestFirst.size() <= newestFirst.size() ? oldestFirst : newestFirst;
        return neither == null ? order.stream().min(Comparator.naturalOrder()).orElseThrow() : neither;
    }

    private static BigDecimal change(ReadRow r) {
        BigDecimal in = r.moneyIn() == null ? BigDecimal.ZERO : r.moneyIn();
        return r.moneyOut() == null ? in : in.subtract(r.moneyOut());
    }

    /** Looks only at rows above the headings that name an account number, so a phone number or a customer number there is no reason to warn. */
    private static boolean otherAccount(List<RowData> grid, StatementLayout layout, String last4) {
        boolean found = false;
        for (RowData row : grid) {
            if (row.rowNumber() >= layout.headingRow()) {
                break;
            }
            String line = String.join(" ", StatementLayouts.headings(row));
            String words = StatementLayouts.normalise(line);
            if (StatementWords.ALL.accountNumber().stream().noneMatch(words::contains)) {
                continue;
            }
            Matcher m = ACCOUNT.matcher(line);
            while (m.find()) {
                if (m.group().endsWith(last4)) {
                    return false;
                }
                found = true;
            }
        }
        return found;
    }
}
