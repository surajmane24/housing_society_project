package com.hsp.billing.service;

import com.hsp.billing.dto.OpeningBalances;
import com.hsp.billing.dto.OpeningBalances.OpeningBalanceRow;
import com.hsp.billing.dto.OpeningBalancesUpdate;
import com.hsp.billing.dto.OpeningBalancesUpdate.OpeningBalanceInput;
import com.hsp.billing.entity.AllocationOrigin;
import com.hsp.billing.entity.OpeningBalance;
import com.hsp.billing.entity.OpeningBalanceSetup;
import com.hsp.billing.entity.OpeningKind;
import com.hsp.billing.repository.BillingSettingsRepository;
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
import java.util.Objects;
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
 * first, then the date, then every row (all errors at once), then the versions, then the writes in chunks, all in one transaction.
 */
@Service
public class OpeningBalanceService {

    /** B-062: so many changed rows are read and written together. */
    private static final int CHUNK = 500;

    private final BillingLock lock;
    private final CallerCheck callers;
    private final OpeningBalanceRepository balances;
    private final OpeningBalanceSetupRepository setups;
    private final BillingSettingsRepository settings;
    private final FlatBillingFacts facts;
    private final DuesLedger ledger;
    private final MoneyAllocationRepository allocations;
    private final AuditLog audit;
    private final Clock clock;

