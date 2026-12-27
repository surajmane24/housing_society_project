package com.hsp.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.common.testsupport.TestPeople;
import com.hsp.flat.FlatApi;
import com.hsp.flat.ImportFiles;
import com.hsp.people.entity.Member;
import com.hsp.people.entity.MemberStatus;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

/**
 * F-025 AC-16.4: every cell of the permission table of the requirements, section 4a, on real people and flats: an allowed action succeeds and changes
 * what it should, a refused one is answered with 403 and changes nothing. {@code PermissionMatrixIT} asks every single endpoint with a made-up target.
 */
class LoginEmailMatrixIT extends AccountTestBase {

    private static final String YES = "yes";
    private static final String NO = "no";

    /** The columns of the table: Society Admin, Treasurer, Committee member, Owner, Tenant, Family member. */
    private static final Map<String, String[]> TABLE = new LinkedHashMap<>();

    static {
        TABLE.put("change own address", new String[] {YES, YES, YES, YES, YES, YES});
        TABLE.put("see the state", new String[] {YES, YES, YES, NO, NO, NO});
        TABLE.put("filter: no address", new String[] {YES, YES, YES, NO, NO, NO});
        TABLE.put("see the full address", new String[] {YES, NO, NO, NO, NO, NO});
        TABLE.put("set the address of another person", new String[] {YES, NO, NO, NO, NO, NO});
        TABLE.put("new person: invite form", new String[] {YES, NO, NO, NO, NO, NO});
        TABLE.put("new person: flat form", new String[] {YES, NO, NO, NO, NO, NO});
        TABLE.put("family member by the flat form of the committee", new String[] {YES, NO, NO, NO, NO, NO});
        TABLE.put("family member of the own household", new String[] {NO, NO, NO, YES, YES, NO});
        TABLE.put("import", new String[] {YES, NO, NO, NO, NO, NO});
    }

    private FlatApi flats;
    private LoggedIn admin;
    private String flat;

    private String family(String mobile) {
        return "{\"name\":\"Fia Test\"," + TestPeople.emailField(mobile) + "\"mobile\":\"" + mobile + "\",\"familyRelation\":\"SON\"}";
    }

    private Member member(Role role) {
        return login.member(admin.society(), Set.of(role), MemberStatus.ACTIVE);
    }

    private static String number() {
        return TestLogin.randomMobile().e164();
    }

    private boolean exists(String mobile) {
        return owner.queryForObject("select count(*) from person where mobile = ?", Integer.class, mobile) == 1;
    }

    /** 2xx and done, or 403 and not done; anything else is a mistake of the test or the application. */
    private static String cell(ResultActions result, boolean done) {
        int status = result.andReturn().getResponse().getStatus();
        assertThat(status).satisfiesAnyOf(s -> assertThat(s).isBetween(200, 299), s -> assertThat(s).isEqualTo(403));
        assertThat(done).as("done, status " + status).isEqualTo(status != 403);
        return done ? YES : NO;
    }

    private static boolean ok(ResultActions r) {
        return r.andReturn().getResponse().getStatus() == 200;
    }

