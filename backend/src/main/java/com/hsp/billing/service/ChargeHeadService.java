package com.hsp.billing.service;

import com.hsp.billing.dto.ChargeHeadCreate;
import com.hsp.billing.dto.ChargeHeadDetails;
import com.hsp.billing.dto.ChargeHeadListItem;
import com.hsp.billing.dto.ChargeHeadUpdate;
import com.hsp.billing.dto.HeadFlatInput;
import com.hsp.billing.dto.HeadFlatItem;
import com.hsp.billing.dto.HeadFlatsUpdate;
import com.hsp.billing.dto.HeadFlatsView;
import com.hsp.billing.dto.NewRateRequest;
import com.hsp.billing.dto.RateInput;
import com.hsp.billing.dto.RateView;
import com.hsp.billing.entity.AppliesTo;
import com.hsp.billing.entity.ChargeHead;
import com.hsp.billing.entity.ChargeHeadFlat;
import com.hsp.billing.entity.ChargeMethod;
import com.hsp.billing.entity.ChargeRate;
import com.hsp.billing.repository.BillLineRepository;
import com.hsp.billing.repository.ChargeHeadFlatRepository;
import com.hsp.billing.repository.ChargeHeadRepository;
import com.hsp.billing.repository.ChargeRateRepository;
import com.hsp.common.audit.AuditAction;
import com.hsp.common.audit.AuditLog;
import com.hsp.common.error.ErrorCode;
import com.hsp.common.error.FieldViolation;
import com.hsp.common.error.HspException;
import com.hsp.common.error.NotFoundException;
import com.hsp.common.paging.FlatLabelOrder;
import com.hsp.common.paging.PageQuery;
import com.hsp.common.paging.PageResponse;
import com.hsp.common.security.CurrentUser;
import com.hsp.common.security.Permission;
import com.hsp.flat.service.FlatBillingFacts;
import com.hsp.flat.service.FlatBillingFacts.FlatRef;
import com.hsp.people.service.CallerCheck;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Charge heads, their rates and selected flats (F-004 US-5 to US-7, design 3.3). Every write takes the billing lock first, checks the
 * caller again, checks the version, flushes (so a unique index answers now) and audits. A head of another society is 404.
 */
@Service
public class ChargeHeadService {

    static final Map<String, String> SORT_PATHS = Map.of("displayOrder", "displayOrder", "name", "name");

    private final ChargeHeadRepository heads;
    private final ChargeRateRepository rates;
    private final ChargeHeadFlatRepository headFlats;
    private final BillLineRepository lines;
    private final BillingLock lock;
    private final BillingCalendar calendar;
    private final CallerCheck callers;
    private final AuditLog audit;
    private final FlatBillingFacts flatFacts;

    public ChargeHeadService(ChargeHeadRepository heads, ChargeRateRepository rates, ChargeHeadFlatRepository headFlats, BillLineRepository lines,
            BillingLock lock, BillingCalendar calendar, CallerCheck callers, AuditLog audit, FlatBillingFacts flatFacts) {
        this.heads = heads;
        this.rates = rates;
        this.headFlats = headFlats;
        this.lines = lines;
        this.lock = lock;
        this.calendar = calendar;
        this.callers = callers;
        this.audit = audit;
        this.flatFacts = flatFacts;
    }

    // ------------------------------------------------------------------------------------------------------ reads

    @Transactional(readOnly = true)
    public PageResponse<ChargeHeadListItem> list(Boolean active, PageQuery page) {
        Page<ChargeHead> found = heads.findByActive(active, page.toPageable(SORT_PATHS,
                Sort.by(Sort.Order.asc("displayOrder"), Sort.Order.asc("name").ignoreCase()), "id"));
        List<UUID> ids = found.getContent().stream().map(ChargeHead::getId).toList();
        Map<UUID, List<ChargeRate>> ratesOf = ratesOf(ids);
        Map<UUID, Integer> counts = selectedCounts(found.getContent());
        LocalDate current = calendar.currentMonth();
        return PageResponse.of(found, h -> {
            List<ChargeRate> r = ratesOf.getOrDefault(h.getId(), List.of());
            return new ChargeHeadListItem(h.getId(), h.getName(), h.getMethod(), h.getAppliesTo(), h.getDisplayOrder(), h.isActive(),
                    view(currentOf(r, current), false), view(nextOf(r, current), false), counts.getOrDefault(h.getId(), 0), h.getVersion());
        });
    }

