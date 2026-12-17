package com.hsp.common.entity;

import com.hsp.common.testsupport.OwnerJdbc;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.tenancy.SocietyContext;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.MutableClock;
import com.hsp.common.testsupport.TestSocietyHeaderFilter;
import com.hsp.testrecord.entity.TestRecord;
import com.hsp.testrecord.repository.TestRecordRepository;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** AC-4.1, 4.2, 4.3, 4.6, BR-2, BR-3: audit columns, soft delete and optimistic locking of the common base. */
class BaseEntityIT extends AbstractIntegrationTest {

    private static final String URL = "/api/v1/_test/records";

    @Autowired TestRecordRepository repo;
    JdbcTemplate jdbc = OwnerJdbc.template();
    @Autowired MutableClock clock;
    @Autowired MockMvc mvc;

    private final UUID society = UUID.randomUUID();

    @BeforeEach
    void enterSociety() {
        SocietyContext.set(society);
    }

    @AfterEach
    void leaveSociety() {
        SocietyContext.clear();
        clock.reset();
    }

    @Test
    void newRecordGetsIdSocietyAndAuditColumns() {
        TestRecord saved = load(create("audit").getId());
        assertThat(saved.getId()).isNotNull();
        assertThat(saved.getSocietyId()).isEqualTo(society);
        assertThat(saved.getCreatedAt()).isNotNull().isEqualTo(saved.getUpdatedAt());
        assertThat(saved.getCreatedBy()).isEqualTo("system");
        assertThat(saved.getUpdatedBy()).isEqualTo("system");
        assertThat(saved.getVersion()).isZero();
        assertThat(saved.isDeleted()).isFalse();
    }

    @Test
    void updateChangesOnlyTheUpdatedColumns() {
        TestRecord before = load(create("before").getId());
        // Makes "updated_by changes, created_by does not" observable while the only auditor is still "system".
        jdbc.update("update test_record set created_by = 'creator', updated_by = 'creator' where id = ?", before.getId());

        clock.advance(Duration.ofHours(1));
        TestRecord edit = load(before.getId());
        edit.setName("after");
        repo.save(edit);

        TestRecord after = load(before.getId());
        assertThat(after.getName()).isEqualTo("after");
        assertThat(after.getCreatedAt()).isEqualTo(before.getCreatedAt());
        assertThat(after.getCreatedBy()).isEqualTo("creator");
        assertThat(after.getUpdatedAt()).isAfter(before.getUpdatedAt().plus(Duration.ofMinutes(59)));
        assertThat(after.getUpdatedBy()).isEqualTo("system");
        assertThat(after.getVersion()).isEqualTo(1);
    }

    static Stream<Arguments> deletePaths() {
        return Stream.of(
                path("delete", (r, e) -> r.delete(e)),
                path("deleteById", (r, e) -> r.deleteById(e.getId())),
                path("deleteAllById", (r, e) -> r.deleteAllById(List.of(e.getId()))),
                path("deleteAll(entities)", (r, e) -> r.deleteAll(List.of(e))),
                path("deleteAll()", (r, e) -> r.deleteAll()),
                path("deleteAllInBatch(entities)", (r, e) -> r.deleteAllInBatch(List.of(e))),
                path("deleteAllInBatch()", (r, e) -> r.deleteAllInBatch()),
                path("deleteAllByIdInBatch", (r, e) -> r.deleteAllByIdInBatch(List.of(e.getId()))));
    }

    private static Arguments path(String name, BiConsumer<TestRecordRepository, TestRecord> call) {
        return Arguments.argumentSet(name, call);
    }

    @ParameterizedTest
    @MethodSource("deletePaths")
    void everyDeletePathKeepsTheRowAndHidesIt(BiConsumer<TestRecordRepository, TestRecord> deletePath) {
        TestRecord saved = create("gone");
        deletePath.accept(repo, saved);

        Map<String, Object> row = jdbc.queryForMap("select * from test_record where id = ?", saved.getId());
        assertThat(row.get("deleted_at")).isNotNull();
        assertThat(row.get("deleted_by")).isEqualTo("system");
        assertThat(row.get("version")).isEqualTo(1L);

        assertThat(repo.findById(saved.getId())).isEmpty();
        assertThat(repo.existsById(saved.getId())).isFalse();
        assertThat(repo.findAll()).isEmpty();
        assertThat(repo.jpqlByName("gone")).isEmpty();
        assertThat(repo.count()).isZero();

        // the unique key is partial, so the name is free again
        assertThat(create("gone").getId()).isNotEqualTo(saved.getId());
    }

    @Test
    void deleteThroughTheApiHidesTheRecord() throws Exception {
        UUID id = create("api-delete").getId();
        mvc.perform(inSociety(delete(URL + "/" + id))).andExpect(status().isNoContent());
        mvc.perform(inSociety(get(URL + "/" + id))).andExpect(status().isNotFound());
        mvc.perform(inSociety(get(URL))).andExpect(jsonPath("$.totalItems").value(0));
    }

    @Test
    void secondSaveOfTheSameVersionIsRejectedByTheApi() throws Exception {
        UUID id = create("original").getId();
        mvc.perform(inSociety(put(URL + "/" + id)).content(body("first", 0)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value(1));
        mvc.perform(inSociety(put(URL + "/" + id)).content(body("second", 0)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONCURRENT_MODIFICATION"));
        assertThat(load(id).getName()).isEqualTo("first");
    }

    @Test
    void secondSaveOfAStaleEntityIsRejectedByTheRepository() {
        UUID id = create("original").getId();
        TestRecord first = load(id);
        TestRecord second = load(id);
        first.setName("first");
        repo.save(first);
        second.setName("second");
        assertThatThrownBy(() -> repo.save(second)).isInstanceOf(OptimisticLockingFailureException.class);
        assertThat(load(id).getName()).isEqualTo("first");
    }

    @Test
    void updateWithoutAVersionIsABadRequest() throws Exception {
        UUID id = create("original").getId();
        mvc.perform(inSociety(put(URL + "/" + id)).content("{\"name\":\"x\",\"amount\":\"1.00\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BAD_REQUEST"));
    }

    @Test
    void createThroughTheApiReturnsMoneyAsAString() throws Exception {
        mvc.perform(inSociety(post(URL)).content("{\"name\":\"new\",\"amount\":\"123456.50\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.amount").value("123456.50"))
                .andExpect(jsonPath("$.createdBy").value("system"));
    }

    private TestRecord create(String name) {
        return repo.save(new TestRecord(name, new BigDecimal("1.00")));
    }

    private TestRecord load(UUID id) {
        return repo.findById(id).orElseThrow();
    }

    private MockHttpServletRequestBuilder inSociety(MockHttpServletRequestBuilder request) {
        return request.header(TestSocietyHeaderFilter.HEADER, society).contentType(MediaType.APPLICATION_JSON);
    }

    private static String body(String name, long version) {
        return "{\"name\":\"%s\",\"amount\":\"1.00\",\"version\":%d}".formatted(name, version);
    }
}