    /** What this person can really do, action by action. */
    private Map<String, String> tryAll(LoggedIn who, int n) throws Exception {
        Map<String, String> can = new LinkedHashMap<>();
        ResultActions r = start(who);
        can.put("change own address", cell(r, !mailsTo(addressOf(who), CURRENT).isEmpty()));

        Member target = member(Role.OWNER);
        r = mvc.perform(get("/api/v1/people/" + target.getId()).header("Authorization", who.bearer()));
        String details = r.andReturn().getResponse().getContentAsString();
        can.put("see the state", cell(r, details.contains("\"emailState\":\"NOT_CONFIRMED\"")));
        can.put("see the full address", details.contains(TestPeople.emailOf(target.getPerson().getMobile())) ? YES : NO);
        r = mvc.perform(get("/api/v1/people?emailState=MISSING").header("Authorization", who.bearer()));
        can.put("filter: no address", cell(r, ok(r)));

        String address = fresh("set");
        r = adminSets(who, target.getId(), address, target.getVersion());
        can.put("set the address of another person", cell(r, address.equals(owner.queryForObject("select email from person where id = ?", String.class, target.getPersonId()))));

        String m = number();
        r = mvc.perform(post("/api/v1/people").header("Authorization", who.bearer()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Nina Test\"," + TestPeople.emailField(m) + "\"mobile\":\"" + m + "\",\"roles\":[\"TREASURER\"]}"));
        can.put("new person: invite form", cell(r, exists(m)));
        m = number();
        r = flats.post(who, "/api/v1/flats/" + flat + "/owners", "{\"person\":" + FlatApi.newPerson("Omkar Test", m) + ",\"ownerSince\":\"2020-01-01\",\"flatVersion\":" + flats.flatVersion(admin, flat) + "}");
        can.put("new person: flat form", cell(r, exists(m)));
        m = number();
        r = flats.post(who, "/api/v1/flats/" + flat + "/family", "{\"household\":\"OWNER\",\"person\":" + FlatApi.newPerson("Fia Test", m) + ",\"familyRelation\":\"SON\"}");
        can.put("family member by the flat form of the committee", cell(r, exists(m)));
        m = number();
        r = flats.post(who, "/api/v1/my-flats/" + flat + "/family", family(m));
        can.put("family member of the own household", cell(r, exists(m)));
        m = number();
        byte[] file = ImportFiles.file(ImportFiles.rows(ImportFiles.flat("I" + n, "1")),
                ImportFiles.rows(ImportFiles.resident("I" + n, "1", "Owner", null, "Imported Test", m, "Y", "01-01-2020")));
        r = ImportFiles.run(mvc, who, file, ImportFiles.hashOf(mvc, admin, file));
        can.put("import", cell(r, exists(m)));
        return can;
    }

    @Test
    void everyCellOfTheTable() throws Exception {
        flats = new FlatApi(mvc);
        admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        flat = flats.flat(admin, flats.wing(admin, "A"), "1");
        Map<Role, LoggedIn> people = new EnumMap<>(Role.class);
        people.put(Role.SOCIETY_ADMIN, admin);
        for (Role role : Role.values()) {
            if (role != Role.SOCIETY_ADMIN) {
                people.put(role, login.login(member(role), "WEB"));
            }
        }
        // the residents live in the flat, so that only the role can be the reason of a refusal
        flats.post(admin, "/api/v1/flats/" + flat + "/owners", "{\"person\":" + FlatApi.existing(people.get(Role.OWNER).member().getId()) + ",\"ownerSince\":\"2019-01-01\",\"flatVersion\":"
                + flats.flatVersion(admin, flat) + "}").andExpect(r -> assertThat(r.getResponse().getStatus()).isEqualTo(201));
        flats.post(admin, "/api/v1/flats/" + flat + "/tenancy", "{\"tenants\":[" + FlatApi.existing(people.get(Role.TENANT).member().getId())
                + "],\"primaryIndex\":0,\"movedInOn\":\"2023-01-01\",\"flatVersion\":" + flats.flatVersion(admin, flat) + "}").andExpect(r -> assertThat(r.getResponse().getStatus()).isBetween(200, 201));
        flats.post(admin, "/api/v1/flats/" + flat + "/family", "{\"household\":\"OWNER\",\"person\":" + FlatApi.existing(people.get(Role.FAMILY_MEMBER).member().getId())
                + ",\"familyRelation\":\"SON\"}").andExpect(r -> assertThat(r.getResponse().getStatus()).isEqualTo(201));

        Role[] columns = {Role.SOCIETY_ADMIN, Role.TREASURER, Role.COMMITTEE_MEMBER, Role.OWNER, Role.TENANT, Role.FAMILY_MEMBER};
        for (int c = 0; c < columns.length; c++) {
            Map<String, String> expected = new LinkedHashMap<>();
            for (var row : TABLE.entrySet()) {
                expected.put(row.getKey(), row.getValue()[c]);
            }
            assertThat(tryAll(people.get(columns[c]), c)).as(columns[c].name()).containsExactlyInAnyOrderEntriesOf(expected);
        }
    }
}
