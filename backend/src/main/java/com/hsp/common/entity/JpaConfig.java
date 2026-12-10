package com.hsp.common.entity;

import java.time.Clock;
import java.util.Optional;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.auditing.DateTimeProvider;
import org.springframework.data.domain.AuditorAware;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;

/** JPA auditing (Clock-based time; the auditor is the logged-in person, the operator, or "system") and the soft-delete repository base. */
@Configuration
@EnableJpaAuditing(auditorAwareRef = "auditorProvider", dateTimeProviderRef = "auditingDateTimeProvider")
@EnableJpaRepositories(basePackages = "com.hsp", repositoryFactoryBeanClass = HspRepositoryFactoryBean.class)
public class JpaConfig {

    /** The person id of the logged-in user (AC-3.8), "operator" for the set-up commands, otherwise "system" (jobs, tests). */
    @Bean
    AuditorAware<String> auditorProvider() {
        return () -> Optional.of(com.hsp.common.audit.AuditLog.currentActor());
    }

    @Bean
    DateTimeProvider auditingDateTimeProvider(Clock clock) {
        return () -> Optional.of(clock.instant());
    }
}
