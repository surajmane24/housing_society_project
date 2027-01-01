package com.hsp.statement.service;

import com.hsp.common.audit.AuditAction;
import com.hsp.common.audit.AuditLog;
import com.hsp.common.error.NotFoundException;
import com.hsp.common.paging.PageQuery;
import com.hsp.common.paging.PageResponse;
import com.hsp.common.security.CurrentUser;
import com.hsp.common.security.Permission;
import com.hsp.common.tenancy.SocietyContext;
import com.hsp.common.text.SearchText;
import com.hsp.flat.service.FlatBillingFacts;
import com.hsp.flat.service.FlatBillingFacts.FlatRef;
import com.hsp.people.service.CallerCheck;
import com.hsp.statement.dto.RememberedPayerItem;
import com.hsp.statement.dto.StatementFlat;
import com.hsp.statement.entity.PayerKind;
import com.hsp.statement.entity.RememberedPayer;
import com.hsp.statement.entity.StatementLine;
import com.hsp.statement.matching.LineMatcher;
import com.hsp.statement.matching.MatchFacts.Remembered;
import com.hsp.statement.repository.RememberedPayerRepository;
import jakarta.persistence.criteria.Predicate;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Who paid for which flat before (US-8). What is a sure sign and what a hint is decided by {@link LineMatcher}, here and in the matching. */
@Service
public class RememberedPayers {

    private final RememberedPayerRepository payers;
    private final PayerKeys keys;
    private final FlatBillingFacts flats;
    private final LineChanges changes;
    private final CallerCheck callers;
    private final AuditLog audit;

    public RememberedPayers(RememberedPayerRepository payers, PayerKeys keys, FlatBillingFacts flats, LineChanges changes, CallerCheck callers, AuditLog audit) {
        this.payers = payers;
        this.keys = keys;
        this.flats = flats;
        this.changes = changes;
        this.callers = callers;
        this.audit = audit;
    }

    private record Payer(PayerKind kind, String text) {}

    /** A UPI ID, or else a name (AC-8.1). */
    private static Payer payerOf(StatementLine line) {
        return line.getUpiId() != null ? new Payer(PayerKind.UPI_ID, line.getUpiId()) : line.getPayerName() != null ? new Payer(PayerKind.NAME, line.getPayerName()) : null;
    }

    /** After a line was recorded, in its transaction and under the billing lock. "Last used" is the day of the bank, never the day of recording (13.6 no. 12). */
    @Transactional(propagation = Propagation.MANDATORY)
    public void learn(StatementLine line, Collection<UUID> paidFlats) {
        Payer payer = payerOf(line);
        if (payer == null) {
            return;
        }
        String key = keys.of(payer.kind(), payer.text());
        Map<UUID, RememberedPayer> known = payers.findByPayerKeyIn(List.of(key)).stream().collect(Collectors.toMap(RememberedPayer::getFlatId, p -> p));
        for (UUID flat : new java.util.LinkedHashSet<>(paidFlats)) {
            RememberedPayer p = known.get(flat);
            if (p == null) {
                payers.save(new RememberedPayer(payer.kind(), key, payer.text(), flat, line.getTxnDate()));
            } else {
                p.usedAgain(line.getTxnDate());
            }
        }
    }

    /**
     * AC-8.6: the payment was a mistake. A line whose texts were removed after 12 months names no payer any more; then every payer of the flat is forgotten, because the wrong one
     * would stay a sure sign (design 14.6, A-9). The others are learnt again with their next recorded line.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void forget(StatementLine line, UUID flatId) {
        if (line.getTextsRemovedAt() != null) {
            List<RememberedPayer> all = payers.findByFlatId(flatId);
            all.forEach(this::forget);
            if (!all.isEmpty()) {
                audit.record(AuditAction.REMEMBERED_PAYER_DELETED, SocietyContext.require(), new AuditLog.Target("flat", flatId), Map.of("flatId", flatId.toString(), "count", all.size()));
            }
            return;
        }
        Payer payer = payerOf(line);
        if (payer != null) {
            payers.findByPayerKeyIn(List.of(keys.of(payer.kind(), payer.text()))).stream().filter(p -> p.getFlatId().equals(flatId)).forEach(this::forget);
        }
    }

    private void forget(RememberedPayer p) {
        p.forget();
        payers.delete(p);
    }

    /** E24. */
    @Transactional(readOnly = true)
    public PageResponse<RememberedPayerItem> list(String search, UUID flatId, PageQuery page) {
        Specification<RememberedPayer> spec = (root, query, cb) -> flatId == null ? cb.conjunction() : cb.equal(root.get("flatId"), flatId);
        if (search != null && !search.isBlank()) {
            String pattern = SearchText.contains(search);
            String label = search.strip().toLowerCase(Locale.ROOT);
            List<UUID> named = flats.allRefs().stream().filter(f -> f.label().toLowerCase(Locale.ROOT).contains(label)).map(FlatRef::flatId).toList();
            spec = spec.and((root, query, cb) -> {
                List<Predicate> any = new ArrayList<>(List.of(cb.like(cb.lower(root.get("payerText")), pattern, SearchText.ESCAPE)));
                if (!named.isEmpty()) {
                    any.add(root.get("flatId").in(named));
                }
                return cb.or(any.toArray(Predicate[]::new));
            });
        }
        Map<String, List<String>> paths = new TreeMap<>(Map.of("payer", List.of("payerText"), "lastUsedOn", List.of("lastUsedOn")));
        Page<RememberedPayer> found = payers.findAll(spec, page.toPageableByPaths(paths, Sort.by(Sort.Direction.DESC, "lastUsedOn"), "id"));
        return new PageResponse<>(items(found.getContent()), page.page(), page.size(), found.getTotalElements());
    }

    private List<RememberedPayerItem> items(List<RememberedPayer> page) {
        if (page.isEmpty()) {
            return List.of();
        }
        Map<String, List<Remembered>> byKey = new HashMap<>();
        payers.findByPayerKeyIn(page.stream().map(RememberedPayer::getPayerKey).distinct().toList())
                .forEach(p -> byKey.computeIfAbsent(p.getPayerKey(), k -> new ArrayList<>()).add(new Remembered(p.getFlatId(), p.getLastUsedOn())));
        List<UUID> ids = page.stream().map(RememberedPayer::getFlatId).distinct().toList();
        Map<UUID, FlatRef> refs = flats.refs(ids);
        Map<UUID, LocalDate> changed = flats.lastOccupancyChange(ids);
        return page.stream().map(p -> new RememberedPayerItem(p.getId(), p.getKind(), p.getPayerText(), new StatementFlat(p.getFlatId(), refs.containsKey(p.getFlatId()) ? refs.get(p.getFlatId()).label() : null),
                p.getLastUsedOn(), p.getKind() == PayerKind.UPI_ID && refs.containsKey(p.getFlatId()) && LineMatcher.isSure(byKey.get(p.getPayerKey()), changed::get), p.getVersion())).toList();
    }

    /** E25: not used again until the next recorded line. */
    public void delete(CurrentUser caller, UUID id, Long version) {
        changes.run(() -> {
            callers.requireStillAllowed(caller, Permission.PAYMENTS_MANAGE);
            RememberedPayer p = payers.findById(id).orElseThrow(() -> new NotFoundException("Remembered payer not found"));
            p.requireVersion(version);
            forget(p);
            audit.record(AuditAction.REMEMBERED_PAYER_DELETED, caller.societyId(), new AuditLog.Target("remembered_payer", id), Map.of("flatId", p.getFlatId().toString()));
            return null;
        });
    }
}
