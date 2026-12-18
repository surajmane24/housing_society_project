package com.hsp.people.repository;

import org.springframework.transaction.annotation.Transactional;
import com.hsp.common.entity.HspRepository;
import com.hsp.people.entity.Person;
import java.util.Optional;
import java.util.UUID;

/** Platform-level: use only inside {@code com.hsp.people.service} (build rule, ADR-007). */
@Transactional(readOnly = true)
public interface PersonRepository extends HspRepository<Person, UUID> {

    Optional<Person> findByMobile(String mobile);

    /** The people behind these numbers (E.164); platform-level, used by the import to learn which numbers are known. */
    java.util.List<Person> findByMobileIn(java.util.Collection<String> mobiles);
}
