package com.hsp.statement.reading;

import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.common.spreadsheet.Grid;
import com.hsp.statement.reading.ReadRow.Problem;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** F-012.1 T-4: the made-up statement in both file types is read as {@code expected.json} says (AC-3.1, AC-3.4, AC-2.2, AC-2.7). */
class SampleReadingTest {

    private static final Path FOLDER = Path.of("../packages/shared/test-fixtures/bank-statement");

    @ParameterizedTest
    @ValueSource(strings = {"made-up-statement.xlsx", "made-up-statement.csv"})
    void isReadAsExpected(String file) throws IOException {
        JsonNode expected = JsonMapper.builder().build().readTree(Files.readString(FOLDER.resolve("expected.json")));
        JsonNode reading = expected.path("reading");
        Grid grid = StatementFiles.read(Files.readAllBytes(FOLDER.resolve(file)), Tables.LIMITS).grid();
        StatementLayouts.Found found = StatementLayouts.find(grid.rows(), null);
        assertThat(found.source()).isEqualTo(StatementLayouts.Source.PROPOSED);
        assertThat(found.layout()).isEqualTo(new StatementLayout(reading.path("headingRow").asInt(), new StatementLayout.Columns(0, 2, 5, 4, 3, 6, null, null), StatementLayout.AmountForm.TWO_COLUMNS));

        ReadStatement read = StatementRows.read(grid.rows(), found.layout(), 5000, expected.path("society").path("bankAccountLast4").asString());
        assertThat(read.rows()).hasSize(reading.path("rowsRead").asInt());
        assertThat(read.moneyInSum()).isEqualTo(reading.path("moneyInSum").asString());
        assertThat(read.moneyOut()).hasSize(reading.path("moneyOut").asInt());
        assertThat(read.moneyOutSum()).isEqualTo(reading.path("moneyOutSum").asString());
        assertThat(read.from()).hasToString(reading.path("periodFrom").asString());
        assertThat(read.to()).hasToString(reading.path("periodTo").asString());
        assertThat(read.balanceBreak()).isNull();
        assertThat(read.otherAccount()).isFalse();
        for (JsonNode s : reading.path("skipped")) {
            assertThat(read.skipped().get(Problem.valueOf(s.path("reason").asString()))).hasToString(s.path("rowNumbers").toString().replace(",", ", "));
        }
        assertThat(read.skipped()).hasSize(reading.path("skipped").size());

        List<String> lines = new ArrayList<>();
        expected.path("lines").forEach(l -> lines.add(l.path("rowNumber").asInt() + " " + l.path("date").asString() + " " + l.path("moneyIn").asString() + " "
                + (l.path("reference").isNull() ? null : l.path("reference").asString())));
        assertThat(read.moneyIn()).extracting(r -> r.rowNumber() + " " + r.date() + " " + r.moneyIn() + " " + r.reference()).isEqualTo(lines);
        assertThat(StatementRows.read(grid.rows(), found.layout(), 5000, "9999").otherAccount()).isTrue();
    }
}
