package com.hsp.billing.service;

import com.hsp.billing.dto.BillingSettingsUpdate;
import com.hsp.billing.dto.BillingSettingsView;
import com.hsp.billing.dto.LateFeeSettings;
import com.hsp.billing.entity.BillKind;
import com.hsp.billing.entity.BillingSettings;
import com.hsp.billing.repository.BillRepository;
import com.hsp.billing.repository.BillingSettingsRepository;
import com.hsp.billing.repository.ChargeHeadRepository;
import com.hsp.billing.repository.OpeningBalanceSetupRepository;
import com.hsp.common.audit.AuditAction;
import com.hsp.common.audit.AuditLog;
import com.hsp.common.error.ErrorCode;
import com.hsp.common.error.FieldViolation;
import com.hsp.common.error.HspException;
import com.hsp.common.security.CurrentUser;
import com.hsp.common.security.Permission;
import com.hsp.people.service.CallerCheck;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Billing settings (F-004 US-4, design 3.2). A save takes the billing lock first, checks the caller again, checks the version,
 * the month window, the lock on the first month and readiness, then writes and audits only the changed fields.
 */
@Service
public class BillingSettingsService {

    private final BillingSettingsRepository settings;
    private final BillRepository bills;
    private final ChargeHeadRepository heads;
    private final BillingLock lock;
    private final CallerCheck callers;
    private final AuditLog audit;
    private final BillingCalendar calendar;
    private final OpeningBalanceSetupRepository openings;

    public BillingSettingsService(BillingSettingsRepository settings, BillRepository bills, ChargeHeadRepository heads, BillingLock lock,
            CallerCheck callers, AuditLog audit, BillingCalendar calendar, OpeningBalanceSetupRepository openings) {
        this.openings = openings;
        this.settings = settings;
        this.bills = bills;
        this.heads = heads;
        this.lock = lock;
        this.callers = callers;
        this.audit = audit;
        this.calendar = calendar;
    }

    @Transactional(readOnly = true)
    public BillingSettingsView get() {
        return view(settings.findFirstBy());
    }

