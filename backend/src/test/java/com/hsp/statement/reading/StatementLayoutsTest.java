package com.hsp.statement.reading;

import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.common.spreadsheet.Grid;
import com.hsp.statement.reading.StatementLayout.AmountForm;
import com.hsp.statement.reading.StatementLayout.Columns;
import com.hsp.statement.reading.StatementLayouts.Found;
import com.hsp.statement.reading.StatementLayouts.Remembered;
import com.hsp.statement.reading.StatementLayouts.Source;
import com.hsp.statement.reading.StatementWords.Field;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import tools.jackson.databind.json.JsonMapper;

/** F-012.1 T-4: the heading row and the columns (AC-2.1 to AC-2.5). */
class StatementLayoutsTest {

    private static Found find(Remembered remembered, String... rows) {
        return StatementLayouts.find(Tables.grid(rows).rows(), remembered);
    }

    /** Made-up heading rows in the styles that are seen in public; none is the file of a real bank. */
    @ParameterizedTest
    @CsvSource(delimiter = ';', nullValues = "-", value = {
            "Txn Date|Value Date|Narration|Chq/Ref No|Withdrawal Amt|Deposit Amt|Closing Balance; 0,2,5,4,3,6,-,-; TWO_COLUMNS",
            "Value Date|Transaction Date|Transaction Remarks|Withdrawal Amount (INR )|Deposit Amount (INR )|Balance (INR ); 1,2,4,3,-,5,-,-; TWO_COLUMNS",
            "Sl No|Date|Particulars|Chq. / Ref. No.|Debit|Credit|Balance; 1,2,5,4,3,6,-,-; TWO_COLUMNS",
            "DATE|DESCRIPTION|AMOUNT (INR)|DR / CR|BALANCE; 0,1,-,-,-,4,2,3; ONE_COLUMN_DRCR_COLUMN",
            "Tran Date|Particulars|Amount|Running Balance; 0,1,-,-,-,3,2,-; ONE_COLUMN_CR_SUFFIX",
            "Date|Details|Transaction Type|Debit|Credit; 0,1,4,3,-,-,-,-; TWO_COLUMNS"})
    void proposesTheColumns(String row, String columns, AmountForm form) {
        Found found = find(null, "My bank", "Statement of|account|from to", row);
        assertThat(found.source()).isEqualTo(Source.PROPOSED);
        assertThat(found.layout().headingRow()).isEqualTo(3);
        assertThat(found.layout().amountForm()).isEqualTo(form);
        List<String> chosen = new ArrayList<>();
        Columns c = found.layout().columns();
        for (Integer i : new Integer[] {c.date(), c.text(), c.moneyIn(), c.moneyOut(), c.reference(), c.balance(), c.amount(), c.drCr()}) {
            chosen.add(i == null ? "-" : i.toString());
        }
        assertThat(String.join(",", chosen)).isEqualTo(columns);
        assertThat(found.layout().problems(40)).isEmpty();
    }

    /** AC-2.2. */
    @Test
    void theHeadingsStandInTheFirstFortyRows() {
        List<String> rows = new ArrayList<>();
        for (int i = 1; i < 40; i++) {
            rows.add("line|" + i + "|x");
        }
        rows.add("Date|Narration|Deposit");
        assertThat(find(null, rows.toArray(String[]::new)).layout().headingRow()).isEqualTo(40);
        rows.addFirst("one|more|row");
        assertThat(find(null, rows.toArray(String[]::new))).isEqualTo(new Found(null, Source.CHOOSE_ROW, false));
        assertThat(find(null, "Date|Narration|Nothing", "1|2|3").source()).as("no word for money").isEqualTo(Source.CHOOSE_ROW);
    }

    /** AC-2.5: the same headings, also some rows lower and in other capitals; anything else is asked again. */
    @Test
    void theConfirmedColumnsAreUsedAgain() {
        StatementLayout chosen = new StatementLayout(1, new Columns(1, 2, 3, null, null, null, null, null), AmountForm.TWO_COLUMNS); // another date than HSP proposes
        Grid first = Tables.grid("Date|Value Date|Narration|Deposit", "1|2|3|4");
        Remembered remembered = new Remembered(chosen, StatementLayouts.headings(first.rows().getFirst()));
        assertThat(find(remembered, "My bank", "x", "DATE|Value  Date|Narration.|Deposit|", "1|2|3|4"))
                .isEqualTo(new Found(new StatementLayout(3, chosen.columns(), AmountForm.TWO_COLUMNS), Source.REMEMBERED, false));
        Found moved = find(remembered, "Date|Narration|Value Date|Deposit", "1|2|3|4");
        assertThat(moved.source()).isEqualTo(Source.PROPOSED);
        assertThat(moved.changed()).isTrue();
        assertThat(moved.layout().columns().date()).isZero();
        assertThat(find(remembered, "Date|Value Date|Narration|Deposit|Balance", "1|2|3|4|5").changed()).isTrue();
        assertThat(find(remembered, "a|b|c")).isEqualTo(new Found(null, Source.CHOOSE_ROW, true));
    }

    /** AC-2.3. */
    @Test
    void aLayoutOfAPersonIsChecked() {
        assertThat(new StatementLayout(1, new Columns(null, 0, null, 0, null, 40, null, null), AmountForm.TWO_COLUMNS).problems(40)).extracting(p -> p.field() + " " + p.messageKey())
                .containsExactly("columns.date validation.required", "columns.moneyIn validation.required", "columns.moneyOut validation.columnTwice", "columns.balance validation.column");
        assertThat(new StatementLayout(1, new Columns(0, 1, 2, null, null, null, null, null), AmountForm.ONE_COLUMN_DRCR_COLUMN).problems(40)).extracting(StatementLayout.Problem::field)
                .containsExactly("columns.amount", "columns.drCr");
        assertThat(new StatementLayout(1, new Columns(0, 1, null, null, null, null, 2, null), AmountForm.ONE_COLUMN_CR_SUFFIX).problems(40)).isEmpty();
    }

    /** It is kept as JSON with the bank account. */
    @Test
    void whatIsRememberedSurvivesJson() {
        JsonMapper json = JsonMapper.builder().build();
        Remembered r = new Remembered(new StatementLayout(7, new Columns(0, 2, 5, 4, 3, 6, null, null), AmountForm.TWO_COLUMNS), List.of("Date", "", "Text"));
        assertThat(json.readValue(json.writeValueAsString(r), Remembered.class)).isEqualTo(r);
    }

    /** A heading word belongs to one field, and is written the way headings are compared. */
    @Test
    void theWordsAreUniqueAndNormal() {
        Set<String> seen = new HashSet<>();
        assertThat(StatementWords.ALL.headings()).containsOnlyKeys(Field.values());
        StatementWords.ALL.headings().values().forEach(words -> words.forEach(w -> {
            assertThat(seen.add(w)).as(w).isTrue();
            assertThat(StatementLayouts.normalise(w)).isEqualTo(w);
        }));
    }
}
