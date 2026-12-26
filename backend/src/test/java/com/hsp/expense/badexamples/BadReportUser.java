package com.hsp.expense.badexamples;

import com.hsp.report.service.DashboardService;

/** F-012 (ADR-018): a feature that knows the reports above it. */
public class BadReportUser {

    public String name(DashboardService dashboard) {
        return dashboard.toString();
    }
}
