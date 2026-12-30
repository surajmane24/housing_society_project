package com.hsp.report.controller;

import com.hsp.common.limit.LimitedRequest;
import com.hsp.common.limit.RequestLimit;
import com.hsp.common.security.CurrentUser;
import com.hsp.report.dto.DashboardCollections;
import com.hsp.report.dto.DashboardComplaints;
import com.hsp.report.dto.DashboardIncomeExpenses;
import com.hsp.report.service.DashboardService;
import java.time.YearMonth;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** The dashboard of the committee (F-012 E1 to E3): one address for each part, so that a part has exactly one permission. {@code month} absent: the current month in India. */
@RestController
@RequestMapping("/api/v1/dashboard")
public class DashboardController {

    private final DashboardService service;

    public DashboardController(DashboardService service) {
        this.service = service;
    }

    @GetMapping("/collections")
    @PreAuthorize("hasAuthority('DUES_VIEW')")
    @RequestLimit(LimitedRequest.READS)
    public DashboardCollections collections(@RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM") YearMonth month) {
        return service.collections(CurrentUser.require(), month);
    }

    @GetMapping("/income-expenses")
    @PreAuthorize("hasAuthority('EXPENSES_VIEW')")
    @RequestLimit(LimitedRequest.READS)
    public DashboardIncomeExpenses incomeExpenses(@RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM") YearMonth month) {
        return service.incomeExpenses(CurrentUser.require(), month);
    }

    @GetMapping("/complaints")
    @PreAuthorize("hasAuthority('COMPLAINTS_MANAGE')")
    @RequestLimit(LimitedRequest.READS)
    public DashboardComplaints complaints(@RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM") YearMonth month) {
        return service.complaints(month);
    }
}