    @Transactional(readOnly = true)
    public ChargeHeadDetails get(UUID id) {
        return details(load(id));
    }

    @Transactional(readOnly = true)
    public HeadFlatsView flats(UUID id) {
        return flatsView(load(id));
    }

    // ------------------------------------------------------------------------------------------------------ head

    @Transactional
    public ChargeHeadDetails create(CurrentUser caller, ChargeHeadCreate request) {
        enter(caller);
        List<FieldViolation> problems = new ArrayList<>(ChargeRules.checkAppliesTo(request.method(), request.appliesTo()));
        problems.addAll(ChargeRules.checkRate(request.method(), request.rate(), "rate."));
        fail(problems);
        if (heads.countByActiveTrue() >= ChargeRules.MAX_ACTIVE_HEADS) {
            throw activeLimit();
        }
        ChargeHead h = new ChargeHead();
        h.setName(request.name().strip());
        h.setDescription(blankToNull(request.description()));
        h.setMethod(request.method());
        h.setAppliesTo(request.appliesTo());
        h.setDisplayOrder(request.displayOrder().shortValue());
        h.setActive(true);
        h = heads.saveAndFlush(h);
        addRateRow(h, calendar.firstOpenMonth(), request.rate());
        audit.record(AuditAction.CHARGE_HEAD_CREATED, h.getSocietyId(), target(h),
                Map.of("name", h.getName(), "method", h.getMethod().name(), "appliesTo", h.getAppliesTo().name()));
        return details(h);
    }

    @Transactional
    public ChargeHeadDetails update(CurrentUser caller, UUID id, ChargeHeadUpdate request) {
        enter(caller);
        ChargeHead h = load(id);
        h.requireVersion(request.version());
        List<FieldViolation> problems = new ArrayList<>(ChargeRules.checkAppliesTo(request.method(), request.appliesTo()));
        boolean methodChanges = request.method() != h.getMethod();
        if (methodChanges) {
            if (onBills(h)) {
                throw new HspException(ErrorCode.CHARGE_METHOD_LOCKED, "Head is on bills");
            }
            problems.addAll(ChargeRules.checkRate(request.method(), request.rate(), "rate."));
        }
        fail(problems);
        Map<String, Object> from = new LinkedHashMap<>();
        Map<String, Object> to = new LinkedHashMap<>();
        diff(from, to, "name", h.getName(), request.name().strip());
        diff(from, to, "description", h.getDescription(), blankToNull(request.description()));
        diff(from, to, "method", h.getMethod().name(), request.method().name());
        diff(from, to, "appliesTo", h.getAppliesTo().name(), request.appliesTo().name());
        diff(from, to, "displayOrder", (int) h.getDisplayOrder(), request.displayOrder());
        AppliesTo oldApplies = h.getAppliesTo();
        h.setName(request.name().strip());
        h.setDescription(blankToNull(request.description()));
        h.setMethod(request.method());
        h.setAppliesTo(request.appliesTo());
        h.setDisplayOrder(request.displayOrder().shortValue());
        if (methodChanges) {
            replaceRates(h, request.rate());
            adjustUnits(h);
        }
        if (oldApplies == AppliesTo.SELECTED_FLATS && request.appliesTo() != AppliesTo.SELECTED_FLATS) {
            removeAllFlats(h);
        }
        heads.saveAndFlush(h);
        if (!to.isEmpty()) {
            audit.record(AuditAction.CHARGE_HEAD_CHANGED, h.getSocietyId(), target(h), Map.of("fields", List.copyOf(to.keySet()), "from", from, "to", to));
        }
        return details(h);
    }

