package com.hsp.complaint.service;

import com.hsp.common.time.BusinessTime;
import com.hsp.complaint.dto.ComplaintPeriodFigures;
import com.hsp.complaint.dto.ComplaintPeriodFigures.CategoryCount;
import com.hsp.complaint.dto.ComplaintPeriodFigures.Closed;
import com.hsp.complaint.dto.ComplaintPeriodFigures.Raised;
import com.hsp.complaint.dto.HandlerComplaintFigures;
import com.hsp.complaint.entity.ClosedHow;
import com.hsp.complaint.entity.ComplaintCategory;
import com.hsp.complaint.repository.ComplaintRepository;
import com.hsp.complaint.repository.ComplaintRepository.Counts;
import com.hsp.complaint.repository.ComplaintRepository.OfCategory;
import com.hsp.complaint.repository.ComplaintRepository.OfClosing;
import com.hsp.complaint.repository.ComplaintRepository.Ratings;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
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

    /** By the moment of raising, both days included, in India: withdrawn ones, ones without a text and ones of people who have left count too (F-012 AC-7.5). */
    public Raised raised(LocalDate from, LocalDate to) {
        Map<ComplaintCategory, OfCategory> found = complaints.countRaisedByCategory(BusinessTime.startOfDay(from), BusinessTime.startOfDay(to.plusDays(1))).stream()
                .collect(Collectors.toMap(OfCategory::getCategory, Function.identity()));
        List<CategoryCount> rows = Arrays.stream(ComplaintCategory.values()).map(c -> {
            OfCategory n = found.get(c);
            return n == null ? new CategoryCount(c, 0, 0) : new CategoryCount(c, n.getRaised(), n.getNotClosed());
        }).toList();
        return new Raised(rows.stream().mapToLong(CategoryCount::raised).sum(), rows.stream().mapToLong(CategoryCount::notClosed).sum(), rows);
    }

    /** By the moment of closing, both days included, in India (F-012 AC-7.2). A complaint that was opened again is not closed. */
    public Closed closed(LocalDate from, LocalDate to) {
        Map<ClosedHow, Long> found = complaints.countClosedByHow(BusinessTime.startOfDay(from), BusinessTime.startOfDay(to.plusDays(1))).stream()
                .collect(Collectors.toMap(OfClosing::getHow, OfClosing::getCount));
        return new Closed(found.values().stream().mapToLong(Long::longValue).sum(), found.getOrDefault(ClosedHow.CONFIRMED, 0L), found.getOrDefault(ClosedHow.AUTO, 0L),
                found.getOrDefault(ClosedHow.WITHDRAWN, 0L));
    }

    /** By the moment the rating was given, both days included, in India (F-012 AC-7.4). */
    public ComplaintPeriodFigures.Ratings ratings(LocalDate from, LocalDate to) {
        Ratings r = complaints.ratingsBetween(BusinessTime.startOfDay(from), BusinessTime.startOfDay(to.plusDays(1)));
        return new ComplaintPeriodFigures.Ratings(average(r.getStars(), r.getCount()), r.getCount());
    }

    /** Null without a rating; 4.25 is 4.3. */
    static Double average(Long stars, long count) {
        return count == 0 ? null : BigDecimal.valueOf(stars).divide(BigDecimal.valueOf(count), 1, RoundingMode.HALF_UP).doubleValue();
    }
}
