package com.hsp.complaint.service;

import java.util.Locale;

/** How a complaint number is written on the server (Q23): {@code C-1042}. */
final class ComplaintNumbers {

    static final String PREFIX = "C-";
    /** For a search in lower case. */
    static final String SEARCH_PREFIX = PREFIX.toLowerCase(Locale.ROOT);

    private ComplaintNumbers() {}

    static String text(long number) {
        return PREFIX + number;
    }
}
