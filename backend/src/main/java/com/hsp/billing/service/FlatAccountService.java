package com.hsp.billing.service;

import com.hsp.billing.dto.AllocationKind;
import com.hsp.billing.dto.FlatAccount;
import com.hsp.billing.dto.OpenDue;
import com.hsp.billing.entity.Bill;
import com.hsp.billing.entity.DueKind;
import com.hsp.billing.entity.FlatCredit;
import com.hsp.billing.entity.FlatDue;
import com.hsp.billing.repository.BillRepository;
import com.hsp.billing.repository.FlatCreditRepository;
import com.hsp.billing.repository.FlatDueRepository;
import com.hsp.common.error.NotFoundException;
import com.hsp.common.tenancy.SocietyContext;
import com.hsp.common.time.BusinessTime;
import com.hsp.flat.service.FlatBillingFacts;
import com.hsp.flat.service.FlatBillingFacts.FlatRef;
import com.hsp.society.service.SocietyService;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** The account of one flat for the committee (F-005 US-6, US-9): open dues in the order they are settled, overdue, advance. */
@Service
public class FlatAccountService {

    private final FlatDueRepository dues;
    private final FlatCreditRepository credits;
    private final BillRepository bills;
    private final FlatBillingFacts facts;
    private final SocietyService societies;
    private final Clock clock;
    private final com.hsp.notification.api.NotificationService notifications;

    /** The three Dues reminder types of F-010 (design 5.8); "Last reminder" is the newest of any of them. */
    static final java.util.Set<String> DUES_REMINDER_TYPES = BillingNotificationTypes.DUES_TYPES;

    public FlatAccountService(FlatDueRepository dues, FlatCreditRepository credits, BillRepository bills, FlatBillingFacts facts, SocietyService societies, Clock clock,
            com.hsp.notification.api.NotificationService notifications) {
        this.notifications = notifications;
        this.dues = dues;
        this.credits = credits;
        this.bills = bills;
        this.facts = facts;
        this.societies = societies;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public FlatAccount get(UUID flatId) {
        FlatRef ref = facts.refs(List.of(flatId)).get(flatId);
        if (ref == null) {
            throw new NotFoundException("Flat not found");
        }
        LocalDate today = BusinessTime.today(clock);
        List<FlatDue> open = dues.openDues(List.of(flatId)).stream().sorted(Comparator.comparing((FlatDue d) -> d.getKind() == DueKind.OPENING ? 0 : 1)
                .thenComparing(FlatDue::getDueDate).thenComparing(d -> d.getBillNumber() == null ? "" : d.getBillNumber()).thenComparing(FlatDue::getId)).toList();
        Map<UUID, Bill> billOf = bills.findAllById(open.stream().map(FlatDue::getBillId).filter(java.util.Objects::nonNull).toList()).stream()
                .collect(Collectors.toMap(Bill::getId, Function.identity()));
        List<OpenDue> rows = open.stream().map(d -> openDue(d, billOf.get(d.getBillId()), today)).toList();
        BigDecimal total = open.stream().map(FlatDue::getOutstanding).reduce(BigDecimal.ZERO, BigDecimal::add).setScale(2);
        BigDecimal overdue = rows.stream().filter(OpenDue::overdue).map(OpenDue::outstanding).reduce(BigDecimal.ZERO, BigDecimal::add).setScale(2);
        BigDecimal advance = credits.openCredits(List.of(flatId)).stream().map(FlatCredit::getRemaining).reduce(BigDecimal.ZERO, BigDecimal::add).setScale(2);
        LocalDate oldest = open.stream().map(FlatDue::getDueDate).min(Comparator.naturalOrder()).orElse(null);
        int days = oldest == null || !today.isAfter(oldest) ? 0 : (int) ChronoUnit.DAYS.between(oldest, today);
        String owner = facts.primaryOwners(List.of(flatId)).get(flatId);
        FlatAccount.LastReminder last = notifications.lastRequest(flatId, DUES_REMINDER_TYPES).map(r -> new FlatAccount.LastReminder(r.at(), r.recipients())).orElse(null);
        return new FlatAccount(flatId, ref.label(), societies.letterhead(SocietyContext.require()).name(), owner, total, overdue, advance, oldest, days, rows, last);
    }

    /** Overdue from the day after the due date (AC-9.5). */
    static OpenDue openDue(FlatDue d, Bill bill, LocalDate today) {
        boolean overdue = today.isAfter(d.getDueDate());
        if (d.getKind() == DueKind.OPENING) {
            return new OpenDue(AllocationKind.OPENING, d.getDueDate().plusDays(1), null, null, null, null, null, d.getDueDate(), d.getOutstanding(), overdue, BillSettlements.statusOf(d));
        }
        return new OpenDue(AllocationKind.BILL, null, d.getBillId(), d.getBillNumber(), bill == null ? null : bill.getKind(), bill == null ? null : bill.getTitle(),
                bill == null ? null : BillingCalendar.toMonth(bill.getBillingMonth()), d.getDueDate(),
                d.getOutstanding(), overdue, BillSettlements.statusOf(d));
    }
}
