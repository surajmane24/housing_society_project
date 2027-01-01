package com.hsp.common.entity;

import java.util.Collection;

/** How many values one query may be asked for. A caller with more asks in steps; the message names no value. */
public final class ValuesPerCall {

    public static final int MOST = 1_000;

    private ValuesPerCall() {}

    public static <C extends Collection<?>> C check(C values) {
        if (values.size() > MOST) {
            throw new IllegalArgumentException("At most " + MOST + " values a call, not " + values.size());
        }
        return values;
    }
}
