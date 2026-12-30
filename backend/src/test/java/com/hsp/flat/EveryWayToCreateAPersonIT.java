package com.hsp.flat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.tenancy.SocietyContext;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.people.entity.Member;
import com.hsp.people.entity.MemberStatus;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * F-025 AC-6.1 to 6.3, 6.8 (T-C8): none of the ways to create a person makes one without a valid address. A new way belongs in this list. The command
 * {@code setup} needs an empty database: {@code FirstSetupIT.theSetupCommandRefusesBadInputWithExitCode2AndCreatesNothing}.
 */
class EveryWayToCreateAPersonIT extends AbstractIntegrationTest {

    /** What a client may send in the place of an address; null leaves the field out. */
    private static final List<String> NO_ADDRESS = Arrays.asList(null, "", "   ", "asha", "asha@example", "a@example.in, b@example.in", "Asha <a@example.in>",
            "off\u200Bice@example.in", "a@example.in\\r\\nBcc: b@example.in", "<b>a@example.in</b>", "a".repeat(250) + "@example.in");

    @Autowired MockMvc mvc;
    @Autowired TestLogin login;
    @Autowired JdbcTemplate appJdbc;
    @Autowired TransactionTemplate tx;
    JdbcTemplate owner = OwnerJdbc.template();

    /** One way: the answer for a new person with this JSON (name, mobile and perhaps an address). {@code field}: where the refusal is shown. */
    private interface Way {
        ResultActions send(String person) throws Exception;
    }

    private record Named(String name, String field, Way way) {}

    private static String person(String mobile, String email) {
        return "\"name\":\"New Person\",\"mobile\":\"" + mobile + "\"" + (email == null ? "" : ",\"email\":\"" + email + "\"");
    }

    private long people(String mobile) {
        return owner.queryForObject("select count(*) from person where mobile = ?", Long.class, mobile);
    }

    @Test
    void noEndpointCreatesAPersonWithoutAValidAddress() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        FlatApi api = new FlatApi(mvc);
        String wing = api.wing(admin, "A");
        String flat = api.flat(admin, wing, "1");
        String let = api.flat(admin, wing, "2");
        String empty = api.flat(admin, wing, "3");
        Member ownerMember = login.member(admin.society(), Set.of(Role.OWNER), MemberStatus.ACTIVE);
        for (String f : List.of(flat, let, empty)) {
            api.post(admin, "/api/v1/flats/" + f + "/owners", "{\"person\":" + FlatApi.existing(ownerMember.getId()) + ",\"ownerSince\":\"2019-01-01\",\"flatVersion\":"
                    + api.flatVersion(admin, f) + "}").andExpect(status().isCreated());
        }
        Member tenant = login.member(admin.society(), Set.of(Role.TENANT), MemberStatus.ACTIVE);
        ResultActions started = api.post(admin, "/api/v1/flats/" + let + "/tenancy", "{\"tenants\":[" + FlatApi.existing(tenant.getId()) + "],\"primaryIndex\":0,\"movedInOn\":\"2023-01-01\",\"flatVersion\":"
                + api.flatVersion(admin, let) + "}").andExpect(status().isCreated());
        String tenancy = FlatApi.read(started, "$.tenantHousehold.tenancyId");
        LoggedIn resident = login.login(ownerMember, "WEB");

        List<Named> ways = List.of(
                new Named("invite", "email", p -> api.post(admin, "/api/v1/people", "{" + p + ",\"roles\":[\"COMMITTEE_MEMBER\"]}")),
                new Named("family by a resident", "email", p -> api.post(resident, "/api/v1/my-flats/" + flat + "/family", "{" + p + ",\"familyRelation\":\"SPOUSE\"}")),
                new Named("family by the admin", "person.email", p -> api.post(admin, "/api/v1/flats/" + flat + "/family",
                        "{\"household\":\"OWNER\",\"person\":{" + p + "},\"familyRelation\":\"SPOUSE\"}")),
                new Named("owner", "person.email", p -> api.post(admin, "/api/v1/flats/" + flat + "/owners",
                        "{\"person\":{" + p + "},\"ownerSince\":\"2020-01-01\",\"flatVersion\":" + api.flatVersion(admin, flat) + "}")),
                new Named("co-tenant", "person.email", p -> api.post(admin, "/api/v1/flats/" + let + "/tenancy/" + tenancy + "/tenants",
                        "{\"person\":{" + p + "},\"movedInOn\":\"2023-02-01\",\"version\":" + owner.queryForObject("select version from tenancy where id = ?::uuid", Long.class, tenancy) + "}")),
                new Named("tenancy", "tenants[0].email", p -> api.post(admin, "/api/v1/flats/" + empty + "/tenancy",
                        "{\"tenants\":[{" + p + "}],\"primaryIndex\":0,\"movedInOn\":\"2023-01-01\",\"flatVersion\":" + api.flatVersion(admin, empty) + "}")),
                new Named("transfer", "newOwners[0].email", p -> api.post(admin, "/api/v1/flats/" + flat + "/transfer",
                        "{\"date\":\"" + LocalDate.now(ZoneId.of("Asia/Kolkata")) + "\",\"newOwners\":[{" + p + "}],\"primaryIndex\":0,\"flatVersion\":" + api.flatVersion(admin, flat) + "}")));

