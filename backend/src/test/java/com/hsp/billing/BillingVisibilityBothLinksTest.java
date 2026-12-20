package com.hsp.billing;

import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.billing.entity.CreditKind;
import com.hsp.billing.entity.FlatCredit;
import com.hsp.billing.entity.Payment;
import com.hsp.billing.service.BillingVisibility;
import com.hsp.flat.entity.LinkRelation;
import com.hsp.flat.service.FlatBillingFacts.BillViewerLink;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

/**
 * F-005 security tester: a person who is Owner and Tenant of the same flat (the flat rules refuse it through the API, so the data can only come from an
 * old import or SQL) must never see more than the union of his two links, and an Owner link wins for dues and credits (design 7.2).
 */
class BillingVisibilityBothLinksTest {

    final UUID flat = UUID.randomUUID();
    final BillingVisibility v = new BillingVisibility(null, null, null);

    static Payment payment(UUID flat, LocalDate receivedOn) {
        Payment p = Mockito.mock(Payment.class);
        Mockito.when(p.getFlatId()).thenReturn(flat);
        Mockito.when(p.getReceivedOn()).thenReturn(receivedOn);
        return p;
    }

    @Test
    void paymentsAreTheUnionOfTheTwoWindowsAndNeverAnotherFlat() {
        List<BillViewerLink> links = List.of(new BillViewerLink(flat, "A-1", LinkRelation.OWNER, LocalDate.of(2027, 1, 20)), new BillViewerLink(flat, "A-1", LinkRelation.TENANT, LocalDate.of(2027, 1, 10)));
        assertThat(v.canSeePayment(links, payment(flat, LocalDate.of(2027, 1, 9)))).isFalse();
        assertThat(v.canSeePayment(links, payment(flat, LocalDate.of(2027, 1, 10)))).isTrue();
        assertThat(v.canSeePayment(links, payment(flat, LocalDate.of(2027, 1, 25)))).isTrue();
        assertThat(v.canSeePayment(links, payment(UUID.randomUUID(), LocalDate.of(2027, 1, 25)))).isFalse();
        assertThat(v.canSeePayment(List.of(), payment(flat, LocalDate.of(2027, 1, 25)))).isFalse();
    }

    @Test
    void anOwnerLinkWinsForDuesAndOnlyAnOwnerSeesAnOpeningAdvance() {
        BillViewerLink owner = new BillViewerLink(flat, "A-1", LinkRelation.OWNER, LocalDate.of(2027, 1, 20));
        BillViewerLink tenant = new BillViewerLink(flat, "A-1", LinkRelation.TENANT, LocalDate.of(2027, 1, 10));
        assertThat(BillingVisibility.perFlat(List.of(tenant, owner))).containsExactly(owner);
        assertThat(BillingVisibility.perFlat(List.of(owner, tenant))).containsExactly(owner);
        FlatCredit opening = Mockito.mock(FlatCredit.class);
        Mockito.when(opening.getKind()).thenReturn(CreditKind.OPENING);
        Mockito.when(opening.getReceivedOn()).thenReturn(LocalDate.of(2026, 3, 31));
        assertThat(v.credits(List.of(owner), flat).test(opening)).isTrue();
        assertThat(v.credits(List.of(tenant), flat).test(opening)).isFalse();
        assertThat(v.credits(List.of(), flat).test(opening)).isFalse();
        assertThat(v.credits(List.of(owner), UUID.randomUUID()).test(opening)).isFalse();
    }
}
