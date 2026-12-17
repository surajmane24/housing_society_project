package com.hsp.common.tenancy;

import com.hsp.common.testsupport.OwnerJdbc;
import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.testrecord.entity.TestRecord;
import com.hsp.testrecord.repository.TestRecordRepository;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Manager item M-2 (BR-1): an entity loaded in society B and kept (detached) must not be changed or deleted
 * through save/delete while society A is the current context. Whether the call throws or does nothing is not
 * prescribed; what matters is that B's row in the database is untouched.
 */
class DetachedEntityCrossSocietyIT extends AbstractIntegrationTest {

    @Autowired TestRecordRepository repo;
    JdbcTemplate jdbc = OwnerJdbc.template();

    private final UUID a = UUID.randomUUID();
    private final UUID b = UUID.randomUUID();

    @Test
    void saveOfDetachedEntityFromAnotherSocietyDoesNotChangeIt() {
        TestRecord detached = SocietyContext.runAs(b, () -> repo.save(new TestRecord("original", new BigDecimal("5.00"))));
        detached.setName("hijacked");
        try {
            SocietyContext.runAs(a, () -> repo.save(detached));
        } catch (RuntimeException expectedOrNot) {
            // refusing is fine
        }
        assertThat(jdbc.queryForObject("select name from test_record where id = ?", String.class, detached.getId()))
                .isEqualTo("original");
        assertThat(jdbc.queryForObject("select count(*) from test_record where name = 'hijacked'", Long.class)).isZero();
        assertThat(jdbc.queryForObject("select society_id from test_record where id = ?", UUID.class, detached.getId()))
                .isEqualTo(b);
    }

    @Test
    void deleteOfDetachedEntityFromAnotherSocietyDoesNotDeleteIt() {
        TestRecord detached = SocietyContext.runAs(b, () -> repo.save(new TestRecord("keep-me", new BigDecimal("1.00"))));
        try {
            SocietyContext.runAs(a, () -> repo.delete(detached));
        } catch (RuntimeException expectedOrNot) {
            // refusing is fine
        }
        assertThat(jdbc.queryForObject("select deleted_at is null from test_record where id = ?", Boolean.class,
                detached.getId())).isTrue();
        assertThat(SocietyContext.runAs(b, () -> repo.findById(detached.getId()))).isPresent();
    }
}
