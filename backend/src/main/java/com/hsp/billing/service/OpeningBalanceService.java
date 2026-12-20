package com.hsp.billing.service;

import com.hsp.billing.dto.OpeningBalances;
import com.hsp.billing.dto.OpeningBalances.OpeningBalanceRow;
import com.hsp.billing.dto.OpeningBalancesUpdate;
import com.hsp.billing.dto.OpeningBalancesUpdate.OpeningBalanceInput;
import com.hsp.billing.entity.AllocationOrigin;
import com.hsp.billing.entity.FlatDue;
import com.hsp.billing.entity.OpeningBalance;
import com.hsp.billing.entity.OpeningBalanceSetup;
import com.hsp.billing.entity.OpeningKind;
import com.hsp.billing.repository.BillingSettingsRepository;
import com.hsp.billing.repository.FlatDueRepository;
import com.hsp.billing.repository.MoneyAllocationRepository;
import com.hsp.billing.repository.OpeningBalanceRepository;
import com.hsp.billing.repository.OpeningBalanceSetupRepository;
import com.hsp.common.audit.AuditAction;
import com.hsp.common.audit.AuditLog;
import com.hsp.common.security.CurrentUser;
import com.hsp.common.security.Permission;
import com.hsp.common.time.BusinessTime;
import com.hsp.flat.service.FlatBillingFacts;
import com.hsp.flat.service.FlatBillingFacts.FlatRef;
import com.hsp.people.service.CallerCheck;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import com.hsp.common.error.FieldViolation;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Opening balances (F-005 US-8, design 5.6): what each flat owed or had paid ahead on one "As on" date. An opening balance is NOT a bill
 * (trap 1) and not a payment: it is a row of its own, and the ledger gives it a due or a credit. A save is all or nothing: the lock
 * first, then the date, then every row (all errors at once), then the versions, then the writes.
 */
@Service
public class OpeningBalanceService {

    private final BillingLock lock;
    private final CallerCheck callers;
    private final OpeningBalanceRepository balances;
    private final OpeningBalanceSetupRepository setups;
    private final BillingSettingsRepository settings;
    private final FlatBillingFacts facts;
    private final DuesLedger ledger;
    private final FlatDueRepository dues;
    private final MoneyAllocationRepository allocations;
    private final AuditLog audit;
    private final Clock clock;

