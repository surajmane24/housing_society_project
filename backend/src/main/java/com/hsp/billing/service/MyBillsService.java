package com.hsp.billing.service;

import com.hsp.billing.dto.BillDetails;
import com.hsp.billing.dto.MyBillFlat;
import com.hsp.billing.dto.MyBillItem;
import com.hsp.billing.dto.MyBillPage;
import com.hsp.billing.entity.Bill;
import com.hsp.billing.repository.BillRepository;
import com.hsp.common.error.NotFoundException;
import com.hsp.common.paging.PageQuery;
import com.hsp.common.security.CurrentUser;
import com.hsp.common.tenancy.SocietyContext;
import com.hsp.flat.entity.LinkRelation;
import com.hsp.flat.service.FlatBillingFacts;
import com.hsp.flat.service.FlatBillingFacts.BillViewerLink;
import com.hsp.society.service.SocietyService;
import jakarta.persistence.criteria.Predicate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The bills of the flats a resident is linked to (F-004 US-13, design 3.6): an owner sees all bills of his flats, a tenant only the bills dated on or after
 * his move-in. Everything else is 404 (AC-13.4). The scope comes from {@code FlatBillingFacts}, never from the request.
 */
@Service
public class MyBillsService {

    static final Map<String, String> SORT_PATHS = Map.of("billingMonth", "billingMonth");

    private final BillRepository bills;
    private final FlatBillingFacts facts;
    private final BillMapper mapper;
    private final SocietyService societies;
    private final BillSettlements settlements;

    public MyBillsService(BillRepository bills, FlatBillingFacts facts, BillMapper mapper, SocietyService societies, BillSettlements settlements) {
        this.settlements = settlements;
        this.bills = bills;
        this.facts = facts;
        this.mapper = mapper;
        this.societies = societies;
    }

    @Transactional(readOnly = true)
    public MyBillPage list(CurrentUser caller, UUID flatId, PageQuery page) {
        List<BillViewerLink> links = facts.billViewerLinks(caller.memberId());
        List<MyBillFlat> flats = links.stream().map(l -> new MyBillFlat(l.flatId(), l.label(), l.relation()))
                .sorted(Comparator.comparing(MyBillFlat::label, String.CASE_INSENSITIVE_ORDER)).toList();
        if (links.isEmpty() || (flatId != null && links.stream().noneMatch(l -> l.flatId().equals(flatId)))) {
            return new MyBillPage(List.of(), page.page(), page.size(), 0, flats);
        }
        Specification<Bill> spec = scope(links).and((r, q, cb) -> flatId == null ? cb.conjunction() : cb.equal(r.get("flatId"), flatId));
        Page<Bill> found = bills.findAll(spec, page.toPageable(SORT_PATHS, Sort.by(Sort.Order.desc("billingMonth"), Sort.Order.asc("flatLabel")), "id"));
        Map<UUID, BillSettlements.Summary> sums = settlements.summaries(found.getContent());
        List<MyBillItem> items = found.getContent().stream().map(b -> new MyBillItem(b.getId(), b.getBillNumber(), b.getFlatId(), b.getFlatLabel(),
                BillingCalendar.toMonth(b.getBillingMonth()), b.getTotal(), b.getDueDate(), b.getStatus(), sums.get(b.getId()).paymentStatus(), sums.get(b.getId()).overdue(),
                sums.get(b.getId()).outstanding())).toList();
        return new MyBillPage(items, found.getNumber(), found.getSize(), found.getTotalElements(), flats);
    }

    @Transactional(readOnly = true)
    public BillDetails get(CurrentUser caller, UUID id) {
        List<BillViewerLink> links = facts.billViewerLinks(caller.memberId());
        Bill b = bills.findWithLinesById(id).orElseThrow(() -> new NotFoundException("Bill not found"));
        boolean visible = links.stream().anyMatch(l -> l.flatId().equals(b.getFlatId()) && (l.relation() == LinkRelation.OWNER
                || l.visibleFrom() == null || !b.getBillDate().isBefore(l.visibleFrom())));
        if (!visible) {
            throw new NotFoundException("Bill not found");
        }
        return mapper.details(b, societies.letterhead(SocietyContext.require()), settlements.details(b, false), false);
    }

    private static Specification<Bill> scope(List<BillViewerLink> links) {
        return (root, query, cb) -> {
            List<Predicate> any = new ArrayList<>();
            for (BillViewerLink l : links) {
                Predicate flat = cb.equal(root.get("flatId"), l.flatId());
                any.add(l.relation() == LinkRelation.OWNER || l.visibleFrom() == null ? flat
                        : cb.and(flat, cb.greaterThanOrEqualTo(root.get("billDate"), l.visibleFrom())));
            }
            return cb.or(any.toArray(Predicate[]::new));
        };
    }
}
