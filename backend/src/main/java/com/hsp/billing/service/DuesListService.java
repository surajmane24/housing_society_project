package com.hsp.billing.service;

import com.hsp.billing.dto.DuesListItem;
import com.hsp.billing.dto.DuesPage;
import com.hsp.billing.dto.DuesView;
import com.hsp.billing.dto.OverdueBand;
import com.hsp.billing.entity.DueKind;
import com.hsp.billing.repository.FlatCreditRepository;
import com.hsp.billing.repository.FlatDueRepository;
import com.hsp.billing.repository.FlatDueRepository.FlatDues;
import com.hsp.common.paging.PageQuery;
import com.hsp.common.time.BusinessTime;
import com.hsp.flat.service.FlatBillingFacts;
import com.hsp.flat.service.FlatBillingFacts.FlatRef;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The dues list of the committee (F-005 US-9, D-6): ONE sum per flat over the open dues and ONE over the open credits; filtering,
 * sorting and paging happen in Java on at most one row per flat, and owner names are looked up only for the rows shown.
 */
@Service
public class DuesListService {

    /** One flat before filtering. */
    record Row(UUID flatId, String label, UUID wingId, BigDecimal openingDues, BigDecimal billsOutstanding, BigDecimal totalDues, BigDecimal overdueAmount,
            LocalDate oldestDueDate, int daysOverdue, BigDecimal advance) {}

    private static final BigDecimal ZERO = new BigDecimal("0.00");

    private final FlatDueRepository dues;
    private final FlatCreditRepository credits;
    private final FlatBillingFacts facts;
    private final Clock clock;

    public DuesListService(FlatDueRepository dues, FlatCreditRepository credits, FlatBillingFacts facts, Clock clock) {
        this.dues = dues;
        this.credits = credits;
        this.facts = facts;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public DuesPage list(DuesView view, UUID wingId, boolean overdueOnly, OverdueBand band, String search, PageQuery page) {
        DuesView v = view == null ? DuesView.DUES : view;
        List<Row> rows = rows(v, wingId, overdueOnly, band, search);
        rows.sort(comparator(page.sort(), v));
        BigDecimal totalDues = rows.stream().map(Row::totalDues).reduce(BigDecimal.ZERO, BigDecimal::add).setScale(2);
        BigDecimal totalOverdue = rows.stream().map(Row::overdueAmount).reduce(BigDecimal.ZERO, BigDecimal::add).setScale(2);
        BigDecimal totalAdvance = rows.stream().map(Row::advance).reduce(BigDecimal.ZERO, BigDecimal::add).setScale(2);
        int from = (int) Math.min((long) page.page() * page.size(), rows.size());
        List<Row> shown = rows.subList(from, Math.min(rows.size(), from + page.size()));
        Map<UUID, String> owners = facts.primaryOwners(shown.stream().map(Row::flatId).toList());
        List<DuesListItem> items = shown.stream().map(r -> new DuesListItem(r.flatId(), r.label(), owners.get(r.flatId()), r.openingDues().setScale(2), r.billsOutstanding().setScale(2),
                r.totalDues().setScale(2), r.overdueAmount().setScale(2), r.oldestDueDate(), r.daysOverdue(), r.advance().setScale(2))).toList();
        return new DuesPage(items, page.page(), page.size(), rows.size(), totalDues, totalOverdue, totalAdvance);
    }

    /**
     * F-010 E3, E4 (US-15): the flats of the dues list (view DUES) with these filters, in label order: flat id → flat label. The same
     * rows as {@link #list}, so "Send reminders" works on exactly the flats the committee sees.
     */
    @Transactional(readOnly = true)
    public Map<UUID, String> flatIds(UUID wingId, boolean overdueOnly, OverdueBand band, String search) {
        List<Row> rows = rows(DuesView.DUES, wingId, overdueOnly, band, search);
        rows.sort(Comparator.comparing(Row::label, String.CASE_INSENSITIVE_ORDER).thenComparing(Row::flatId));
        Map<UUID, String> out = new java.util.LinkedHashMap<>();
        rows.forEach(r -> out.put(r.flatId(), r.label()));
        return out;
    }

    /** One row per flat that passes the filters (before sorting and paging). */
    private List<Row> rows(DuesView v, UUID wingId, boolean overdueOnly, OverdueBand band, String search) {
        LocalDate today = BusinessTime.today(clock);
        Map<UUID, FlatDues> sums = dues.sumPerFlat(DueKind.OPENING, DueKind.BILL, today).stream().collect(Collectors.toMap(FlatDues::getFlatId, Function.identity()));
        Map<UUID, BigDecimal> advance = new HashMap<>();
        credits.advancePerFlat().forEach(r -> advance.put((UUID) r[0], (BigDecimal) r[1]));
        String text = search == null ? "" : search.strip().toLowerCase(Locale.ROOT);
        List<Row> rows = new ArrayList<>();
        for (FlatRef f : facts.allRefs()) {
            FlatDues d = sums.get(f.flatId());
            BigDecimal adv = advance.getOrDefault(f.flatId(), ZERO);
            if (wingId != null && !wingId.equals(f.wingId())) {
                continue;
            }
            if (!text.isEmpty() && !f.label().toLowerCase(Locale.ROOT).contains(text) && !f.label().toLowerCase(Locale.ROOT).replace("-", "").contains(text)) {
                continue;
            }
            if (v == DuesView.ADVANCE ? adv.signum() <= 0 : d == null) {
                continue;
            }
            LocalDate oldest = d == null ? null : d.getOldestDueDate();
            int days = oldest == null || !today.isAfter(oldest) ? 0 : (int) ChronoUnit.DAYS.between(oldest, today);
            BigDecimal overdue = d == null ? ZERO : d.getOverdueAmount();
            if (v == DuesView.DUES && ((overdueOnly && overdue.signum() <= 0) || (band != null && !band.contains(days)))) {
                continue;
            }
            rows.add(new Row(f.flatId(), f.label(), f.wingId(), d == null ? ZERO : d.getOpeningDues(), d == null ? ZERO : d.getBillsOutstanding(), d == null ? ZERO : d.getTotalDues(), overdue,
                    oldest, days, adv));
        }
        return rows;
    }

    /** The client's sort (first order only), else highest total (or highest advance) first; ties by flat label. */
    private static Comparator<Row> comparator(Sort sort, DuesView view) {
        Comparator<Row> byLabel = Comparator.comparing(Row::label, String.CASE_INSENSITIVE_ORDER).thenComparing(Row::flatId);
        Sort.Order o = sort.isUnsorted() ? null : sort.iterator().next();
        String field = o == null ? (view == DuesView.ADVANCE ? "advance" : "totalDues") : o.getProperty();
        boolean desc = o == null ? !"flatLabel".equals(field) : o.isDescending();
        Comparator<Row> main = switch (field) {
            case "flatLabel" -> Comparator.comparing(Row::label, String.CASE_INSENSITIVE_ORDER);
            case "overdueAmount" -> Comparator.comparing(Row::overdueAmount);
            case "daysOverdue" -> Comparator.comparingInt(Row::daysOverdue);
            case "advance" -> Comparator.comparing(Row::advance);
            default -> Comparator.comparing(Row::totalDues);
        };
        return (desc ? main.reversed() : main).thenComparing(byLabel);
    }
}
