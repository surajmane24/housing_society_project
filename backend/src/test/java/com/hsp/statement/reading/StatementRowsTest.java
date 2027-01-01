package com.hsp.statement.reading;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hsp.common.error.HspException;
import com.hsp.common.spreadsheet.CellValue;
import com.hsp.common.spreadsheet.Grid;
import com.hsp.common.spreadsheet.RowData;
import com.hsp.statement.reading.ReadRow.Problem;
import com.hsp.statement.reading.StatementLayout.AmountForm;
import com.hsp.statement.reading.StatementLayout.Columns;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** F-012.1 T-4: what becomes a line and what is skipped, and why (AC-3.1 to AC-3.6, AC-2.4, AC-2.7, BR-2, E-12). */
class StatementRowsTest {

    private static final String HEAD = "Date|Narration|Ref No|Withdrawal|Deposit|Balance";

    private static ReadRow one(String row) {
        return Tables.read(HEAD, row).rows().getFirst();
    }

    /** AC-3.2: the two money columns. Nothing is a line unless it is exactly readable. */
    @ParameterizedTest
    @CsvSource(nullValues = "-", value = {"'', '1,23,456.00', -, 123456.00", "'0.00', '\u20b95,000', -, 5000.00", "'0', 5000.5, -, 5000.50", "'--', 10, -, 10.00", "'', 0, NOT_READABLE, -",
            "'', -5, NOT_READABLE, -", "'', 1.234, NOT_READABLE, -", "'', 1e2, NOT_READABLE, -", "'', '=5', NOT_READABLE, -", "'', '(500)', NOT_READABLE, -", "'', '500 Cr', NOT_READABLE, -", "5, 5, NOT_READABLE, -",
            "x, 5, NOT_READABLE, -", "-5, '', NOT_READABLE, -", "'', '', NO_AMOUNT, -", "0.00, 0.00, NO_AMOUNT, -", "'', 9999999999.99, -, 9999999999.99", "'', 10000000000, NOT_READABLE, -"})
    void moneyInTwoColumns(String out, String in, Problem problem, String moneyIn) {
        ReadRow row = one("03/04/2026|TEXT|REF123|" + out + "|" + in + "|");
        assertThat(row.problem()).isEqualTo(problem);
        assertThat(row.isMoneyIn()).isEqualTo(moneyIn != null);
        if (moneyIn != null) {
            assertThat(row.moneyIn()).hasToString(moneyIn);
            assertThat(row.moneyOut()).isNull();
        }
    }

    /** BR-2. */
    @Test
    void moneyOutIsNoLine() {
        ReadStatement read = Tables.read(HEAD, "03/04/2026|PAID|1|500|0.00|", "04/04/2026|PAID|2|1,500.50||");
        assertThat(read.moneyIn()).isEmpty();
        assertThat(read.moneyInSum()).hasToString("0.00");
        assertThat(read.moneyOutSum()).hasToString("2000.50");
        assertThat(read.skipped()).isEmpty();
    }

    /** AC-2.4. */
    @Test
    void oneAmountColumn() {
        ReadStatement column = Tables.read("Date|Description|Amount|Dr/Cr", "03/04/2026|A|500.00|CR", "03/04/2026|B|20|Dr.", "03/04/2026|C|30|", "03/04/2026|D|40|??", "03/04/2026|E|-50|CR", "03/04/2026|F|0|CR",
                "03/04/2026|G||CR", "03/04/2026|H|5|Credit");
        assertThat(column.rows()).extracting(ReadRow::toString).containsExactly("ReadRow[2, in]", "ReadRow[3, out]", "ReadRow[4, NOT_READABLE]", "ReadRow[5, NOT_READABLE]", "ReadRow[6, NOT_READABLE]",
                "ReadRow[7, NOT_READABLE]", "ReadRow[8, NO_AMOUNT]", "ReadRow[9, in]");
        ReadStatement suffix = Tables.read("Date|Description|Amount|Balance", "03/04/2026|A|500.00 Cr|1,500.00 Cr", "03/04/2026|B|1,700.00Dr|200.00 Dr", "03/04/2026|C|30|");
        assertThat(suffix.rows()).extracting(ReadRow::toString).containsExactly("ReadRow[2, in]", "ReadRow[3, out]", "ReadRow[4, NOT_READABLE]");
        assertThat(suffix.balanceBreak()).as("1500 - 1700 = 200 overdrawn").isNull();
    }

    @Test
    void datesAndTotals() {
        ReadStatement read = Tables.read(HEAD, "01/04/2026|OPENING||||100", "04/13/2026|A||| 5|", "02/04/2026|B|||5|", "|continued text||||", "|Total|||5|", "|GRAND|||5.00|", "|SOMETHING|||6|", "03/04/2026|TOTAL SECURITY|||7|");
        assertThat(read.rows()).extracting(ReadRow::problem).containsExactly(Problem.NO_AMOUNT, Problem.NO_DATE, null, Problem.NO_DATE, Problem.TOTAL_ROW, Problem.TOTAL_ROW, Problem.NO_DATE, null);
        assertThat(read.skipped()).containsEntry(Problem.NO_DATE, List.of(3, 5, 8)).containsEntry(Problem.TOTAL_ROW, List.of(6, 7));
        assertThat(read.from()).isEqualTo(LocalDate.of(2026, 4, 1));
        assertThat(read.to()).isEqualTo(LocalDate.of(2026, 4, 3));
    }