    @Transactional
    public ChargeHeadDetails setActive(CurrentUser caller, UUID id, Long version, boolean active) {
        enter(caller);
        ChargeHead h = load(id);
        h.requireVersion(version);
        if (h.isActive() != active) {
            if (active && heads.countByActiveTrue() >= ChargeRules.MAX_ACTIVE_HEADS) {
                throw activeLimit();
            }
            h.setActive(active);
            heads.saveAndFlush(h);
            audit.record(active ? AuditAction.CHARGE_HEAD_ACTIVATED : AuditAction.CHARGE_HEAD_DEACTIVATED, h.getSocietyId(), target(h), Map.of("name", h.getName()));
        }
        return details(h);
    }

    @Transactional
    public void delete(CurrentUser caller, UUID id, Long version) {
        enter(caller);
        ChargeHead h = load(id);
        h.requireVersion(version);
        if (onBills(h)) {
            throw new HspException(ErrorCode.CHARGE_HEAD_IN_USE, "Head is on bills");
        }
        rates.findByChargeHeadIdOrderByEffectiveFromDesc(id).forEach(rates::delete);
        headFlats.findByChargeHeadId(id).forEach(headFlats::delete);
        heads.delete(h);
        heads.flush();
        audit.record(AuditAction.CHARGE_HEAD_DELETED, h.getSocietyId(), target(h), Map.of("name", h.getName()));
    }

    // ------------------------------------------------------------------------------------------------------ rates

    @Transactional
    public ChargeHeadDetails addRate(CurrentUser caller, UUID id, NewRateRequest request) {
        enter(caller);
        ChargeHead h = load(id);
        h.requireVersion(request.version());
        fail(ChargeRules.checkRate(h.getMethod(), request.rate(), ""));
        LocalDate month = BillingCalendar.toDate(request.effectiveFrom());
        LocalDate current = calendar.currentMonth();
        if (month.isBefore(current.minusMonths(24)) || month.isAfter(current.plusMonths(24))) {
            fail(List.of(new FieldViolation("effectiveFrom", "validation.monthRange", Map.of("min", BillingCalendar.toMonth(current.minusMonths(24)).toString(),
                    "max", BillingCalendar.toMonth(current.plusMonths(24)).toString()))));
        }
        LocalDate billedUpTo = calendar.billedUpTo();
        if (billedUpTo != null && !month.isAfter(billedUpTo)) {
            throw billed(billedUpTo);
        }
        ChargeRate r = addRateRow(h, month, request.rate());
        heads.forceIncrementVersion(h);
        audit.record(AuditAction.CHARGE_RATE_ADDED, h.getSocietyId(), target(h), rateDetail(h, r));
        return details(h);
    }

    @Transactional
    public ChargeHeadDetails removeRate(CurrentUser caller, UUID id, UUID rateId, Long version) {
        enter(caller);
        ChargeHead h = load(id);
        h.requireVersion(version);
        List<ChargeRate> all = rates.findByChargeHeadIdOrderByEffectiveFromDesc(id);
        ChargeRate r = all.stream().filter(x -> x.getId().equals(rateId)).findFirst().orElseThrow(() -> new NotFoundException("Rate not found"));
        LocalDate billedUpTo = calendar.billedUpTo();
        if (billedUpTo != null && !r.getEffectiveFrom().isAfter(billedUpTo)) {
            throw billed(billedUpTo);
        }
        if (all.size() <= 1) {
            throw new HspException(ErrorCode.LAST_RATE, "A head needs one rate");
        }
        rates.delete(r);
        heads.forceIncrementVersion(h);
        audit.record(AuditAction.CHARGE_RATE_REMOVED, h.getSocietyId(), target(h), rateDetail(h, r));
        return details(h);
    }

    // ------------------------------------------------------------------------------------------------------ selected flats

