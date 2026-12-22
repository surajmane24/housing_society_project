package com.hsp.billing.service;

import com.hsp.billing.repository.BillRepository;
import com.hsp.billing.repository.BillRunRepository;
import com.hsp.billing.repository.PaymentRepository;
import com.hsp.common.security.CurrentUser;
import com.hsp.common.security.Permission;
import com.hsp.flat.service.FlatBillingFacts.BillViewerLink;
import com.hsp.notification.api.NotificationSourceAccess;
import com.hsp.notification.api.Source;
import com.hsp.notification.api.SourceKinds;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * AC-4.6, design 5.8: whether "Open" of a money Inbox item still leads somewhere for this member, by the same rules as the screens it
 * opens: a bill by {@link BillingVisibility#canSeeBill} (or {@code BILLS_VIEW}), a payment by {@code canSeePayment} (or {@code DUES_VIEW}),
 * the flat's dues while he has a current Owner or Tenant link to it (or {@code DUES_VIEW}), a bill run with {@code BILLS_VIEW}. A source
 * that no longer exists is not available. Committee permissions count only when they are the caller's own (fail closed otherwise).
 * A cancelled bill or a reversed payment still opens (E-10: the screen shows it as cancelled).
 */
@Component
public class BillingSourceAccess implements NotificationSourceAccess {

    private final BillingVisibility visibility;
    private final BillRepository bills;
    private final PaymentRepository payments;
    private final BillRunRepository runs;

    public BillingSourceAccess(BillingVisibility visibility, BillRepository bills, PaymentRepository payments, BillRunRepository runs) {
        this.visibility = visibility;
        this.bills = bills;
        this.payments = payments;
        this.runs = runs;
    }

    @Override
    public Set<String> sourceKinds() {
        return Set.of(SourceKinds.BILL, SourceKinds.PAYMENT, SourceKinds.FLAT_DUES, SourceKinds.BILL_RUN);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean available(UUID memberId, Source source) {
        return switch (source.kind()) {
            case SourceKinds.BILL -> bills.findById(source.id())
                    .map(b -> can(memberId, Permission.BILLS_VIEW) || visibility.canSeeBill(links(memberId), b)).orElse(false);
            case SourceKinds.PAYMENT -> payments.findById(source.id())
                    .map(p -> can(memberId, Permission.DUES_VIEW) || visibility.canSeePayment(links(memberId), p)).orElse(false);
            case SourceKinds.FLAT_DUES -> can(memberId, Permission.DUES_VIEW) || links(memberId).stream().anyMatch(l -> l.flatId().equals(source.id()));
            case SourceKinds.BILL_RUN -> can(memberId, Permission.BILLS_VIEW) && runs.findById(source.id()).isPresent();
            default -> false;
        };
    }

    private List<BillViewerLink> links(UUID memberId) {
        return visibility.links(memberId);
    }

    /** The permission of the logged-in caller, only when the caller is this member. */
    private static boolean can(UUID memberId, Permission permission) {
        Authentication a = SecurityContextHolder.getContext().getAuthentication();
        return a != null && a.getPrincipal() instanceof CurrentUser user && memberId.equals(user.memberId()) && user.can(permission);
    }
}