    /** AC-3.5: also in a column that HSP does not use. */
    @Test
    void aFormulaCellTakesTheRowOut() {
        StatementLayout layout = new StatementLayout(1, new Columns(0, 1, 2, null, null, null, null, null), AmountForm.TWO_COLUMNS);
        CellValue formula = new CellValue(null, null, true);
        CellValue date = new CellValue("2026-04-03", LocalDate.of(2026, 4, 3), false);
        CellValue five = new CellValue("5", null, false);
        assertThat(StatementRows.row(new RowData(2, List.of(date, five, formula)), layout).problem()).isEqualTo(Problem.FORMULA);
        assertThat(StatementRows.row(new RowData(2, List.of(date, five, five, formula)), layout).problem()).isEqualTo(Problem.FORMULA);
        assertThat(StatementRows.row(new RowData(2, List.of(date, five, five)), layout).isMoneyIn()).isTrue();
    }

    /** Design 5.2: a text that could be a formula stays a text in the bank text, and is refused where a reference stands. */
    @Test
    void textsThatLookLikeFormulas() {
        assertThat(one("03/04/2026|=1+1|ABC123||5|").text()).isEqualTo("=1+1");
        assertThat(one("03/04/2026|<script>alert(1)</script>|ABC123||5|").text()).isEqualTo("<script>alert(1)</script>");
        assertThat(one("03/04/2026|A|=cmd||5|").problem()).isEqualTo(Problem.NOT_READABLE);
        assertThat(one("03/04/2026|A|@x||5|").problem()).isEqualTo(Problem.NOT_READABLE);
        assertThat(one("03/04/2026|A|-||5|")).satisfies(r -> assertThat(r.isMoneyIn()).isTrue()).satisfies(r -> assertThat(r.reference()).isNull());
        assertThat(one("03/04/2026|  A \u00a0 \u202e302 \u200b|ABC123||5|").text()).isEqualTo("A 302");
    }

    /** AC-3.4, both directions. */
    @Test
    void theBalance() {
        String[] down = {HEAD, "01/04/2026|A||| 10|110", "02/04/2026|B||20||90", "03/04/2026|C|||5|95"};
        String[] up = {HEAD, "03/04/2026|C|||5|95", "02/04/2026|B||20||90", "01/04/2026|A|||10|110"};
        assertThat(Tables.read(down).balanceBreak()).isNull();
        assertThat(Tables.read(up).balanceBreak()).isNull();
        assertThat(Tables.read(HEAD, down[1], down[3]).balanceBreak()).as("B is missing").isEqualTo(3);
        assertThat(Tables.read(HEAD, up[1], up[3]).balanceBreak()).isEqualTo(3);
        assertThat(Tables.read(HEAD, down[1], "02/04/2026|B||bad||90", down[3]).balanceBreak()).as("after a row that is not readable").isEqualTo(4);
        assertThat(Tables.read(HEAD, down[1], "|continued||||", "02/04/2026|C|||5|", "02/04/2026|B||20||95").balanceBreak()).as("a row without a balance counts").isNull();
        assertThat(Tables.read(HEAD, "02/04/2026|B||20||95", "02/04/2026|C|||5|", down[1]).balanceBreak()).as("the same with the newest first").isNull();
        assertThat(Tables.read(HEAD, down[1], "02/04/2026|C|||5|", down[2]).balanceBreak()).isEqualTo(4);
        assertThat(Tables.read("Date|Narration|Deposit|Balance", "01/04/2026|A|10|110", "03/04/2026|C|5|95").balanceBreak()).as("no column for money out").isNull();
        assertThat(Tables.read(HEAD, down[1]).balanceBreak()).isNull();
    }

    /** AC-2.7. */
    @Test
    void theAccountNumberAboveTheHeadings() {
        String row = "03/04/2026|A|||5|";
        assertThat(Tables.read("Account No|XXXX-XXXX-9876||", HEAD, row).otherAccount()).isTrue();
        assertThat(Tables.read("Statement of A/c No. : 00012345 4321 for April||", HEAD, row).otherAccount()).isFalse();
        assertThat(Tables.read("Phone|9876543210||", "Customer ID|12349876||", HEAD, row).otherAccount()).as("no account number").isFalse();
        assertThat(Tables.read("Account Name|MADE UP SOCIETY 2026||", HEAD, row).otherAccount()).isFalse();
        assertThat(Tables.read(HEAD, "03/04/2026|Account No 99999876|||5|").otherAccount()).as("below the headings").isFalse();
    }

    @Test
    void fiveThousandRowsAndOneMore() {
        Grid grid = Tables.grid(HEAD, "03/04/2026|A|||5|", "03/04/2026|A|||5|");
        StatementLayout layout = StatementLayouts.find(grid.rows(), null).layout();
        assertThat(StatementRows.read(grid.rows(), layout, 2, null).rows()).hasSize(2);
        assertThatThrownBy(() -> StatementRows.read(grid.rows(), layout, 1, null)).isInstanceOfSatisfying(HspException.class, e -> assertThat(e.properties()).containsEntry("reason", "TOO_MANY_ROWS"));
    }

    /** AC-11.5. */
    @Test
    void nothingPrintsAValue() {
        ReadStatement read = Tables.read(HEAD, "03/04/2026|SECRET|SECRETREF||4711|");
        assertThat(read.toString() + read.rows()).doesNotContain("SECRET").doesNotContain("4711");
    }
}
