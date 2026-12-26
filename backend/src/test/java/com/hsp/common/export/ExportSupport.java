package com.hsp.common.export;

import com.hsp.common.export.ExportGate.Content;
import com.hsp.common.export.ReportDocument.Column;
import com.hsp.common.export.ReportDocument.Kind;
import com.hsp.common.export.ReportDocument.Line;
import com.hsp.common.export.ReportDocument.Table;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/** A small document with a column of each kind. */
final class ExportSupport {

    record Item(String text, BigDecimal amount, Long count, LocalDate day) {}

    private ExportSupport() {}

    static ReportDocument document(List<Item> rows) {
        List<Column<Item>> columns = List.of(new Column<>("Name", Kind.TEXT, 20, Item::text), new Column<>("Amount", Kind.MONEY, 10, Item::amount), new Column<>("Number", Kind.COUNT, 8, Item::count),
                new Column<>("Day", Kind.DATE, 10, Item::day));
        BigDecimal sum = rows.stream().map(Item::amount).reduce(new BigDecimal("0.00"), BigDecimal::add);
        return new ReportDocument("Test report", "December 2026", List.of(new Line("Search", "=2+2"), Line.note("A sentence.")),
                List.of(new Table<>("Things", columns, rows, () -> java.util.Arrays.asList("Total", sum, (long) rows.size(), null), "No rows match"),
                        new ReportDocument.Facts("Facts", List.of(new ReportDocument.Fact("Owed", Kind.MONEY, new BigDecimal("-12000.00")), new ReportDocument.Fact("How many", Kind.COUNT, 3L)))),
                false);
    }

    static Item item(String text, String amount) {
        return new Item(text, new BigDecimal(amount), 1L, LocalDate.of(2026, 12, 26));
    }

    static Content content() {
        return new Content(document(List.of(item("One", "0.10"))), "test-report", "2026-12", 1, Map.of("month", "2026-12"), Map.of("searchUsed", true));
    }
}
