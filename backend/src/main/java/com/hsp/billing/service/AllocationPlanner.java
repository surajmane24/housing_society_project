package com.hsp.billing.service;

import com.hsp.billing.entity.AllocationPart;
import com.hsp.billing.entity.CreditKind;
import com.hsp.billing.entity.DueKind;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/**
 * Pure rule of BR-3 and BR-4 (F-005 design 5.2): open dues and open credits of ONE flat in, pieces out. Used by the ledger and by the
 * payment preview, so what is shown is what is saved. Dues: opening first, then due date, then bill number; inside a due the
 * charges before the late fee. Credits: opening first, then date received, then receipt number. Each due is settled in full before
 * the next one gets money.
 */
public final class AllocationPlanner {

    private AllocationPlanner() {}

    public record DueIn(UUID id, DueKind kind, LocalDate dueDate, String billNumber, BigDecimal chargesOpen, BigDecimal lateFeeOpen) {}

    public record CreditIn(UUID id, CreditKind kind, LocalDate receivedOn, String receiptNumber, BigDecimal remaining) {}

    public record Piece(UUID creditId, UUID dueId, AllocationPart part, BigDecimal amount) {}

    public static final Comparator<DueIn> DUE_ORDER = Comparator.comparing((DueIn d) -> d.kind() == DueKind.OPENING ? 0 : 1)
            .thenComparing(DueIn::dueDate)
            .thenComparing(d -> d.billNumber() == null ? "" : d.billNumber())
            .thenComparing(DueIn::id);

    public static final Comparator<CreditIn> CREDIT_ORDER = Comparator.comparing((CreditIn c) -> c.kind() == CreditKind.OPENING ? 0 : 1)
            .thenComparing(CreditIn::receivedOn)
            .thenComparing(c -> c.receiptNumber() == null ? "" : c.receiptNumber())
            .thenComparing(CreditIn::id);

    public static List<Piece> plan(List<DueIn> dues, List<CreditIn> credits) {
        List<DueIn> d = dues.stream().sorted(DUE_ORDER).toList();
        List<CreditIn> c = credits.stream().sorted(CREDIT_ORDER).toList();
        List<Piece> out = new ArrayList<>();
        int ci = 0;
        BigDecimal left = c.isEmpty() ? BigDecimal.ZERO : c.get(0).remaining();
        for (DueIn due : d) {
            for (AllocationPart part : AllocationPart.values()) {
                BigDecimal open = part == AllocationPart.CHARGES ? due.chargesOpen() : due.lateFeeOpen();
                while (open.signum() > 0 && ci < c.size()) {
                    if (left.signum() <= 0) {
                        ci++;
                        left = ci < c.size() ? c.get(ci).remaining() : BigDecimal.ZERO;
                        continue;
                    }
                    BigDecimal take = open.min(left);
                    out.add(new Piece(c.get(ci).id(), due.id(), part, take));
                    open = open.subtract(take);
                    left = left.subtract(take);
                }
            }
        }
        return out;
    }
}