    @Transactional
    public HeadFlatsView saveFlats(CurrentUser caller, UUID id, HeadFlatsUpdate request) {
        enter(caller);
        ChargeHead h = load(id);
        h.requireVersion(request.version());
        if (h.getAppliesTo() != AppliesTo.SELECTED_FLATS) {
            throw new HspException(ErrorCode.INVALID_STATE, "Head does not apply to selected flats").with("reason", "NOT_SELECTED_FLATS");
        }
        List<HeadFlatInput> input = request.flats();
        Map<UUID, FlatRef> refs = flatFacts.refs(input.stream().map(HeadFlatInput::flatId).toList());
        List<FieldViolation> problems = new ArrayList<>();
        Set<UUID> seen = new HashSet<>();
        for (int i = 0; i < input.size(); i++) {
            HeadFlatInput f = input.get(i);
            String field = "flats[" + i + "]";
            if (!seen.add(f.flatId())) {
                problems.add(new FieldViolation(field + ".flatId", "validation.duplicate"));
            } else if (!refs.containsKey(f.flatId())) {
                problems.add(new FieldViolation(field + ".flatId", "validation.flatNotFound"));
            }
            if (h.getMethod() == ChargeMethod.PER_UNIT && f.units() == null) {
                problems.add(new FieldViolation(field + ".units", "validation.unitsRequired"));
            } else if (h.getMethod() != ChargeMethod.PER_UNIT && f.units() != null) {
                problems.add(new FieldViolation(field + ".units", "validation.unitsNotAllowed"));
            }
        }
        fail(problems);
        List<ChargeHeadFlat> stored = headFlats.findByChargeHeadId(id);
        Map<UUID, FlatRef> storedRefs = flatFacts.refs(stored.stream().map(ChargeHeadFlat::getFlatId).toList());
        Map<UUID, ChargeHeadFlat> storedLive = new LinkedHashMap<>();
        stored.stream().filter(s -> storedRefs.containsKey(s.getFlatId())).forEach(s -> storedLive.put(s.getFlatId(), s));
        Set<UUID> wanted = new HashSet<>();
        input.forEach(f -> wanted.add(f.flatId()));
        for (HeadFlatInput f : input) {
            ChargeHeadFlat row = storedLive.get(f.flatId());
            Short units = f.units() == null ? null : f.units().shortValue();
            if (row == null) {
                ChargeHeadFlat n = new ChargeHeadFlat();
                n.setChargeHeadId(id);
                n.setFlatId(f.flatId());
                n.setUnits(units);
                headFlats.save(n);
                audit.record(AuditAction.CHARGE_HEAD_FLAT_ADDED, h.getSocietyId(), target(h), flatDetail(h, refs.get(f.flatId()).label(), f.units()));
            } else if (!Objects.equals(row.getUnits(), units)) {
                Short old = row.getUnits();
                row.setUnits(units);
                headFlats.save(row);
                Map<String, Object> d = new LinkedHashMap<>();
                d.put("head", h.getName());
                d.put("flatLabel", refs.get(f.flatId()).label());
                d.put("from", old == null ? "" : old.intValue());
                d.put("to", units == null ? "" : units.intValue());
                audit.record(AuditAction.CHARGE_HEAD_FLAT_UNITS_CHANGED, h.getSocietyId(), target(h), d);
            }
        }
        for (ChargeHeadFlat row : storedLive.values()) {
            if (!wanted.contains(row.getFlatId())) {
                headFlats.delete(row);
                audit.record(AuditAction.CHARGE_HEAD_FLAT_REMOVED, h.getSocietyId(), target(h),
                        flatDetail(h, storedRefs.get(row.getFlatId()).label(), row.getUnits() == null ? null : row.getUnits().intValue()));
            }
        }
        headFlats.flush();
        heads.forceIncrementVersion(h);
        return flatsView(h);
    }

    // ------------------------------------------------------------------------------------------------------ helpers

    private void enter(CurrentUser caller) {
        lock.acquireWaiting();
        callers.requireStillAllowed(caller, Permission.BILLING_MANAGE);
    }

    private ChargeHead load(UUID id) {
        return heads.findById(id).orElseThrow(() -> new NotFoundException("Charge head not found"));
    }

    private boolean onBills(ChargeHead h) {
        return lines.existsByChargeHeadId(h.getId());
    }

    private static void fail(List<FieldViolation> problems) {
        if (!problems.isEmpty()) {
            throw new HspException(ErrorCode.VALIDATION_FAILED, problems.size() + " field(s) are invalid", problems, problems.size());
        }
    }

