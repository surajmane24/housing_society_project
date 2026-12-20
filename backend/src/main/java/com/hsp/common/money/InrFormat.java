package com.hsp.common.money;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Indian rupee text with lakh and crore grouping: {@code 105000.5} becomes {@code ₹1,05,000.50} (F-005 receipts and bills). */
public final class InrFormat {

    private InrFormat() {}

    /** {@code ₹} and the amount, two decimals, the last three digits together and the rest in pairs. A negative amount has a minus sign first. */
    public static String format(BigDecimal amount) {
        BigDecimal v = amount.setScale(2, RoundingMode.HALF_UP);
        boolean negative = v.signum() < 0;
        String[] parts = v.abs().toPlainString().split("\\.");
        String digits = parts[0];
        String grouped = digits.length() <= 3 ? digits : group(digits.substring(0, digits.length() - 3)) + "," + digits.substring(digits.length() - 3);
        return (negative ? "-" : "") + "₹" + grouped + "." + parts[1];
    }

    private static String group(String head) {
        StringBuilder out = new StringBuilder();
        int first = head.length() % 2;
        if (first > 0) {
            out.append(head, 0, first);
        }
        for (int i = first; i < head.length(); i += 2) {
            if (out.length() > 0) {
                out.append(',');
            }
            out.append(head, i, i + 2);
        }
        return out.toString();
    }
}
