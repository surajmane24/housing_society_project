package com.hsp.billing.service;

import com.hsp.billing.dto.DuesExportRow;
import com.hsp.billing.dto.DuesFilter;
import com.hsp.billing.dto.DuesTotals;
import com.hsp.billing.dto.DuesView;
import com.hsp.common.export.ExportFormat;
import com.hsp.common.export.ExportGate;
import com.hsp.common.export.ExportGate.Content;
import com.hsp.common.export.ExportKind;
import com.hsp.common.export.ExportProperties;
import com.hsp.common.export.ExportedFile;
import com.hsp.common.export.ReportDocument;
import com.hsp.common.export.ReportDocument.Column;
import com.hsp.common.export.ReportDocument.Fact;
import com.hsp.common.export.ReportDocument.Facts;
import com.hsp.common.export.ReportDocument.Kind;
import com.hsp.common.export.ReportDocument.Line;
import com.hsp.common.export.ReportDocument.Table;
import com.hsp.common.export.ReportTexts;
import com.hsp.common.security.CurrentUser;
import com.hsp.common.time.BusinessTime;
import com.hsp.common.time.DateText;
import com.hsp.flat.service.FlatBillingFacts;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

/**
 * The dues list as Excel and PDF (F-012 US-8, US-9; E8): every match in the order of the list, and the summary that stands above the list, from the methods the list
 * itself uses. With "Overdue only" or a band it is the defaulters list and says who decides (AC-6.4). No mobile number, no e-mail address and no name but the primary
 * owner's: {@link DuesExportRow} has none (AC-8.4).
 */
@Service
public class DuesExportService {

    private final DuesListService list;
    private final FlatBillingFacts facts;
    private final ExportGate gate;
    private final ExportProperties limits;
    private final Clock clock;

    public DuesExportService(DuesListService list, FlatBillingFacts facts, ExportGate gate, ExportProperties limits, Clock clock) {
        this.list = list;
        this.facts = facts;
        this.gate = gate;
        this.limits = limits;
        this.clock = clock;
    }

    /** For a person with {@code DUES_VIEW}, as the list. */
    public ExportedFile export(CurrentUser caller, DuesFilter filter, Sort sort, ExportFormat format) {
        return gate.make(caller, ExportKind.DUES, format, () -> {
            DuesTotals totals = list.summary(filter);
            gate.refuseTooLarge(format, totals.flats(), limits.maxRows().dues());
            String wing = filter.wingId() == null ? null : facts.wingName(filter.wingId()).orElse("Unknown wing");
            ReportDocument document = document(filter, wing, list.all(filter, sort), totals, BusinessTime.today(clock));
            return new Content(document, advances(filter) ? "advances" : overdue(filter) ? "overdue-dues" : "dues", null, totals.flats(), Map.of(), codes(filter, sort));
        });
    }

    static ReportDocument document(DuesFilter filter, String wing, List<DuesExportRow> rows, DuesTotals totals, LocalDate today) {
        boolean advances = advances(filter);
        boolean overdue = overdue(filter);
        List<Column<DuesExportRow>> columns = new ArrayList<>(List.of(
                new Column<>("Flat", Kind.TEXT, 8, DuesExportRow::flatLabel),
                new Column<>("Wing", Kind.TEXT, 9, DuesExportRow::wing),
                new Column<>("Primary owner", Kind.TEXT, 20, DuesExportRow::primaryOwnerName)));
        List<Fact> summary = new ArrayList<>(List.of(new Fact("Number of flats", Kind.COUNT, totals.flats())));
        if (advances) {
            columns.add(new Column<>("Advance", Kind.MONEY, 11, DuesExportRow::advance));
            summary.add(new Fact("Total advance", Kind.MONEY, totals.totalAdvance()));
        } else {
            columns.add(new Column<>("Opening dues", Kind.MONEY, 11, DuesExportRow::openingDues));
            columns.add(new Column<>("Bills outstanding", Kind.MONEY, 11, DuesExportRow::billsOutstanding));
            columns.add(new Column<>(ReportTexts.TOTAL_DUES, Kind.MONEY, 11, DuesExportRow::totalDues));
            columns.add(new Column<>("Overdue amount", Kind.MONEY, 11, DuesExportRow::overdueAmount));
            columns.add(new Column<>("Oldest due date", Kind.DATE, 10, DuesExportRow::oldestDueDate));
            columns.add(new Column<>("Days overdue", Kind.COUNT, 7, r -> r.daysOverdue() > 0 ? (long) r.daysOverdue() : null)); // empty as on the screen
            summary.add(new Fact(ReportTexts.TOTAL_DUES, Kind.MONEY, totals.totalDues()));
            summary.add(new Fact("Total overdue", Kind.MONEY, totals.totalOverdue()));
        }
        return new ReportDocument(advances ? ReportTexts.ADVANCES : overdue ? ReportTexts.OVERDUE_DUES : ReportTexts.DUES, "As on " + DateText.date(today), lines(filter, wing),
                List.of(new Table<>(null, columns, rows, null, ReportTexts.NO_ROWS), new Facts("Summary", summary)), !advances);
    }

    /** AC-8.7: what the list was filtered by, so that nobody takes a part for the whole. "Overdue only" and the days do not count in the view of the advances. */
    private static List<Line> lines(DuesFilter filter, String wing) {
        List<Line> lines = new ArrayList<>();
        if (overdue(filter)) {
            lines.add(Line.note(ReportTexts.OVERDUE_NOTE));
        }
        if (wing != null) {
            lines.add(new Line("Wing", wing));
        }
        if (overdue(filter) && filter.overdueOnly()) {
            lines.add(new Line("Overdue only", "Yes"));
        }
        if (overdue(filter) && filter.band() != null) {
            lines.add(new Line("Days overdue", ReportTexts.band(filter.band())));
        }
        if (searched(filter)) {
            lines.add(new Line("Search", filter.search()));
        }
        return lines;
    }

    /** For the audit row (AC-11.3): codes, and of the search only that there was one. */
    private static Map<String, Object> codes(DuesFilter filter, Sort sort) {
        Map<String, Object> codes = new LinkedHashMap<>();
        codes.put("view", filter.view());
        if (filter.wingId() != null) {
            codes.put("wingId", filter.wingId());
        }
        if (overdue(filter) && filter.overdueOnly()) {
            codes.put("overdueOnly", true);
        }
        if (overdue(filter) && filter.band() != null) {
            codes.put("band", filter.band());
        }
        codes.put("searchUsed", searched(filter));
        sort.stream().findFirst().ifPresent(o -> codes.put("sort", o.getProperty() + (o.isAscending() ? ",asc" : ",desc")));
        return codes;
    }

    private static boolean searched(DuesFilter filter) {
        return filter.search() != null && !filter.search().isBlank();
    }

    private static boolean advances(DuesFilter filter) {
        return filter.view() == DuesView.ADVANCE;
    }

    private static boolean overdue(DuesFilter filter) {
        return !advances(filter) && (filter.overdueOnly() || filter.band() != null);
    }
}
