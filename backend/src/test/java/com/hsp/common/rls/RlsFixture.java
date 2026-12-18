package com.hsp.common.rls;

import com.hsp.common.security.Role;
import com.hsp.common.tenancy.SocietyContext;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.flat.FlatApi;
import com.hsp.testrecord.entity.TestRecord;
import com.hsp.testrecord.repository.TestRecordRepository;
import java.math.BigDecimal;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Component;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Test classpath only (F-024): a society with a row in every table that row-level security protects, made through the API (admin,
 * wing, flat, tenancy with a new tenant = person + membership + link) and the test table. Row ids are read as the table owner.
 */
@Lazy
@Component
public class RlsFixture {

    /** The ids of one society's rows; {@code rows} maps table name to one row id. */
    public record Data(TestLogin.LoggedIn admin, UUID societyId, UUID tenantMemberId, UUID tenantPersonId, String tenantMobile, Map<String, UUID> rows) {
        public UUID row(String table) {
            return rows.get(table);
        }
    }

    /** The society tables of ADR-012 class S (and test_record) that the fixture fills. */
    public static final java.util.List<String> SOCIETY_TABLES = java.util.List.of("society_member", "wing", "flat", "tenancy", "flat_link", "test_record");

    private final TestLogin login;
    private final MockMvc mvc;
    private final TestRecordRepository records;

    public RlsFixture(TestLogin login, MockMvc mvc, TestRecordRepository records) {
        this.login = login;
        this.mvc = mvc;
        this.records = records;
    }

    public Data society(String wingCode) throws Exception {
        TestLogin.LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        FlatApi api = new FlatApi(mvc);
        String flatId = api.flat(admin, api.wing(admin, wingCode), "101");
        String mobile = TestLogin.randomMobile().e164();
        String body = "{\"tenants\":[" + FlatApi.newPerson("Nisha Iyer", mobile) + "],\"movedInOn\":\"2024-02-01\",\"flatVersion\":"
                + api.flatVersion(admin, flatId) + "}";
        api.post(admin, "/api/v1/flats/" + flatId + "/tenancy", body).andExpect(status().isCreated());
        UUID society = admin.society().getId();
        UUID record = SocietyContext.runAs(society, () -> records.save(new TestRecord("rec-" + UUID.randomUUID(), new BigDecimal("1.00"))).getId());
        var owner = OwnerJdbc.template();
        UUID tenantMember = owner.queryForObject("select id from society_member where society_id = ? and id <> ? limit 1", UUID.class, society, admin.member().getId());
        UUID tenantPerson = owner.queryForObject("select person_id from society_member where id = ?", UUID.class, tenantMember);
        Map<String, UUID> rows = new java.util.LinkedHashMap<>();
        rows.put("society_member", tenantMember);
        rows.put("wing", owner.queryForObject("select id from wing where society_id = ?", UUID.class, society));
        rows.put("flat", UUID.fromString(flatId));
        rows.put("tenancy", owner.queryForObject("select id from tenancy where society_id = ?", UUID.class, society));
        rows.put("flat_link", owner.queryForObject("select id from flat_link where society_id = ? limit 1", UUID.class, society));
        rows.put("test_record", record);
        rows.put("person", tenantPerson);
        rows.put("society", society);
        return new Data(admin, society, tenantMember, tenantPerson, mobile, rows);
    }
}
