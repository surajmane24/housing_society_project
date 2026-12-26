package com.hsp.report.service;

import com.hsp.billing.dto.DuesOverview;
import com.hsp.billing.dto.DuesOverview.FlatsAndAmount;
import com.hsp.common.export.ExportFormat;
import com.hsp.common.export.ExportGate;
import com.hsp.common.export.ExportGate.Content;
import com.hsp.common.export.ExportKind;
import com.hsp.common.export.ExportedFile;
import com.hsp.common.export.ReportDocument;
import com.hsp.common.export.ReportDocument.Column;
import com.hsp.common.export.ReportDocument.Fact;
import com.hsp.common.export.ReportDocument.Facts;
import com.hsp.common.export.ReportDocument.Kind;
import com.hsp.common.export.ReportDocument.Line;
import com.hsp.common.export.ReportDocument.Section;
import com.hsp.common.export.ReportDocument.Table;
import com.hsp.common.export.ReportTexts;
import com.hsp.common.security.CurrentUser;
import com.hsp.common.time.DateText;
import com.hsp.common.time.ReportPeriod;
import com.hsp.complaint.dto.ComplaintPeriodFigures.CategoryCount;
import com.hsp.complaint.dto.HandlerComplaintFigures;
import com.hsp.expense.dto.ExpenseSummary.CategoryRow;
import com.hsp.report.dto.CollectionsReport;
import com.hsp.report.dto.CollectionsReport.MonthRow;
import com.hsp.report.dto.ComplaintStatistics;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.stereotype.Service;

/**
 * The two reports as Excel and PDF (F-012 US-8, US-9; E5, E7). A file is made from the same object that the screen shows, asked for inside the transaction of the
 * file, so the two cannot differ (AC-8.2); a column the person may not see is not in it either.
 */
@Service
public class ReportFiles {

    /** One line of the dues of today. */
    record DuesLine(String text, long flats, BigDecimal amount) {}

    private final ExportGate gate;
    private final CollectionsReportService collections;
    private final ComplaintStatisticsService complaints;

    public ReportFiles(ExportGate gate, CollectionsReportService collections, ComplaintStatisticsService complaints) {
        this.gate = gate;
        this.collections = collections;
        this.complaints = complaints;
    }

    /** For a person with {@code DUES_VIEW}, as the report itself. */
    public ExportedFile collections(CurrentUser caller, String financialYear, ExportFormat format) {
        return gate.make(caller, ExportKind.COLLECTIONS_EXPENSES, format, () -> {
            CollectionsReport report = collections.report(caller, financialYear);
            return new Content(document(report), "collections-and-expenses", report.financialYear(), report.months().size(), Map.of("financialYear", report.financialYear()), Map.of());
        });
    }

    /** For a person with {@code COMPLAINTS_MANAGE}: numbers and categories only (AC-7.6). */
    public ExportedFile complaints(CurrentUser caller, YearMonth month, String financialYear, ExportFormat format) {
        return gate.make(caller, ExportKind.COMPLAINT_STATISTICS, format, () -> {
            ComplaintStatistics s = complaints.statistics(month, financialYear);
            boolean year = s.period().kind() == ReportPeriod.Kind.FINANCIAL_YEAR;
            return new Content(document(s), "complaint-statistics", s.period().value(), s.categories().size(), Map.of(year ? "financialYear" : "month", s.period().value()), Map.of());
        });
    }

    static ReportDocument document(CollectionsReport r) {
        List<Section> sections = new ArrayList<>();
        sections.add(months(r));
        if (r.spentByCategory() != null) {
            sections.add(new Table<>("Spent by category (" + r.financialYear() + ")",
                    List.of(new Column<CategoryRow>(ReportTexts.CATEGORY, Kind.TEXT, 24, c -> ReportTexts.expenseCategory(c.category())), new Column<>("Number", Kind.COUNT, 10, CategoryRow::count),
                            new Column<>(ReportTexts.AMOUNT, Kind.MONEY, 14, CategoryRow::amount)),
                    r.spentByCategory(), () -> Arrays.asList(ReportTexts.TOTAL, null, r.spentTotal()), ReportTexts.NONE_SPENT));
        }
        sections.add(dues(r.dues(), r.madeAt()));
        return new ReportDocument(ReportTexts.COLLECTIONS, "Financial year " + r.financialYear(),
                List.of(Line.note(ReportTexts.DUES_NOTE), Line.note(ReportTexts.INCOME_NOTE), Line.note(ReportTexts.OVERDUE_NOTE)), sections, false);
    }

