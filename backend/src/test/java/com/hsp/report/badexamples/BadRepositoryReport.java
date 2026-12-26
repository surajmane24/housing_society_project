package com.hsp.report.badexamples;

import com.hsp.report.badexamples.repository.OwnReportRepository;

/**
 * F-012 (ADR-018): a report that reads for itself. Its sum would be a second one beside the list. (The repository of another feature is refused too, already by
 * {@code ArchitectureRulesTest.featuresDoNotTouchEachOthersRepositories}, which reads this package as well.)
 */
public class BadRepositoryReport {

    public long count(OwnReportRepository expenses) {
        return expenses.count();
    }
}
