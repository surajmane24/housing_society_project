package com.hsp.billing.service;

import com.hsp.billing.dto.BillDetails;
import com.hsp.billing.dto.BillLineView;
import com.hsp.billing.dto.DueAllocation;
import com.hsp.billing.dto.LateFeeItemView;
import com.hsp.billing.dto.LateFeeSettings;
import com.hsp.billing.entity.BillKind;
import com.hsp.billing.entity.BillLineSource;
import com.hsp.billing.entity.ChargeCategory;
import com.hsp.billing.entity.LateFeeMethod;
import com.hsp.billing.entity.Payment;
import com.hsp.billing.entity.PaymentMode;
import com.hsp.billing.entity.PaymentStatus;
import com.hsp.billing.entity.ReversalKind;
import com.hsp.billing.repository.PaymentRepository;
import com.hsp.common.error.ErrorCode;
import com.hsp.common.error.HspException;
import com.hsp.common.error.NotFoundException;
import com.hsp.common.money.InrFormat;
import com.hsp.common.money.RupeeWords;
import com.hsp.common.pdf.PdfDocument;
import com.hsp.common.pdf.PdfDocument.Column;
import com.hsp.common.pdf.PdfException;
import com.hsp.common.security.CurrentUser;
import com.hsp.society.dto.Letterhead;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.stream.Stream;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The receipt and the bill as PDF (F-005 US-13, US-14, design 5.7). Everything printed comes from the stored copies of the payment or from
 * the same details the screens use, so the committee and the resident get the same document. Who may see what is decided before: the
 * committee reads by permission, a resident through {@link MyDuesService} and {@link MyBillsService} (not found otherwise).
 * All free text goes through {@link PdfDocument}, which prints it literally.
 */
@Service
public class DocumentService {

    /** A made document and the file name it is offered under. */
    public record Document(byte[] bytes, String fileName) {}

    // F-010 (design 1): one set of date patterns for PDFs and messages
    private static final DateTimeFormatter DATE = com.hsp.common.time.DateText.DATE;
    private static final DateTimeFormatter DATE_TIME = com.hsp.common.time.DateText.DATE_TIME;
    private static final DateTimeFormatter MONTH = com.hsp.common.time.DateText.MONTH;
    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");

    private final PaymentRepository payments;
    private final PaymentViews views;
    private final BillQueryService billQueries;
    private final MyBillsService myBills;
    private final MyDuesService myDues;
    private final Clock clock;

