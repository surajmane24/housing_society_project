package com.hsp.report.controller;

import com.hsp.common.export.ExportFormat;
import com.hsp.common.export.FileAnswer;
import com.hsp.common.limit.LimitedRequest;
import com.hsp.common.limit.RequestLimit;
import com.hsp.common.security.CurrentUser;
import com.hsp.report.dto.CollectionsReport;
import com.hsp.report.dto.ComplaintStatistics;
import com.hsp.report.service.CollectionsReportService;
import com.hsp.report.service.ComplaintStatisticsService;
import com.hsp.report.service.ReportFiles;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.YearMonth;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** The two reports of the committee (F-012 E4, E6) and their files (E5, E7), each with the permission of the report. */
@RestController
@RequestMapping("/api/v1/reports")
public class ReportController {

    private final CollectionsReportService collections;
    private final ComplaintStatisticsService complaints;
    private final ReportFiles files;

    public ReportController(CollectionsReportService collections, ComplaintStatisticsService complaints, ReportFiles files) {
        this.collections = collections;
        this.complaints = complaints;
        this.files = files;
    }

    /** {@code financialYear} for example {@code 2026-27}; absent: the current one in India. */
    @GetMapping("/collections-expenses")
    @PreAuthorize("hasAuthority('DUES_VIEW')")
    @RequestLimit(LimitedRequest.READS)
    public CollectionsReport collectionsAndExpenses(@RequestParam(required = false) String financialYear) {
        return collections.report(CurrentUser.require(), financialYear);
    }

    /** At most one of the two; none: the current month in India. */
    @GetMapping("/complaint-statistics")
    @PreAuthorize("hasAuthority('COMPLAINTS_MANAGE')")
    @RequestLimit(LimitedRequest.READS)
    public ComplaintStatistics complaintStatistics(@RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM") YearMonth month, @RequestParam(required = false) String financialYear) {
        return complaints.statistics(month, financialYear);
    }

    /** The report of this year as a file. */
    @GetMapping("/collections-expenses/export")
    @PreAuthorize("hasAuthority('DUES_VIEW')")
    @RequestLimit(LimitedRequest.READS)
    @FileAnswer
    public ResponseEntity<byte[]> exportCollectionsAndExpenses(@RequestParam(required = false) String financialYear,
            @Parameter(required = true, schema = @Schema(allowableValues = {"xlsx", "pdf"})) @RequestParam(required = false) String format) {
        ExportFormat f = ExportFormat.parse(format, ExportFormat.XLSX, ExportFormat.PDF);
        return files.collections(CurrentUser.require(), financialYear, f).response();
    }

    /** The statistics of this period as a file. */
    @GetMapping("/complaint-statistics/export")
    @PreAuthorize("hasAuthority('COMPLAINTS_MANAGE')")
    @RequestLimit(LimitedRequest.READS)
    @FileAnswer
    public ResponseEntity<byte[]> exportComplaintStatistics(@RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM") YearMonth month, @RequestParam(required = false) String financialYear,
            @Parameter(required = true, schema = @Schema(allowableValues = {"xlsx", "pdf"})) @RequestParam(required = false) String format) {
        ExportFormat f = ExportFormat.parse(format, ExportFormat.XLSX, ExportFormat.PDF);
        return files.complaints(CurrentUser.require(), month, financialYear, f).response();
    }
}
