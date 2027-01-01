package com.hsp.statement.matching;

import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.common.spreadsheet.GridLimits;
import com.hsp.statement.reading.StatementFiles;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.MatchResult;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * F-012.1 AC-12.4: this repository is public. The fixtures hold no form that only a real statement has. To add a made-up line: a long number holds {@code 0000} or begins
 * with {@code 555}, a UPI ID ends in {@code @bank}, a bank code is {@code ABCD}, {@code XABC} or {@code SETL}.
 */
class NoRealDataTest {

    private static final Path FOLDER = Path.of("../packages/shared/test-fixtures/bank-statement");
    private static final Pattern LONG_NUMBER = Pattern.compile("[0-9]{9,}");
    private static final Pattern MOBILE = Pattern.compile("(?<![0-9])(?:91|0)?[6-9][0-9]{9}(?![0-9])");
    private static final Pattern UPI_HANDLE = Pattern.compile("[A-Za-z0-9._-]@([A-Za-z]+)");
    private static final Pattern IFSC = Pattern.compile("(?<![A-Z0-9])([A-Z]{4})0[A-Z0-9]{6}(?![A-Z0-9])");

    private static List<String> found(String text) {
        List<String> out = new ArrayList<>();
        LONG_NUMBER.matcher(text).results().map(MatchResult::group).filter(n -> !n.contains("0000") && !n.startsWith("555") && !n.contains("555000")).forEach(out::add);
        MOBILE.matcher(text).results().map(MatchResult::group).filter(n -> !n.contains("0000")).forEach(out::add);
        UPI_HANDLE.matcher(text).results().map(m -> m.group(1).toLowerCase(java.util.Locale.ROOT)).filter(h -> !h.equals("bank") && !h.equals("bankx") && !h.equals("b") /* a handle that the bank has cut */).forEach(out::add);
        IFSC.matcher(text).results().map(m -> m.group(1)).filter(b -> !List.of("ABCD", "XABC", "SETL").contains(b)).forEach(out::add);
        return out;
    }

    @Test
    void theFixturesHoldOnlyMadeUpData() throws IOException {
        try (Stream<Path> files = Files.list(FOLDER)) {
            for (Path file : files.toList()) {
                String text = file.toString().endsWith(".xlsx")
                        ? StatementFiles.read(Files.readAllBytes(file), new GridLimits(1 << 20, 5000, 40, 2000, 1 << 21, 1 << 22)).grid().rows().toString()
                        : Files.readString(file);
                assertThat(found(text)).as(file.getFileName().toString()).isEmpty();
            }
        }
    }

    @Test
    void itFindsWhatItShouldFind() {
        // put together here, so that no such text stands in the repository
        assertThat(found("ACCOUNT " + "12345".repeat(2) + "1")).hasSize(1);
        assertThat(found("CALL " + "9" + "87654321".repeat(1) + "2")).isNotEmpty();
        assertThat(found("name@" + "realbank")).containsExactly("realbank");
        assertThat(found("WXYZ" + "0123456")).containsExactly("WXYZ");
        assertThat(found("UPI/CR/633700000001/A/ABCD/5550000302/a@bank ABCD0000302")).isEmpty();
    }
}
