package com.hsp.complaint.service;

import com.hsp.complaint.dto.HandlerComplaintFigures;
import com.hsp.complaint.repository.ComplaintRepository;
import com.hsp.complaint.repository.ComplaintRepository.Counts;
import com.hsp.complaint.repository.ComplaintRepository.Ratings;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * How many complaints there are, and how they are rated (F-009 C-6). The only place that counts complaints of a society: the numbers above the list use it, and
 * the dashboard and the reports (F-012) must, so all screens agree. The caller decides who may see them.
 */
@Service
@Transactional(readOnly = true)
public class ComplaintFigures {

    /** The average counts the ratings given in this time (AC-12.6). */
    static final Duration RATED_WITHIN = Duration.ofDays(90);

    /** Stands for "nobody": the database has no empty list. */
    private static final UUID NOBODY = new UUID(0, 0);

    private final ComplaintRepository complaints;
    private final Clock clock;

    public ComplaintFigures(ComplaintRepository complaints, Clock clock) {
        this.complaints = complaints;
        this.clock = clock;
    }

    /** @param handlerIds who handles complaints now ({@link ComplaintHandlers#current()}): an assignee who is none of them counts as nobody (AC-7.5) */
    public HandlerComplaintFigures now(Collection<UUID> handlerIds) {
        Instant now = clock.instant();
        Counts c = complaints.countNotClosed(handlerIds.isEmpty() ? List.of(NOBODY) : handlerIds, now);
        Ratings r = complaints.ratingsSince(now.minus(RATED_WITHIN));
        return new HandlerComplaintFigures(c.getOpen(), c.getInProgress(), c.getResolved(), c.getPastTarget(), c.getUnassigned(), average(r.getStars(), r.getCount()), r.getCount());
    }

    /** Null without a rating; 4.25 is 4.3. */
    static Double average(Long stars, long count) {
        return count == 0 ? null : BigDecimal.valueOf(stars).divide(BigDecimal.valueOf(count), 1, RoundingMode.HALF_UP).doubleValue();
    }
}
