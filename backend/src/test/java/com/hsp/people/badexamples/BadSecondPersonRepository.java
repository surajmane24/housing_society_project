package com.hsp.people.badexamples;

import com.hsp.people.entity.Person;
import java.util.UUID;
import org.springframework.data.repository.NoRepositoryBean;
import org.springframework.data.repository.Repository;

/**
 * SEC-22 G14: a second repository of Person inside the people package, with the type arguments in another order, so a rule
 * that reads the first type argument of the direct interface does not see it. Never created ({@code @NoRepositoryBean}).
 */
public final class BadSecondPersonRepository {

    private BadSecondPersonRepository() {}

    @NoRepositoryBean
    public interface Base<I, T> extends Repository<T, I> {}

    @NoRepositoryBean
    public interface SecondPersonRepository extends Base<UUID, Person> {}
}
