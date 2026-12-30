package com.hsp.common.tenancy;

import javax.sql.DataSource;
import org.springframework.beans.BeansException;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.flyway.autoconfigure.FlywayMigrationStrategy;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.orm.jpa.AbstractEntityManagerFactoryBean;

/** Wiring of F-024 (ADR-012): the society binding on every transaction, and the safe order at start-up. */
@Configuration
public class RowLevelSecurityConfig {

    /**
     * {@code JpaTransactionManager.afterPropertiesSet} takes the dialect from the entity manager factory, so the dialect is set
     * on the factory before it is initialised (not on the transaction manager).
     */
    @Bean
    static BeanPostProcessor societyBindingDialectInstaller(ObjectProvider<DatabaseSocietyBinder> binder) {
        return new BeanPostProcessor() {
            @Override
            public Object postProcessBeforeInitialization(Object bean, String beanName) throws BeansException {
                if (bean instanceof AbstractEntityManagerFactoryBean emf) {
                    emf.setJpaDialect(new SocietyBindingJpaDialect(binder.getObject()));
                }
                return bean;
            }
        };
    }

    /** Local, test and dev migrate at the start; a server only compares ({@link DatabaseStart}, ADR-019). */
    @Bean
    FlywayMigrationStrategy rowLevelSecurityMigration(DataSource dataSource, DatabaseStart start, @Value("${hsp.db.migrate-at-start:true}") boolean migrateAtStart) {
        return flyway -> {
            if (migrateAtStart) {
                start.migrate(flyway, dataSource);
            } else {
                start.compare(flyway, dataSource);
            }
        };
    }

    /** Refuses the start when the key was not loaded (for example {@code spring.flyway.enabled=false}). */
    @Bean
    SmartInitializingSingleton societyBindingReady(DatabaseSocietyBinder binder) {
        return () -> {
            if (!binder.isReady()) {
                throw new IllegalStateException("The server does not start: the society binding key was not loaded (database migration did not run).");
            }
        };
    }
}