    public OpeningBalanceService(BillingLock lock, CallerCheck callers, OpeningBalanceRepository balances, OpeningBalanceSetupRepository setups,
            BillingSettingsRepository settings, FlatBillingFacts facts, DuesLedger ledger, FlatDueRepository dues, MoneyAllocationRepository allocations, AuditLog audit,
            Clock clock) {
        this.lock = lock;
        this.callers = callers;
        this.balances = balances;
        this.setups = setups;
        this.settings = settings;
        this.facts = facts;
        this.ledger = ledger;
        this.dues = dues;
        this.allocations = allocations;
        this.audit = audit;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public OpeningBalances get() {
        OpeningBalanceSetup setup = setups.findFirstBy().orElse(null);
        Map<UUID, Long> revision = revisions();
        Map<UUID, OpeningBalance> byFlat = balances.findAll().stream().collect(Collectors.toMap(OpeningBalance::getFlatId, Function.identity()));
        List<FlatRef> flats = facts.allRefs();
        Map<UUID, String> owners = facts.primaryOwners(flats.stream().map(FlatRef::flatId).toList());
        List<OpeningBalanceRow> rows = new ArrayList<>(flats.size());
        for (FlatRef f : flats) {
            OpeningBalance b = byFlat.get(f.flatId());
            rows.add(new OpeningBalanceRow(f.flatId(), f.wingId(), f.label(), owners.get(f.flatId()), b != null && b.getKind() == OpeningKind.DUES ? b.getAmount() : null,
                    b != null && b.getKind() == OpeningKind.ADVANCE ? b.getAmount() : null, b == null ? null : revision.get(f.flatId()) - 1));
        }
        return new OpeningBalances(setup == null ? null : setup.getAsOn(), setup == null ? null : setup.getVersion(), rows);
    }

    @Transactional
    public OpeningBalances save(CurrentUser caller, OpeningBalancesUpdate request) {
        lock.acquireWaiting();
        callers.requireStillAllowed(caller, Permission.PAYMENTS_MANAGE);
        OpeningBalanceSetup setup = setups.findFirstBy().orElse(null);
        Map<UUID, OpeningBalance> current = balances.findAll().stream().collect(Collectors.toMap(OpeningBalance::getFlatId, Function.identity()));
        Map<UUID, Long> revision = revisions();
        Map<UUID, FlatRef> refs = facts.refs(request.rows().stream().map(OpeningBalanceInput::flatId).distinct().toList());
        List<FieldViolation> problems = new ArrayList<>();

        // rows: every error at once, with the index of the row in the request
        Set<UUID> seen = new HashSet<>();
        Set<UUID> afterChange = new HashSet<>(current.keySet());
        for (int i = 0; i < request.rows().size(); i++) {
            OpeningBalanceInput r = request.rows().get(i);
            String at = "rows[" + i + "]";
            if (!refs.containsKey(r.flatId())) {
                problems.add(new FieldViolation(at + ".flatId", "validation.flatNotFound"));
                continue;
            }
            if (!seen.add(r.flatId())) {
                problems.add(new FieldViolation(at + ".flatId", "validation.invalid"));
            }
            if (r.owes() != null && r.advance() != null) {
                problems.add(new FieldViolation(at + ".owes", "validation.openingBoth"));
            }
            if (r.owes() == null && r.advance() == null) {
                afterChange.remove(r.flatId());
            } else {
                afterChange.add(r.flatId());
            }
        }
        LocalDate today = BusinessTime.today(clock);
        LocalDate asOn = request.asOn();
        LocalDate first = settings.findFirstBy().map(s -> s.getFirstBillingMonth()).orElse(null);
        if (asOn == null) {
            if (!afterChange.isEmpty()) {
                problems.add(new FieldViolation("asOn", "validation.required"));
            }
        } else if (asOn.isAfter(today)) {
            problems.add(new FieldViolation("asOn", "validation.dateFuture"));
        } else if (first != null && !asOn.isBefore(first)) {
            problems.add(new FieldViolation("asOn", "validation.openingDateBeforeFirstMonth", Map.of("month", YearMonth.from(first).toString())));
        }
        PaymentRules.require(problems);

        // versions: a row that someone else changed since the page was opened (AC-8.8)
        boolean dateChanged = asOn != null && (setup == null || !setup.getAsOn().equals(asOn));
        if (dateChanged && setup != null) {
            setup.requireVersion(request.setupVersion());
        }
        if (dateChanged && setup == null && request.setupVersion() != null) {
            throw new OptimisticLockingFailureException("The opening date was never saved");
        }
        for (OpeningBalanceInput r : request.rows()) {
            OpeningBalance cur = current.get(r.flatId());
            if (r.version() == null ? cur != null : (cur == null || revision.get(r.flatId()) - 1 != r.version())) {
                throw new OptimisticLockingFailureException("Opening balance of flat " + r.flatId() + " changed");
            }
        }

        // changed rows only; a row that is the same as the saved one is ignored
        List<OpeningBalanceInput> changed = new ArrayList<>();
        for (OpeningBalanceInput r : request.rows()) {
            OpeningBalance cur = current.get(r.flatId());
            OpeningKind kind = r.owes() != null ? OpeningKind.DUES : r.advance() != null ? OpeningKind.ADVANCE : null;
            BigDecimal amount = r.owes() != null ? r.owes() : r.advance();
            boolean same = cur == null ? kind == null : kind != null && cur.getKind() == kind && cur.getAmount().compareTo(amount) == 0;
            if (!same) {
                changed.add(r);
            }
        }
        // opening dues that a live payment paid when it was recorded cannot change (AC-8.6)
        for (int i = 0; i < request.rows().size(); i++) {
            OpeningBalanceInput r = request.rows().get(i);
            if (!changed.contains(r)) {
                continue;
            }
            OpeningBalance cur = current.get(r.flatId());
            if (cur != null && cur.getKind() == OpeningKind.DUES) {
                FlatDue d = dues.findByOpeningBalanceId(cur.getId()).orElse(null);
                String receipt = d == null ? null : allocations.livePaymentReceiptOfDue(d.getId(), AllocationOrigin.PAYMENT);
                if (receipt != null) {
                    problems.add(new FieldViolation("rows[" + i + "].owes", "validation.openingHasPayment", Map.of("receiptNumber", receipt)));
                }
            }
        }
        PaymentRules.require(problems);

        LocalDate effective = asOn != null ? asOn : setup == null ? null : setup.getAsOn();
        if (dateChanged) {
            LocalDate old = setup == null ? null : setup.getAsOn();
            if (setup == null) {
                setup = new OpeningBalanceSetup();
            }
            setup.setAsOn(asOn);
            setup = setups.saveAndFlush(setup);
            if (old != null) {
                ledger.moveAsOn(asOn);
            }
            Map<String, Object> d = new LinkedHashMap<>();
            d.put("from", old == null ? "" : old.toString());
            d.put("to", asOn.toString());
            audit.record(AuditAction.OPENING_DATE_CHANGED, setup.getSocietyId(), new AuditLog.Target("opening_balance_setup", setup.getId()), d);
        }
        for (OpeningBalanceInput r : changed) {
            OpeningBalance old = current.get(r.flatId());
            OpeningBalance created = null;
            if (old != null) {
                balances.delete(old);
                balances.flush();
            }
            if (r.owes() != null || r.advance() != null) {
                created = balances.saveAndFlush(new OpeningBalance(r.flatId(), r.owes() != null ? OpeningKind.DUES : OpeningKind.ADVANCE, r.owes() != null ? r.owes() : r.advance()));
            }
            ledger.replaceOpening(r.flatId(), old, created, effective);
            Map<String, Object> d = new LinkedHashMap<>();
            d.put("flatLabel", refs.get(r.flatId()).label());
            d.put("from", old == null ? "" : old.getKind().name() + " " + old.getAmount().toPlainString());
            d.put("to", created == null ? "" : created.getKind().name() + " " + created.getAmount().toPlainString());
            audit.record(AuditAction.OPENING_BALANCE_CHANGED, setup.getSocietyId(), new AuditLog.Target("opening_balance", created != null ? created.getId() : old.getId()), d);
        }
        return get();
    }

    /** Rows each flat has ever had (see {@code OpeningBalanceRepository.revisionCounts}). */
    private Map<UUID, Long> revisions() {
        Map<UUID, Long> out = new HashMap<>();
        for (Object[] r : balances.revisionCounts()) {
            out.put((UUID) r[0], ((Number) r[1]).longValue());
        }
        return out;
    }
}
