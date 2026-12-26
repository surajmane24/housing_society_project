package com.hsp.billing.service;

import com.hsp.billing.dto.PaymentFilter;
import com.hsp.billing.entity.Payment;
import com.hsp.billing.entity.PaymentStatus;
import com.hsp.billing.repository.PaymentRepository;
import com.hsp.common.export.ExportFormat;
import com.hsp.common.export.ExportGate;
import com.hsp.common.export.ExportGate.Content;
import com.hsp.common.export.ExportKind;
import com.hsp.common.export.ExportProperties;
import com.hsp.common.export.ExportedFile;
import com.hsp.common.export.FilterCodes;
import com.hsp.common.export.ReportDocument;
import com.hsp.common.export.ReportDocument.Column;
import com.hsp.common.export.ReportDocument.Kind;
import com.hsp.common.export.ReportDocument.Line;
import com.hsp.common.export.ReportDocument.Table;
import com.hsp.common.export.ReportTexts;
import com.hsp.common.export.RunningTotal;
import com.hsp.common.paging.PageQuery;
import com.hsp.common.security.CurrentUser;
import com.hsp.common.time.BusinessTime;
import com.hsp.common.time.DateText;
import com.hsp.flat.service.FlatBillingFacts;
import com.hsp.flat.service.FlatBillingFacts.FlatRef;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;

/**
 * The payments of a period as Excel (F-012 US-10, E9): every match of the list, with its own filter and in its order, read step by step. Reversed payments are listed
 * and marked, and are not in the total (AC-10.2). No mobile number, no e-mail address and no allocation: no column has one.
 */
@Service
public class PaymentExportService {

    private static final int STEP = 1_000;

    private final PaymentRepository payments;
    private final FlatBillingFacts facts;
    private final ExportGate gate;
    private final ExportProperties limits;

    public PaymentExportService(PaymentRepository payments, FlatBillingFacts facts, ExportGate gate, ExportProperties limits) {
        this.payments = payments;
        this.facts = facts;
        this.gate = gate;
        this.limits = limits;
    }

    /**
     * For a person with {@code DUES_VIEW}, as the list.
     *
     * @throws com.hsp.common.error.HspException {@code EXPORT_PERIOD_REQUIRED} without both days or for more than 366 days
     */
    public ExportedFile export(CurrentUser caller, PaymentFilter filter, PageQuery order, ExportFormat format) {
        LocalDate from = filter.receivedFrom();
        LocalDate to = filter.receivedTo();
        if (from == null || to == null) {
            throw ExportGate.periodMissing();
        }
        if (ChronoUnit.DAYS.between(from, to) > limits.maxDays().payments()) {
            throw ExportGate.periodTooLong(limits.maxDays().payments());
        }
        return gate.make(caller, ExportKind.PAYMENTS, format, () -> {
            Specification<Payment> matches = PaymentQueryService.filters(filter);
            long rows = payments.count(matches);
            gate.refuseTooLarge(format, rows, limits.maxRows().payments(), "PAYMENT_ROWS");
            String wing = filter.wingId() == null ? null : facts.wingName(filter.wingId()).orElse("Unknown wing");
            String flat = filter.flatId() == null ? null : Optional.ofNullable(facts.refs(List.of(filter.flatId())).get(filter.flatId())).map(FlatRef::label).orElse("Unknown flat");
            ReportDocument document = document(filter, wing, flat, payments.inChunks(matches, PaymentQueryService.pageable(order).getSort(), STEP));
            Map<String, Object> filters = new FilterCodes().add("wingId", filter.wingId()).add("flatId", filter.flatId()).add("mode", filter.mode()).add("status", filter.status())
                    .end(filter.search(), order.sort());
            return new Content(document, "payments", from + "-to-" + to, rows, Map.of("from", from.toString(), "to", to.toString()), filters);
        });
    }

    static ReportDocument document(PaymentFilter filter, String wing, String flat, Iterable<Payment> payments) {
        List<Column<Payment>> columns = List.of(
                new Column<>("Receipt number", Kind.TEXT, 14, Payment::getReceiptNumber),
                new Column<>("Receipt date", Kind.DATE, 10, Payment::getReceiptDate),
                new Column<>("Date received", Kind.DATE, 10, Payment::getReceivedOn),
                new Column<>("Flat", Kind.TEXT, 8, Payment::getFlatLabel),
                new Column<>("Received from", Kind.TEXT, 20, Payment::getReceivedFrom),
                new Column<>(ReportTexts.MODE, Kind.TEXT, 10, p -> ReportTexts.paymentMode(p.getMode())),
                new Column<>("Reference or cheque number", Kind.TEXT, 16, PaymentQueryService::reference),
                new Column<>("Cheque date", Kind.DATE, 10, Payment::getChequeDate),
                new Column<>("Bank", Kind.TEXT, 16, Payment::getBankName),
                new Column<>(ReportTexts.AMOUNT, Kind.MONEY, 12, Payment::getAmount),
                new Column<>(ReportTexts.STATUS, Kind.TEXT, 8, p -> ReportTexts.paymentStatus(p.getStatus())),
                new Column<>("Reversal kind", Kind.TEXT, 14, p -> p.getReversalKind() == null ? null : ReportTexts.reversalKind(p.getReversalKind())),
                new Column<>("Reversed on", Kind.DATE, 10, p -> p.getReversedAt() == null ? null : p.getReversedAt().atZone(BusinessTime.ASIA_KOLKATA).toLocalDate()),
                new Column<>("Remark", Kind.TEXT, 24, Payment::getRemark));
        RunningTotal<Payment> live = new RunningTotal<>(payments, p -> p.getStatus() == PaymentStatus.RECORDED, Payment::getAmount);
        Table<Payment> table = new Table<>(null, columns, live, () -> {
            Object[] total = new Object[10];
            total[0] = "Total of " + live.count() + (live.count() == 1 ? " payment" : " payments") + " (reversed payments are not counted)";
            total[9] = live.sum();
            return Arrays.asList(total);
        }, ReportTexts.NO_ROWS);
        return new ReportDocument(ReportTexts.PAYMENTS, "Received from " + DateText.date(filter.receivedFrom()) + " to " + DateText.date(filter.receivedTo()), lines(filter, wing, flat),
                List.of(table), true);
    }

    /** AC-8.7: what the list was filtered by, besides the period. */
    private static List<Line> lines(PaymentFilter filter, String wing, String flat) {
        List<Line> lines = new ArrayList<>();
        if (wing != null) {
            lines.add(new Line("Wing", wing));
        }
        if (flat != null) {
            lines.add(new Line("Flat", flat));
        }
        if (filter.mode() != null) {
            lines.add(new Line(ReportTexts.MODE, ReportTexts.paymentMode(filter.mode())));
        }
        if (filter.status() != null) {
            lines.add(new Line(ReportTexts.STATUS, ReportTexts.paymentStatus(filter.status())));
        }
        if (FilterCodes.searched(filter.search())) {
            lines.add(new Line("Search", filter.search()));
        }
        return lines;
    }
}
