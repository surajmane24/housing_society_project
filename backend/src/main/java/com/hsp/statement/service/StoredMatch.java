package com.hsp.statement.service;

import com.hsp.statement.matching.MatchResult;
import com.hsp.statement.matching.MatchResult.Known;
import com.hsp.statement.matching.MatchResult.Suggestion;
import com.hsp.statement.matching.Sign;
import java.util.List;

/** The part of a {@link MatchResult} that is kept in {@code statement_line.match}: codes and ids only. */
record StoredMatch(List<Sign> reasons, List<Suggestion> suggestions, Known known) {

    static final StoredMatch NONE = new StoredMatch(List.of(), List.of(), null);

    static StoredMatch of(MatchResult r) {
        return new StoredMatch(r.reasons(), r.suggestions(), r.known());
    }
}
