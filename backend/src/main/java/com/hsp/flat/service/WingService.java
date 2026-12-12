package com.hsp.flat.service;

import com.hsp.common.audit.AuditAction;
import com.hsp.common.audit.AuditLog;
import com.hsp.common.error.ErrorCode;
import com.hsp.common.error.HspException;
import com.hsp.common.error.NotFoundException;
import com.hsp.common.paging.PageQuery;
import com.hsp.common.paging.PageResponse;
import com.hsp.common.security.CurrentUser;
import com.hsp.common.security.Permission;
import com.hsp.flat.dto.WingCreate;
import com.hsp.flat.dto.WingItem;
import com.hsp.flat.dto.WingUpdate;
import com.hsp.flat.entity.Wing;
import com.hsp.flat.repository.FlatRepository;
import com.hsp.flat.repository.WingRepository;
import com.hsp.people.service.CallerCheck;
import com.hsp.society.service.SocietyService;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Wings of the society (F-003 US-3). Every write: society lock, caller checked again, version checked (BR-18), change, flush (so the
 * unique index of the code fires now and {@code ConstraintErrors} gives {@code DUPLICATE_VALUE}), audit. A wing of another society
 * does not exist for the caller (404). Flat labels are computed from the code when read, so a changed code changes nothing else.
 */
@Service
public class WingService {

    /** The API sort names and the entity paths behind them. */
    static final Map<String, String> SORT_PATHS = Map.of("code", "code", "name", "name");

    private final WingRepository wings;
    private final FlatRepository flats;
    private final SocietyService societies;
    private final CallerCheck callers;
    private final AuditLog audit;
    private final FlatUsage usage;

    public WingService(WingRepository wings, FlatRepository flats, SocietyService societies, CallerCheck callers, AuditLog audit,
            FlatUsage usage) {
        this.wings = wings;
        this.flats = flats;
        this.societies = societies;
        this.callers = callers;
        this.audit = audit;
        this.usage = usage;
    }

    @Transactional(readOnly = true)
    public PageResponse<WingItem> list(PageQuery page) {
        Page<Wing> found = wings.findAll(page.toPageable(SORT_PATHS, Sort.by(Sort.Order.asc("code").ignoreCase()), "id"));
        Map<UUID, Long> counts = flatCounts(found.getContent().stream().map(Wing::getId).toList());
        Map<UUID, Long> occupied = usage.occupiedPerWing(counts.keySet());
        return PageResponse.of(found, w -> item(w, counts, occupied));
    }

    @Transactional(readOnly = true)
    public WingItem get(UUID id) {
        Wing w = load(id);
        return item(w, flatCounts(List.of(id)), usage.occupiedPerWing(List.of(id)));
    }

    @Transactional
    public WingItem create(CurrentUser caller, WingCreate request) {
        lockAndCheck(caller);
        Wing wing = wings.saveAndFlush(new Wing(request.code().strip(), cleanName(request.name())));
        audit.record(AuditAction.WING_CREATED, wing.getSocietyId(), target(wing), Map.of("code", wing.getCode()));
        return item(wing, Map.of(), Map.of());
    }

    @Transactional
    public WingItem update(CurrentUser caller, UUID id, WingUpdate request) {
        lockAndCheck(caller);
        Wing wing = load(id);
        wing.requireVersion(request.version());
        String oldCode = wing.getCode();
        String oldName = wing.getName();
        String code = request.code().strip();
        String name = cleanName(request.name());
        wing.setCode(code);
        wing.setName(name);
        wings.saveAndFlush(wing);
        if (!Objects.equals(oldCode, code)) {
            audit.record(AuditAction.WING_CHANGED, wing.getSocietyId(), target(wing), change("code", oldCode, code));
        }
        if (!Objects.equals(oldName, name)) {
            audit.record(AuditAction.WING_CHANGED, wing.getSocietyId(), target(wing), change("name", oldName, name));
        }
        return item(wing, flatCounts(List.of(id)), usage.occupiedPerWing(List.of(id)));
    }

    @Transactional
    public void delete(CurrentUser caller, UUID id, Long version) {
        lockAndCheck(caller);
        Wing wing = load(id);
        wing.requireVersion(version);
        if (flats.countByWing_Id(id) > 0) {
            throw new HspException(ErrorCode.WING_HAS_FLATS, "The wing still has flats");
        }
        wings.delete(wing);
        audit.record(AuditAction.WING_DELETED, wing.getSocietyId(), target(wing), Map.of("code", wing.getCode()));
    }

    /** The wing for the flat code: same society, not deleted. Used by the flat service. */
    Wing requireWing(UUID id) {
        return load(id);
    }

    private void lockAndCheck(CurrentUser caller) {
        societies.lock(caller.societyId());
        callers.requireStillAllowed(caller, Permission.FLATS_EDIT);
    }

    private Wing load(UUID id) {
        return wings.findById(id).orElseThrow(() -> new NotFoundException("Wing not found"));
    }

    private Map<UUID, Long> flatCounts(Collection<UUID> wingIds) {
        Map<UUID, Long> counts = new HashMap<>();
        if (!wingIds.isEmpty()) {
            for (Object[] row : flats.countPerWing(wingIds)) {
                counts.put((UUID) row[0], (Long) row[1]);
            }
        }
        return counts;
    }

    private static WingItem item(Wing w, Map<UUID, Long> counts, Map<UUID, Long> occupied) {
        return new WingItem(w.getId(), w.getCode(), w.getName(), counts.getOrDefault(w.getId(), 0L), occupied.getOrDefault(w.getId(), 0L),
                w.getVersion());
    }

    private static AuditLog.Target target(Wing w) {
        return new AuditLog.Target("wing", w.getId());
    }

    private static Map<String, Object> change(String field, String from, String to) {
        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("field", field);
        detail.put("from", from);
        detail.put("to", to);
        return detail;
    }

    private static String cleanName(String name) {
        if (name == null || name.isBlank()) {
            return null;
        }
        return name.strip();
    }
}