    public OpeningBalanceService(BillingLock lock, CallerCheck callers, OpeningBalanceRepository balances, OpeningBalanceSetupRepository setups,
            BillingSettingsRepository settings, FlatBillingFacts facts, DuesLedger ledger, MoneyAllocationRepository allocations, AuditLog audit,
            Clock clock) {
        this.lock = lock;
        this.callers = callers;
        this.balances = balances;
        this.setups = setups;
        this.settings = settings;
        this.facts = facts;
        this.ledger = ledger;
        this.allocations = allocations;
        this.audit = audit;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public OpeningBalances get() {
        OpeningBalanceSetup setup = setups.findFirstBy().orElse(null);
        Map<UUID, OpeningBalance> byFlat = balances.findAll().stream().collect(Collectors.toMap(OpeningBalance::getFlatId, Function.identity()));
        List<FlatRef> flats = facts.allRefs();
        Map<UUID, String> owners = facts.primaryOwners(flats.stream().map(FlatRef::flatId).toList());
        List<OpeningBalanceRow> rows = new ArrayList<>(flats.size());
        for (FlatRef f : flats) {
            OpeningBalance b = byFlat.get(f.flatId());
            rows.add(new OpeningBalanceRow(f.flatId(), f.wingId(), f.label(), owners.get(f.flatId()), b != null && b.getKind() == OpeningKind.DUES ? b.getAmount() : null,
                    b != null && b.getKind() == OpeningKind.ADVANCE ? b.getAmount() : null, b == null ? null : token(b)));
        }
        return new OpeningBalances(setup == null ? null : setup.getAsOn(), setup == null ? null : setup.getVersion(), rows);
    }

    @Transactional
    public OpeningBalances save(CurrentUser caller, OpeningBalancesUpdate request) {
        lock.acquireWaiting();
        callers.requireStillAllowed(caller, Permission.PAYMENTS_MANAGE);
        OpeningBalanceSetup setup = setups.findFirstBy().orElse(null);
        Map<UUID, OpeningBalance> current = balances.findAll().stream().collect(Collectors.toMap(OpeningBalance::getFlatId, Function.identity()));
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
            if (r.version() == null ? cur != null : (cur == null || token(cur) != r.version())) {
                throw new OptimisticLockingFailureException("Opening balance of flat " + r.flatId() + " changed");
            }
        }

        // changed rows only; a row that is the same as the saved one is ignored
        List<OpeningBalanceInput> changed = new ArrayList<>();
        Map<Integer, OpeningBalance> changedDues = new LinkedHashMap<>();
        for (int i = 0; i < request.rows().size(); i++) {
            OpeningBalanceInput r = request.rows().get(i);
            OpeningBalance cur = current.get(r.flatId());
            OpeningKind kind = r.owes() != null ? OpeningKind.DUES : r.advance() != null ? OpeningKind.ADVANCE : null;
            BigDecimal amount = r.owes() != null ? r.owes() : r.advance();
            boolean same = cur == null ? kind == null : kind != null && cur.getKind() == kind && cur.getAmount().compareTo(amount) == 0;
            if (!same) {
                changed.add(r);
                if (cur != null && cur.getKind() == OpeningKind.DUES) {
                    changedDues.put(i, cur);
                }
            }
        }
        // opening dues that a live payment paid when it was recorded cannot change (AC-8.6)
        if (!changedDues.isEmpty()) {
            Map<UUID, String> receipts = allocations.livePaymentReceiptsOfOpenings(changedDues.values().stream().map(OpeningBalance::getId).toList(), AllocationOrigin.PAYMENT).stream()
                    .collect(Collectors.toMap(MoneyAllocationRepository.OpeningReceipt::getOpeningBalanceId, MoneyAllocationRepository.OpeningReceipt::getReceiptNumber));
            changedDues.forEach((i, cur) -> {
                String receipt = receipts.get(cur.getId());
                if (receipt != null) {
                    problems.add(new FieldViolation("rows[" + i + "].owes", "validation.openingHasPayment", Map.of("receiptNumber", receipt)));
                }
            });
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
        for (int from = 0; from < changed.size(); from += CHUNK) {
            replace(changed.subList(from, Math.min(from + CHUNK, changed.size())), current, refs, effective, setup.getSocietyId());
        }
        return get();
    }

    /** One chunk of changed rows (B-062): the old rows go, the new ones come, the ledger follows, one audit row for each flat. */
    private void replace(List<OpeningBalanceInput> rows, Map<UUID, OpeningBalance> current, Map<UUID, FlatRef> refs, LocalDate asOn, UUID society) {
        balances.deleteAll(rows.stream().map(r -> current.get(r.flatId())).filter(Objects::nonNull).toList());
        balances.flush(); // before the inserts: a flat has one live row
        Map<UUID, OpeningBalance> created = new HashMap<>();
        for (OpeningBalanceInput r : rows) {
            if (r.owes() != null || r.advance() != null) {
                created.put(r.flatId(), new OpeningBalance(r.flatId(), r.owes() != null ? OpeningKind.DUES : OpeningKind.ADVANCE, r.owes() != null ? r.owes() : r.advance()));
            }
        }
        balances.saveAllAndFlush(created.values());
        ledger.replaceOpenings(rows.stream().map(r -> new DuesLedger.OpeningChange(r.flatId(), current.get(r.flatId()), created.get(r.flatId()))).toList(), asOn);
        for (OpeningBalanceInput r : rows) {
            OpeningBalance before = current.get(r.flatId());
            OpeningBalance after = created.get(r.flatId());
            Map<String, Object> d = new LinkedHashMap<>();
            d.put("flatLabel", refs.get(r.flatId()).label());
            d.put("from", text(before));
            d.put("to", text(after));
            audit.record(AuditAction.OPENING_BALANCE_CHANGED, society, new AuditLog.Target("opening_balance", after != null ? after.getId() : before.getId()), d);
        }
    }

    private static String text(OpeningBalance b) {
        return b == null ? "" : b.getKind().name() + " " + b.getAmount().toPlainString();
    }

    /**
     * The revision a client sends back (AC-8.8). A change replaces the row (ADR-015), so the row's own {@code version} starts again at 0;
     * the token is 52 bits of the row's id instead (safe as a JSON number), and a new row always has a new id.
     */
    static long token(OpeningBalance b) {
        return b.getId().getLeastSignificantBits() & ((1L << 52) - 1);
    }
}
