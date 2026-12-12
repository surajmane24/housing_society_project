package com.hsp.people.knowngaps;

import com.hsp.people.entity.Person;
import java.util.UUID;
import org.springframework.data.repository.NoRepositoryBean;
import org.springframework.data.repository.Repository;

/**
 * Security Tester, F-002 round 2 (SEC-22): a second repository of Person inside the people package, with the type
 * arguments in another order, so the rule "one repository each for the platform-level entities" does not see it. Never
 * created ({@code @NoRepositoryBean}). Recorded by {@code com.hsp.GuardRailKnownGapsTest}.
 */
public final class Round2PeopleExamples {

    private Round2PeopleExamples() {}

    @NoRepositoryBean
    public interface G14Base<I, T> extends Repository<T, I> {}

    @NoRepositoryBean
    public interface G14SecondPersonRepository extends G14Base<UUID, Person> {}
}
