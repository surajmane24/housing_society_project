package com.hsp.billing.service;

import com.hsp.billing.dto.AllocationKind;
import com.hsp.billing.dto.MyBillFlat;
import com.hsp.billing.dto.MyDues;
import com.hsp.billing.dto.MyFlatDues;
import com.hsp.billing.dto.MyPaymentPage;
import com.hsp.billing.dto.OpenDue;
import com.hsp.billing.dto.PaymentDetails;
import com.hsp.billing.dto.PaymentListItem;
import com.hsp.billing.entity.Bill;
import com.hsp.billing.entity.FlatDue;
import com.hsp.billing.entity.Payment;
import com.hsp.billing.repository.BillRepository;
import com.hsp.billing.repository.FlatCreditRepository;
import com.hsp.billing.repository.FlatDueRepository;
import com.hsp.billing.repository.PaymentRepository;
import com.hsp.common.error.NotFoundException;
import com.hsp.common.paging.FlatLabelOrder;
import com.hsp.common.paging.PageQuery;
import com.hsp.common.security.CurrentUser;
import com.hsp.common.time.BusinessTime;
import com.hsp.flat.entity.LinkRelation;
import com.hsp.flat.service.FlatBillingFacts.BillViewerLink;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * "My dues and payments" for owners and tenants (F-005 US-15, US-16). What is seen comes from {@link BillingVisibility}, never from the
 * request; a payment or flat that is not allowed is "not found" (AC-15.5).
 */
@Service
public class MyDuesService {

    private final BillingVisibility visibility;
    private final FlatDueRepository dues;
    private final FlatCreditRepository credits;
    private final BillRepository bills;
    private final PaymentRepository payments;
    private final PaymentViews views;
    private final Clock clock;

    public MyDuesService(BillingVisibility visibility, FlatDueRepository dues, FlatCreditRepository credits, BillRepository bills, PaymentRepository payments, PaymentViews views, Clock clock) {
        this.visibility = visibility;
        this.dues = dues;
        this.credits = credits;
        this.bills = bills;
        this.payments = payments;
        this.views = views;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public MyDues dues(CurrentUser caller) {
        List<BillViewerLink> links = BillingVisibility.perFlat(visibility.links(caller.memberId()));
        LocalDate today = BusinessTime.today(clock);
        List<MyFlatDues> out = new ArrayList<>();
        for (BillViewerLink l : links) {
            out.add(flatDues(l, today));
        }
        out.sort(Comparator.comparing(MyFlatDues::flatLabel, FlatLabelOrder.NATURAL));
        return new MyDues(out);
    }

    /**
     * What one link sees of its flat's dues today (the body of {@link #dues}, extracted for F-010 T-E1, design 5.8: dues reminders use the
     * same figures as "My dues and payments", AC-14.4). A tenant gets only the bills he may see, never opening dues or advance (BR-6).
     */
    @Transactional(readOnly = true)
    public MyFlatDues flatDues(BillViewerLink l, LocalDate today) {
        List<FlatDue> open = dues.openDues(List.of(l.flatId())).stream().sorted(Comparator.comparing((FlatDue d) -> d.getKind() == com.hsp.billing.entity.DueKind.OPENING ? 0 : 1)
                .thenComparing(FlatDue::getDueDate).thenComparing(d -> d.getBillNumber() == null ? "" : d.getBillNumber()).thenComparing(FlatDue::getId)).toList();
        Map<UUID, Bill> billOf = bills.findAllById(open.stream().map(FlatDue::getBillId).filter(java.util.Objects::nonNull).toList()).stream()
                .collect(Collectors.toMap(Bill::getId, Function.identity()));
        boolean owner = l.relation() == LinkRelation.OWNER;
        List<OpenDue> rows = new ArrayList<>();
        for (FlatDue d : open) {
            Bill b = billOf.get(d.getBillId());
            boolean seen = d.getKind() == com.hsp.billing.entity.DueKind.OPENING ? owner : visibility.canSeeBill(List.of(l), b);
            if (seen) {
                rows.add(FlatAccountService.openDue(d, b, today));
            }
        }
        BigDecimal total = rows.stream().map(OpenDue::outstanding).reduce(BigDecimal.ZERO, BigDecimal::add).setScale(2);
        BigDecimal overdue = rows.stream().filter(OpenDue::overdue).map(OpenDue::outstanding).reduce(BigDecimal.ZERO, BigDecimal::add).setScale(2);
        BigDecimal advance = null;
        BigDecimal opening = null;
        if (owner) {
            advance = visibleAdvance(l.flatId());
            opening = rows.stream().filter(r -> r.kind() == AllocationKind.OPENING).map(OpenDue::outstanding).reduce(BigDecimal.ZERO, BigDecimal::add).setScale(2);
            if (opening.signum() == 0) {
                opening = null;
            }
        }
        return new MyFlatDues(l.flatId(), l.label(), l.relation(), total, overdue, advance, opening, rows);
    }

    private BigDecimal visibleAdvance(UUID flatId) {
        return credits.openCredits(List.of(flatId)).stream().map(com.hsp.billing.entity.FlatCredit::getRemaining).reduce(BigDecimal.ZERO, BigDecimal::add).setScale(2);
    }

    @Transactional(readOnly = true)
    public MyPaymentPage payments(CurrentUser caller, UUID flatId, PageQuery page) {
        List<BillViewerLink> links = visibility.links(caller.memberId());
        List<MyBillFlat> flats = BillingVisibility.perFlat(links).stream().map(l -> new MyBillFlat(l.flatId(), l.label(), l.relation()))
                .sorted(Comparator.comparing(MyBillFlat::label, FlatLabelOrder.NATURAL)).toList();
        if (links.isEmpty() || (flatId != null && links.stream().noneMatch(l -> l.flatId().equals(flatId)))) {
            return new MyPaymentPage(List.of(), page.page(), page.size(), 0, flats);
        }
        Page<Payment> found = payments.findAll(visibility.payments(links, flatId), page.toPageable(Map.of("receiptNumber", "receiptNumber"), Sort.by(Sort.Order.desc("receiptNumber")), "id"));
        List<PaymentListItem> items = found.getContent().stream().map(PaymentQueryService::item).toList();
        return new MyPaymentPage(items, found.getNumber(), found.getSize(), found.getTotalElements(), flats);
    }

    @Transactional(readOnly = true)
    public PaymentDetails payment(CurrentUser caller, UUID id) {
        Payment p = ownPayment(caller, id);
        return views.resident(p, visibility.links(caller.memberId()));
    }

    /** The Owner and Tenant links of the caller (for folding the rows of a payment). */
    public List<BillViewerLink> viewerLinks(CurrentUser caller) {
        return visibility.links(caller.memberId());
    }

    /** The payment when the caller may see it, else "not found" (also for the receipt PDF). */
    @Transactional(readOnly = true)
    public Payment ownPayment(CurrentUser caller, UUID id) {
        Payment p = payments.findById(id).orElseThrow(() -> new NotFoundException("Payment not found"));
        if (!visibility.canSeePayment(visibility.links(caller.memberId()), p)) {
            throw new NotFoundException("Payment not found");
        }
        return p;
    }
}
