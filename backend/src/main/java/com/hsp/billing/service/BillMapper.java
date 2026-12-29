package com.hsp.billing.service;

import com.hsp.billing.dto.BillDetails;
import com.hsp.billing.dto.BillLineView;
import com.hsp.billing.dto.BillListItem;
import com.hsp.billing.dto.BillSettlement;
import com.hsp.billing.dto.LateFeeElsewhere;
import com.hsp.billing.dto.LateFeeItemView;
import com.hsp.billing.dto.LateFeeSettings;
import com.hsp.billing.dto.LateFeeWaiverView;
import com.hsp.billing.entity.Bill;
import com.hsp.billing.entity.BillLateFee;
import com.hsp.billing.entity.BillLine;
import com.hsp.billing.entity.BillStatus;
import com.hsp.billing.entity.LateFeeWaiver;
import com.hsp.billing.repository.BillLateFeeRepository;
import com.hsp.billing.repository.BillRepository;
import com.hsp.billing.repository.LateFeeWaiverRepository;
import com.hsp.people.service.ResidentAccessService;
import com.hsp.people.service.ResidentAccessService.MemberSummary;
import com.hsp.society.dto.Letterhead;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.UnaryOperator;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/** Bill to DTO, one place for the committee's and the resident's answers. Money fields stay BigDecimal (JSON strings with 2 decimals). */
@Component
public class BillMapper {

    private final ResidentAccessService access;
    private final BillLateFeeRepository lateFees;
    private final LateFeeWaiverRepository waivers;
    private final BillRepository bills;

    public BillMapper(ResidentAccessService access, BillLateFeeRepository lateFees, LateFeeWaiverRepository waivers, BillRepository bills) {
        this.access = access;
        this.lateFees = lateFees;
        this.waivers = waivers;
        this.bills = bills;
    }

    public static BillListItem item(Bill b, BillSettlements.Summary s) {
        return new BillListItem(b.getId(), b.getBillNumber(), b.getKind(), b.getTitle(), b.getFlatId(), b.getFlatLabel(), b.getBilledTo(), BillingCalendar.toMonth(b.getBillingMonth()),
                b.getBillDate(), b.getDueDate(), b.getTotal(), b.getStatus(), s.paymentStatus(), s.overdue(), s.outstanding());
    }

    /** For the committee, who sees every bill: only here {@code lateFeesElsewhere} (AC-7.7, design 7.2) and {@code oneTimeChargeId} (F-006 trap 14) are filled. */
    public BillDetails forCommittee(Bill b, Letterhead society, BillSettlement settlement) {
        return details(b, society, settlement, null);
    }

    /**
     * For a resident (B-052): a late bill he may not see is no row, its fee is only part of {@code earlierDuesAmount}.
     *
     * @param seen gets the ids of the late bills and gives back those this reader may see; whatever it does not give back stays hidden
     */
    public BillDetails forResident(Bill b, Letterhead society, BillSettlement settlement, UnaryOperator<Set<UUID>> seen) {
        return details(b, society, settlement, Objects.requireNonNull(seen));
    }

    private BillDetails details(Bill b, Letterhead society, BillSettlement settlement, UnaryOperator<Set<UUID>> seen) {
        boolean committee = seen == null;
        List<BillLineView> lines = b.getLines().stream().sorted(Comparator.comparingInt(BillLine::getLineNo))
                .map(l -> new BillLineView(l.getLineNo(), l.getHeadName(), l.getMethod(), l.getRate(), l.getQuantity(), l.getAmount(), l.getSource())).toList();
        String by = null;
        if (b.getCancelledByMemberId() != null) {
            Map<UUID, MemberSummary> names = access.summaries(Set.of(b.getCancelledByMemberId()), false);
            MemberSummary s = names.get(b.getCancelledByMemberId());
            by = s == null ? null : s.name();
        }
        LateFeeSettings rule = b.getLateFeeMethod() == null ? null
                : new LateFeeSettings(b.getLateFeeMethod(), b.getLateFeeRate(), b.getLateFeeAmount(), b.getLateFeeGraceDays() == null ? null : (int) b.getLateFeeGraceDays());
        List<BillLateFee> fees = lateFees.findByBillIdInOrderByLateBillNumberAsc(List.of(b.getId()));
        BigDecimal earlierDues = null;
        if (!committee && !fees.isEmpty()) {
            Set<UUID> visible = seen.apply(fees.stream().map(BillLateFee::getLateBillId).collect(Collectors.toSet()));
            BigDecimal hidden = fees.stream().filter(l -> !visible.contains(l.getLateBillId())).map(BillLateFee::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
            earlierDues = hidden.signum() == 0 ? null : hidden;
            fees = fees.stream().filter(l -> visible.contains(l.getLateBillId())).toList();
        }
        List<LateFeeItemView> items = fees.stream()
                .map(l -> new LateFeeItemView(l.getLateBillId(), l.getLateBillNumber(), l.getDays(), l.getCountedTo(), l.getAmount())).toList();
        return new BillDetails(b.getId(), b.getBillNumber(), b.getKind(), BillingCalendar.toMonth(b.getBillingMonth()), b.getBillDate(), b.getDueDate(), b.getFlatId(),
                b.getFlatLabel(), b.getFlatUse(), b.getArea(), b.getAreaBasis(), b.getBilledTo(), lines, b.getTotal(), b.getNote(), b.getStatus(), b.getCancelReason(),
                b.getCancelledAt(), by, society, b.getVersion(), settlement, waiver(b), rule, items, earlierDues, committee ? elsewhere(b) : List.of(), b.getTitle(),
                b.getChargeCategory(), b.getDescription(), committee ? b.getOneTimeChargeId() : null);
    }

    private LateFeeWaiverView waiver(Bill b) {
        LateFeeWaiver w = waivers.findByBillId(b.getId()).orElse(null);
        if (w == null) {
            return null;
        }
        MemberSummary who = access.summaries(Set.of(w.getWaivedByMemberId()), false).get(w.getWaivedByMemberId());
        return new LateFeeWaiverView(w.getAmount(), w.getReason(), w.getWaivedAt(), who == null ? null : who.name());
    }

    /** Later live bills that hold the late fee of this (live) bill (AC-7.7). */
    private List<LateFeeElsewhere> elsewhere(Bill b) {
        if (b.getStatus() != BillStatus.ISSUED) {
            return List.of();
        }
        List<BillLateFee> held = lateFees.findByLateBillIdIn(List.of(b.getId()));
        if (held.isEmpty()) {
            return List.of();
        }
        Map<UUID, Bill> holders = bills.findAllById(held.stream().map(BillLateFee::getBillId).toList()).stream().collect(Collectors.toMap(Bill::getId, Function.identity()));
        List<LateFeeElsewhere> out = new ArrayList<>();
        for (BillLateFee l : held) {
            Bill h = holders.get(l.getBillId());
            if (h != null && h.getStatus() == BillStatus.ISSUED) {
                out.add(new LateFeeElsewhere(h.getId(), h.getBillNumber(), l.getAmount()));
            }
        }
        out.sort(Comparator.comparing(LateFeeElsewhere::billNumber));
        return out;
    }
}
