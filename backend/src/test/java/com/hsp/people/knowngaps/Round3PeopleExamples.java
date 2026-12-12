package com.hsp.people.knowngaps;

import com.hsp.people.entity.Member;
import com.hsp.people.entity.Person;
import jakarta.persistence.criteria.Subquery;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.repository.NoRepositoryBean;
import org.springframework.data.repository.RepositoryDefinition;

/**
 * Security Tester, F-002 round 3 (SEC-24): two ways to read Person of all societies inside the people package that pass
 * every rule of {@code GuardRails}. Never created ({@code @NoRepositoryBean}, plain class). Recorded by
 * {@code com.hsp.GuardRailRound3KnownGapsTest}.
 */
public final class Round3PeopleExamples {

    private Round3PeopleExamples() {}

    /** K13: a second Person repository by annotation, without extending Repository. */
    @NoRepositoryBean
    @RepositoryDefinition(domainClass = Person.class, idClass = UUID.class)
    public interface K13RepositoryDefinition {
        List<Person> findAll();
    }

    /** K17: a Specification of Member with a subquery over Person (Criteria API, no query text). */
    public static class K17SpecificationOverPerson {
        static Specification<Member> anyPersonNamed(String name) {
            return (root, query, cb) -> {
                Subquery<Long> sq = query.subquery(Long.class);
                var p = sq.from(Person.class);
                sq.select(cb.count(p)).where(cb.equal(p.get("name"), name));
                return cb.greaterThan(sq, 0L);
            };
        }
    }
}
