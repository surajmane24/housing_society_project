package com.hsp.badexamples;

import com.hsp.people.entity.Member;
import org.springframework.data.jpa.domain.Specification;

/** SEC-24 K11: a database function called through the Criteria API in a Specification (ordinary for list filters). */
public class BadCriteriaFunction {
    static Specification<Member> otherSociety(String society) {
        return (root, query, cb) -> cb.isNotNull(cb.function("set_config", String.class, cb.literal("hsp.society_id"),
                cb.literal(society), cb.literal(true)));
    }
}
