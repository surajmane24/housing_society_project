package com.hsp.common.tenancy;

import com.hsp.common.testsupport.OwnerJdbc;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.error.ErrorCode;
import com.hsp.common.error.HspException;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.TestSocietyHeaderFilter;
import com.hsp.testrecord.entity.TestRecord;
import com.hsp.testrecord.repository.TestRecordRepository;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;

/** AC-4.4, AC-4.5, BR-1: one society never sees another's records, and nothing is saved without a society. */
class SocietyIsolationIT extends AbstractIntegrationTest {

    @Autowired TestRecordRepository repo;
    JdbcTemplate jdbc = OwnerJdbc.template();
    @Autowired TransactionTemplate tx;
    @Autowired MockMvc mvc;

    private final UUID a = UUID.randomUUID();
    private final UUID b = UUID.randomUUID();
    private UUID idOfA;
    private UUID idOfB;

    @BeforeEach
    void oneRecordPerSociety() {
        idOfA = SocietyContext.runAs(a, () -> repo.save(record("shared-name")).getId());
        idOfB = SocietyContext.runAs(b, () -> repo.save(record("shared-name")).getId());
    }

    @AfterEach
    void contextIsAlwaysRestored() {
        assertThat(SocietyContext.current()).isNull();
    }

    /** The ADR-005 spike: {@code @TenantId} must filter load-by-id too, not only queries. */
    @Test
    void loadByIdOfAnotherSocietyReturnsNothing() {
        SocietyContext.runAs(a, () -> {
            assertThat(repo.findById(idOfB)).isEmpty();
            assertThat(repo.existsById(idOfB)).isFalse();
            assertThat(repo.findById(idOfA)).isPresent();
        });
    }

    @Test
    void everyKindOfQueryIsLimitedToTheSociety() {
        SocietyContext.runAs(a, () -> {
            assertThat(repo.findAll()).extracting(TestRecord::getId).containsExactly(idOfA);
            assertThat(repo.findAll(PageRequest.of(0, 20)).getTotalElements()).isEqualTo(1);
            assertThat(repo.count()).isEqualTo(1);
            assertThat(repo.findByName("shared-name")).extracting(TestRecord::getId).containsExactly(idOfA);
            assertThat(repo.jpqlByName("shared-name")).extracting(TestRecord::getId).containsExactly(idOfA);
        });
    }

    @Test
    void anotherSocietysRecordCannotBeDeleted() {
        SocietyContext.runAs(a, () -> repo.deleteById(idOfB));
        assertThat(SocietyContext.runAs(b, () -> repo.existsById(idOfB))).isTrue();
    }

    @Test
    void apiAnswers404ForAnotherSocietysRecord() throws Exception {
        mvc.perform(get("/api/v1/_test/records/" + idOfB).header(TestSocietyHeaderFilter.HEADER, a))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
        mvc.perform(delete("/api/v1/_test/records/" + idOfB).header(TestSocietyHeaderFilter.HEADER, a))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/_test/records").header(TestSocietyHeaderFilter.HEADER, a))
                .andExpect(jsonPath("$.totalItems").value(1))
                .andExpect(jsonPath("$.items[0].id").value(idOfA.toString()));
    }

    @Test
    void withoutASocietyReadsAreEmptyAndSavesAreRefused() {
        assertThat(repo.findAll()).isEmpty();
        assertThat(repo.findById(idOfA)).isEmpty();
        assertSaveRefused();
    }

    /**
     * F-024 R-1 (design 9.1): this test used to assert that platform work sees every society. AC-3.5 (BR-1) says the database
     * shows PLATFORM no row; the test is turned round like the knownGap_ tests, the other assertions stay.
     */
    @Test
    void platformWorkSeesNoSocietyRowInTheDatabaseAndCannotCreateSocietyRecords() {
        SocietyContext.runAsPlatform(() -> {
            assertThat(repo.findByName("shared-name")).isEmpty();
            assertSaveRefused();
            return null;
        });
        assertThat(jdbc.queryForObject("select count(*) from test_record where society_id = ?", Long.class,
                SocietyContext.PLATFORM)).isZero();
    }

    /** Hibernate fixes the society when the session opens, so a switch inside a transaction would be ignored. */
    @Test
    void switchingSocietyInsideATransactionIsRefused() {
        SocietyContext.runAs(a, () -> tx.executeWithoutResult(s -> {
            assertThatThrownBy(() -> SocietyContext.runAs(b, () -> repo.findAll()))
                    .isInstanceOf(IllegalStateException.class);
            assertThat(SocietyContext.runAs(a, () -> repo.count())).isEqualTo(1);
        }));
    }

    private void assertSaveRefused() {
        assertThatThrownBy(() -> repo.save(record("orphan")))
                .isInstanceOfSatisfying(HspException.class,
                        e -> assertThat(e.code()).isEqualTo(ErrorCode.SOCIETY_CONTEXT_MISSING));
    }

    private static TestRecord record(String name) {
        return new TestRecord(name, new BigDecimal("1.00"));
    }
}
