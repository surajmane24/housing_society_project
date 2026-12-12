package com.hsp.people.repository;

import com.hsp.common.entity.HspRepository;
import com.hsp.people.entity.Person;
import java.util.Optional;
import java.util.UUID;

/** Platform-level: use only inside {@code com.hsp.people.service} (build rule, ADR-007). */
public interface PersonRepository extends HspRepository<Person, UUID> {

    Optional<Person> findByMobile(String mobile);
}
