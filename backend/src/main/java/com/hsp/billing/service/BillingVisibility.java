package com.hsp.billing.service;

import com.hsp.billing.entity.Bill;
import com.hsp.billing.entity.CreditKind;
import com.hsp.billing.entity.DueKind;
import com.hsp.billing.entity.FlatCredit;
import com.hsp.billing.entity.Payment;
import com.hsp.billing.repository.FlatDueRepository;
import com.hsp.billing.repository.MoneyAllocationRepository;
import com.hsp.flat.entity.LinkRelation;
import com.hsp.flat.service.FlatBillingFacts;
import com.hsp.flat.service.FlatBillingFacts.BillViewerLink;
import jakarta.persistence.criteria.Predicate;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * The ONE place that decides what a resident sees of bills, payments, dues and PDFs (F-005 D-7, design 7.2, US-16). The scope is always
 * the links of the caller ({@code FlatBillingFacts.billViewerLinks}), never something from the request.
 *
 * <p>An owner "since S" sees a bill when its date is on or after S, or it is live and still has something to pay, or a live payment received
 * on or after S is allocated to it. A payment is seen when it was received on or after S. A tenant sees bills dated and payments received
 * on or after the move-in date. An owner or tenant without a date sees everything of the flat. Everything else is "not found".
 */
@Component
public class BillingVisibility {

    private final FlatBillingFacts facts;
    private final FlatDueRepository dues;
    private final MoneyAllocationRepository allocations;

    public BillingVisibility(FlatBillingFacts facts, FlatDueRepository dues, MoneyAllocationRepository allocations) {
        this.facts = facts;
        this.dues = dues;
        this.allocations = allocations;
    }

    /** The Owner and Tenant links of the member. */
    @Transactional(readOnly = true)
    /** {@link #links(UUID)} of many members at once (F-010 money Notifications); a member without such a link is not in the map. */
    public java.util.Map<UUID, List<BillViewerLink>> links(java.util.Collection<UUID> memberIds) {
        return facts.billViewerLinks(memberIds);
    }

    public List<BillViewerLink> links(UUID memberId) {
        return facts.billViewerLinks(memberId);
    }

    /** The links with one per flat: an Owner link wins over a Tenant link on the same flat (design 7.2). */
    public static List<BillViewerLink> perFlat(List<BillViewerLink> links) {
        List<BillViewerLink> out = new ArrayList<>();
        for (BillViewerLink l : links) {
            BillViewerLink same = out.stream().filter(o -> o.flatId().equals(l.flatId())).findFirst().orElse(null);
            if (same == null) {
                out.add(l);
            } else if (same.relation() != LinkRelation.OWNER && l.relation() == LinkRelation.OWNER) {
                out.set(out.indexOf(same), l);
            }
        }
        return out;
    }

    // ---- bills ----

    /** The bills the links allow, as a filter for the list. Two small queries per owner flat that has a date (AC-16.1). */
    @Transactional(readOnly = true)
    public Specification<Bill> bills(List<BillViewerLink> links) {
        List<Specification<Bill>> any = new ArrayList<>();
        for (BillViewerLink l : links) {
            UUID flat = l.flatId();
            LocalDate from = l.visibleFrom();
            if (from == null) {
                any.add((r, q, cb) -> cb.equal(r.get("flatId"), flat));
            } else if (l.relation() == LinkRelation.OWNER) {
                Set<UUID> extra = extraBillIds(flat, from);
                any.add((r, q, cb) -> {
                    Predicate dated = cb.greaterThanOrEqualTo(r.get("billDate"), from);
                    Predicate visible = extra.isEmpty() ? dated : cb.or(dated, r.get("id").in(extra));
                    return cb.and(cb.equal(r.get("flatId"), flat), visible);
                });
            } else {
                any.add((r, q, cb) -> cb.and(cb.equal(r.get("flatId"), flat), cb.greaterThanOrEqualTo(r.get("billDate"), from)));
            }
        }
        return (r, q, cb) -> any.isEmpty() ? cb.disjunction() : cb.or(any.stream().map(s -> s.toPredicate(r, q, cb)).toArray(Predicate[]::new));
    }

    @Transactional(readOnly = true)
    public boolean canSeeBill(List<BillViewerLink> links, Bill b) {
        for (BillViewerLink l : links) {
            if (!l.flatId().equals(b.getFlatId())) {
                continue;
            }
            LocalDate from = l.visibleFrom();
            if (from == null || !b.getBillDate().isBefore(from)) {
                return true;
            }
            if (l.relation() == LinkRelation.OWNER && extraBillIds(l.flatId(), from).contains(b.getId())) {
                return true;
            }
        }
        return false;
    }

    private Set<UUID> extraBillIds(UUID flat, LocalDate from) {
        Set<UUID> out = new HashSet<>(dues.openBillIdsOfFlat(flat, DueKind.BILL));
        out.addAll(allocations.billIdsPaidSince(flat, from, CreditKind.PAYMENT));
        return out;
    }

    // ---- money on a visible bill ----

    /** Which credits of a flat the resident may see by name and date; the rest are only part of the one sum {@code earlierPayments}. */
    public java.util.function.Predicate<FlatCredit> credits(List<BillViewerLink> links, UUID flatId) {
        BillViewerLink l = perFlat(links).stream().filter(x -> x.flatId().equals(flatId)).findFirst().orElse(null);
        return c -> {
            if (l == null) {
                return false;
            }
            LocalDate from = l.visibleFrom();
            if (from == null) {
                return true;
            }
            if (c.getKind() == CreditKind.OPENING) {
                return l.relation() == LinkRelation.OWNER;
            }
            return !c.getReceivedOn().isBefore(from);
        };
    }

    // ---- payments ----

    /** The payments the links allow: received on or after the date of the link, or all when there is none. */
    public Specification<Payment> payments(List<BillViewerLink> links, UUID flatId) {
        List<BillViewerLink> mine = links.stream().filter(l -> flatId == null || l.flatId().equals(flatId)).toList();
        return (r, q, cb) -> {
            List<Predicate> any = new ArrayList<>();
            for (BillViewerLink l : mine) {
                Predicate flat = cb.equal(r.get("flatId"), l.flatId());
                any.add(l.visibleFrom() == null ? flat : cb.and(flat, cb.greaterThanOrEqualTo(r.get("receivedOn"), l.visibleFrom())));
            }
            return any.isEmpty() ? cb.disjunction() : cb.or(any.toArray(Predicate[]::new));
        };
    }

    public boolean canSeePayment(List<BillViewerLink> links, Payment p) {
        return links.stream().anyMatch(l -> l.flatId().equals(p.getFlatId()) && (l.visibleFrom() == null || !p.getReceivedOn().isBefore(l.visibleFrom())));
    }
}
