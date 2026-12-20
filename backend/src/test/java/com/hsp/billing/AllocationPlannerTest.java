package com.hsp.billing;

import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.billing.entity.AllocationPart;
import com.hsp.billing.entity.CreditKind;
import com.hsp.billing.entity.DueKind;
import com.hsp.billing.service.AllocationPlanner;
import com.hsp.billing.service.AllocationPlanner.CreditIn;
import com.hsp.billing.service.AllocationPlanner.DueIn;
import com.hsp.billing.service.AllocationPlanner.Piece;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** F-005 AC-4.1, 4.2 (BR-3, BR-4): the pure allocation rule. The same steps as the worked example 4.1 and its edge cases. */
class AllocationPlannerTest {

    static BigDecimal m(String v) {
        return new BigDecimal(v);
    }

    static DueIn opening(String amount) {
        return new DueIn(UUID.randomUUID(), DueKind.OPENING, LocalDate.of(2026, 11, 30), null, m(amount), m("0.00"));
    }

    static DueIn bill(String number, LocalDate due, String charges, String lateFee) {
        return new DueIn(UUID.randomUUID(), DueKind.BILL, due, number, m(charges), m(lateFee));
    }

    static CreditIn payment(String receipt, LocalDate on, String amount) {
        return new CreditIn(UUID.randomUUID(), CreditKind.PAYMENT, on, receipt, m(amount));
    }

    static BigDecimal total(List<Piece> pieces) {
        return pieces.stream().map(Piece::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    static BigDecimal to(List<Piece> pieces, DueIn due) {
        return pieces.stream().filter(p -> p.dueId().equals(due.id())).map(Piece::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    @Test
    void workedExampleTenDecember_openingFirstThenTheBill() {
        DueIn open = opening("1500.00");
        DueIn dec = bill("2026-27/000001", LocalDate.of(2026, 12, 16), "3837.50", "0.00");
        List<Piece> p = AllocationPlanner.plan(List.of(dec, open), List.of(payment("R/2026-27/000001", LocalDate.of(2026, 12, 10), "2000.00")));
        assertThat(to(p, open)).isEqualByComparingTo("1500.00");
        assertThat(to(p, dec)).isEqualByComparingTo("500.00");
        assertThat(total(p)).isEqualByComparingTo("2000.00");
    }

    @Test
    void workedExampleTwelveDecember_theRestIsAdvance() {
        DueIn dec = bill("2026-27/000001", LocalDate.of(2026, 12, 16), "3337.50", "0.00"); // 3,337.50 still open
        CreditIn cheque = payment("R/2026-27/000002", LocalDate.of(2026, 12, 12), "5000.00");
        List<Piece> p = AllocationPlanner.plan(List.of(dec), List.of(cheque));
        assertThat(total(p)).isEqualByComparingTo("3337.50");
        assertThat(cheque.remaining().subtract(total(p))).isEqualByComparingTo("1662.50");
    }

    @Test
    void billsAreSettledByDueDateThenNumber_eachInFullBeforeTheNext() {
        DueIn jan = bill("2026-27/000010", LocalDate.of(2027, 1, 16), "100.00", "0.00");
        DueIn decB = bill("2026-27/000003", LocalDate.of(2026, 12, 16), "100.00", "0.00");
        DueIn decA = bill("2026-27/000002", LocalDate.of(2026, 12, 16), "100.00", "0.00");
        List<Piece> p = AllocationPlanner.plan(List.of(jan, decB, decA), List.of(payment("R/1", LocalDate.of(2026, 12, 20), "250.00")));
        assertThat(to(p, decA)).isEqualByComparingTo("100.00");
        assertThat(to(p, decB)).isEqualByComparingTo("100.00");
        assertThat(to(p, jan)).isEqualByComparingTo("50.00");
        assertThat(p).extracting(Piece::dueId).containsExactly(decA.id(), decB.id(), jan.id());
    }

    @Test
    void insideABillTheChargesComeBeforeTheLateFee() {
        DueIn b = bill("2026-27/000001", LocalDate.of(2026, 12, 16), "100.00", "20.00");
        List<Piece> p = AllocationPlanner.plan(List.of(b), List.of(payment("R/1", LocalDate.of(2026, 12, 20), "110.00")));
        assertThat(p).hasSize(2);
        assertThat(p.get(0).part()).isEqualTo(AllocationPart.CHARGES);
        assertThat(p.get(0).amount()).isEqualByComparingTo("100.00");
        assertThat(p.get(1).part()).isEqualTo(AllocationPart.LATE_FEE);
        assertThat(p.get(1).amount()).isEqualByComparingTo("10.00");
    }

    @Test
    void moneyReceivedFirstIsUsedFirst_openingAdvanceBeforePayments() {
        DueIn b = bill("2026-27/000001", LocalDate.of(2026, 12, 16), "300.00", "0.00");
        CreditIn later = payment("R/2", LocalDate.of(2026, 12, 11), "200.00");
        CreditIn earlier = payment("R/1", LocalDate.of(2026, 12, 10), "200.00");
        CreditIn adv = new CreditIn(UUID.randomUUID(), CreditKind.OPENING, LocalDate.of(2026, 11, 30), null, m("50.00"));
        List<Piece> p = AllocationPlanner.plan(List.of(b), List.of(later, earlier, adv));
        assertThat(p).extracting(Piece::creditId).containsExactly(adv.id(), earlier.id(), later.id());
        assertThat(p).extracting(x -> x.amount().toPlainString()).containsExactly("50.00", "200.00", "50.00");
        assertThat(total(p)).isEqualByComparingTo("300.00");
    }

    @Test
    void sameDayPaymentsAreUsedByReceiptNumber() {
        DueIn b = bill("2026-27/000001", LocalDate.of(2026, 12, 16), "100.00", "0.00");
        CreditIn second = payment("R/2026-27/000002", LocalDate.of(2026, 12, 10), "100.00");
        CreditIn first = payment("R/2026-27/000001", LocalDate.of(2026, 12, 10), "100.00");
        assertThat(AllocationPlanner.plan(List.of(b), List.of(second, first))).extracting(Piece::creditId).containsExactly(first.id());
    }

    @Test
    void neverMoreThanOwedNeverMoreThanTheMoney() {
        DueIn b = bill("2026-27/000001", LocalDate.of(2026, 12, 16), "100.00", "0.00");
        assertThat(total(AllocationPlanner.plan(List.of(b), List.of(payment("R/1", LocalDate.of(2026, 12, 10), "999.00"))))).isEqualByComparingTo("100.00");
        assertThat(total(AllocationPlanner.plan(List.of(b), List.of(payment("R/1", LocalDate.of(2026, 12, 10), "0.01"))))).isEqualByComparingTo("0.01");
    }

    @Test
    void nothingWhenThereAreNoDuesOrNoMoney() {
        assertThat(AllocationPlanner.plan(List.of(), List.of(payment("R/1", LocalDate.of(2026, 12, 10), "100.00")))).isEmpty();
        assertThat(AllocationPlanner.plan(List.of(bill("2026-27/000001", LocalDate.of(2026, 12, 16), "100.00", "0.00")), List.of())).isEmpty();
    }

    @Test
    void aPartlyPaidDueOnlyAsksForWhatIsOpen() {
        DueIn b = bill("2026-27/000001", LocalDate.of(2026, 12, 16), "40.00", "0.00"); // 60 of 100 already paid
        assertThat(total(AllocationPlanner.plan(List.of(b), List.of(payment("R/1", LocalDate.of(2026, 12, 10), "100.00"))))).isEqualByComparingTo("40.00");
    }
}