    private static HspException activeLimit() {
        return new HspException(ErrorCode.ACTIVE_HEAD_LIMIT, "Too many active heads", List.of(), ChargeRules.MAX_ACTIVE_HEADS)
                .with("limit", ChargeRules.MAX_ACTIVE_HEADS);
    }

    private HspException billed(LocalDate billedUpTo) {
        String up = BillingCalendar.toMonth(billedUpTo).toString();
        String open = BillingCalendar.toMonth(calendar.firstOpenMonth()).toString();
        return new HspException(ErrorCode.RATE_MONTH_HAS_BILLS, "Bills exist for the month", List.of(), up, open)
                .with("billedUpTo", up).with("firstOpenMonth", open);
    }

    private static AuditLog.Target target(ChargeHead h) {
        return new AuditLog.Target("charge_head", h.getId());
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.strip();
    }

    private static void diff(Map<String, Object> from, Map<String, Object> to, String field, Object oldValue, Object newValue) {
        if (!Objects.equals(oldValue, newValue)) {
            from.put(field, oldValue == null ? "" : oldValue);
            to.put(field, newValue == null ? "" : newValue);
        }
    }

    private ChargeRate addRateRow(ChargeHead h, LocalDate month, RateInput in) {
        ChargeRate r = new ChargeRate();
        r.setChargeHeadId(h.getId());
        r.setEffectiveFrom(month);
        r.setResidentialRate(in.residentialRate());
        r.setCommercialRate(in.commercialRate());
        r.setUnitRate(in.unitRate());
        return rates.saveAndFlush(r);
    }

    /** D-15: the method changed, so every rate is replaced by one rate from the first month without bills. */
    private void replaceRates(ChargeHead h, RateInput in) {
        rates.findByChargeHeadIdOrderByEffectiveFromDesc(h.getId()).forEach(rates::delete);
        rates.flush();
        addRateRow(h, calendar.firstOpenMonth(), in);
    }

    /** D-15: to Per unit the selected flats get 1 unit; from Per unit the units are cleared. */
    private void adjustUnits(ChargeHead h) {
        for (ChargeHeadFlat f : headFlats.findByChargeHeadId(h.getId())) {
            Short wanted = h.getMethod() == ChargeMethod.PER_UNIT ? (f.getUnits() == null ? Short.valueOf((short) 1) : f.getUnits()) : null;
            if (!Objects.equals(wanted, f.getUnits())) {
                f.setUnits(wanted);
                headFlats.save(f);
            }
        }
    }

    private void removeAllFlats(ChargeHead h) {
        List<ChargeHeadFlat> rows = headFlats.findByChargeHeadId(h.getId());
        Map<UUID, FlatRef> refs = flatFacts.refs(rows.stream().map(ChargeHeadFlat::getFlatId).toList());
        for (ChargeHeadFlat row : rows) {
            headFlats.delete(row);
            if (refs.containsKey(row.getFlatId())) {
                audit.record(AuditAction.CHARGE_HEAD_FLAT_REMOVED, h.getSocietyId(), target(h),
                        flatDetail(h, refs.get(row.getFlatId()).label(), row.getUnits() == null ? null : row.getUnits().intValue()));
            }
        }
    }

    private static Map<String, Object> flatDetail(ChargeHead h, String label, Integer units) {
        Map<String, Object> d = new LinkedHashMap<>();
        d.put("head", h.getName());
        d.put("flatLabel", label);
        if (units != null) {
            d.put("units", units);
        }
        return d;
    }

    private static Map<String, Object> rateDetail(ChargeHead h, ChargeRate r) {
        Map<String, Object> d = new LinkedHashMap<>();
        d.put("head", h.getName());
        d.put("effectiveFrom", BillingCalendar.toMonth(r.getEffectiveFrom()).toString());
        if (r.getResidentialRate() != null) {
            d.put("residentialRate", r.getResidentialRate().toPlainString());
        }
        if (r.getCommercialRate() != null) {
            d.put("commercialRate", r.getCommercialRate().toPlainString());
        }
        if (r.getUnitRate() != null) {
            d.put("unitRate", r.getUnitRate().toPlainString());
        }
        return d;
    }

