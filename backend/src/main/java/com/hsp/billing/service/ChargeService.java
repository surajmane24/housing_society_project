package com.hsp.billing.service;

import com.hsp.billing.dto.LateFeeSettings;
import com.hsp.billing.entity.Bill;
import com.hsp.billing.entity.BillKind;
import com.hsp.billing.entity.BillLateFee;
import com.hsp.billing.entity.BillLine;
import com.hsp.billing.entity.BillLineSource;
import com.hsp.billing.entity.BillRun;
import com.hsp.billing.entity.ChargeCategory;
import com.hsp.billing.entity.RunFailure;
import com.hsp.billing.entity.SeriesKind;
import com.hsp.billing.repository.BillLateFeeRepository;
import com.hsp.billing.repository.BillRepository;
import com.hsp.billing.service.BillDraft.LateFeeItem;
import com.hsp.billing.service.BillDraft.LineDraft;
import com.hsp.common.time.FinancialYear;
import com.hsp.society.entity.AreaBasis;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * The generic charge engine (ADR-013): the ONLY writer of bills and bill numbers. Any planner (monthly maintenance,
 * one-time charges) hands it {@link BillDraft}s. It runs inside the caller's transaction and only while the billing lock is held,
 * so numbers are gapless: the sequence row and the bills commit or roll back together.
 *
 * <p>F-005: a bill copies the late-fee rule in force ({@code lateFeeRule}, null when Off), gets its "Late fee" line as the last line
 * (source PENALTY) and the breakdown of that line, and its due (with the advance used) is opened in the ledger (D-8).
 *
 * <p>F-006: a bill comes from a bill run or from a one-time charge ({@link IssueOrigin}, exactly one). A one-time bill has no run, no
 * billing month and no late-fee line, but exactly one ONE_TIME_CHARGE line and the copied {@link ChargeText}.
 */
@Service
public class ChargeService {

    /** Where the bills of a batch come from: a bill run (MONTHLY) or a one-time charge (ONE_TIME), exactly one of them. */
    public record IssueOrigin(UUID billRunId, UUID oneTimeChargeId) {

        public IssueOrigin {
            if ((billRunId == null) == (oneTimeChargeId == null)) {
                throw new IllegalArgumentException("A bill comes from a bill run or from a one-time charge, exactly one");
            }
        }

        public static IssueOrigin run(UUID id) {
            return new IssueOrigin(id, null);
        }

        public static IssueOrigin charge(UUID id) {
            return new IssueOrigin(null, id);
        }
    }

    /** What every bill of a one-time charge copies from it; the description may be null. */
    public record ChargeText(String title, ChargeCategory category, String description) {}

    /**
     * What to issue: the kind, the month (null for ONE_TIME), the dates, the note, the basis of area, the late-fee rule (null = none) and the
     * text of a one-time charge (null for MONTHLY) for every bill of the batch.
     */
    public record IssueRequest(BillKind kind, LocalDate month, LocalDate billDate, LocalDate dueDate, String note, AreaBasis areaBasis, List<BillDraft> drafts,
            LateFeeSettings lateFeeRule, ChargeText text) {

        public IssueRequest(BillKind kind, LocalDate month, LocalDate billDate, LocalDate dueDate, String note, AreaBasis areaBasis, List<BillDraft> drafts,
                LateFeeSettings lateFeeRule) {
            this(kind, month, billDate, dueDate, note, areaBasis, drafts, lateFeeRule, null);
        }

        public IssueRequest(BillKind kind, LocalDate month, LocalDate billDate, LocalDate dueDate, String note, AreaBasis areaBasis, List<BillDraft> drafts) {
            this(kind, month, billDate, dueDate, note, areaBasis, drafts, null, null);
        }
    }

    public static final String LATE_FEE_LINE = "Late fee";

    private final NumberSeries numbers;
    private final BillRepository bills;
    private final BillLateFeeRepository lateFees;
    private final BillingLock lock;
    private final DuesLedger ledger;

    public ChargeService(NumberSeries numbers, BillRepository bills, BillLateFeeRepository lateFees, BillingLock lock, DuesLedger ledger) {
        this.numbers = numbers;
        this.bills = bills;
        this.lateFees = lateFees;
        this.lock = lock;
        this.ledger = ledger;
    }

    /** The bills of a monthly run (F-004). */
    @Transactional(propagation = Propagation.MANDATORY)
    public List<Bill> issue(BillRun run, IssueRequest request) {
        return issue(IssueOrigin.run(run.getId()), request);
    }

