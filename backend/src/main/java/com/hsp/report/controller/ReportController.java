package com.hsp.report.controller;

import com.hsp.common.security.CurrentUser;
import com.hsp.report.dto.CollectionsReport;
import com.hsp.report.dto.ComplaintStatistics;
import com.hsp.report.service.CollectionsReportService;
import com.hsp.report.service.ComplaintStatisticsService;
import java.time.YearMonth;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** The two reports of the committee (F-012 E4, E6). */
@RestController
@RequestMapping("/api/v1/reports")
public class ReportController {

    private final CollectionsReportService collections;
    private final ComplaintStatisticsService complaints;

    public ReportController(CollectionsReportService collections, ComplaintStatisticsService complaints) {
        this.collections = collections;
        this.complaints = complaints;
    }

    /** {@code financialYear} for example {@code 2026-27}; absent: the current one in India. */
    @GetMapping("/collections-expenses")
    @PreAuthorize("hasAuthority('DUES_VIEW')")
    public CollectionsReport collectionsAndExpenses(@RequestParam(required = false) String financialYear) {
        return collections.report(CurrentUser.require(), financialYear);
    }

    /** At most one of the two; none: the current month in India. */
    @GetMapping("/complaint-statistics")
    @PreAuthorize("hasAuthority('COMPLAINTS_MANAGE')")
    public ComplaintStatistics complaintStatistics(@RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM") YearMonth month, @RequestParam(required = false) String financialYear) {
        return complaints.statistics(month, financialYear);
    }
}