    private Map<UUID, List<ChargeRate>> ratesOf(List<UUID> headIds) {
        Map<UUID, List<ChargeRate>> out = new LinkedHashMap<>();
        if (!headIds.isEmpty()) {
            rates.findByChargeHeadIdIn(headIds).forEach(r -> out.computeIfAbsent(r.getChargeHeadId(), k -> new ArrayList<>()).add(r));
        }
        return out;
    }

    /** Live selected flats per head (a deleted flat is not counted, AC-7.4). */
    private Map<UUID, Integer> selectedCounts(List<ChargeHead> page) {
        List<UUID> ids = page.stream().filter(h -> h.getAppliesTo() == AppliesTo.SELECTED_FLATS).map(ChargeHead::getId).toList();
        Map<UUID, Integer> out = new LinkedHashMap<>();
        if (ids.isEmpty()) {
            return out;
        }
        List<ChargeHeadFlat> rows = headFlats.findByChargeHeadIdIn(ids);
        Map<UUID, FlatRef> refs = flatFacts.refs(rows.stream().map(ChargeHeadFlat::getFlatId).distinct().toList());
        rows.stream().filter(r -> refs.containsKey(r.getFlatId())).forEach(r -> out.merge(r.getChargeHeadId(), 1, Integer::sum));
        return out;
    }

    /** The rate valid in the current month: the greatest start not after it. */
    static ChargeRate currentOf(List<ChargeRate> all, LocalDate currentMonth) {
        return all.stream().filter(r -> !r.getEffectiveFrom().isAfter(currentMonth)).max(Comparator.comparing(ChargeRate::getEffectiveFrom)).orElse(null);
    }

    static ChargeRate nextOf(List<ChargeRate> all, LocalDate currentMonth) {
        return all.stream().filter(r -> r.getEffectiveFrom().isAfter(currentMonth)).min(Comparator.comparing(ChargeRate::getEffectiveFrom)).orElse(null);
    }

    private static RateView view(ChargeRate r, boolean removable) {
        return r == null ? null : new RateView(r.getId(), BillingCalendar.toMonth(r.getEffectiveFrom()), r.getResidentialRate(), r.getCommercialRate(),
                r.getUnitRate(), removable);
    }

    private ChargeHeadDetails details(ChargeHead h) {
        List<ChargeRate> all = rates.findByChargeHeadIdOrderByEffectiveFromDesc(h.getId());
        LocalDate current = calendar.currentMonth();
        LocalDate billedUpTo = calendar.billedUpTo();
        List<RateView> views = all.stream().map(r -> view(r, all.size() >= 2 && (billedUpTo == null || r.getEffectiveFrom().isAfter(billedUpTo)))).toList();
        int selected = h.getAppliesTo() == AppliesTo.SELECTED_FLATS ? selectedCounts(List.of(h)).getOrDefault(h.getId(), 0) : 0;
        return new ChargeHeadDetails(h.getId(), h.getName(), h.getDescription(), h.getMethod(), h.getAppliesTo(), h.getDisplayOrder(), h.isActive(),
                onBills(h), views, view(currentOf(all, current), false), view(nextOf(all, current), false), selected,
                BillingCalendar.toMonth(calendar.firstOpenMonth()), (int) heads.countByActiveTrue(), h.getVersion());
    }

    private HeadFlatsView flatsView(ChargeHead h) {
        List<ChargeHeadFlat> rows = headFlats.findByChargeHeadId(h.getId());
        Map<UUID, FlatRef> refs = flatFacts.refs(rows.stream().map(ChargeHeadFlat::getFlatId).toList());
        List<HeadFlatItem> items = rows.stream().filter(r -> refs.containsKey(r.getFlatId()))
                .map(r -> new HeadFlatItem(r.getFlatId(), refs.get(r.getFlatId()).label(), refs.get(r.getFlatId()).wingId(),
                        r.getUnits() == null ? null : r.getUnits().intValue()))
                .sorted(Comparator.comparing(HeadFlatItem::label, FlatLabelOrder.NATURAL)).toList();
        return new HeadFlatsView(h.getVersion(), h.getMethod(), items);
    }
}
