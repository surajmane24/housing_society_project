package com.hsp.common.text;

import java.util.Locale;

/** The LIKE pattern of a search box: "contains, any case", with the wildcards of the user taken literally. Use it with the escape character {@code \\}. */
public final class SearchText {

    public static final char ESCAPE = '\\';

    private SearchText() {}

    public static String contains(String text) {
        return "%" + text.strip().toLowerCase(Locale.ROOT).replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
    }
}