    /** @throws BillingFailure {@code BILL_NUMBER_LIMIT} or {@code CONCURRENT_CHANGE} (a unique index fired: impossible under the lock) */
    @Transactional(propagation = Propagation.MANDATORY)
    public List<Bill> issue(IssueOrigin origin, IssueRequest request) {
        lock.requireHeld();
        requireShape(origin, request);
        if (request.drafts().isEmpty()) {
            return List.of();
        }
        String fy = FinancialYear.of(request.billDate());
        int n = request.drafts().size();
        List<Bill> out = new ArrayList<>(n);
        List<BillLateFee> breakdown = new ArrayList<>();
        Map<UUID, BigDecimal> lateFeeOf = new HashMap<>();
        try {
            int first;
            try {
                first = numbers.take(SeriesKind.BILL, fy, n);
            } catch (NumberSeries.LimitReached e) {
                throw new BillingFailure(RunFailure.BILL_NUMBER_LIMIT, null);
            }
            int i = 0;
            List<BillDraft> drafts = request.drafts();
            for (BillDraft d : drafts) {
                int number = first + i++;
                Bill b = new Bill();
                b.setBillRunId(origin.billRunId());
                b.setOneTimeChargeId(origin.oneTimeChargeId());
                b.setKind(request.kind());
                b.setFlatId(d.flatId());
                b.setWingId(d.wingId());
                b.setFlatLabel(d.label());
                b.setFlatUse(d.use());
                b.setArea(d.area());
                b.setAreaBasis(request.areaBasis());
                b.setBillingMonth(request.month());
                b.setFinancialYear(fy);
                b.setNumberInYear(number);
                b.setBillNumber(FinancialYear.format(fy, number));
                b.setBillDate(request.billDate());
                b.setDueDate(request.dueDate());
                b.setBilledTo(d.billedTo());
                b.setTotal(d.total());
                b.setNote(request.note());
                if (request.text() != null) {
                    b.setTitle(request.text().title());
                    b.setChargeCategory(request.text().category());
                    b.setDescription(request.text().description());
                }
                LateFeeSettings rule = request.lateFeeRule();
                if (rule != null) {
                    b.setLateFeeMethod(rule.method());
                    b.setLateFeeRate(rule.rate());
                    b.setLateFeeAmount(rule.amount());
                    b.setLateFeeGraceDays(rule.graceDays() == null ? null : rule.graceDays().shortValue());
                }
                short lineNo = 1;
                for (LineDraft l : d.lines()) {
                    BillLine line = new BillLine();
                    line.setLineNo(lineNo++);
                    line.setSource(l.source());
                    line.setChargeHeadId(l.headId());
                    line.setHeadName(l.headName());
                    line.setMethod(l.method());
                    line.setRate(l.rate());
                    line.setQuantity(l.quantity());
                    line.setAmount(l.amount());
                    b.addLine(line);
                }
                if (d.lateFee() != null) {
                    BillLine fee = new BillLine();
                    fee.setLineNo(lineNo);
                    fee.setSource(BillLineSource.PENALTY);
                    fee.setHeadName(LATE_FEE_LINE);
                    fee.setAmount(d.lateFee().amount());
                    b.addLine(fee);
                    b.setLateFeeTotal(d.lateFee().amount());
                }
                out.add(b);
            }
            bills.saveAll(out);
            bills.flush();
            // trap 6: bills first, then their breakdown, then the dues that point at the bills
            for (int k = 0; k < out.size(); k++) {
                Bill b = out.get(k);
                BillDraft d = drafts.get(k);
                if (d.lateFee() != null) {
                    lateFeeOf.put(b.getId(), d.lateFee().amount());
                    for (LateFeeItem item : d.lateFee().items()) {
                        breakdown.add(new BillLateFee(b.getId(), item.lateBillId(), item.billNumber(), item.days(), item.countedTo(), item.dueSoFar(), item.alreadyCharged(), item.amount()));
                    }
                }
            }
            if (!breakdown.isEmpty()) {
                lateFees.saveAll(breakdown);
                lateFees.flush();
            }
            ledger.openForBills(out, lateFeeOf);
        } catch (DataIntegrityViolationException e) {
            throw new BillingFailure(RunFailure.CONCURRENT_CHANGE, null);
        }
        return out;
    }

    /** The shape of a batch must fit its kind (F-006 design 5.2). A wrong shape is a programming error, never a user error. */
    private static void requireShape(IssueOrigin origin, IssueRequest r) {
        switch (r.kind()) {
            case MONTHLY -> {
                require(origin.billRunId() != null, "a monthly bill needs a bill run");
                require(r.month() != null, "a monthly bill needs a billing month");
                require(r.text() == null, "a monthly bill has no text of a one-time charge");
                require(r.drafts().stream().flatMap(d -> d.lines().stream()).allMatch(l -> l.source() == BillLineSource.CHARGE_HEAD),
                        "the lines of a monthly bill come from charge heads");
            }
            case ONE_TIME -> {
                require(origin.oneTimeChargeId() != null, "a one-time bill needs its charge");
                require(r.month() == null, "a one-time bill has no billing month");
                require(r.text() != null, "a one-time bill needs the text of its charge");
                require(r.drafts().stream().allMatch(d -> d.lines().size() == 1 && d.lines().getFirst().source() == BillLineSource.ONE_TIME_CHARGE),
                        "a one-time bill has exactly one line, of source ONE_TIME_CHARGE");
                require(r.drafts().stream().allMatch(d -> d.lateFee() == null), "a one-time bill never has a late fee (AC-3.6)");
            }
        }
    }

    private static void require(boolean ok, String message) {
        if (!ok) {
            throw new IllegalArgumentException(message);
        }
    }
}