    @Transactional
    public BillingSettingsView save(CurrentUser caller, BillingSettingsUpdate request) {
        lock.acquireWaiting();
        callers.requireStillAllowed(caller, Permission.BILLING_MANAGE);
        Optional<BillingSettings> existing = settings.findFirstBy();
        if (existing.isPresent() != (request.version() != null)) {
            throw new HspException(ErrorCode.CONCURRENT_MODIFICATION, "Settings changed or never saved");
        }
        existing.ifPresent(s -> s.requireVersion(request.version()));
        LocalDate first = request.firstBillingMonth() == null ? null : BillingCalendar.toDate(request.firstBillingMonth());
        LocalDate current = calendar.currentMonth();
        if (first != null && (first.isBefore(current.minusMonths(12)) || first.isAfter(current.plusMonths(12)))) {
            throw new HspException(ErrorCode.VALIDATION_FAILED, "First billing month out of range", List.of(new FieldViolation("firstBillingMonth",
                    "validation.monthRange", Map.of("min", YearMonth.from(current.minusMonths(12)).toString(), "max", YearMonth.from(current.plusMonths(12)).toString()))));
        }
        if (first != null) {
            LocalDate asOn = openings.findFirstBy().map(o -> o.getAsOn()).orElse(null);
            if (asOn != null && !first.isAfter(asOn)) {
                throw new HspException(ErrorCode.VALIDATION_FAILED, "First billing month is not after the opening date", List.of(new FieldViolation("firstBillingMonth",
                        "validation.firstMonthAfterOpening", Map.of("date", asOn.toString()))), 1);
            }
        }
        LocalDate oldFirst = existing.map(BillingSettings::getFirstBillingMonth).orElse(null);
        if (bills.existsByKind(BillKind.MONTHLY) && !Objects.equals(oldFirst, first)) {
            throw new HspException(ErrorCode.FIRST_MONTH_LOCKED, "Bills exist");
        }
        if (request.autoBilling()) {
            List<String> missing = new ArrayList<>();
            if (first == null) {
                missing.add("FIRST_BILLING_MONTH");
            }
            if (heads.countByActiveTrue() == 0) {
                missing.add("ACTIVE_HEAD");
            }
            if (!missing.isEmpty()) {
                throw new HspException(ErrorCode.BILLING_NOT_READY, "Billing is not ready").with("missing", missing);
            }
        }
        LateFeeSettings lateFee = request.lateFee() == null ? lateFeeOf(existing.orElse(null)) : request.lateFee();
        if (request.lateFee() != null) {
            List<FieldViolation> bad = LateFeeRules.validate(request.lateFee(), "lateFee");
            if (!bad.isEmpty()) {
                throw new HspException(ErrorCode.VALIDATION_FAILED, bad.size() + " field(s) are invalid", bad, bad.size());
            }
            lateFee = LateFeeRules.normalize(request.lateFee());
        }
        LateFeeSettings oldLate = lateFeeOf(existing.orElse(null));
        String note = clean(request.billNote());
        BillingSettings s = existing.orElseGet(BillingSettings::new);
        Map<String, Object> from = new LinkedHashMap<>();
        Map<String, Object> to = new LinkedHashMap<>();
        change(from, to, "autoBilling", existing.isPresent() ? s.isAutoBilling() : false, request.autoBilling());
        change(from, to, "firstBillingMonth", oldFirst == null ? null : YearMonth.from(oldFirst).toString(), request.firstBillingMonth() == null ? null : request.firstBillingMonth().toString());
        change(from, to, "billDay", existing.isPresent() ? (int) s.getBillDay() : 1, request.billDay());
        change(from, to, "dueDays", existing.isPresent() ? (int) s.getDueDays() : 15, request.dueDays());
        change(from, to, "billNote", existing.map(BillingSettings::getBillNote).orElse(null), note);
        change(from, to, "lateFeeMethod", oldLate.method().name(), lateFee.method().name());
        change(from, to, "lateFeeRate", oldLate.rate() == null ? null : oldLate.rate().toPlainString(), lateFee.rate() == null ? null : lateFee.rate().toPlainString());
        change(from, to, "lateFeeAmount", oldLate.amount() == null ? null : oldLate.amount().toPlainString(), lateFee.amount() == null ? null : lateFee.amount().toPlainString());
        change(from, to, "lateFeeGraceDays", oldLate.graceDays(), lateFee.graceDays());
        s.setAutoBilling(request.autoBilling());
        s.setFirstBillingMonth(first);
        s.setBillDay(request.billDay().shortValue());
        s.setDueDays(request.dueDays().shortValue());
        s.setBillNote(note);
        s.setLateFee(lateFee.method(), lateFee.rate(), lateFee.amount(), lateFee.graceDays() == null ? null : lateFee.graceDays().shortValue());
        s = settings.saveAndFlush(s);
        if (!to.isEmpty() || existing.isEmpty()) {
            audit.record(AuditAction.BILLING_SETTINGS_CHANGED, s.getSocietyId(), new AuditLog.Target("billing_settings", s.getId()),
                    Map.of("fields", List.copyOf(to.keySet()), "from", from, "to", to));
        }
        return view(Optional.of(s));
    }

    private static void change(Map<String, Object> from, Map<String, Object> to, String field, Object oldValue, Object newValue) {
        if (!Objects.equals(oldValue, newValue)) {
            from.put(field, oldValue == null ? "" : oldValue);
            to.put(field, newValue == null ? "" : newValue);
        }
    }

    /** Blank becomes null; a line break is stored as {@code \n} (D-20). */
    static String clean(String note) {
        if (note == null || note.isBlank()) {
            return null;
        }
        return note.replace("\r\n", "\n").replace('\r', '\n').strip();
    }

    private BillingSettingsView view(Optional<BillingSettings> row) {
        BillingSettings s = row.orElse(null);
        return new BillingSettingsView(s != null && s.isAutoBilling(),
                s == null || s.getFirstBillingMonth() == null ? null : BillingCalendar.toMonth(s.getFirstBillingMonth()),
                s == null ? 1 : s.getBillDay(), s == null ? 15 : s.getDueDays(), s == null ? null : s.getBillNote(),
                s == null ? null : s.getVersion(), bills.existsByKind(BillKind.MONTHLY), BillingCalendar.toMonth(calendar.firstOpenMonth()),
                (int) heads.countByActiveTrue(), lateFeeOf(s));
    }

    /** The late-fee setting of a row; Off when the row is missing or never set (AC-10.1). */
    static LateFeeSettings lateFeeOf(BillingSettings s) {
        if (s == null || s.getLateFeeMethod() == null || s.getLateFeeMethod() == com.hsp.billing.entity.LateFeeMethod.OFF) {
            return LateFeeSettings.off();
        }
        return new LateFeeSettings(s.getLateFeeMethod(), s.getLateFeeRate(), s.getLateFeeAmount(), s.getLateFeeGraceDays() == null ? null : (int) s.getLateFeeGraceDays());
    }
}
