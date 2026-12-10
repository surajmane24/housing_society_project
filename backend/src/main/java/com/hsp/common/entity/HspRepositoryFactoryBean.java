package com.hsp.common.entity;

import jakarta.persistence.EntityManager;
import java.time.Clock;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.AuditorAware;
import org.springframework.data.jpa.repository.support.JpaRepositoryFactory;
import org.springframework.data.jpa.repository.support.JpaRepositoryFactoryBean;
import org.springframework.data.jpa.repository.support.JpaRepositoryImplementation;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.core.RepositoryInformation;
import org.springframework.data.repository.core.support.RepositoryFactorySupport;

/** Builds {@link HspRepositoryImpl} with the Clock and the AuditorAware (a plain base class cannot be injected). */
public class HspRepositoryFactoryBean<R extends Repository<T, I>, T, I> extends JpaRepositoryFactoryBean<R, T, I> {

    private Clock clock;
    private AuditorAware<String> auditor;

    public HspRepositoryFactoryBean(Class<? extends R> repositoryInterface) {
        super(repositoryInterface);
    }

    @Autowired
    public void setClock(Clock clock) {
        this.clock = clock;
    }

    @Autowired
    public void setAuditor(AuditorAware<String> auditor) {
        this.auditor = auditor;
    }

    @Override
    protected RepositoryFactorySupport createRepositoryFactory(EntityManager em) {
        return new JpaRepositoryFactory(em) {
            @Override
            protected JpaRepositoryImplementation<?, ?> getTargetRepository(RepositoryInformation information,
                    EntityManager entityManager) {
                if (AuditedEntity.class.isAssignableFrom(information.getDomainType())) {
                    return getTargetRepositoryViaReflection(information, getEntityInformation(information.getDomainType()),
                            entityManager, clock, auditor);
                }
                return super.getTargetRepository(information, entityManager);
            }

            @Override
            protected Class<?> getRepositoryBaseClass(org.springframework.data.repository.core.RepositoryMetadata metadata) {
                return AuditedEntity.class.isAssignableFrom(metadata.getDomainType())
                        ? HspRepositoryImpl.class
                        : super.getRepositoryBaseClass(metadata);
            }
        };
    }
}
