package com.hsp.billing.service;

import com.hsp.billing.dto.BillDetails;
import com.hsp.billing.dto.BillLineView;
import com.hsp.billing.dto.BillListItem;
import com.hsp.billing.dto.BillSettlement;
import com.hsp.billing.entity.Bill;
import com.hsp.billing.entity.BillLine;
import com.hsp.people.service.ResidentAccessService;
import com.hsp.people.service.ResidentAccessService.MemberSummary;
import com.hsp.society.dto.Letterhead;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Component;

/** Bill to DTO, one place for the committee's and the resident's answers. Money fields stay BigDecimal (JSON strings with 2 decimals). */
@Component
public class BillMapper {

    private final ResidentAccessService access;

    public BillMapper(ResidentAccessService access) {
        this.access = access;
    }

    public static BillListItem item(Bill b, BillSettlements.Summary s) {
        return new BillListItem(b.getId(), b.getBillNumber(), b.getFlatId(), b.getFlatLabel(), b.getBilledTo(), BillingCalendar.toMonth(b.getBillingMonth()),
                b.getBillDate(), b.getDueDate(), b.getTotal(), b.getStatus(), s.paymentStatus(), s.overdue(), s.outstanding());
    }

    public BillDetails details(Bill b, Letterhead society, BillSettlement settlement) {
        List<BillLineView> lines = b.getLines().stream().sorted(Comparator.comparingInt(BillLine::getLineNo))
                .map(l -> new BillLineView(l.getLineNo(), l.getHeadName(), l.getMethod(), l.getRate(), l.getQuantity(), l.getAmount())).toList();
        String by = null;
        if (b.getCancelledByMemberId() != null) {
            Map<java.util.UUID, MemberSummary> names = access.summaries(Set.of(b.getCancelledByMemberId()), false);
            MemberSummary s = names.get(b.getCancelledByMemberId());
            by = s == null ? null : s.name();
        }
        return new BillDetails(b.getId(), b.getBillNumber(), b.getKind(), BillingCalendar.toMonth(b.getBillingMonth()), b.getBillDate(), b.getDueDate(), b.getFlatId(),
                b.getFlatLabel(), b.getFlatUse(), b.getArea(), b.getAreaBasis(), b.getBilledTo(), lines, b.getTotal(), b.getNote(), b.getStatus(), b.getCancelReason(),
                b.getCancelledAt(), by, society, b.getVersion(), settlement);
    }
}
