package com.hsp.notification.api;

import com.hsp.flat.entity.LinkRelation;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * SPI (recipe 2.3 step 5): finds the candidate members of one Recipient rule kind, at processing time, in the society's
 * transaction. A new rule kind is a new {@link RecipientRule} record plus one bean of this type. The finder then keeps only Active
 * members, removes duplicates and applies the society switches.
 */
public interface RecipientRuleResolver<R extends RecipientRule> {

    /** A candidate and the relations by which he matched (empty for rules that are not about a flat). */
    record Candidate(UUID memberId, Set<LinkRelation> relations) {
        public Candidate {
            relations = relations.isEmpty() ? Set.of() : Set.copyOf(relations);
        }
    }

    Class<R> ruleType();

    List<Candidate> candidates(R rule);

    /**
     * The candidates of several rules of this kind, in the same order (BUG-6: the worker expands a batch of requests at once). The
     * default asks one rule after the other; a resolver may answer all with one query, with the same candidates per rule.
     */
    default List<List<Candidate>> candidatesOfAll(List<R> rules) {
        return rules.stream().map(this::candidates).toList();
    }
}
