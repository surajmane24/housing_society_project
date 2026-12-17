package com.hsp.common.rls;

import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.common.tenancy.SocietyContext;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * F-024 tester (extra, AC-3.2, AC-3.7, E-3): many threads on the normal pool, alternating society A, society B and "no society",
 * share pooled connections. Every transaction must see exactly its own society (never the society a previous transaction left on the
 * physical connection), and a statement with no society must see no row at all.
 */
class RlsConcurrencyIT extends AbstractIntegrationTest {

    @Autowired JdbcTemplate appJdbc;
    @Autowired TransactionTemplate tx;
    @Autowired RlsFixture fixture;

    @Test
    void manyThreadsAlternatingSocietiesNeverSeeEachOthersRowsOnReusedConnections() throws Exception {
        RlsFixture.Data a = fixture.society("CA");
        RlsFixture.Data b = fixture.society("CB");
        int threads = 8;
        int rounds = 120;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Integer>> futures = new ArrayList<>();
        for (int t = 0; t < threads; t++) {
            final int seed = t;
            Callable<Integer> job = () -> {
                start.await();
                int checks = 0;
                for (int i = 0; i < rounds; i++) {
                    int kind = (seed + i) % 3;
                    if (kind == 2) {
                        // no society: in a transaction and in auto-commit, nothing is visible
                        assertThat(tx.<Long>execute(s -> appJdbc.queryForObject("select count(*) from flat", Long.class))).isZero();
                        assertThat(appJdbc.queryForObject("select count(*) from society_member", Long.class)).isZero();
                        assertThat(tx.<UUID>execute(s -> appJdbc.queryForObject("select hsp_rls.current_society()", UUID.class))).isNull();
                    } else {
                        RlsFixture.Data me = kind == 0 ? a : b;
                        RlsFixture.Data other = kind == 0 ? b : a;
                        SocietyContext.runAs(me.societyId(), () -> tx.executeWithoutResult(s -> {
                            assertThat(appJdbc.queryForObject("select hsp_rls.current_society()", UUID.class)).isEqualTo(me.societyId());
                            assertThat(appJdbc.queryForObject("select count(*) from flat where society_id = ?", Long.class, other.societyId())).isZero();
                            assertThat(appJdbc.queryForObject("select count(*) from flat where society_id = ?", Long.class, me.societyId())).isEqualTo(1L);
                            assertThat(appJdbc.queryForObject("select count(*) from person where id = ?", Long.class, other.tenantPersonId())).isZero();
                            assertThat(appJdbc.queryForObject("select count(*) from society", Long.class)).isEqualTo(1L);
                        }));
                    }
                    checks++;
                }
                return checks;
            };
            futures.add(pool.submit(job));
        }
        start.countDown();
        int total = 0;
        for (Future<Integer> f : futures) {
            total += f.get(3, TimeUnit.MINUTES);
        }
        pool.shutdownNow();
        assertThat(total).isEqualTo(threads * rounds);
    }
}
