package com.hsp.statement.dto;

import com.hsp.statement.entity.LineState;
import java.util.Set;

/** AC-6.1. */
public enum LineTab {
    MATCHED(LineState.MATCHED), CHECK(LineState.CHECK),
    /** With "Date not allowed" (N-12). */
    NO_MATCH(LineState.NO_MATCH, LineState.DATE_NOT_ALLOWED), DONE(LineState.RECORDED, LineState.ALREADY_RECORDED), SET_ASIDE(LineState.SET_ASIDE);

    private final Set<LineState> states;

    LineTab(LineState... states) {
        this.states = Set.of(states);
    }

    public Set<LineState> states() {
        return states;
    }
}
