package com.hsp.common.testsupport;

import com.zaxxer.hikari.HikariDataSource;
import java.time.Duration;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.WeakHashMap;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * TEST ONLY (B-080). Every connection pool of the test process: the pools of all cached application contexts and those of
 * {@link OwnerJdbc}. A context that is not in use keeps its pool, and the pool opens new connections whenever it likes; so whoever changes
 * something a connection takes over when it is opened (the time zone of the JVM) has to renew all of them, see {@link JvmTimeZone}.
 */
@Configuration
public class TestPools {

    private static final Set<HikariDataSource> POOLS = Collections.synchronizedSet(Collections.newSetFromMap(new WeakHashMap<>()));
    private static final Duration SETTLE = Duration.ofSeconds(10);

    @Bean
    static BeanPostProcessor poolRegistrar() {
        return new BeanPostProcessor() {
            @Override
            public Object postProcessBeforeInitialization(Object bean, String name) {
                if (bean instanceof HikariDataSource pool) {
                    register(pool);
                }
                return bean;
            }
        };
    }

    static void register(HikariDataSource pool) {
        POOLS.add(pool);
    }

    /** The pools that are open now and have been used. */
    static List<HikariDataSource> open() {
        synchronized (POOLS) {
            return POOLS.stream().filter(p -> !p.isClosed() && p.getHikariPoolMXBean() != null).toList();
        }
    }

    /**
     * Closes every connection that was opened before this call; one in use is closed when it is given back. Twice, because a pool may be in
     * the middle of opening one: it is full again after the first round, so nothing old is on its way any more, and the second round
     * takes also the late ones.
     */
    static void renewAllConnections() {
        List<HikariDataSource> pools = open();
        pools.forEach(p -> p.getHikariPoolMXBean().softEvictConnections());
        pools.forEach(TestPools::awaitFull);
        pools.forEach(p -> p.getHikariPoolMXBean().softEvictConnections());
    }

    /** Waits until every pool has its connections again (at most 10 s for each). */
    static void awaitFull() {
        open().forEach(TestPools::awaitFull);
    }

    private static void awaitFull(HikariDataSource pool) {
        long end = System.nanoTime() + SETTLE.toNanos();
        while (!pool.isClosed() && pool.getHikariPoolMXBean().getTotalConnections() < pool.getMinimumIdle() && System.nanoTime() < end) {
            try {
                Thread.sleep(5);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            }
        }
    }
}
