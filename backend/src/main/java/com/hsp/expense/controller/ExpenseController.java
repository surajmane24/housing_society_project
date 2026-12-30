package com.hsp.expense.controller;

import com.hsp.common.export.ExcelAnswer;
import com.hsp.common.export.ExportFormat;
import com.hsp.common.paging.PageQuery;
import com.hsp.common.paging.PagingParameters;
import com.hsp.common.paging.SortParameter;
import com.hsp.common.paging.SortableFields;
import com.hsp.common.security.CurrentUser;
import com.hsp.expense.dto.ExpenseApproveRequest;
import com.hsp.expense.dto.ExpenseChange;
import com.hsp.expense.dto.ExpenseDetails;
import com.hsp.expense.dto.ExpenseForm;
import com.hsp.expense.dto.ExpenseListFilter;
import com.hsp.expense.dto.ExpensePage;
import com.hsp.expense.dto.ExpenseReasonRequest;
import com.hsp.expense.entity.ExpenseCategory;
import com.hsp.expense.entity.ExpenseStatus;
import com.hsp.expense.service.ExpenseCommandService;
import com.hsp.expense.service.ExpenseCommandService.Entered;
import com.hsp.expense.service.ExpenseExportService;
import com.hsp.expense.service.ExpenseQueryService;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import java.time.YearMonth;
import java.util.List;
import java.util.UUID;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Expenses for Admin and Treasurer (F-007 design 3). There is no DELETE: an expense is cancelled with a reason (BR-5). */
@RestController
@Validated
@RequestMapping("/api/v1/expenses")
public class ExpenseController {

    private final ExpenseQueryService queries;
    private final ExpenseCommandService commands;
    private final ExpenseExportService exports;

    public ExpenseController(ExpenseQueryService queries, ExpenseCommandService commands, ExpenseExportService exports) {
        this.exports = exports;
        this.queries = queries;
        this.commands = commands;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('EXPENSES_VIEW')")
    @PagingParameters
    public ExpensePage list(@RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM") YearMonth month, @RequestParam(required = false) String financialYear,
            @RequestParam(required = false) ExpenseCategory category, @RequestParam(required = false) List<ExpenseStatus> status, @RequestParam(required = false) String search,
            @Parameter(hidden = true) @SortableFields({"expenseDate", "amount"}) PageQuery page) {
        return queries.list(new ExpenseListFilter(month, financialYear, category, status, search), page, CurrentUser.require().memberId());
    }

    /** F-012 E10: every expense of the list with these filters in this order, as Excel; only for a month or a financial year. */
    @GetMapping("/export")
    @PreAuthorize("hasAuthority('EXPENSES_VIEW')")
    @SortParameter
    @ExcelAnswer
    public ResponseEntity<byte[]> exportExpenses(@RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM") YearMonth month, @RequestParam(required = false) String financialYear,
            @RequestParam(required = false) ExpenseCategory category, @RequestParam(required = false) List<ExpenseStatus> status, @RequestParam(required = false) String search,
            @Parameter(required = true, schema = @Schema(allowableValues = "xlsx")) @RequestParam(required = false) String format,
            @Parameter(hidden = true) @SortableFields({"expenseDate", "amount"}) PageQuery order) {
        ExportFormat f = ExportFormat.parse(format, ExportFormat.XLSX);
        return exports.export(CurrentUser.require(), new ExpenseListFilter(month, financialYear, category, status, search), order, f).response();
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('EXPENSES_VIEW')")
    public ExpenseDetails get(@PathVariable UUID id) {
        return queries.get(id, CurrentUser.require().memberId());
    }

    @PostMapping
    @PreAuthorize("hasAuthority('EXPENSES_MANAGE')")
    public ResponseEntity<ExpenseDetails> create(@RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey, @Valid @RequestBody ExpenseForm form) {
        Entered r = commands.create(CurrentUser.require(), idempotencyKey, form);
        return ResponseEntity.status(r.created() ? HttpStatus.CREATED : HttpStatus.OK).body(r.expense());
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('EXPENSES_MANAGE')")
    public ExpenseDetails change(@PathVariable UUID id, @Valid @RequestBody ExpenseChange request) {
        return commands.change(CurrentUser.require(), id, request);
    }

    @PostMapping("/{id}/cancel")
    @PreAuthorize("hasAuthority('EXPENSES_MANAGE')")
    public ExpenseDetails cancel(@PathVariable UUID id, @Valid @RequestBody ExpenseReasonRequest request) {
        return commands.cancel(CurrentUser.require(), id, request.version(), request.reason());
    }

    @PostMapping("/{id}/approve")
    @PreAuthorize("hasAuthority('EXPENSES_APPROVE')")
    public ExpenseDetails approve(@PathVariable UUID id, @Valid @RequestBody ExpenseApproveRequest request) {
        return commands.approve(CurrentUser.require(), id, request.version());
    }

    @PostMapping("/{id}/reject")
    @PreAuthorize("hasAuthority('EXPENSES_APPROVE')")
    public ExpenseDetails reject(@PathVariable UUID id, @Valid @RequestBody ExpenseReasonRequest request) {
        return commands.reject(CurrentUser.require(), id, request.version(), request.reason());
    }
}