        for (Named way : ways) {
            for (String email : NO_ADDRESS) {
                String mobile = TestLogin.randomMobile().e164();
                ResultActions answer = way.way().send(person(mobile, email));
                assertThat(answer.andReturn().getResponse().getStatus()).as(way.name() + " " + email).isEqualTo(400);
                assertThat(FlatApi.<List<String>>readAny(answer, "$.fieldErrors[*].field")).as(way.name() + " " + email).containsExactly(way.field());
                assertThat(people(mobile)).isZero();
            }
            String mobile = TestLogin.randomMobile().e164();
            assertThat(way.way().send(person(mobile, com.hsp.common.testsupport.TestPeople.emailOf(mobile))).andReturn().getResponse().getStatus()).as(way.name()).isBetween(200, 201);
            assertThat(owner.queryForObject("select email from person where mobile = ?", String.class, mobile)).as(way.name())
                    .isEqualTo(com.hsp.common.testsupport.TestPeople.emailOf(mobile));
        }
    }

    /** AC-6.2: an address together with an existing person is refused, so a form can never change a stored one that way. */
    @Test
    void anAddressForAnExistingPersonIsRefused() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        FlatApi api = new FlatApi(mvc);
        String flat = api.flat(admin, api.wing(admin, "A"), "1");
        Member known = login.member(admin.society(), Set.of(Role.OWNER), MemberStatus.ACTIVE);
        String before = owner.queryForObject("select email from person where id = ?", String.class, known.getPersonId());
        ResultActions answer = api.post(admin, "/api/v1/flats/" + flat + "/owners", "{\"person\":{\"memberId\":\"" + known.getId()
                + "\",\"email\":\"other@example.in\"},\"ownerSince\":\"2020-01-01\",\"flatVersion\":" + api.flatVersion(admin, flat) + "}").andExpect(status().isBadRequest());
        assertThat(FlatApi.<List<String>>readAny(answer, "$.fieldErrors[*].messageKey")).containsExactly("validation.personChoice");
        assertThat(owner.queryForObject("select email from person where id = ?", String.class, known.getPersonId())).isEqualTo(before);
    }

    @Test
    void theImportCreatesNobodyWithoutAnAddress() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        String mobile = TestLogin.randomMobile().e164();
        List<Object> row = new ArrayList<>(ImportFiles.resident("A", "1", "Owner", null, "New Person", mobile, "Y", "01-01-2020"));
        row.set(com.hsp.flat.service.FlatSheets.R_EMAIL, null);
        byte[] file = ImportFiles.file(ImportFiles.rows(ImportFiles.flat("A", "1")), ImportFiles.rows(row));
        String hash = ImportFiles.hashOf(mvc, admin, file);
        assertThat(ImportFiles.run(mvc, admin, file, hash).andReturn().getResponse().getStatus()).isBetween(400, 499);
        assertThat(people(mobile)).isZero();
    }

    /** The last guard (V31): the application's own database user cannot do it with SQL either, nor give somebody the mark of the people from before. */
    @Test
    void theApplicationRoleCannotInsertOrLeaveAPersonWithoutAnAddress() {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        Member known = login.member(admin.society(), Set.of(Role.OWNER), MemberStatus.ACTIVE);
        String insert = "insert into person (id, created_at, created_by, updated_at, updated_by, name, mobile, email, email_exempt) values (gen_random_uuid(), now(), 'x', now(), 'x', 'New Person', '"
                + TestLogin.randomMobile().e164() + "', %s, %s)";
        SocietyContext.runAs(admin.society().getId(), () -> {
            for (String none : List.of("null", "''", "'  '")) {
                assertThatThrownBy(() -> tx.executeWithoutResult(s -> appJdbc.update(insert.formatted(none, "false")))).hasStackTraceContaining("ck_person_email_required");
            }
            assertThatThrownBy(() -> tx.executeWithoutResult(s -> appJdbc.update(insert.formatted("null", "true")))).hasStackTraceContaining("row-level security");
            assertThatThrownBy(() -> tx.executeWithoutResult(s -> appJdbc.update("update person set email = null, email_confirmed_at = null where id = ?", known.getPersonId())))
                    .hasStackTraceContaining("ck_person_email_required");
        });
    }
}
