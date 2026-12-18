package com.hsp.common.rls;

import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.common.tenancy.SocietyContext;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/** F-024 AC-3.6: a nested transaction on another connection keeps the society, and runAs between transactions switches the next one (normal pool, two connections). */
class RowLevelSecurityNestingIT extends AbstractIntegrationTest {

    @Autowired JdbcTemplate appJdbc;
    @Autowired TransactionTemplate tx;
    @Autowired PlatformTransactionManager manager;
    @Autowired RlsFixture fixture;

    private UUID society() {
        return appJdbc.queryForObject("select hsp_rls.current_society()", UUID.class);
    }

    @Test
    void requiresNewKeepsTheSociety() throws Exception {
        RlsFixture.Data a = fixture.society("A");
        TransactionTemplate nested = new TransactionTemplate(manager);
        nested.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        SocietyContext.runAs(a.societyId(), () -> tx.executeWithoutResult(outer -> {
            int outerPid = appJdbc.queryForObject("select pg_backend_pid()", Integer.class);
            assertThat(society()).isEqualTo(a.societyId());
            nested.executeWithoutResult(inner -> {
                int innerPid = appJdbc.queryForObject("select pg_backend_pid()", Integer.class);
                assertThat(innerPid).as("a second physical connection").isNotEqualTo(outerPid);
                assertThat(society()).isEqualTo(a.societyId());
                assertThat(appJdbc.queryForObject("select count(*) from wing", Long.class)).isEqualTo(1L);
            });
            // the outer transaction is still bound after the inner one ended
            assertThat(society()).isEqualTo(a.societyId());
        }));
    }

    @Test
    void runAsAfterATransactionSwitchesTheNextTransaction() throws Exception {
        RlsFixture.Data a = fixture.society("A");
        RlsFixture.Data b = fixture.society("B");
        for (int round = 0; round < 3; round++) {
            assertThat(SocietyContext.runAs(a.societyId(), () -> tx.<UUID>execute(s -> society()))).isEqualTo(a.societyId());
            assertThat(SocietyContext.runAs(b.societyId(), () -> tx.<UUID>execute(s -> society()))).isEqualTo(b.societyId());
            assertThat(SocietyContext.runAs(b.societyId(), () -> tx.<String>execute(s -> appJdbc.queryForObject("select string_agg(distinct society_id::text, ',') from wing", String.class))))
                    .isEqualTo(b.societyId().toString());
            assertThat(tx.<UUID>execute(s -> society())).isNull();
        }
    }
}
