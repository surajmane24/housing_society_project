package com.hsp.common.contact;

import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * The states and union territories of India by their ISO 3166-2:IN code (without {@code IN-}): 28 states and 8 union
 * territories. One list for the society address, and later vendors (F-021) and emergency contacts (F-019). The same codes
 * are in {@code INDIAN_STATES} of {@code packages/shared/constants}; the database check of V9 lists the same 36.
 */
public enum IndianState {
    AN, AP, AR, AS, BR, CH, CT, DH, DL, GA, GJ, HP, HR, JH, JK, KA, KL, LA, LD, MH,
    ML, MN, MP, MZ, NL, OD, PB, PY, RJ, SK, TN, TS, TR, UP, UK, WB;

    private static final Set<String> CODES = Arrays.stream(values()).map(Enum::name).collect(Collectors.toUnmodifiableSet());

    public static boolean isCode(String code) {
        return code != null && CODES.contains(code);
    }
}
