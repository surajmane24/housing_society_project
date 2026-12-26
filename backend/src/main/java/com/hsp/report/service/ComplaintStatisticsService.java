package com.hsp.report.service;

import com.hsp.common.time.ReportPeriod;
import com.hsp.complaint.dto.ComplaintPeriodFigures.Raised;
import com.hsp.complaint.service.ComplaintFigures;
import com.hsp.complaint.service.ComplaintQueryService;
import com.hsp.report.dto.ComplaintStatistics;
import com.hsp.report.dto.ComplaintStatistics.RaisedTotal;
import java.time.Clock;
import java.time.YearMonth;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** The report "Complaint statistics" (F-012 US-7; E6), for a person with {@code COMPLAINTS_MANAGE}. It counts nothing itself: {@link ComplaintFigures} does. */
@Service
@Transactional(readOnly = true)
public class ComplaintStatisticsService {

    private final ComplaintFigures figures;
    private final ComplaintQueryService queries;
    private final Clock clock;

    public ComplaintStatisticsService(ComplaintFigures figures, ComplaintQueryService queries, Clock clock) {
        this.figures = figures;
        this.queries = queries;
        this.clock = clock;
    }

    /** Of a month or a financial year, not both; neither: the current month. */
    public ComplaintStatistics statistics(YearMonth month, String financialYear) {
        ReportPeriod p = ReportPeriod.of(month, financialYear, clock);
        Raised raised = figures.raised(p.from(), p.to());
        return new ComplaintStatistics(p, clock.instant(), queries.figures(), raised.categories(), new RaisedTotal(raised.total(), raised.notClosed()), figures.closed(p.from(), p.to()),
                figures.ratings(p.from(), p.to()));
    }
}
