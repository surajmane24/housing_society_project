package com.hsp.common.export;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

/** F-012 AC-13.4: exact, only what counts, and from zero for each reading. */
class RunningTotalTest {

    @Test
    void addsUpWhatWasRead() {
        RunningTotal<String> total = new RunningTotal<>(List.of("0.10", "0.20", "-5.00", "1234.56"), s -> !s.startsWith("-"), BigDecimal::new);
        assertThat(total.sum()).isEqualTo("0.00");
        var rows = total.iterator();
        rows.next();
        assertThat(total.sum()).isEqualTo("0.10");
        rows.forEachRemaining(s -> {});
        assertThat(total.sum()).isEqualTo("1234.86");
        assertThat(total.count()).isEqualTo(3);
        assertThat(total).hasSize(4);
        assertThat(total.sum()).isEqualTo("1234.86");
        assertThat(total.count()).as("a second reading starts from zero").isEqualTo(3);
    }
}
