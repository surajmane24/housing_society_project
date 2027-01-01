package com.hsp.statement.matching;

import com.hsp.statement.entity.LineKind;
import com.hsp.statement.entity.LineState;
import java.math.BigDecimal;

/** Whether a line can be recorded now, and what its amount does to the dues of the flat. Worked out at every look, never stored (design 5.4). */
public final class LineReadiness {

    /** The largest payment of F-005 ({@code PaymentCreate.amount}). */
    public static final BigDecimal LARGEST = new BigDecimal("9999999.99");

    public enum EffectKind {
        /** Nothing is left to pay. */
        SETTLES,
        /** {@code amount} stays open. */
        LEAVES_OPEN,
        /** {@code amount} is more than the dues and becomes an advance. */
        ADVANCE
    }

    public record Effect(EffectKind kind, BigDecimal amount) {}

    private LineReadiness() {}

    /**
     * AC-7.1. A cheque or cash line is never ticked (AC-6.5).
     *
     * @param state {@code MATCHED} by HSP or by the choice of a person
     */
    public static boolean isTicked(LineState state, LineKind kind, String reference, String receivedFrom, BigDecimal amount, boolean hold) {
        return state == LineState.MATCHED && kind == LineKind.TRANSFER && reference != null && receivedFrom != null && !receivedFrom.isBlank() && amount.compareTo(LARGEST) <= 0 && !hold;
    }

    /** AC-5.7. @param duesLeft the dues of the flat now, less the ticked lines of the statement that come before this one; below zero counts as zero */
    public static Effect effect(BigDecimal duesLeft, BigDecimal amount) {
        int c = duesLeft.max(BigDecimal.ZERO).compareTo(amount);
        BigDecimal rest = duesLeft.max(BigDecimal.ZERO).subtract(amount).abs();
        return new Effect(c == 0 ? EffectKind.SETTLES : c > 0 ? EffectKind.LEAVES_OPEN : EffectKind.ADVANCE, rest);
    }
}