    public DocumentService(PaymentRepository payments, PaymentViews views, BillQueryService billQueries, MyBillsService myBills, MyDuesService myDues, Clock clock) {
        this.payments = payments;
        this.views = views;
        this.billQueries = billQueries;
        this.myBills = myBills;
        this.myDues = myDues;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public Document receipt(UUID paymentId) {
        Payment p = payments.findById(paymentId).orElseThrow(() -> new NotFoundException("Payment not found"));
        return receipt(p, views.committee(p).receiptAllocations());
    }

    @Transactional(readOnly = true)
    public Document myReceipt(CurrentUser caller, UUID paymentId) {
        Payment p = myDues.ownPayment(caller, paymentId);
        return receipt(p, views.resident(p, myDues.viewerLinks(caller)).receiptAllocations());
    }

    @Transactional(readOnly = true)
    public Document bill(UUID billId) {
        return bill(billQueries.get(billId));
    }

    @Transactional(readOnly = true)
    public Document myBill(CurrentUser caller, UUID billId) {
        return bill(myBills.get(caller, billId));
    }

    // ---- receipt ----

    Document receipt(Payment p, List<DueAllocation> allocations) {
        try {
            PdfDocument pdf = PdfDocument.create(p.getReceiptNumber(), p.getReceiptNumber());
            letterhead(pdf, p.getSocietyName(), p.getSocietyRegistrationNo(), p.getSocietyAddress());
            pdf.heading("RECEIPT");
            pdf.rows("Receipt number", p.getReceiptNumber());
            pdf.rows("Receipt date", DATE.format(p.getReceiptDate()));
            pdf.rows("Date received", DATE.format(p.getReceivedOn()));
            pdf.rows("Flat", p.getFlatLabel());
            pdf.rows("Received from", p.getReceivedFrom());
            pdf.rows("Amount", InrFormat.format(p.getAmount()));
            pdf.rows("Amount in words", RupeeWords.of(p.getAmount()));
            pdf.rows("Mode", modeText(p.getMode()));
            if (p.getMode() == PaymentMode.CHEQUE) {
                pdf.rows("Cheque number", p.getChequeNumber());
                pdf.rows("Cheque date", p.getChequeDate() == null ? "" : DATE.format(p.getChequeDate()));
                pdf.rows("Bank", p.getBankName());
            } else if (p.getReference() != null && !p.getReference().isBlank()) {
                pdf.rows("Reference", p.getReference());
            }
            pdf.gap(6).subheading("How this payment was used");
            List<List<String>> rows = new ArrayList<>();
            for (DueAllocation a : allocations) {
                rows.add(List.of(allocationText(a, p.getOpeningAsOn()), InrFormat.format(a.amount())));
            }
            rows.add(List.of("Total", InrFormat.format(p.getAmount())));
            pdf.table(List.of(new Column("Towards", 5f, false), new Column("Amount", 2f, true)), rows);
            if (p.getRemark() != null && !p.getRemark().isBlank()) {
                pdf.rows("Remark", p.getRemark());
            }
            if (p.getMode() == PaymentMode.CHEQUE) {
                pdf.note("Subject to clearance of the cheque.");
            }
            pdf.rows("Recorded by", p.getRecordedByName());
            pdf.note("This is a computer-generated receipt and needs no signature.");
            if (p.getStatus() == PaymentStatus.REVERSED) {
                pdf.stamp("CANCELLED");
                pdf.note("Reversed on " + (p.getReversedAt() == null ? "" : DATE.format(p.getReversedAt().atZone(IST).toLocalDate())) + ": "
                        + (p.getReversalKind() == ReversalKind.ENTERED_BY_MISTAKE ? "Entered by mistake" : "Cheque or payment failed"));
            }
            return new Document(pdf.toBytes(), "Receipt-" + p.getReceiptNumber().replace('/', '-') + ".pdf");
        } catch (PdfException e) {
            throw new HspException(ErrorCode.DOCUMENT_FAILED, "The PDF could not be made");
        }
    }

    private static String allocationText(DueAllocation a, LocalDate openingAsOn) {
        return switch (a.kind()) {
            case ADVANCE -> "Advance";
            case OTHER -> "Other dues of the flat";
            case OPENING -> "Dues before " + DATE.format(openingAsOn != null ? openingAsOn.plusDays(1) : a.duesBefore());
            case BILL -> a.billNumber() + (a.title() != null ? " · " + a.title() : a.billingMonth() == null ? "" : " · " + MONTH.format(a.billingMonth()));
        };
    }

    private static String modeText(PaymentMode m) {
        return switch (m) {
            case CASH -> "Cash";
            case UPI -> "UPI";
            case BANK_TRANSFER -> "Bank transfer";
            case CHEQUE -> "Cheque";
        };
    }

    // ---- bill ----

    Document bill(BillDetails b) {
        try {
            PdfDocument pdf = PdfDocument.create(b.billNumber(), b.billNumber());
            Letterhead s = b.society();
            letterhead(pdf, s == null ? "" : s.name(), s == null ? null : s.registrationNo(),
                    s == null ? "" : Stream.of(s.addressLine1(), s.addressLine2(), s.locality(), (s.city() == null ? "" : s.city()) + (s.pinCode() == null ? "" : " " + s.pinCode()))
                            .filter(x -> x != null && !x.isBlank()).reduce((x, y) -> x + ", " + y).orElse(""));
            boolean oneTime = b.kind() == BillKind.ONE_TIME; // F-006 design 5.7: it has a title and no month
            pdf.heading(oneTime ? "One-time charge" : "Maintenance bill for " + MONTH.format(b.billingMonth()));
            pdf.rows("Bill number", b.billNumber());
            if (oneTime) {
                pdf.rows("Charge", b.title());
                pdf.rows("Category", categoryText(b.category()));
            }
            pdf.rows(oneTime ? "Charge date" : "Bill date", DATE.format(b.billDate()));
            pdf.rows("Due date", DATE.format(b.dueDate()));
            pdf.rows("Flat", b.flatLabel());
            pdf.rows("Billed to", b.billedTo() == null || b.billedTo().isEmpty() ? "Owner not recorded" : String.join(", ", b.billedTo()));
            pdf.rows("Flat use", b.flatUse() == null ? "" : b.flatUse().name().charAt(0) + b.flatUse().name().substring(1).toLowerCase(Locale.ENGLISH));
            pdf.rows("Area", b.area() == null ? "" : b.area().toPlainString() + " sq.ft");
            pdf.gap(6);
            List<List<String>> rows = new ArrayList<>();
            for (BillLineView l : b.lines()) {
                boolean late = l.source() == BillLineSource.PENALTY;
                rows.add(List.of(late ? "Late fee" : l.headName(), late ? "" : basis(l), InrFormat.format(l.amount())));
            }
            rows.add(List.of("Total", "", InrFormat.format(b.total())));
            pdf.table(List.of(new Column("Charge", 4f, false), new Column("How it was worked out", 4f, false), new Column("Amount", 2f, true)), rows);
            LateFeeSettings rule = b.lateFeeRule();
            boolean explained = b.earlierDuesAmount() != null || (b.lateFeeItems() != null && !b.lateFeeItems().isEmpty());
            if (explained) {
                pdf.subheading("How the late fee was worked out");
                List<List<String>> items = new ArrayList<>();
                for (LateFeeItemView i : b.lateFeeItems()) {
                    items.add(List.of(i.billNumber(), rule != null && rule.method() == LateFeeMethod.FIXED_AMOUNT ? "" : String.valueOf(i.days()),
                            i.countedTo() == null ? "" : DATE.format(i.countedTo()), InrFormat.format(i.amount())));
                }
                if (b.earlierDuesAmount() != null) {
                    // B-052: the late bills this reader may not see, as one sum without number, days or date
                    items.add(List.of("Earlier dues of the flat", "", "", InrFormat.format(b.earlierDuesAmount())));
                }
                pdf.table(List.of(new Column("Bill", 4f, false), new Column("Days", 1f, false), new Column("Counted to", 2f, false), new Column("Amount", 2f, true)), items);
            }
            boolean ruleless = rule == null || rule.method() == null || rule.method() == LateFeeMethod.OFF;
            pdf.note(ruleless && explained
                    ? "No late fee rule for this bill itself; the late fee above is for earlier bills, by their own rule" : ruleInWords(rule));
            if (b.lateFeeWaiver() != null) {
                pdf.rows("Late fee waived", InrFormat.format(b.lateFeeWaiver().amount()));
            }
            if (b.settlement() != null) {
                BigDecimal outstanding = b.settlement().outstanding();
                pdf.rows("Paid", InrFormat.format(b.total().subtract(outstanding).subtract(b.lateFeeWaiver() == null ? BigDecimal.ZERO : b.lateFeeWaiver().amount())));
                pdf.rows("Outstanding as on " + DATE_TIME.format(clock.instant().atZone(IST)) + " IST", InrFormat.format(outstanding));
            }
            if (b.description() != null) {
                pdf.gap(4).note(b.description());
            }
            if (b.note() != null && !b.note().isBlank()) {
                pdf.gap(4).note(b.note());
            }
            if (b.status() == com.hsp.billing.entity.BillStatus.CANCELLED) {
                pdf.stamp("CANCELLED");
            }
            return new Document(pdf.toBytes(), "Bill-" + b.billNumber().replace('/', '-') + ".pdf");
        } catch (PdfException e) {
            throw new HspException(ErrorCode.DOCUMENT_FAILED, "The PDF could not be made");
        }
    }

    /** The words of the screens (F-006 BR-7, B-049): {@code billing.chargeCategory} in the English texts of web and phone; {@code OneTimeTesterIT} compares them. */
    private static String categoryText(ChargeCategory c) {
        return switch (c) {
            case REPAIRS -> "Repairs and works";
            case EVENT -> "Event or festival";
            case FINE -> "Fine / penalty";
            case OTHER -> "Other";
        };
    }

    private static String basis(BillLineView l) {
        if (l.method() == null || l.quantity() == null || l.rate() == null || l.method() == com.hsp.billing.entity.ChargeMethod.FIXED_PER_FLAT) {
            return "fixed";
        }
        String rate = InrFormat.format(l.rate());
        return l.method() == com.hsp.billing.entity.ChargeMethod.PER_SQFT ? l.quantity().toPlainString() + " sq.ft × " + rate : l.quantity().stripTrailingZeros().toPlainString() + " × " + rate;
    }

    /** The rule copied onto the bill, in words. */
    static String ruleInWords(LateFeeSettings rule) {
        if (rule == null || rule.method() == null || rule.method() == LateFeeMethod.OFF) {
            return "No late fee";
        }
        int grace = rule.graceDays() == null ? 0 : rule.graceDays();
        if (rule.method() == LateFeeMethod.SIMPLE_INTEREST) {
            return "Late fee: simple interest " + rule.rate().toPlainString() + " % a year, counted per day from the day after the due date, " + grace + " grace days";
        }
        return "Late fee: " + InrFormat.format(rule.amount()) + " once, when unpaid after " + grace + " grace days";
    }

    // ---- shared ----

    private static void letterhead(PdfDocument pdf, String name, String registrationNo, String address) {
        pdf.centered(name == null ? "" : name, true);
        if (registrationNo != null && !registrationNo.isBlank()) {
            pdf.centered("Registration no. " + registrationNo, false);
        }
        if (address != null && !address.isBlank()) {
            pdf.centered(address, false);
        }
        pdf.gap(6);
    }
}
