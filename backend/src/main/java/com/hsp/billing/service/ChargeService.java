package com.hsp.billing.service;

import com.hsp.billing.dto.LateFeeSettings;
import com.hsp.billing.entity.Bill;
import com.hsp.billing.entity.BillKind;
import com.hsp.billing.entity.BillLateFee;
import com.hsp.billing.entity.BillLine;
import com.hsp.billing.entity.BillLineSource;
import com.hsp.billing.entity.BillRun;
import com.hsp.billing.entity.RunFailure;
import com.hsp.billing.entity.SeriesKind;
import com.hsp.billing.repository.BillLateFeeRepository;
import com.hsp.billing.repository.BillRepository;
import com.hsp.billing.service.BillDraft.LateFeeItem;
import com.hsp.billing.service.BillDraft.LineDraft;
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
 * The generic charge engine (ADR-013): the ONLY writer of bills and bill numbers. Any planner (monthly maintenance now, penalties and
 * one-time charges later) hands it {@link BillDraft}s. It runs inside the caller's transaction and only while the billing lock is held,
 * so numbers are gapless: the sequence row and the bills commit or roll back together.
 *
 * <p>F-005: a bill copies the late-fee rule in force ({@code lateFeeRule}, null when Off), gets its "Late fee" line as the last line
 * (source PENALTY) and the breakdown of that line, and its due (with the advance used) is opened in the ledger (D-8).
 */
@Service
public class ChargeService {

    /** What to issue: the kind, the month, the dates, the note, the basis of area and the late-fee rule (null = none) for every bill of the batch. */
    public record IssueRequest(BillKind kind, LocalDate month, LocalDate billDate, LocalDate dueDate, String note, AreaBasis areaBasis, List<BillDraft> drafts,
            LateFeeSettings lateFeeRule) {

        public IssueRequest(BillKind kind, LocalDate month, LocalDate billDate, LocalDate dueDate, String note, AreaBasis areaBasis, List<BillDraft> drafts) {
            this(kind, month, billDate, dueDate, note, areaBasis, drafts, null);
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

    /** @throws BillingFailure {@code BILL_NUMBER_LIMIT} or {@code CONCURRENT_CHANGE} (a unique index fired: impossible under the lock) */
    @Transactional(propagation = Propagation.MANDATORY)
    public List<Bill> issue(BillRun run, IssueRequest request) {
        lock.requireHeld();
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
                b.setBillRunId(run.getId());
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
}
