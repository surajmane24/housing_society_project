package com.hsp.billing.service;

import com.hsp.billing.dto.DuesExportRow;
import com.hsp.billing.dto.DuesFilter;
import com.hsp.billing.dto.DuesListItem;
import com.hsp.billing.dto.DuesOverview;
import com.hsp.billing.dto.DuesOverview.FlatsAndAmount;
import com.hsp.billing.dto.DuesPage;
import com.hsp.billing.dto.DuesTotals;
import com.hsp.billing.dto.DuesView;
import com.hsp.billing.dto.OverdueBand;
import com.hsp.billing.entity.DueKind;
import com.hsp.billing.repository.FlatCreditRepository;
import com.hsp.billing.repository.FlatDueRepository;
import com.hsp.billing.repository.FlatDueRepository.FlatDues;
import com.hsp.common.paging.FlatLabelOrder;
import com.hsp.common.paging.PageQuery;
import com.hsp.common.time.BusinessTime;
import com.hsp.flat.service.FlatBillingFacts;
import com.hsp.flat.service.FlatBillingFacts.FlatRef;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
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
    private static final int OWNERS_AT_ONCE = 500;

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
    public DuesPage list(DuesFilter filter, PageQuery page) {
        List<Row> rows = matching(allRows(), filter);
        rows.sort(comparator(page.sort(), filter.view()));
        DuesTotals totals = totals(rows);
        int from = (int) Math.min((long) page.page() * page.size(), rows.size());
        List<Row> shown = rows.subList(from, Math.min(rows.size(), from + page.size()));
        Map<UUID, String> owners = facts.primaryOwners(shown.stream().map(Row::flatId).toList());
        List<DuesListItem> items = shown.stream().map(r -> new DuesListItem(r.flatId(), r.label(), owners.get(r.flatId()), r.openingDues().setScale(2), r.billsOutstanding().setScale(2),
                r.totalDues().setScale(2), r.overdueAmount().setScale(2), r.oldestDueDate(), r.daysOverdue(), r.advance().setScale(2))).toList();
        return new DuesPage(items, page.page(), page.size(), totals.flats(), totals.totalDues(), totals.totalOverdue(), totals.totalAdvance());
    }

    /** The summary above the list with this filter (F-012 BR-3). */
    @Transactional(readOnly = true)
    public DuesTotals summary(DuesFilter filter) {
        return totals(matching(allRows(), filter));
    }

    /** The dues of today for the dashboard and the report: the summaries of the list with the filters of its seven links, read once. */
    @Transactional(readOnly = true)
    public DuesOverview overview() {
        List<Row> all = allRows();
        DuesTotals dues = totals(matching(all, DuesFilter.ALL_DUES));
        DuesTotals overdue = totals(matching(all, DuesFilter.OVERDUE));
        DuesTotals advances = totals(matching(all, DuesFilter.ADVANCES));
        List<DuesOverview.BandRow> bands = Arrays.stream(OverdueBand.values()).map(b -> {
            DuesTotals t = totals(matching(all, DuesFilter.overdue(b)));
            return new DuesOverview.BandRow(b, t.flats(), t.totalOverdue());
        }).toList();
        return new DuesOverview(new FlatsAndAmount(dues.flats(), dues.totalDues()), new FlatsAndAmount(overdue.flats(), overdue.totalOverdue()), bands,
                new FlatsAndAmount(advances.flats(), advances.totalAdvance()));
    }

    /** Every row of the list with this filter in this order, with wing and primary owner, for a file (F-012 AC-8.3). */
    @Transactional(readOnly = true)
    public List<DuesExportRow> all(DuesFilter filter, Sort sort) {
        List<Row> rows = matching(allRows(), filter);
        rows.sort(comparator(sort, filter.view()));
        Map<UUID, String> wings = facts.wingNames();
        List<DuesExportRow> out = new ArrayList<>(rows.size());
        for (int i = 0; i < rows.size(); i += OWNERS_AT_ONCE) {
            List<Row> some = rows.subList(i, Math.min(rows.size(), i + OWNERS_AT_ONCE));
            Map<UUID, String> owners = facts.primaryOwners(some.stream().map(Row::flatId).toList());
            some.forEach(r -> out.add(new DuesExportRow(wings.get(r.wingId()), r.label(), owners.get(r.flatId()), r.openingDues().setScale(2), r.billsOutstanding().setScale(2),
                    r.totalDues().setScale(2), r.overdueAmount().setScale(2), r.oldestDueDate(), r.daysOverdue(), r.advance().setScale(2))));
        }
        return out;
    }

    /**
     * F-010 E3, E4 (US-15): the flats of the dues list with this filter, in label order: flat id → flat label. The same
     * rows as {@link #list}, so "Send reminders" works on exactly the flats the committee sees.
     */
    @Transactional(readOnly = true)
    public Map<UUID, String> flatIds(DuesFilter filter) {
        List<Row> rows = matching(allRows(), filter);
        rows.sort(Comparator.comparing(Row::label, FlatLabelOrder.NATURAL).thenComparing(Row::flatId));
        Map<UUID, String> out = new java.util.LinkedHashMap<>();
        rows.forEach(r -> out.put(r.flatId(), r.label()));
        return out;
    }

    /** What each flat that owes something owes now, opening balance and bills together (F-012.1 BR-5 c). The advance is not taken off: with open dues there is none. */
    @Transactional(readOnly = true)
    public Map<UUID, BigDecimal> outstandingByFlat() {
        return dues.sumPerFlat(DueKind.OPENING, DueKind.BILL, BusinessTime.today(clock)).stream().collect(Collectors.toMap(FlatDues::getFlatId, d -> d.getTotalDues().setScale(2)));
    }

    /** One row for every live flat, also for one that owes nothing: the two sums and the flats, read once. */
    private List<Row> allRows() {
        LocalDate today = BusinessTime.today(clock);
        Map<UUID, FlatDues> sums = dues.sumPerFlat(DueKind.OPENING, DueKind.BILL, today).stream().collect(Collectors.toMap(FlatDues::getFlatId, Function.identity()));
        Map<UUID, BigDecimal> advance = new HashMap<>();
        credits.advancePerFlat().forEach(r -> advance.put((UUID) r[0], (BigDecimal) r[1]));
        List<Row> rows = new ArrayList<>();
        for (FlatRef f : facts.allRefs()) {
            FlatDues d = sums.get(f.flatId());
            LocalDate oldest = d == null ? null : d.getOldestDueDate();
            int days = oldest == null || !today.isAfter(oldest) ? 0 : (int) ChronoUnit.DAYS.between(oldest, today);
            rows.add(new Row(f.flatId(), f.label(), f.wingId(), d == null ? ZERO : d.getOpeningDues(), d == null ? ZERO : d.getBillsOutstanding(), d == null ? ZERO : d.getTotalDues(),
                    d == null ? ZERO : d.getOverdueAmount(), oldest, days, advance.getOrDefault(f.flatId(), ZERO)));
        }
        return rows;
    }

    private static List<Row> matching(List<Row> rows, DuesFilter filter) {
        return rows.stream().filter(r -> matches(r, filter)).collect(Collectors.toCollection(ArrayList::new));
    }

    /** The one rule for who is on the list; the figures, the reminders and the file use it too. A flat has an oldest due exactly when it owes something. */
    private static boolean matches(Row r, DuesFilter f) {
        if (f.wingId() != null && !f.wingId().equals(r.wingId())) {
            return false;
        }
        String text = f.search() == null ? "" : f.search().strip().toLowerCase(Locale.ROOT);
        String label = r.label().toLowerCase(Locale.ROOT);
        if (!text.isEmpty() && !label.contains(text) && !label.replace("-", "").contains(text)) {
            return false;
        }
        if (f.view() == DuesView.ADVANCE) {
            return r.advance().signum() > 0;
        }
        return r.oldestDueDate() != null && (!f.overdueOnly() || r.overdueAmount().signum() > 0) && (f.band() == null || f.band().contains(r.daysOverdue()));
    }

    private static DuesTotals totals(List<Row> rows) {
        return new DuesTotals(rows.size(), sum(rows, Row::totalDues), sum(rows, Row::overdueAmount), sum(rows, Row::advance));
    }

    private static BigDecimal sum(List<Row> rows, Function<Row, BigDecimal> amount) {
        return rows.stream().map(amount).reduce(BigDecimal.ZERO, BigDecimal::add).setScale(2);
    }

    /** The client's sort (first order only), else highest total (or highest advance) first; ties by flat label. */
    private static Comparator<Row> comparator(Sort sort, DuesView view) {
        Comparator<Row> byLabel = Comparator.comparing(Row::label, FlatLabelOrder.NATURAL).thenComparing(Row::flatId);
        Sort.Order o = sort.isUnsorted() ? null : sort.iterator().next();
        String field = o == null ? (view == DuesView.ADVANCE ? "advance" : "totalDues") : o.getProperty();
        boolean desc = o == null ? !"flatLabel".equals(field) : o.isDescending();
        Comparator<Row> main = switch (field) {
            case "flatLabel" -> Comparator.comparing(Row::label, FlatLabelOrder.NATURAL);
            case "overdueAmount" -> Comparator.comparing(Row::overdueAmount);
            case "daysOverdue" -> Comparator.comparingInt(Row::daysOverdue);
            case "advance" -> Comparator.comparing(Row::advance);
            default -> Comparator.comparing(Row::totalDues);
        };
        return (desc ? main.reversed() : main).thenComparing(byLabel);
    }
}
