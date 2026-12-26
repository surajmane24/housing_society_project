package com.hsp.billing.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.billing.dto.PaymentFilter;
import com.hsp.billing.entity.Payment;
import com.hsp.billing.entity.PaymentMode;
import com.hsp.billing.entity.PaymentStatus;
import com.hsp.billing.entity.ReversalKind;
import com.hsp.common.export.PoisonedDocument;
import com.hsp.common.export.ReportDocument;
import com.hsp.common.export.ReportDocument.Line;
import com.hsp.common.export.ReportDocument.Table;
import com.hsp.common.spreadsheet.HarmlessCellsCheck;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** F-012 T-22: what the payments file holds; and every text of it is harmless in Excel (AC-11.1). */
class PaymentExportDocumentTest {

    private static final LocalDate FROM = LocalDate.of(2026, 4, 1);
    private static final LocalDate TO = LocalDate.of(2027, 3, 31);
    private static final PaymentFilter PERIOD = new PaymentFilter(FROM, TO, null, null, null, null, null);

    private static Payment payment(String number, String amount, PaymentMode mode, String reference, String cheque) {
        Payment.Builder b = new Payment.Builder();
        b.receiptNumber = number;
        b.receiptDate = LocalDate.of(2026, 12, 26);
        b.receivedOn = LocalDate.of(2026, 12, 25);
        b.flatLabel = "A-1";
        b.receivedFrom = "Asha Patil";
        b.mode = mode;
        b.reference = reference;
        b.chequeNumber = cheque;
        b.chequeDate = cheque == null ? null : LocalDate.of(2026, 12, 24);
        b.bankName = cheque == null ? null : "State Bank";
        b.amount = new BigDecimal(amount);
        b.remark = "For December";
        return b.build();
    }

    private static List<Payment> three() {
        Payment reversed = payment("R/2026-27/000002", "9999999999.99", PaymentMode.CHEQUE, null, "123456");
        reversed.reverse(ReversalKind.PAYMENT_FAILED, "Cheque bounced", Instant.parse("2026-12-31T18:40:00Z"), UUID.randomUUID()); // 00:10 on 1 January in India
        return List.of(payment("R/2026-27/000001", "0.10", PaymentMode.UPI, "UPI0000001", null), reversed, payment("R/2026-27/000003", "0.20", PaymentMode.CASH, null, null));
    }

    private static byte[] xlsx(ReportDocument document) {
        return PoisonedDocument.xlsx(document, "Shanti");
    }

    /** AC-10.1, AC-10.2: exactly these; no mobile number, no e-mail address, no allocation. */
    @Test
    void theColumns() {
        assertThat(((Table<?>) PaymentExportService.document(PERIOD, null, null, List.of()).sections().getFirst()).columns().stream().map(ReportDocument.Column::heading).toList()).containsExactly(
                "Receipt number", "Receipt date", "Date received", "Flat", "Received from", "Mode", "Reference or cheque number", "Cheque date", "Bank", "Amount", "Status", "Reversal kind",
                "Reversed on", "Remark");
    }

    @Test
    void aReversedPaymentIsMarkedAndNotInTheTotal() {
        byte[] file = xlsx(PaymentExportService.document(PERIOD, null, null, three()));
        assertThat(HarmlessCellsCheck.row(file, "R/2026-27/000001")).containsExactly(LocalDate.of(2026, 12, 26), LocalDate.of(2026, 12, 25), "A-1", "Asha Patil", "UPI", "UPI0000001", null, null,
                new BigDecimal("0.1"), "Recorded", null, null, "For December");
        assertThat(HarmlessCellsCheck.row(file, "R/2026-27/000002")).containsExactly(LocalDate.of(2026, 12, 26), LocalDate.of(2026, 12, 25), "A-1", "Asha Patil", "Cheque", "123456",
                LocalDate.of(2026, 12, 24), "State Bank", new BigDecimal("9.99999999999E9"), "Reversed", "Payment failed", LocalDate.of(2027, 1, 1), "For December");
        assertThat((BigDecimal) HarmlessCellsCheck.row(file, "Total of 2 payments (reversed payments are not counted)").get(8)).isEqualByComparingTo("0.30");
        List<List<Object>> formats = HarmlessCellsCheck.formats(file);
        assertThat(formats).filteredOn(r -> r.size() > 9 && "#,##0.00".equals(r.get(9))).as("three rows and the total").hasSize(4);
        assertThat(HarmlessCellsCheck.row(xlsx(PaymentExportService.document(PERIOD, null, null, three().subList(1, 2))), "Total of 0 payments (reversed payments are not counted)").get(8))
                .isEqualTo(new BigDecimal("0.0"));
    }

    /** AC-8.7, AC-8.8. */
    @Test
    void theFirstRowsNameThePeriodAndTheFilters() {
        ReportDocument all = PaymentExportService.document(PERIOD, null, null, List.of());
        assertThat(all.reportName()).isEqualTo("Payments");
        assertThat(all.period()).isEqualTo("Received from 01-Apr-2026 to 31-Mar-2027");
        assertThat(all.lines()).isEmpty();
        assertThat(HarmlessCellsCheck.text(xlsx(all))).contains("No rows match").doesNotContain("Total of");
        assertThat(PaymentExportService.document(new PaymentFilter(FROM, TO, UUID.randomUUID(), UUID.randomUUID(), PaymentMode.BANK_TRANSFER, PaymentStatus.REVERSED, " a-1 "), "Wing A", "A-1", List.of())
                .lines()).containsExactly(new Line("Wing", "Wing A"), new Line("Flat", "A-1"), new Line("Mode", "Bank transfer"), new Line("Status", "Reversed"), new Line("Search", " a-1 "));
        assertThat(PaymentExportService.document(new PaymentFilter(FROM, TO, null, null, null, null, "  "), null, null, List.of()).lines()).isEmpty();
    }

    @Test
    void everyTextOfTheExcelFileIsHarmless() {
        ReportDocument doc = PaymentExportService.document(new PaymentFilter(FROM, TO, UUID.randomUUID(), UUID.randomUUID(), PaymentMode.UPI, PaymentStatus.RECORDED, "x"), "Wing A", "A-1", three());
        assertThat(PoisonedDocument.expected(doc)).as("nine text columns in three rows, five lines with a value").isEqualTo(32);
        for (String bad : HarmlessCellsCheck.DANGEROUS) {
            assertThat(HarmlessCellsCheck.dangerousTexts(PoisonedDocument.xlsx(PoisonedDocument.of(doc, bad), bad))).hasSize(PoisonedDocument.expected(doc) + 1).containsOnly(bad);
        }
    }

    @Test
    void everyModeStatusAndKindHasAText() {
        Arrays.stream(PaymentMode.values()).forEach(m -> assertThat(com.hsp.common.export.ReportTexts.paymentMode(m)).isNotBlank());
        Arrays.stream(ReversalKind.values()).forEach(k -> assertThat(com.hsp.common.export.ReportTexts.reversalKind(k)).isNotBlank());
    }
}
