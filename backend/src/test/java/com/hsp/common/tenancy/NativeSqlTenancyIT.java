package com.hsp.common.tenancy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.testrecord.entity.TestRecord;
import com.hsp.testrecord.repository.TestRecordRepository;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Security finding SEC-1 (Manager item M-1): marks exactly where the society filter stops. Everything that goes
 * through Hibernate's entity model is filtered; native SQL and JDBC are not and must carry {@code society_id = ?}.
 * The {@code knownGap_} tests record today's behaviour, they do not approve it: when a database-level guard (such as
 * row-level security) is added they fail, and must then be turned round to expect nothing.
 */
class NativeSqlTenancyIT extends AbstractIntegrationTest {

    @Autowired TestRecordRepository repo;
    @Autowired EntityManager em;
    @Autowired JdbcTemplate jdbc;
    @Autowired TransactionTemplate tx;

    private final UUID a = UUID.randomUUID();
    private final UUID b = UUID.randomUUID();
    private UUID idOfB;

    @BeforeEach
    void recordInSocietyB() {
        idOfB = SocietyContext.runAs(b, () -> repo.save(new TestRecord("b-secret", new BigDecimal("1.00"))).getId());
    }

    @Test
    void bulkJpqlUpdateAndDeleteCannotReachAnotherSociety() {
        Integer updated = SocietyContext.runAs(a, () -> tx.execute(s -> em
                .createQuery("update TestRecord r set r.name = 'hijacked' where r.id = :id")
                .setParameter("id", idOfB).executeUpdate()));
        Integer deleted = SocietyContext.runAs(a, () -> tx.execute(s -> em
                .createQuery("delete from TestRecord r where r.id = :id").setParameter("id", idOfB).executeUpdate()));
        assertThat(updated).isZero();
        assertThat(deleted).isZero();
        assertThat(nameInDatabase()).isEqualTo("b-secret");
    }

    @Test
    void referenceToAnotherSocietysRecordCannotBeLoaded() {
        SocietyContext.runAs(a, () -> tx.executeWithoutResult(s ->
                assertThatThrownBy(() -> repo.getReferenceById(idOfB).getName()).isInstanceOf(RuntimeException.class)));
    }

    /** Second line of defence: the UPDATE statement itself carries society_id, so it matches no row of B. */
    @Test
    void entityLoadedByNativeSqlFromAnotherSocietyCannotBeSaved() {
        assertThatThrownBy(() -> SocietyContext.runAs(a, () -> tx.executeWithoutResult(s -> {
            TestRecord foreign = (TestRecord) em.createNativeQuery("select * from test_record where id = :id", TestRecord.class)
                    .setParameter("id", idOfB).getSingleResult();
            foreign.setName("hijacked");
        }))).isInstanceOf(RuntimeException.class);
        assertThat(nameInDatabase()).isEqualTo("b-secret");
    }

    @Test
    void knownGap_nativeSqlAndJdbcReadAcrossSocieties() {
        SocietyContext.runAs(a, () -> {
            Integer viaNativeQuery = tx.execute(s -> em.createNativeQuery("select name from test_record where id = :id")
                    .setParameter("id", idOfB).getResultList().size());
            assertThat(viaNativeQuery).isEqualTo(1);
            assertThat(nameInDatabase()).isEqualTo("b-secret");
        });
    }

    @Test
    void knownGap_nativeSqlWritesAcrossSocieties() {
        Integer rows = SocietyContext.runAs(a, () -> tx.execute(s -> {
            int n = em.createNativeQuery("update test_record set name = 'hijacked' where id = :id")
                    .setParameter("id", idOfB).executeUpdate();
            s.setRollbackOnly();
            return n;
        }));
        assertThat(rows).isEqualTo(1);
    }

    private String nameInDatabase() {
        return jdbc.queryForObject("select name from test_record where id = ?", String.class, idOfB);
    }
}
