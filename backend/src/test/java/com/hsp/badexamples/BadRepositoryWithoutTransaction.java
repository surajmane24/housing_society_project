package com.hsp.badexamples;

import java.util.UUID;
import org.springframework.data.repository.NoRepositoryBean;
import org.springframework.data.repository.Repository;

/** F-024 G-F24-3: a repository without {@code @Transactional(readOnly = true)}. {@code @NoRepositoryBean}: Spring Data never creates it. */
@NoRepositoryBean
public interface BadRepositoryWithoutTransaction extends Repository<Object, UUID> {
    Object findByName(String name);
}
