package com.hsp.expense.controller;

import com.hsp.expense.dto.ExpenseSummary;
import com.hsp.expense.service.ExpenseQueryService;
import java.time.YearMonth;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Where the money went, by category and month (F-007 US-7, E8). */
@RestController
@RequestMapping("/api/v1/expense-summary")
public class ExpenseSummaryController {

    private final ExpenseQueryService queries;

    public ExpenseSummaryController(ExpenseQueryService queries) {
        this.queries = queries;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('EXPENSES_VIEW')")
    public ExpenseSummary summary(@RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM") YearMonth month) {
        return queries.summary(month);
    }
}
