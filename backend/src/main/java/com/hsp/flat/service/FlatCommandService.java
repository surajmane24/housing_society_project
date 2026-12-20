package com.hsp.flat.service;

import com.hsp.common.audit.AuditAction;
import com.hsp.common.audit.AuditLog;
import com.hsp.common.error.ErrorCode;
import com.hsp.common.error.HspException;
import com.hsp.common.error.NotFoundException;
import com.hsp.common.security.CurrentUser;
import com.hsp.common.security.Permission;
import com.hsp.flat.dto.FlatDetails;
import com.hsp.flat.dto.FlatRequest;
import com.hsp.flat.entity.Flat;
import com.hsp.flat.entity.Wing;
import com.hsp.flat.repository.FlatRepository;
import com.hsp.people.service.CallerCheck;
import com.hsp.society.service.SocietyService;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Creates, changes and deletes flats (F-003 US-4). Order of every write (design 5.3): society lock, caller checked again, load,
 * version, rules, change, flush (the unique index of the number fires now: {@code DUPLICATE_VALUE}), audit. A flat that has or had
 * residents cannot be deleted ({@code FLAT_HAS_HISTORY}); the audit row of a delete keeps the label.
 */
@Service
public class FlatCommandService {

    private final FlatRepository flats;
    private final WingService wings;
    private final FlatQueryService query;
    private final FlatUsage usage;
    private final SocietyService societies;
    private final CallerCheck callers;
    private final AuditLog audit;
    private final java.util.List<FlatHistoryLookup> histories;

    public FlatCommandService(FlatRepository flats, WingService wings, FlatQueryService query, FlatUsage usage, SocietyService societies,
            CallerCheck callers, AuditLog audit, java.util.List<FlatHistoryLookup> histories) {
        this.flats = flats;
        this.wings = wings;
        this.query = query;
        this.usage = usage;
        this.societies = societies;
        this.callers = callers;
        this.audit = audit;
        this.histories = histories;
    }

    @Transactional
    public FlatDetails create(CurrentUser caller, FlatRequest request) {
        lockAndCheck(caller);
        Wing wing = wings.requireWing(request.wingId());
        Flat flat = flats.saveAndFlush(new Flat(wing, request.number().strip(), request.floor().shortValue(), request.type(), request.use(),
                request.area(), clean(request.shareCertificateNo()), request.ownerLivesHere()));
        audit.record(AuditAction.FLAT_CREATED, flat.getSocietyId(), target(flat), Map.of("label", flat.getLabel()));
        return query.details(caller, flat);
    }

    @Transactional
    public FlatDetails update(CurrentUser caller, UUID id, FlatRequest request) {
        lockAndCheck(caller);
        Flat flat = load(id);
        flat.requireVersion(request.version());
        Wing wing = wings.requireWing(request.wingId());
        String oldLabel = flat.getLabel();
        BigDecimal oldArea = flat.getArea();
        List<String> changed = changedFields(flat, wing, request);
        flat.change(wing, request.number().strip(), request.floor().shortValue(), request.type(), request.use(), request.area(),
                clean(request.shareCertificateNo()), request.ownerLivesHere());
        flats.saveAndFlush(flat);
        if (!changed.isEmpty()) {
            Map<String, Object> detail = new LinkedHashMap<>();
            detail.put("label", flat.getLabel());
            detail.put("fields", changed);
            if (changed.contains("area")) {
                detail.put("from", oldArea.toPlainString());
                detail.put("to", flat.getArea().toPlainString());
            }
            if (!Objects.equals(oldLabel, flat.getLabel())) {
                detail.put("oldLabel", oldLabel);
            }
            audit.record(AuditAction.FLAT_CHANGED, flat.getSocietyId(), target(flat), detail);
        }
        return query.details(caller, flat);
    }

    @Transactional
    public void delete(CurrentUser caller, UUID id, Long version) {
        lockAndCheck(caller);
        Flat flat = load(id);
        flat.requireVersion(version);
        if (usage.hasHistory(id)) {
            throw new HspException(ErrorCode.FLAT_HAS_HISTORY, "The flat has or had residents");
        }
        for (FlatHistoryLookup other : histories) {
            if (other.hasHistory(id)) {
                throw new HspException(ErrorCode.FLAT_HAS_BILLING_HISTORY, "The flat has bills, payments or an opening balance", java.util.List.of(), flat.getLabel()).with("flatLabel", flat.getLabel());
            }
        }
        String label = flat.getLabel();
        flats.delete(flat);
        audit.record(AuditAction.FLAT_DELETED, flat.getSocietyId(), target(flat), Map.of("label", label));
    }

    private void lockAndCheck(CurrentUser caller) {
        societies.lock(caller.societyId());
        callers.requireStillAllowed(caller, Permission.FLATS_EDIT);
    }

    private Flat load(UUID id) {
        return flats.findById(id).orElseThrow(() -> new NotFoundException("Flat not found"));
    }

    private static List<String> changedFields(Flat f, Wing wing, FlatRequest r) {
        List<String> changed = new ArrayList<>();
        if (!f.getWing().getId().equals(wing.getId())) {
            changed.add("wing");
        }
        if (!f.getNumber().equals(r.number().strip())) {
            changed.add("number");
        }
        if (f.getFloor() != r.floor()) {
            changed.add("floor");
        }
        if (f.getType() != r.type()) {
            changed.add("type");
        }
        if (f.getUse() != r.use()) {
            changed.add("use");
        }
        if (f.getArea().compareTo(r.area()) != 0) {
            changed.add("area");
        }
        if (!Objects.equals(f.getShareCertificateNo(), clean(r.shareCertificateNo()))) {
            changed.add("shareCertificateNo");
        }
        if (f.isOwnerLivesHere() != r.ownerLivesHere()) {
            changed.add("ownerLivesHere");
        }
        return changed;
    }

    private static AuditLog.Target target(Flat f) {
        return new AuditLog.Target("flat", f.getId());
    }

    private static String clean(String text) {
        return text == null || text.isBlank() ? null : text.strip();
    }
}
