package com.hsp.billing.service;

import com.hsp.billing.entity.BillRunStatus;
import com.hsp.billing.entity.BillingSettings;
import com.hsp.billing.repository.BillRunRepository;
import com.hsp.billing.repository.BillingSettingsRepository;
import java.time.LocalDate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * The automatic run of one society (design 5.6). Called inside {@code SocietyContext.runAs} and outside a transaction: it reads in its own
 * short transaction, then {@code BillRunService.generateSystem} opens the run's transaction. Only the current month (AC-10.5).
 */
@Service
public class BillingAutoRun {

    public enum Outcome { OFF, NOT_DUE, ALREADY_RUN, DONE, FAILED, BUSY, ERROR }

    private final BillingSettingsRepository settings;
    private final BillRunRepository runs;
    private final BillingCalendar calendar;
    private final BillRunService service;
    private final TransactionTemplate tx;

    public BillingAutoRun(BillingSettingsRepository settings, BillRunRepository runs, BillingCalendar calendar, BillRunService service, TransactionTemplate tx) {
        this.settings = settings;
        this.runs = runs;
        this.calendar = calendar;
        this.service = service;
        this.tx = tx;
    }

    public Outcome runFor(LocalDate today) {
        LocalDate[] month = new LocalDate[1];
        Outcome early = tx.execute(s -> {
            BillingSettings b = settings.findFirstBy().orElse(null);
            if (b == null || !b.isAutoBilling()) {
                return Outcome.OFF;
            }
            LocalDate current = calendar.currentMonth();
            if (b.getFirstBillingMonth() == null || b.getFirstBillingMonth().isAfter(current) || today.getDayOfMonth() < b.getBillDay()) {
                return Outcome.NOT_DUE;
            }
            if (runs.existsByBillingMonthAndStatus(current, BillRunStatus.DONE)) {
                return Outcome.ALREADY_RUN;
            }
            month[0] = current;
            return null;
        });
        if (early != null) {
            return early;
        }
        return switch (service.generateSystem(month[0])) {
            case DONE -> Outcome.DONE;
            case FAILED -> Outcome.FAILED;
            case BUSY -> Outcome.BUSY;
        };
    }
}
