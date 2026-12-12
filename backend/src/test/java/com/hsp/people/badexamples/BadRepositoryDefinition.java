package com.hsp.people.badexamples;

import com.hsp.people.entity.Person;
import java.util.List;
import java.util.UUID;
import org.springframework.data.repository.NoRepositoryBean;
import org.springframework.data.repository.RepositoryDefinition;

/** SEC-24 K13: a second Person repository by annotation, without extending Repository. Never created ({@code @NoRepositoryBean}). */
@NoRepositoryBean
@RepositoryDefinition(domainClass = Person.class, idClass = UUID.class)
public interface BadRepositoryDefinition {
    List<Person> findAll();
}
