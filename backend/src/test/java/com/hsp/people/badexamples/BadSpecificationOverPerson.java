package com.hsp.people.badexamples;

import com.hsp.people.entity.Member;
import com.hsp.people.entity.Person;
import jakarta.persistence.criteria.Subquery;
import org.springframework.data.jpa.domain.Specification;

/** SEC-24 K17: a Specification of Member with a subquery over Person (Criteria API, no query text): people of all societies. */
public class BadSpecificationOverPerson {
    static Specification<Member> anyPersonNamed(String name) {
        return (root, query, cb) -> {
            Subquery<Long> sq = query.subquery(Long.class);
            var p = sq.from(Person.class);
            sq.select(cb.count(p)).where(cb.equal(p.get("name"), name));
            return cb.greaterThan(sq, 0L);
        };
    }
}
