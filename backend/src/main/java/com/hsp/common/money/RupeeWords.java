package com.hsp.common.money;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** An amount in words in the Indian system (crore, lakh, thousand), for the receipt: {@code Rupees Two Thousand Only}. */
public final class RupeeWords {

    private static final String[] ONES = {"", "One", "Two", "Three", "Four", "Five", "Six", "Seven", "Eight", "Nine", "Ten", "Eleven", "Twelve", "Thirteen", "Fourteen",
            "Fifteen", "Sixteen", "Seventeen", "Eighteen", "Nineteen"};
    private static final String[] TENS = {"", "", "Twenty", "Thirty", "Forty", "Fifty", "Sixty", "Seventy", "Eighty", "Ninety"};

    private RupeeWords() {}

    public static String of(BigDecimal amount) {
        BigDecimal v = amount.setScale(2, RoundingMode.HALF_UP).abs();
        long rupees = v.longValue();
        int paise = v.remainder(BigDecimal.ONE).movePointRight(2).intValue();
        if (rupees == 0 && paise == 0) {
            return "Rupees Zero Only";
        }
        StringBuilder out = new StringBuilder();
        if (rupees > 0) {
            out.append("Rupees ").append(words(rupees));
        }
        if (paise > 0) {
            out.append(rupees > 0 ? " and " : "").append(below100(paise)).append(" Paise");
        }
        return out.append(" Only").toString();
    }

    private static String words(long n) {
        StringBuilder out = new StringBuilder();
        long[] unit = {10_000_000L, 100_000L, 1_000L};
        String[] name = {"Crore", "Lakh", "Thousand"};
        long rest = n;
        for (int i = 0; i < unit.length; i++) {
            long part = rest / unit[i];
            if (part > 0) {
                out.append(out.length() > 0 ? " " : "").append(words(part)).append(' ').append(name[i]);
                rest %= unit[i];
            }
        }
        if (rest >= 100) {
            out.append(out.length() > 0 ? " " : "").append(ONES[(int) (rest / 100)]).append(" Hundred");
            rest %= 100;
        }
        if (rest > 0) {
            out.append(out.length() > 0 ? " " : "").append(below100((int) rest));
        }
        return out.toString();
    }

    private static String below100(int n) {
        if (n < 20) {
            return ONES[n];
        }
        return TENS[n / 10] + (n % 10 == 0 ? "" : " " + ONES[n % 10]);
    }
}
