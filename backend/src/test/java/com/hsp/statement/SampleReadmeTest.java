package com.hsp.statement;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** F-012.1 T-3 (design 11.5): the table that people read and the answers that the tests use are the same. */
class SampleReadmeTest {

    private static final Map<String, String> STATES = Map.of("MATCHED", "Matched ", "CHECK", "Check", "NO_MATCH", "No match");

    @Test
    void theTableOfTheReadmeIsExpectedJson() throws IOException {
        JsonNode expected = JsonMapper.builder().build().readTree(Files.readString(Path.of("../packages/shared/test-fixtures/bank-statement/expected.json")));
        List<String> readme = Files.readAllLines(Path.of("../docs/features/F-012.1-bank-statement-payments/samples/README.md"));
        int seen = 0;
        for (JsonNode line : expected.path("lines")) {
            int number = line.path("line").asInt();
            String row = readme.stream().filter(r -> r.startsWith("| " + number + " |") || r.startsWith("| 8, 9 |") && (number == 8 || number == 9)).findFirst().orElseThrow();
            assertThat(row.replace(",", "")).as("money in of line " + number).contains(line.path("moneyIn").asString());
            assertThat(row).as("state of line " + number).contains(STATES.get(line.path("state").asString()));
            for (JsonNode flat : line.path("signs")) {
                assertThat(row).as("flat of line " + number).contains(flat.path("flat").asString());
            }
            if (!line.path("flat").isNull()) {
                assertThat(row).contains("Matched " + line.path("flat").asString());
            }
            seen++;
        }
        assertThat(seen).isEqualTo(13);
        String text = String.join(" ", readme).replace(",", "");
        JsonNode reading = expected.path("reading");
        assertThat(text).contains(reading.path("rowsRead").asInt() + " rows below the headings", reading.path("moneyIn").asInt() + " lines with \u20b9" + reading.path("moneyInSum").asString(),
                reading.path("moneyOut").asInt() + " row with \u20b9" + reading.path("moneyOutSum").asString());
    }
}
