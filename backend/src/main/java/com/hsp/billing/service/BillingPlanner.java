package com.hsp.billing.service;

import com.hsp.billing.entity.AppliesTo;
import com.hsp.billing.entity.BillKind;
import com.hsp.billing.entity.BillStatus;
import com.hsp.billing.entity.BillingSettings;
import com.hsp.billing.entity.ChargeHead;
import com.hsp.billing.entity.ChargeHeadFlat;
import com.hsp.billing.entity.ChargeMethod;
import com.hsp.billing.entity.ChargeRate;
import com.hsp.billing.repository.BillRepository;
import com.hsp.billing.repository.BillingSettingsRepository;
import com.hsp.billing.repository.ChargeHeadFlatRepository;
import com.hsp.billing.repository.ChargeHeadRepository;
import com.hsp.billing.repository.ChargeRateRepository;
import com.hsp.billing.service.BillDraft.LineDraft;
import com.hsp.common.error.ErrorCode;
import com.hsp.common.error.HspException;
import com.hsp.flat.dto.Occupancy;
import com.hsp.flat.entity.FlatUse;
import com.hsp.flat.service.FlatBillingFacts;
import com.hsp.flat.service.FlatBillingFacts.BillableFlat;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The monthly planner (F-004 design 5.3): reads only, writes nothing. For a month and a bill date it decides which flats get a bill
 * and which lines; preview shows the plan, generate hands the drafts to {@code ChargeService}. About nine bulk reads (D-6).
 */
@Service
public class BillingPlanner {

    public static final BigDecimal MAX_TOTAL = new BigDecimal("9999999.99");

    /** A flat for which no line came out (AC-8.3). */
    public record Skipped(UUID flatId, String label) {}

    /** A flat whose total is above the cap: generating would fail (E-14). */
    public record Problem(UUID flatId, String label, BigDecimal total) {}

    public record HeadTotal(UUID headId, String name, int lines, BigDecimal total) {}

    public record Plan(LocalDate month, LocalDate billDate, LocalDate dueDate, List<BillDraft> drafts, List<Skipped> skipped, List<Problem> problems,
            int alreadyBilled, List<HeadTotal> perHead, BigDecimal grandTotal, int lateFeeFlats, BigDecimal lateFeeTotal) {}

    /** Settings and active heads, when billing is ready (a first billing month and at least one active head). */
    public record Ready(BillingSettings settings, List<ChargeHead> heads) {}

    private final BillingSettingsRepository settings;
    private final ChargeHeadRepository heads;
    private final ChargeRateRepository rates;
    private final ChargeHeadFlatRepository headFlats;
    private final BillRepository bills;
    private final FlatBillingFacts facts;
    private final LateFeeReader lateFees;

    public BillingPlanner(BillingSettingsRepository settings, ChargeHeadRepository heads, ChargeRateRepository rates,
            ChargeHeadFlatRepository headFlats, BillRepository bills, FlatBillingFacts facts, LateFeeReader lateFees) {
        this.lateFees = lateFees;
        this.settings = settings;
        this.heads = heads;
        this.rates = rates;
        this.headFlats = headFlats;
        this.bills = bills;
        this.facts = facts;
    }

    /** @throws HspException {@code BILLING_NOT_READY} with the property {@code missing} (FIRST_BILLING_MONTH, ACTIVE_HEAD) */
    @Transactional(readOnly = true)
    public Ready ready() {
        BillingSettings s = settings.findFirstBy().orElse(null);
        List<ChargeHead> active = heads.findByActiveTrueOrderByDisplayOrderAscNameAsc().stream()
                .sorted(Comparator.comparingInt((ChargeHead h) -> h.getDisplayOrder()).thenComparing(h -> h.getName().toLowerCase(Locale.ROOT)).thenComparing(ChargeHead::getId))
                .toList();
        List<String> missing = new ArrayList<>();
        if (s == null || s.getFirstBillingMonth() == null) {
            missing.add("FIRST_BILLING_MONTH");
        }
        if (active.isEmpty()) {
            missing.add("ACTIVE_HEAD");
        }
        if (!missing.isEmpty()) {
            throw new HspException(ErrorCode.BILLING_NOT_READY, "Billing is not ready").with("missing", missing);
        }
        return new Ready(s, active);
    }

