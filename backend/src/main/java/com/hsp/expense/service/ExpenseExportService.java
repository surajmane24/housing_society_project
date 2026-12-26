package com.hsp.expense.service;

import com.hsp.common.export.ExportFormat;
import com.hsp.common.export.ExportGate;
import com.hsp.common.export.ExportGate.Content;
import com.hsp.common.export.ExportKind;
import com.hsp.common.export.ExportProperties;
import com.hsp.common.export.ExportedFile;
import com.hsp.common.export.FilterCodes;
import com.hsp.common.export.ReportDocument;
import com.hsp.common.export.ReportDocument.Column;
import com.hsp.common.export.ReportDocument.Kind;
import com.hsp.common.export.ReportDocument.Line;
import com.hsp.common.export.ReportDocument.Table;
import com.hsp.common.export.ReportTexts;
import com.hsp.common.export.RunningTotal;
import com.hsp.common.paging.PageQuery;
import com.hsp.common.security.CurrentUser;
import com.hsp.common.time.DateText;
import com.hsp.expense.dto.ExpenseListFilter;
import com.hsp.expense.entity.Expense;
import com.hsp.expense.entity.ExpenseStatus;
import com.hsp.expense.repository.ExpenseRepository;
import com.hsp.expense.service.ExpenseQueryService.Match;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

/**
 * The expenses of a month or a financial year as Excel (F-012 US-10, E10): every match of the list, with its own filter and in its order, read step by step. The
 * total row is the sum of the counted expenses among them. Of the bills the file holds the number only, no picture and no address (AC-10.4).
 */
@Service
public class ExpenseExportService {

    private static final int STEP = 1_000;

    /** @param files how many bills are attached */
    record Row(Expense expense, long files) {}

    private final ExpenseRepository expenses;
    private final ExpenseQueryService list;
    private final ExpenseFiles files;
    private final ExportGate gate;
    private final ExportProperties limits;

    public ExpenseExportService(ExpenseRepository expenses, ExpenseQueryService list, ExpenseFiles files, ExportGate gate, ExportProperties limits) {
        this.expenses = expenses;
        this.list = list;
        this.files = files;
        this.gate = gate;
        this.limits = limits;
    }

    /**
     * For a person with {@code EXPENSES_VIEW}, as the list.
     *
     * @throws com.hsp.common.error.HspException {@code EXPORT_PERIOD_REQUIRED} without a month and without a financial year
     */
    public ExportedFile export(CurrentUser caller, ExpenseListFilter filter, PageQuery order, ExportFormat format) {
        Match m = list.match(filter);
        boolean year = filter.financialYear() != null;
        if (!year && filter.month() == null) {
            throw ExportGate.periodMissing();
        }
        String period = year ? filter.financialYear() : filter.month().toString();
        return gate.make(caller, ExportKind.EXPENSES, format, () -> {
            long rows = expenses.countOf(m.from(), m.to(), m.categories(), m.statuses(), m.search());
            gate.refuseTooLarge(format, rows, limits.maxRows().expenses(), "EXPENSE_ROWS");
            ReportDocument document = document(filter, expenses.inSteps(page -> step(m, page), ExpenseQueryService.pageable(order).getSort(), STEP));
            Set<ExpenseStatus> statuses = filter.chosenStatuses();
            Map<String, Object> filters = new FilterCodes().add("category", filter.category()).add("status", statuses.isEmpty() ? null : statuses).end(filter.search(), order.sort());
            return new Content(document, "expenses", period, rows, Map.of(year ? "financialYear" : "month", period), filters);
        });
    }

    /** The number of files of all expenses of a step with one question. */
    private List<Row> step(Match m, Pageable page) {
        List<Expense> found = expenses.findStep(m.from(), m.to(), m.categories(), m.statuses(), m.search(), page);
        Map<UUID, Integer> bills = files.counts(found.stream().map(Expense::getId).toList());
        return found.stream().map(e -> new Row(e, bills.get(e.getId()))).toList();
    }

    static ReportDocument document(ExpenseListFilter filter, Iterable<Row> expenses) {
        List<Column<Row>> columns = List.of(
                new Column<>("Expense date", Kind.DATE, 10, r -> r.expense().getExpenseDate()),
                new Column<>(ReportTexts.CATEGORY, Kind.TEXT, 20, r -> ReportTexts.expenseCategory(r.expense().getCategory())),
                new Column<>("Paid to", Kind.TEXT, 20, r -> r.expense().getVendor()),
                new Column<>(ReportTexts.AMOUNT, Kind.MONEY, 12, r -> r.expense().getAmount()),
                new Column<>("Description", Kind.TEXT, 26, r -> r.expense().getDescription()),
                new Column<>("Bill number", Kind.TEXT, 12, r -> r.expense().getBillNumber()),
                new Column<>("Payment mode", Kind.TEXT, 10, r -> r.expense().getPaymentMode() == null ? null : ReportTexts.paymentMode(r.expense().getPaymentMode())),
                new Column<>("Payment reference", Kind.TEXT, 16, r -> r.expense().getPaymentReference()),
                new Column<>(ReportTexts.STATUS, Kind.TEXT, 14, r -> ReportTexts.expenseStatus(r.expense().getStatus())),
                new Column<>("Number of files", Kind.COUNT, 7, Row::files));
        RunningTotal<Row> counted = new RunningTotal<>(expenses, r -> r.expense().getStatus().isCounted(), r -> r.expense().getAmount());
        Table<Row> table = new Table<>(null, columns, counted,
                () -> Arrays.asList("Total of " + counted.count() + (counted.count() == 1 ? " expense" : " expenses") + " (only Recorded and Approved are counted)", null, null, counted.sum()),
                ReportTexts.NO_ROWS);
        return new ReportDocument(ReportTexts.EXPENSES, filter.financialYear() != null ? "Financial year " + filter.financialYear() : DateText.month(filter.month()), lines(filter), List.of(table),
                true);
    }

    /** AC-8.7: what the list was filtered by, besides the period. */
    private static List<Line> lines(ExpenseListFilter filter) {
        List<Line> lines = new ArrayList<>();
        if (filter.category() != null) {
            lines.add(new Line(ReportTexts.CATEGORY, ReportTexts.expenseCategory(filter.category())));
        }
        if (!filter.chosenStatuses().isEmpty()) {
            lines.add(new Line(ReportTexts.STATUS, filter.chosenStatuses().stream().map(ReportTexts::expenseStatus).collect(Collectors.joining(", "))));
        }
        if (FilterCodes.searched(filter.search())) {
            lines.add(new Line("Search", filter.search()));
        }
        return lines;
    }
}
