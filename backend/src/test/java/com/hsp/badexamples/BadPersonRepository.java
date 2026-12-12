package com.hsp.badexamples;

import com.hsp.people.entity.Person;
import java.util.UUID;
import org.springframework.data.repository.NoRepositoryBean;
import org.springframework.data.repository.Repository;

/** Case 13: an own repository for Person. Not created by Spring Data on purpose. */
@NoRepositoryBean
public interface BadPersonRepository extends Repository<Person, UUID> {}
