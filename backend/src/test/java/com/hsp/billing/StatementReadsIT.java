package com.hsp.billing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.billing.dto.LivePayment;
import com.hsp.billing.entity.PaymentMode;
import com.hsp.billing.entity.ReversalKind;
import com.hsp.billing.event.PaymentReversed;
import com.hsp.billing.service.BillQueryService;
import com.hsp.billing.service.DuesListService;
import com.hsp.billing.service.PaymentQueryService;
import com.hsp.common.entity.ValuesPerCall;
import com.hsp.common.security.Role;
import com.hsp.common.tenancy.SocietyContext;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;

/** F-012.1 T-6: what the bank statements read from billing, and the event of a reversal. Another society's rows are never in an answer. */
@RecordApplicationEvents
class StatementReadsIT extends AbstractIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired TestLogin login;
    @Autowired TransactionTemplate tx;
    @Autowired PaymentQueryService payments;
    @Autowired BillQueryService bills;
    @Autowired DuesListService dues;

    private final JdbcTemplate owner = OwnerJdbc.template();

    private record S(LoggedIn admin, PaymentsApi api, UUID f1, UUID f2) {}

    private S society(String wing) throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        PaymentsApi api = new PaymentsApi(mvc);
        String w = api.wing(admin, wing);
        UUID f1 = UUID.fromString(api.flat(admin, w, "1"));
        UUID f2 = UUID.fromString(api.flat(admin, w, "2"));
        api.head(admin, "Maintenance", "PER_SQFT", "ALL_FLATS", 1, "2.75", null, null);
        BillsApiSupport.settings(api, admin);
        BillsApiSupport.generate(api, admin);
        return new S(admin, api, f1, f2);
    }

    private <T> T in(S s, Supplier<T> work) {
        return SocietyContext.runAs(s.admin().society().getId(), () -> tx.execute(x -> work.get()));
    }

    private void reverse(S s, String payment, String kind) throws Exception {
        s.api().post(s.admin(), "/api/v1/payments/" + payment + "/reverse", "{\"kind\":\"" + kind + "\",\"reason\":\"Typed by mistake\",\"version\":0}").andExpect(status().isOk());
    }

    /** AC-4.3, AC-4.5, AC-4.6. */
    @Test
    void livePaymentsByReferenceChequeAndDay() throws Exception {
        S s = society("SR");
        S other = society("SX");
        LocalDate today = LocalDate.now();
        String f1 = s.f1().toString();
        s.api().pay(s.admin(), PaymentsApi.upi(f1, "100.00", "READREF00001")).andExpect(status().isCreated());
        s.api().pay(s.admin(), PaymentsApi.form(s.f2().toString(), "50.00", "BANK_TRANSFER", today.minusDays(1), "READREF00001", null, null, null, "Asha", null).replace("\"confirmDuplicateReference\":false",
                "\"confirmDuplicateReference\":true")).andExpect(status().isCreated());
        s.api().pay(s.admin(), PaymentsApi.form(f1, "70.00", "CHEQUE", today.minusDays(3), null, "004512", today.minusDays(4), "Sample Bank", "Asha", null)).andExpect(status().isCreated());
        reverse(s, s.api().paymentId(s.admin(), f1, "10.00", "READREF00002"), "PAYMENT_FAILED");
        other.api().pay(other.admin(), PaymentsApi.upi(other.f1().toString(), "100.00", "READREF00001")).andExpect(status().isCreated());

        List<LivePayment> byReference = in(s, () -> payments.liveByReferences(List.of("READREF00001", "READREF00002", "NONE00000")));
        assertThat(byReference).extracting(LivePayment::flatId).containsExactly(s.f1(), s.f2());
        assertThat(byReference).extracting(LivePayment::mode).containsExactly(PaymentMode.UPI, PaymentMode.BANK_TRANSFER);
        LivePayment first = byReference.getFirst();
        assertThat(first.amount()).isEqualTo("100.00");
        assertThat(first.receivedOn()).isEqualTo(today);
        assertThat(first.recordedAt()).isNotNull();
        assertThat(first.flatLabel()).isEqualTo("SR-1");
        assertThat(first.receiptNumber()).startsWith("R/");

        assertThat(in(s, () -> payments.liveChequesByNumbers(List.of("004512", "999999")))).extracting(LivePayment::chequeNumber).containsExactly("004512");
        assertThat(in(other, () -> payments.liveChequesByNumbers(List.of("004512")))).isEmpty();

        assertThat(in(s, () -> payments.liveOfFlatsBetween(List.of(s.f1(), s.f2()), today.minusDays(3), today.minusDays(1)))).extracting(p -> p.amount().toPlainString()).containsExactlyInAnyOrder("50.00", "70.00");
        assertThat(in(s, () -> payments.liveOfFlatsBetween(List.of(s.f1()), today.minusDays(2), today))).extracting(p -> p.amount().toPlainString()).containsExactly("100.00");
        assertThat(in(s, () -> payments.liveOfFlatsBetween(List.of(other.f1()), today.minusDays(9), today))).as("a flat of another society").isEmpty();
    }

    /** BR-4 (a), E-11, BR-5 (c). */
    @Test
    void liveBillsAndDues() throws Exception {
        S s = society("SB");
        S other = society("SY");
        Map<String, UUID> numbers = new java.util.HashMap<>();
        owner.query("select bill_number, flat_id from bill where society_id = ?", rs -> { numbers.put(rs.getString(1), rs.getObject(2, UUID.class)); }, s.admin().society().getId());
        assertThat(numbers).hasSize(2);
        List<String> asked = new java.util.ArrayList<>(numbers.keySet());
        asked.add("2020-21/000001");
        asked.add("no number");
        assertThat(in(s, () -> bills.flatsOfLiveBills(asked))).isEqualTo(numbers);
        assertThat(in(other, () -> bills.flatsOfLiveBills(asked)).values()).as("its own bills of the same numbers").containsExactlyInAnyOrder(other.f1(), other.f2());
        // a second bill is often written with its last part only: BILL 2026-27/000001 AND 000002 (design 16.5 U-3)
        List<Integer> endings = numbers.keySet().stream().map(n -> Integer.valueOf(n.substring(n.length() - 6))).toList();
        assertThat(in(s, () -> bills.flatsOfLiveBillsInAnyYear(endings))).isEqualTo(numbers);
        assertThat(in(other, () -> bills.flatsOfLiveBillsInAnyYear(endings)).values()).containsExactlyInAnyOrder(other.f1(), other.f2());
        assertThat(in(s, () -> bills.flatsOfLiveBillsInAnyYear(List.of(999_999)))).isEmpty();

        // a cancelled bill is no sign
        Map<String, Object> bill = owner.queryForMap("select id, bill_number from bill where flat_id = ?", other.f2());
        other.api().post(other.admin(), "/api/v1/bills/" + bill.get("id") + "/cancel", "{\"reason\":\"Made for a test\",\"version\":0}").andExpect(status().isOk());
        assertThat(in(other, () -> bills.flatsOfLiveBills(asked)).values()).containsExactly(other.f1());
        assertThat(in(other, () -> bills.flatsOfLiveBillsInAnyYear(endings)).values()).containsExactly(other.f1());

        assertThat(in(s, dues::outstandingByFlat)).isEqualTo(Map.of(s.f1(), new BigDecimal("2337.50"), s.f2(), new BigDecimal("2337.50")));
        s.api().pay(s.admin(), PaymentsApi.upi(s.f1().toString(), "2337.50", "READREF00003")).andExpect(status().isCreated());
        s.api().pay(s.admin(), PaymentsApi.upi(s.f2().toString(), "337.50", "READREF00004")).andExpect(status().isCreated());
        assertThat(in(s, dues::outstandingByFlat)).isEqualTo(Map.of(s.f2(), new BigDecimal("2000.00")));
    }

    @Test
    void oneCallTakesAtMostAThousandValues() {
        List<String> many = IntStream.range(0, ValuesPerCall.MOST + 1).mapToObj(i -> "SECRET" + i).toList();
        for (Runnable call : List.<Runnable>of(() -> payments.liveByReferences(many), () -> payments.liveChequesByNumbers(many), () -> bills.flatsOfLiveBills(many))) {
            assertThatThrownBy(call::run).isInstanceOf(Exception.class).hasMessageContaining("At most 1000").hasMessageNotContaining("SECRET");
        }
        assertThat(ValuesPerCall.check(many.subList(0, ValuesPerCall.MOST))).hasSize(ValuesPerCall.MOST);
    }

    /** US-9: once for each reversal, with its kind; not for a reversal that was refused. */
    @Test
    void aReversalTellsWhatWasReversed(@Autowired ApplicationEvents events) throws Exception {
        S s = society("SE");
        String payment = s.api().paymentId(s.admin(), s.f1().toString(), "100.00", "READREF00005");
        reverse(s, payment, "ENTERED_BY_MISTAKE");
        String receipt = owner.queryForObject("select receipt_number from payment where id = ?::uuid", String.class, payment);
        s.api().post(s.admin(), "/api/v1/payments/" + payment + "/reverse", "{\"kind\":\"PAYMENT_FAILED\",\"reason\":\"Typed by mistake\",\"version\":1}").andExpect(status().isConflict());
        assertThat(events.stream(PaymentReversed.class)).containsExactly(new PaymentReversed(UUID.fromString(payment), ReversalKind.ENTERED_BY_MISTAKE, receipt));
    }
}