    /** Billed and spent only for a person who may see them: without the permission the report holds null in the total row too. */
    private static Table<MonthRow> months(CollectionsReport r) {
        List<Column<MonthRow>> columns = new ArrayList<>();
        List<Object> total = new ArrayList<>();
        columns.add(new Column<>(ReportTexts.MONTH, Kind.TEXT, 12, m -> DateText.month(m.month())));
        total.add(ReportTexts.TOTAL);
        if (r.total().billed() != null) {
            columns.add(new Column<>(ReportTexts.BILLED, Kind.MONEY, 14, MonthRow::billed));
            total.add(r.total().billed());
        }
        columns.add(new Column<>(ReportTexts.RECEIVED, Kind.MONEY, 14, MonthRow::received));
        total.add(r.total().received());
        if (r.total().spent() != null) {
            columns.add(new Column<>(ReportTexts.SPENT, Kind.MONEY, 14, MonthRow::spent));
            total.add(r.total().spent());
            columns.add(new Column<>(ReportTexts.RECEIVED_MINUS_SPENT, Kind.MONEY, 14, MonthRow::receivedMinusSpent));
            total.add(r.total().receivedMinusSpent());
        }
        return new Table<>(null, columns, r.months(), () -> total, ReportTexts.NO_ROWS);
    }

    private static Table<DuesLine> dues(DuesOverview dues, Instant at) {
        List<DuesLine> lines = new ArrayList<>();
        lines.add(line(ReportTexts.TOTAL_DUES, dues.total()));
        lines.add(line(ReportTexts.OVERDUE_DUES, dues.overdue()));
        dues.bands().forEach(b -> lines.add(new DuesLine("Overdue " + ReportTexts.band(b.band()).toLowerCase(Locale.ROOT), b.flats(), b.amount())));
        lines.add(line(ReportTexts.ADVANCES_HELD, dues.advance()));
        return new Table<>("Dues as on " + DateText.dateTime(at) + " IST",
                List.of(new Column<>("Dues", Kind.TEXT, 24, DuesLine::text), new Column<>("Flats", Kind.COUNT, 10, DuesLine::flats), new Column<>(ReportTexts.AMOUNT, Kind.MONEY, 14, DuesLine::amount)),
                lines, null, ReportTexts.NO_ROWS);
    }

    private static DuesLine line(String text, FlatsAndAmount figure) {
        return new DuesLine(text, figure.flats(), figure.amount());
    }

    static ReportDocument document(ComplaintStatistics s) {
        ReportPeriod p = s.period();
        Table<CategoryCount> raised = new Table<>(null,
                List.of(new Column<>(ReportTexts.CATEGORY, Kind.TEXT, 26, c -> ReportTexts.complaintCategory(c.category())), new Column<>(ReportTexts.RAISED, Kind.COUNT, 14, CategoryCount::raised),
                        new Column<>(ReportTexts.NOT_CLOSED, Kind.COUNT, 14, CategoryCount::notClosed)),
                s.categories(), () -> List.of(ReportTexts.TOTAL, s.total().raised(), s.total().notClosed()), ReportTexts.NO_ROWS);
        Facts period = new Facts("In the period", List.of(count(ReportTexts.CLOSED, s.closed().total()), count("Confirmed by the resident", s.closed().confirmed()),
                count("Closed automatically", s.closed().auto()), count("Withdrawn by the resident", s.closed().withdrawn()),
                new Fact("Ratings given in the period", Kind.TEXT, ratings(s.ratings().average(), s.ratings().count(), ReportTexts.NO_RATINGS))));
        HandlerComplaintFigures n = s.now();
        Facts now = new Facts("Complaints as on " + DateText.dateTime(s.madeAt()) + " IST", List.of(count("Open", n.open()), count("In progress", n.inProgress()),
                count("Resolved and waiting for the resident", n.resolved()), count("Past target", n.pastTarget()), count("Unassigned", n.unassigned()),
                new Fact("Average rating of the last 90 days", Kind.TEXT, ratings(n.ratingAverage(), n.ratingCount(), "No ratings"))));
        return new ReportDocument(ReportTexts.STATISTICS, p.kind() == ReportPeriod.Kind.FINANCIAL_YEAR ? "Financial year " + p.value() : DateText.month(YearMonth.from(p.from())), List.of(),
                List.of(raised, period, now), false);
    }

    private static Fact count(String label, long number) {
        return new Fact(label, Kind.COUNT, number);
    }

    /** {@code 4.2 (38 ratings)}, the words of the screen (AC-7.4). */
    private static String ratings(Double average, long count, String none) {
        return average == null || count == 0 ? none : String.format(Locale.ROOT, "%.1f (%d %s)", average, count, count == 1 ? "rating" : "ratings");
    }
}
