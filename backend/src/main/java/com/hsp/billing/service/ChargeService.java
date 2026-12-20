package com.hsp.billing.service;

import com.hsp.billing.entity.Bill;
import com.hsp.billing.entity.BillKind;
import com.hsp.billing.entity.BillLine;
import com.hsp.billing.entity.BillRun;
import com.hsp.billing.entity.RunFailure;
import com.hsp.billing.entity.SeriesKind;
import com.hsp.billing.repository.BillRepository;
import com.hsp.billing.service.BillDraft.LineDraft;
import com.hsp.society.entity.AreaBasis;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * The generic charge engine (ADR-013): the ONLY writer of bills and bill numbers. Any planner (monthly maintenance now, penalties and
 * one-time charges later) hands it {@link BillDraft}s. It runs inside the caller's transaction and only while the billing lock is held,
 * so numbers are gapless: the sequence row and the bills commit or roll back together.
 */
@Service
public class ChargeService {

    /** What to issue: the kind, the month, the dates, the note and the basis of area for every bill of the batch. */
    public record IssueRequest(BillKind kind, LocalDate month, LocalDate billDate, LocalDate dueDate, String note, AreaBasis areaBasis, List<BillDraft> drafts) {}

    private final NumberSeries numbers;
    private final BillRepository bills;
    private final BillingLock lock;
    private final DuesLedger ledger;

    public ChargeService(NumberSeries numbers, BillRepository bills, BillingLock lock, DuesLedger ledger) {
        this.numbers = numbers;
        this.bills = bills;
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
        try {
            int first;
            try {
                first = numbers.take(SeriesKind.BILL, fy, n);
            } catch (NumberSeries.LimitReached e) {
                throw new BillingFailure(RunFailure.BILL_NUMBER_LIMIT, null);
            }
            int i = 0;
            for (BillDraft d : request.drafts()) {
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
                out.add(b);
            }
            bills.saveAll(out);
            bills.flush();
            ledger.openForBills(out);
        } catch (DataIntegrityViolationException e) {
            throw new BillingFailure(RunFailure.CONCURRENT_CHANGE, null);
        }
        return out;
    }
}
