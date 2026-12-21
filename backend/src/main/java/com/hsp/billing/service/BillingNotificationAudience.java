package com.hsp.billing.service;

import com.hsp.billing.dto.MyFlatDues;
import com.hsp.billing.dto.OpenDue;
import com.hsp.billing.entity.Bill;
import com.hsp.billing.entity.Payment;
import com.hsp.billing.repository.BillRepository;
import com.hsp.billing.repository.PaymentRepository;
import com.hsp.common.time.BusinessTime;
import com.hsp.flat.service.FlatBillingFacts.BillViewerLink;
import com.hsp.notification.api.NotificationAudience;
import com.hsp.notification.api.Recipient;
import com.hsp.notification.api.Value;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Design 5.8 (C-3, BR-5, BR-6): who of the flat's Owners and Tenants gets a money Notification, and with which amounts. Every decision is
 * the one billing already makes for the screens: {@link BillingVisibility} (owner "since", tenant from move-in, Owner link wins on one
 * flat) and {@link MyDuesService#flatDues} (the figures of "My dues and payments", AC-14.4). A tenant's figures never contain opening
 * dues, advance or bills from before his move-in, and no reminder has an "Other dues" line (AC-14.5). Family members never get one
 * (they have no viewer link, AC-17.7). The relation used is stored with the item (R-6a). Runs at processing time in the society's
 * transaction, so a payment made before processing removes or lowers the reminder (AC-16.6).
 */
@Component
public class BillingNotificationAudience implements NotificationAudience {

    private final BillingVisibility visibility;
    private final MyDuesService myDues;
    private final BillRepository bills;
    private final PaymentRepository payments;
    private final Clock clock;

    public BillingNotificationAudience(BillingVisibility visibility, MyDuesService myDues, BillRepository bills, PaymentRepository payments, Clock clock) {
        this.visibility = visibility;
        this.myDues = myDues;
        this.bills = bills;
        this.payments = payments;
        this.clock = clock;
    }

    @Override
    public Set<String> types() {
        return BillingNotificationTypes.RESIDENT_TYPES;
    }

    @Override
    public List<Recipient> refine(AudienceRequest request, List<Recipient> candidates) {
        if (request.flatId() == null) {
            return List.of(); // a money type is always about one flat; without it nobody may see anything
        }
        LocalDate today = BusinessTime.today(clock);
        Bill bill = request.source() != null && com.hsp.notification.api.SourceKinds.BILL.equals(request.source().kind()) ? bills.findById(request.source().id()).orElse(null) : null;
        Payment payment = request.source() != null && com.hsp.notification.api.SourceKinds.PAYMENT.equals(request.source().kind()) ? payments.findById(request.source().id()).orElse(null) : null;
        List<Recipient> out = new ArrayList<>();
        Map<UUID, List<BillViewerLink>> links = visibility.links(candidates.stream().map(Recipient::memberId).toList()); // one query (AC-1.6)
        for (Recipient r : candidates) {
            BillViewerLink link = BillingVisibility.perFlat(links.getOrDefault(r.memberId(), List.of())).stream().filter(l -> l.flatId().equals(request.flatId()))
                    .findFirst().orElse(null);
            if (link == null) {
                continue; // no Owner or Tenant link to this flat now (family, ended link)
            }
            Map<String, Value> own = valuesFor(request.type(), link, today, bill, payment);
            if (own != null) {
                out.add(r.withValues(own).withRelations(Set.of(link.relation())));
            }
        }
        return out;
    }

    /** The Recipient's own Values, or null when he gets nothing. */
    private Map<String, Value> valuesFor(String type, BillViewerLink link, LocalDate today, Bill bill, Payment payment) {
        Map<String, Value> v = new HashMap<>();
        v.put("flat", Value.text(link.label()));
        switch (type) {
            case BillingNotificationTypes.DUES_REMINDER, BillingNotificationTypes.DUES_OVERDUE -> {
                MyFlatDues d = myDues.flatDues(link, today);
                if (d.totalDues().signum() <= 0) {
                    return null; // AC-14.4: he sees ₹0.00 dues
                }
                if (BillingNotificationTypes.DUES_OVERDUE.equals(type) && d.overdueAmount().signum() <= 0) {
                    return null; // AC-16.2: overdue as seen by this Recipient
                }
                LocalDate oldest = d.dues().stream().map(OpenDue::dueDate).filter(Objects::nonNull).min(Comparator.naturalOrder()).orElse(null);
                v.put("total", Value.money(d.totalDues()));
                v.put("overdue", d.overdueAmount().signum() > 0 ? Value.money(d.overdueAmount()) : Value.omit());
                v.put("date", oldest == null ? Value.omit() : Value.date(oldest));
            }
            case BillingNotificationTypes.DUES_DUE_SOON -> {
                if (bill == null || !visibility.canSeeBill(List.of(link), bill)) {
                    return null;
                }
                BigDecimal amount = myDues.flatDues(link, today).dues().stream().filter(o -> bill.getId().equals(o.billId())).map(OpenDue::outstanding)
                        .findFirst().orElse(BigDecimal.ZERO);
                if (amount.signum() <= 0) {
                    return null; // AC-16.6: paid before processing
                }
                v.put("amount", Value.money(amount));
            }
            case BillingNotificationTypes.BILL_ISSUED -> {
                if (bill == null || !visibility.canSeeBill(List.of(link), bill)) {
                    return null;
                }
            }
            case BillingNotificationTypes.PAYMENT_RECORDED, BillingNotificationTypes.PAYMENT_REVERSED -> {
                if (payment == null || !visibility.canSeePayment(List.of(link), payment)) {
                    return null;
                }
            }
            default -> {
                return null;
            }
        }
        return v;
    }
}
