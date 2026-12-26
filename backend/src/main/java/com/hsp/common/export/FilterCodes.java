package com.hsp.common.export;

import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.data.domain.Sort;

/** The filters of a list for the audit row of its file (F-012 AC-11.3): codes and ids, and of a search only that there was one. */
public final class FilterCodes {

    private final Map<String, Object> codes = new LinkedHashMap<>();

    /** @param value a code, an id, a day or a yes, never what somebody typed; null: the filter was not set */
    public FilterCodes add(String name, Object value) {
        if (value != null) {
            codes.put(name, value);
        }
        return this;
    }

    /** The last two: whether there was a search, and the order. */
    public Map<String, Object> end(String search, Sort sort) {
        codes.put("searchUsed", searched(search));
        sort.stream().findFirst().ifPresent(o -> codes.put("sort", o.getProperty() + (o.isAscending() ? ",asc" : ",desc")));
        return codes;
    }

    public static boolean searched(String search) {
        return search != null && !search.isBlank();
    }
}
