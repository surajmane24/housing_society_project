package com.hsp.flat;

import static com.hsp.flat.ImportFiles.file;
import static com.hsp.flat.ImportFiles.flat;
import static com.hsp.flat.ImportFiles.hashOf;
import static com.hsp.flat.ImportFiles.rows;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.common.testsupport.TestPeople;
import com.hsp.flat.service.FlatSheets;
import com.hsp.people.entity.Member;
import com.hsp.people.entity.MemberStatus;
import com.jayway.jsonpath.JsonPath;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** F-025 T-C3, US-6 (AC-6.4), AC-11.6: the e-mail column of the import: required for new people, never written for the others, and the sharing rules. */
class FlatImportAddressIT extends AbstractIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired TestLogin login;
    JdbcTemplate jdbc = OwnerJdbc.template();

    private LoggedIn admin() {
        return login.active(Set.of(Role.SOCIETY_ADMIN));
    }

    private static String mobile() {
        return TestLogin.randomMobile().e164();
    }

    private static String address() {
        return "imp" + UUID.randomUUID().toString().substring(0, 12) + "@example.in";
    }

    private static List<Object> son(String flat, String mobile, String email) {
        List<Object> row = ImportFiles.resident("A", flat, "Family of owner", "Son", "Son Name", mobile, "N", null);
        row.set(FlatSheets.R_EMAIL, email);
        return row;
    }

    private static List<Object> owner(String flat, String mobile, String email) {
        List<Object> row = ImportFiles.resident("A", flat, "Owner", null, "Owner Name", mobile, "Y", "01-01-2020");
        row.set(FlatSheets.R_EMAIL, email);
        return row;
    }

    private String preview(LoggedIn admin, List<List<Object>> residents) throws Exception {
        return ImportFiles.preview(mvc, admin, file(rows(flat("A", "1"), flat("A", "2")), residents)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    /** "row:key" of every error on the e-mail column. */
    private static List<String> addressErrors(String body) {
        List<Map<String, Object>> errors = JsonPath.read(body, "$.errors[*]");
        return errors.stream().filter(e -> String.valueOf(e.get("messageKey")).startsWith("import.errors.email")).map(e -> e.get("row") + ":" + e.get("messageKey")).toList();
    }

    private Member known(LoggedIn admin, Role role, MemberStatus status, String email) {
        Member m = login.member(admin.society(), Set.of(role), status);
        jdbc.update("update person set email = ? where id = ?", email, m.getPersonId());
        return m;
    }

    @Test
    void aNewPersonNeedsOneAddressOfTheUsualFormat() throws Exception {
        LoggedIn admin = admin();
        String body = preview(admin, rows(owner("1", mobile(), null), son("1", mobile(), "  "), son("1", mobile(), "no address"),
                son("1", mobile(), "a@example.in, b@example.in"), son("1", mobile(), "off\u200Bice@example.in"), son("1", mobile(), "=cmd|' /C calc'!A0"), son("1", mobile(), address())));
        assertThat(addressErrors(body)).containsExactlyInAnyOrder("2:import.errors.emailRequired", "3:import.errors.emailRequired", "4:import.errors.email",
                "5:import.errors.email", "6:import.errors.email", "7:import.errors.email");
        assertThat(JsonPath.<Boolean>read(body, "$.canImport")).isFalse();
        // a wrong number is one error, the empty address of an unknown person no second one
        assertThat(addressErrors(preview(admin, rows(owner("1", "12345", null))))).isEmpty();
    }

    /** AC-6.4: whatever the cell holds, the row passes, the stored address stays and the preview counts the row. */
    @Test
    void theAddressOfAnExistingPersonIsNeverChanged() throws Exception {
        LoggedIn admin = admin();
        String stored = address();
        Member one = known(admin, Role.OWNER, MemberStatus.ACTIVE, stored);
        jdbc.update("update person set email_confirmed_at = now() where id = ?", one.getPersonId());
        Member exempt = login.member(admin.society(), Set.of(Role.FAMILY_MEMBER), MemberStatus.ACTIVE);
        TestPeople.withoutAddress(jdbc, exempt.getPersonId());
        String number = one.getPerson().getMobile().e164();
        List<List<Object>> rows = rows(owner("1", number, "someone@else.example"), son("2", exempt.getPerson().getMobile().e164(), "no address"), owner("2", mobile(), address()));
        String body = preview(admin, rows);
        assertThat(JsonPath.<Integer>read(body, "$.errorCount")).isZero();
        assertThat(JsonPath.<Integer>read(body, "$.counts.existingPeopleAddressUnchanged")).isEqualTo(2);
        byte[] f = file(rows(flat("A", "1"), flat("A", "2")), rows);
        ImportFiles.run(mvc, admin, f, hashOf(mvc, admin, f)).andExpect(status().isOk()).andExpect(jsonPath("$.counts.existingPeopleAddressUnchanged").value(2));
        assertThat(jdbc.queryForMap("select email, email_confirmed_at is not null as confirmed from person where id = ?", one.getPersonId()))
                .containsEntry("email", stored).containsEntry("confirmed", true);
        assertThat(jdbc.queryForObject("select email is null and email_exempt from person where id = ?", Boolean.class, exempt.getPersonId())).isTrue();
    }

    /** AC-11.2, 11.6: the people of the society and the rows count together; every row of the group is marked. */
    @Test
    void theLimitCountsTheSocietyAndTheFile() throws Exception {
        LoggedIn admin = admin();
        String email = address();
        known(admin, Role.OWNER, MemberStatus.ACTIVE, email);
        known(admin, Role.FAMILY_MEMBER, MemberStatus.INVITED, email.toUpperCase());
        known(admin, Role.FAMILY_MEMBER, MemberStatus.DEACTIVATED, email);
        List<List<Object>> two = rows(owner("1", mobile(), email), son("1", mobile(), email.toUpperCase()));
        assertThat(addressErrors(preview(admin, two))).isEmpty();
        List<List<Object>> three = new ArrayList<>(two);
        three.add(son("1", mobile(), " " + email));
        String body = preview(admin, three);
        assertThat(addressErrors(body)).containsExactlyInAnyOrder("2:import.errors.emailShareLimit", "3:import.errors.emailShareLimit", "4:import.errors.emailShareLimit");
        assertThat(JsonPath.<List<String>>read(body, "$.errors[*].params.max")).containsOnly("4");
    }

    @Test
    void theAddressOfACommitteePersonIsRefusedAndNobodyIsNamed() throws Exception {
        LoggedIn admin = admin();
        String email = address();
        Member treasurer = known(admin, Role.TREASURER, MemberStatus.ACTIVE, email);
        String body = preview(admin, rows(owner("1", mobile(), email)));
        assertThat(addressErrors(body)).containsExactly("2:import.errors.emailCommitteeShared");
        assertThat(body).doesNotContain(treasurer.getPerson().getName());
    }

    /** AC-11.7: the same address in another society is no error and is not mentioned. */
    @Test
    void anotherSocietyIsNotCompared() throws Exception {
        String email = address();
        known(admin(), Role.TREASURER, MemberStatus.ACTIVE, email);
        assertThat(JsonPath.<Integer>read(preview(admin(), rows(owner("1", mobile(), email))), "$.errorCount")).isZero();
    }

    /** One new person on two flats: counted once, and he has one address. */
    @Test
    void aNewPersonOnSeveralRowsHasOneAddress() throws Exception {
        LoggedIn admin = admin();
        String number = mobile();
        String email = address();
        assertThat(addressErrors(preview(admin, rows(owner("1", number, email), owner("2", number, email.toUpperCase()), son("1", mobile(), email), son("1", mobile(), email),
                son("1", mobile(), email))))).as("four people on five rows").isEmpty();
        assertThat(addressErrors(preview(admin, rows(owner("1", number, email), owner("2", number, address()))))).containsExactlyInAnyOrder(
                "2:import.errors.emailConflict", "3:import.errors.emailConflict");
    }

    @Test
    void theTemplateSaysThatTheAddressIsRequired() throws Exception {
        for (String language : List.of("en", "hi", "mr")) {
            byte[] template = mvc.perform(MockMvcRequestBuilders.get("/api/v1/flat-imports/template").header("Authorization", admin().bearer()).header("Accept-Language", language))
                    .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
            try (var wb = new org.apache.poi.xssf.usermodel.XSSFWorkbook(new java.io.ByteArrayInputStream(template))) {
                List<String> lines = new ArrayList<>();
                wb.getSheet("Instructions").forEach(r -> lines.add(r.getCell(0) == null ? "" : r.getCell(0).getStringCellValue()));
                assertThat(lines).as(language).anyMatch(l -> l.startsWith("14. Email: "));
                assertThat(wb.getSheet("Residents").getRow(1).getCell(FlatSheets.R_EMAIL).getStringCellValue()).contains("@");
            }
        }
    }
}