    /** The plan for {@code month} (day 1) with the given bill date. Joins the caller's transaction. */
    @Transactional(readOnly = true)
    public Plan plan(LocalDate month, LocalDate billDate) {
        Ready ready = ready();
        List<ChargeHead> active = ready.heads();
        List<UUID> headIds = active.stream().map(ChargeHead::getId).toList();
        Map<UUID, ChargeRate> rateOf = new HashMap<>();
        for (ChargeRate r : rates.findByChargeHeadIdIn(headIds)) {
            if (!r.getEffectiveFrom().isAfter(month)) {
                rateOf.merge(r.getChargeHeadId(), r, (a, b) -> a.getEffectiveFrom().isAfter(b.getEffectiveFrom()) ? a : b);
            }
        }
        Map<UUID, Map<UUID, Short>> selected = new HashMap<>();
        for (ChargeHeadFlat f : headFlats.findByChargeHeadIdIn(headIds)) {
            selected.computeIfAbsent(f.getChargeHeadId(), k -> new HashMap<>()).put(f.getFlatId(), f.getUnits());
        }
        Set<UUID> already = new HashSet<>(bills.liveFlatIds(month, BillKind.MONTHLY, BillStatus.ISSUED));
        // The late fee of earlier bills is always worked out, also while the setting is Off: each bill keeps the rule it was made with (Q8, AC-10.5, BR-12).
        // Three queries for the whole society.
        Map<UUID, BillDraft.LateFeeDraft> lateFeeOf = lateFees.forRun(billDate);
        int lateFeeFlats = 0;
        BigDecimal lateFeeTotal = BigDecimal.ZERO;
        List<BillDraft> drafts = new ArrayList<>();
        List<Skipped> skipped = new ArrayList<>();
        List<Problem> problems = new ArrayList<>();
        Map<UUID, int[]> headLines = new LinkedHashMap<>();
        Map<UUID, BigDecimal> headTotals = new LinkedHashMap<>();
        BigDecimal grand = BigDecimal.ZERO;
        int alreadyBilled = 0;
        for (BillableFlat flat : facts.billableFlats()) {
            if (already.contains(flat.flatId())) {
                alreadyBilled++;
                continue;
            }
            List<LineDraft> lines = new ArrayList<>();
            for (ChargeHead head : active) {
                ChargeRate rate = rateOf.get(head.getId());
                if (rate == null || !applies(head, flat, selected.get(head.getId()))) {
                    continue;
                }
                LineDraft line = line(head, rate, flat, selected.get(head.getId()));
                if (line != null) {
                    lines.add(line);
                }
            }
            BillDraft.LateFeeDraft lateFee = lateFeeOf.get(flat.flatId());
            if (lines.isEmpty() && lateFee == null) {
                skipped.add(new Skipped(flat.flatId(), flat.label()));
                continue;
            }
            if (lateFee != null) {
                lateFeeFlats++;
                lateFeeTotal = lateFeeTotal.add(lateFee.amount());
            }
            BillDraft draft = new BillDraft(flat.flatId(), flat.wingId(), flat.label(), flat.use(), flat.area(), flat.ownerNames(), lines, lateFee);
            BigDecimal total = draft.total();
            if (total.compareTo(MAX_TOTAL) > 0) {
                problems.add(new Problem(flat.flatId(), flat.label(), total));
            }
            drafts.add(draft);
            grand = grand.add(total);
            for (LineDraft l : lines) {
                headLines.computeIfAbsent(l.headId(), k -> new int[1])[0]++;
                headTotals.merge(l.headId(), l.amount(), BigDecimal::add);
            }
        }
        List<HeadTotal> perHead = new ArrayList<>();
        for (ChargeHead h : active) {
            if (headLines.containsKey(h.getId())) {
                perHead.add(new HeadTotal(h.getId(), h.getName(), headLines.get(h.getId())[0], headTotals.get(h.getId())));
            }
        }
        int dueDays = ready.settings().getDueDays();
        return new Plan(month, billDate, billDate.plusDays(dueDays), drafts, skipped, problems, alreadyBilled, perHead, grand, lateFeeFlats, lateFeeTotal);
    }

    /**
     * The rule a NEW bill copies, or null when late fee is Off (the new bill then carries no rule). It decides nothing about the late fee of
     * earlier bills: they are charged by their own rule in every run, also while the setting is Off (Q8, AC-10.5).
     */
    public static com.hsp.billing.dto.LateFeeSettings ruleOf(BillingSettings s) {
        if (s == null || s.getLateFeeMethod() == null || s.getLateFeeMethod() == com.hsp.billing.entity.LateFeeMethod.OFF) {
            return null;
        }
        return new com.hsp.billing.dto.LateFeeSettings(s.getLateFeeMethod(), s.getLateFeeRate(), s.getLateFeeAmount(), s.getLateFeeGraceDays() == null ? 0 : (int) s.getLateFeeGraceDays());
    }

    private static boolean applies(ChargeHead head, BillableFlat flat, Map<UUID, Short> selectedFlats) {
        return switch (head.getAppliesTo()) {
            case ALL_FLATS -> true;
            case RENTED_FLATS -> flat.occupancy() == Occupancy.RENTED;
            case SELECTED_FLATS -> selectedFlats != null && selectedFlats.containsKey(flat.flatId());
        };
    }

    /** The line of one head for one flat, or null when the rate for this use is empty or the amount rounds to 0.00 (D-11). */
    private static LineDraft line(ChargeHead head, ChargeRate rate, BillableFlat flat, Map<UUID, Short> selectedFlats) {
        BigDecimal unitRate;
        BigDecimal quantity;
        switch (head.getMethod()) {
            case FIXED_PER_FLAT -> {
                unitRate = flat.use() == FlatUse.RESIDENTIAL ? rate.getResidentialRate() : rate.getCommercialRate();
                quantity = new BigDecimal("1.00");
            }
            case PER_SQFT -> {
                unitRate = flat.use() == FlatUse.RESIDENTIAL ? rate.getResidentialRate() : rate.getCommercialRate();
                quantity = flat.area();
            }
            default -> {
                unitRate = rate.getUnitRate();
                Short units = selectedFlats == null ? null : selectedFlats.get(flat.flatId());
                quantity = units == null ? null : new BigDecimal(units.intValue()).setScale(2);
            }
        }
        if (unitRate == null || quantity == null) {
            return null;
        }
        BigDecimal amount = ChargeCalculator.amount(head.getMethod(), unitRate, quantity);
        if (amount.signum() <= 0) {
            return null;
        }
        return new LineDraft(head.getId(), head.getName(), head.getMethod(), unitRate, quantity, amount);
    }
}
