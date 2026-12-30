package com.hsp.flat;

import com.hsp.common.testsupport.OwnerJdbc;
import static com.hsp.flat.ImportFiles.file;
import static com.hsp.flat.ImportFiles.flat;
import static com.hsp.flat.ImportFiles.hashOf;
import static com.hsp.flat.ImportFiles.resident;
import static com.hsp.flat.ImportFiles.rows;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.spreadsheet.SpreadsheetReader;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.flat.service.FlatSheets;
import com.hsp.people.entity.Member;
import com.hsp.people.entity.MemberStatus;
import java.io.ByteArrayOutputStream;
import java.util.List;
import java.util.Set;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/**
 * F-003 US-11 (T-30, T-31): the template, the check without saving, every rule of design 5.5 step 3 with a test file, the import all
 * or nothing, the hash, the error file and the audit rows. Each test makes its own society.
 */
class FlatImportIT extends AbstractIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired TestLogin login;
    JdbcTemplate jdbc = OwnerJdbc.template();

    private LoggedIn admin() {
        return login.active(Set.of(Role.SOCIETY_ADMIN));
    }

    private static String mobile() {
        return TestLogin.randomMobile().e164();
    }

    private long count(String table, LoggedIn admin) {
        return jdbc.queryForObject("select count(*) from " + table + " where society_id = ? and deleted_at is null", Long.class, admin.society().getId());
    }

    private String errors(byte[] file, LoggedIn admin) throws Exception {
        return ImportFiles.preview(mvc, admin, file).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    private static List<List<Object>> none() {
        return List.of();
    }

    // ---------------------------------------------------------------- AC-11.1 template

    @Test
    void theTemplateHasInstructionsTwoSheetsWithAnExampleAndTheMarkerAndUploadsWithoutErrors() throws Exception {
        LoggedIn admin = admin();
        byte[] template = mvc.perform(MockMvcRequestBuilders.get("/api/v1/flat-imports/template").header("Authorization", admin.bearer()))
                .andExpect(status().isOk()).andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.header().string("Content-Type", ImportFiles.XLSX))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.header().string("Content-Disposition", org.hamcrest.Matchers.containsString("attachment")))
                .andReturn().getResponse().getContentAsByteArray();
        try (XSSFWorkbook wb = new XSSFWorkbook(new java.io.ByteArrayInputStream(template))) {
            assertThat(wb.getSheetName(0)).isEqualTo("Instructions");
            assertThat(wb.getSheet("Instructions").getLastRowNum()).isGreaterThan(8);
            assertThat(wb.getSheet("Flats").getLastRowNum()).as("one example row").isEqualTo(1);
            assertThat(wb.getSheet("Residents").getLastRowNum()).isEqualTo(1);
            assertThat(wb.getSheet("Flats").getRow(0).getCell(0).getStringCellValue()).isEqualTo("Wing code");
            assertThat(wb.isSheetHidden(wb.getSheetIndex("_hsp"))).isTrue();
        }
        // the template as it is (examples only) is a clean file with nothing to import
        mvc.perform(MockMvcRequestBuilders.multipart("/api/v1/flat-imports/preview").file(new org.springframework.mock.web.MockMultipartFile("file", "t.xlsx", ImportFiles.XLSX, template))
                .header("Authorization", admin.bearer())).andExpect(status().isOk()).andExpect(jsonPath("$.errorCount").value(0))
                .andExpect(jsonPath("$.canImport").value(false)).andExpect(jsonPath("$.counts.newFlats").value(0));
    }

    // ---------------------------------------------------------------- AC-11.2 preview saves nothing, counts

    @Test
    void thePreviewCountsEverythingAndSavesNothing() throws Exception {
        LoggedIn admin = admin();
        Member known = login.member(admin.society(), TestLogin.randomMobile(), "Known Person", Set.of(Role.OWNER), MemberStatus.ACTIVE);
        String m1 = mobile();
        String m2 = mobile();
        byte[] f = file(
                rows(flat("A", "Tower A", "101", 1, "2BHK", "Residential", 850.5, "SC-1", "Y"), flat("A", null, "102", 1, "Shop", null, 300, null, "N"), flat("B", "301")),
                rows(resident("A", "101", "Owner", null, "Olga Owner", m1, "Y", "01-04-2020"), resident("A", "101", "Tenant", null, "Tim Tenant", m2, "Y", "15-06-2023"),
                        resident("A", "101", "Family of owner", "Spouse", "Sam Spouse", mobile(), "N", null),
                        resident("B", "301", "Owner", null, "Known Person", known.getPerson().getMobile().e164(), "Y", "01-01-2019")));
        mvc.perform(MockMvcRequestBuilders.multipart("/api/v1/flat-imports/preview").file(new org.springframework.mock.web.MockMultipartFile("file", "x/..\\flats.xlsx", ImportFiles.XLSX, f))
                .header("Authorization", admin.bearer())).andExpect(status().isOk())
                .andExpect(jsonPath("$.fileName").value("flats.xlsx")).andExpect(jsonPath("$.fileHash").isNotEmpty())
                .andExpect(jsonPath("$.counts.newWings").value(2)).andExpect(jsonPath("$.counts.newFlats").value(3)).andExpect(jsonPath("$.counts.newPeople").value(3))
                .andExpect(jsonPath("$.counts.linksToExistingPeople").value(1)).andExpect(jsonPath("$.counts.newLinks").value(4))
                .andExpect(jsonPath("$.errorCount").value(0)).andExpect(jsonPath("$.canImport").value(true)).andExpect(jsonPath("$.ignoredSheets.length()").value(0));
        assertThat(count("wing", admin)).isZero();
        assertThat(count("flat", admin)).isZero();
        assertThat(count("flat_link", admin)).isZero();
        assertThat(jdbc.queryForObject("select count(*) from person where mobile = ?", Long.class, m1)).isZero();
    }

    // ---------------------------------------------------------------- E-11, AC-11.7

    @Test
    void aFileThatIsNoTemplateIsRefusedWithAReasonBeforeAnyRow() throws Exception {
        LoggedIn admin = admin();
        ImportFiles.preview(mvc, admin, "hello".getBytes()).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("IMPORT_FILE_INVALID"))
                .andExpect(jsonPath("$.reason").value("NOT_XLSX"));
        try (XSSFWorkbook wb = new XSSFWorkbook()) {
            wb.createSheet("Flats").createRow(0).createCell(0).setCellValue("Wing code");
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            wb.write(out);
            ImportFiles.preview(mvc, admin, out.toByteArray()).andExpect(status().isBadRequest()).andExpect(jsonPath("$.reason").value("OLD_TEMPLATE"));
        }
        assertThat(count("flat", admin)).isZero();
    }

    @Test
    void formulasAndTextThatLooksLikeFormulasAreErrorsOnTheirCells() throws Exception {
        LoggedIn admin = admin();
        byte[] f;
        try (XSSFWorkbook wb = new XSSFWorkbook()) {
            var flats = wb.createSheet("Flats");
            var head = flats.createRow(0);
            for (int c = 0; c < FlatSheets.FLAT_HEADERS.size(); c++) {
                head.createCell(c).setCellValue(FlatSheets.FLAT_HEADERS.get(c));
            }
            var row = flats.createRow(1);
            row.createCell(0).setCellValue("A");
            row.createCell(2).setCellFormula("1+1"); // a formula in the flat number
            row.createCell(3).setCellValue(1);
            row.createCell(4).setCellValue("2BHK");
            row.createCell(6).setCellValue(800);
            var row2 = flats.createRow(2);
            row2.createCell(0).setCellValue("A");
            row2.createCell(1).setCellValue("=cmd|' /C calc'!A0"); // wing name starts with =
            row2.createCell(2).setCellValue("202");
            row2.createCell(3).setCellValue(1);
            row2.createCell(4).setCellValue("2BHK");
            row2.createCell(6).setCellValue(800);
            var res = wb.createSheet("Residents");
            var rh = res.createRow(0);
            for (int c = 0; c < FlatSheets.RESIDENT_HEADERS.size(); c++) {
                rh.createCell(c).setCellValue(FlatSheets.RESIDENT_HEADERS.get(c));
            }
            var r1 = res.createRow(1);
            r1.createCell(0).setCellValue("A");
            r1.createCell(1).setCellValue("202");
            r1.createCell(2).setCellValue("Owner");
            r1.createCell(4).setCellValue("@evil");
            r1.createCell(5).setCellValue(mobile());
            r1.createCell(6).setCellValue("evil@example.in"); // F-025: a new person needs an address
            r1.createCell(8).setCellValue("01-01-2020");
            var r2 = res.createRow(2);
            r2.createCell(0).setCellValue("A");
            r2.createCell(1).setCellValue("202");
            r2.createCell(2).setCellValue("Owner");
            r2.createCell(4).setCellValue("Plus Person");
            r2.createCell(5).setCellValue("+91 98765 43210"); // a number written +91 is fine
            r2.createCell(6).setCellValue("plus@example.in");
            r2.createCell(8).setCellValue("01-01-2020");
            wb.createSheet("_hsp").createRow(0).createCell(0).setCellValue(FlatSheets.MARKER);
            wb.setSheetHidden(2, true);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            wb.write(out);
            f = out.toByteArray();
        }
        String body = errors(f, admin);
        assertThat(body).contains("\"messageKey\":\"import.errors.formula\"");
        assertThat(body).contains("\"messageKey\":\"import.errors.invalidText\"");
        assertThat(com.jayway.jsonpath.JsonPath.<Integer>read(body, "$.errorCount")).isEqualTo(3); // formula, wing name, name; the +91 number is accepted
        assertThat(body).contains("\"row\":2").contains("\"row\":3");
        assertThat(body).doesNotContain("mobile\"");
        assertThat(com.jayway.jsonpath.JsonPath.<Boolean>read(body, "$.canImport")).isFalse();
    }

    // ---------------------------------------------------------------- AC-11.5, 11.6, 11.8, E-12, E-15 and the household rules

    @Test
    void rowsAgainstRowsAndAgainstTheSociety() throws Exception {
        LoggedIn admin = admin();
        FlatApi api = new FlatApi(mvc);
        String wing = api.wing(admin, "X");
        api.flat(admin, wing, "1"); // 2BHK, 850.00, floor 2, owner lives here
        Member inSociety = login.member(admin.society(), TestLogin.randomMobile(), "Society Person", Set.of(Role.OWNER), MemberStatus.ACTIVE);
        Member gone = login.member(admin.society(), TestLogin.randomMobile(), "Gone Person", Set.of(Role.OWNER), MemberStatus.DEACTIVATED);
        LoggedIn other = admin(); // another society
        String elsewhere = other.person().getMobile().e164();
        String dup = mobile();
        byte[] f = file(
                rows(flat("X", null, "1", 2, "2BHK", "Residential", 850, null, "Y"), // same as in HSP: unchanged
                        flat("X", null, "1", 2, "2BHK", "Residential", 851, null, "Y"), // (the same flat twice: both rows) AC-11.8
                        flat("X", null, "2", 2, "3BHK", "Residential", 900, null, "Y"),
                        flat("Y", "Wing Y", "7", 1, "Office", null, 400, null, "N"),
                        flat("Y", "Wing Other", "8", 1, "Office", null, 400, null, "N")), // wing name conflict
                rows(resident("X", "2", "Owner", null, "Society Person", inSociety.getPerson().getMobile().e164(), "Y", "01-01-2020"),
                        resident("X", "2", "Tenant", null, "Gone Person", gone.getPerson().getMobile().e164(), "Y", "01-01-2021"),
                        resident("X", "2", "Family of owner", "Son", "Other Society", elsewhere, "N", null),
                        resident("X", "2", "Family of tenant", "Son", "Dup One", dup, "N", null),
                        resident("X", "2", "Family of tenant", "Son", "Dup Two", dup, "N", null),
                        resident("Z", "9", "Owner", null, "Nowhere", mobile(), "Y", "01-01-2020"),
                        resident("Y", "7", "Family of owner", "Son", "Orphan Son", mobile(), "N", null)));
        String body = errors(f, admin);
        List<String> keys = com.jayway.jsonpath.JsonPath.read(body, "$.errors[*].messageKey");
        assertThat(keys).contains("import.errors.duplicateFlat", "import.errors.wingNameConflict", "import.errors.deactivated", "import.errors.mobileNotAvailable",
                "import.errors.duplicateMobile", "import.errors.flatNotFound", "import.errors.noOwner");
        // the neutral text of the other society's number never names that society or the person
        assertThat(body).doesNotContain("Other Society\"").doesNotContain(other.person().getName());
        assertThat(com.jayway.jsonpath.JsonPath.<Boolean>read(body, "$.canImport")).isFalse();
        // the flat that is in HSP with the same values is unchanged; with other values it is an error (AC-11.5)
        byte[] g = file(rows(flat("X", null, "1", 2, "2BHK", "Residential", 850, null, "Y")), none());
        mvc.perform(MockMvcRequestBuilders.multipart("/api/v1/flat-imports/preview").file(new org.springframework.mock.web.MockMultipartFile("file", "g.xlsx", ImportFiles.XLSX, g))
                .header("Authorization", admin.bearer())).andExpect(status().isOk()).andExpect(jsonPath("$.counts.unchangedFlats").value(1)).andExpect(jsonPath("$.counts.newFlats").value(0))
                .andExpect(jsonPath("$.errorCount").value(0));
        byte[] h = file(rows(flat("X", null, "1", 2, "2BHK", "Residential", 999, null, "Y")), none());
        assertThat(errors(h, admin)).contains("import.errors.flatDiffers");
    }

    @Test
    void aKnownNumberLinksThePersonAndADifferentNameIsOnlyAWarning() throws Exception {
        LoggedIn admin = admin();
        Member inSociety = login.member(admin.society(), TestLogin.randomMobile(), "Real Name", Set.of(Role.OWNER), MemberStatus.ACTIVE);
        byte[] f = file(rows(flat("A", "1")), rows(resident("A", "1", "Owner", null, "Typed Another Name", inSociety.getPerson().getMobile().e164(), "Y", "01-01-2020")));
        String body = errors(f, admin);
        assertThat(com.jayway.jsonpath.JsonPath.<Integer>read(body, "$.errorCount")).isZero();
        assertThat(com.jayway.jsonpath.JsonPath.<Integer>read(body, "$.warningCount")).isEqualTo(1);
        assertThat(body).contains("import.warnings.nameDiffers").contains("Real Name");
        assertThat(com.jayway.jsonpath.JsonPath.<Integer>read(body, "$.counts.linksToExistingPeople")).isEqualTo(1);
        assertThat(com.jayway.jsonpath.JsonPath.<Integer>read(body, "$.counts.newPeople")).isZero();
    }

    /** B-022 (AC-B022.1): two kinds of warnings, found one after the other, and still in the order of the file; the errors too. */
    @Test
    void theMessagesStandInTheOrderOfTheFile() throws Exception {
        LoggedIn admin = admin();
        String asha = mobile();
        String ravi = mobile();
        byte[] first = file(rows(flat("A", "1"), flat("A", "2")), rows(resident("A", "1", "Owner", null, "Asha Rao", asha, "Y", "01-01-2020"), resident("A", "2", "Owner", null, "Ravi Rao", ravi, "Y", "01-01-2020")));
        ImportFiles.run(mvc, admin, first, ImportFiles.hashOf(mvc, admin, first)).andExpect(status().isOk());
        String meena = login.member(admin.society(), TestLogin.randomMobile(), "Meena Real", Set.of(Role.OWNER), MemberStatus.ACTIVE).getPerson().getMobile().e164();
        String kiran = login.member(admin.society(), TestLogin.randomMobile(), "Kiran Real", Set.of(Role.OWNER), MemberStatus.ACTIVE).getPerson().getMobile().e164();
        byte[] again = file(rows(flat("A", "1"), flat("A", "2"), flat("A", "3"), flat("A", "4")),
                rows(resident("A", "1", "Owner", null, "Asha Rao", asha, "Y", "01-01-2020"), resident("A", "3", "Owner", null, "Another Name", meena, "Y", "01-01-2020"),
                        resident("A", "2", "Owner", null, "Ravi Rao", ravi, "Y", "01-01-2020"), resident("A", "4", "Owner", null, "One More Name", kiran, "Y", "01-01-2020")));
        String body = errors(again, admin);
        assertThat(com.jayway.jsonpath.JsonPath.<List<Integer>>read(body, "$.warnings[*].row")).as(body).containsExactly(2, 3, 4, 5);
        assertThat(com.jayway.jsonpath.JsonPath.<List<String>>read(body, "$.warnings[*].messageKey")).containsExactly("import.warnings.alreadyLinked", "import.warnings.nameDiffers",
                "import.warnings.alreadyLinked", "import.warnings.nameDiffers");

        byte[] wrong = file(rows(flat("A", "5"), flat("B", "B", "1", 1, "Castle", null, 400, null, "N")), rows(resident("Z", "9", "Owner", null, "Nowhere Rao", mobile(), "Y", "01-01-2020"),
                resident("A", "5", "Owner", null, "Wrong Number", "12345", "Y", "01-01-2020"), resident("Z", "8", "Owner", null, "Nowhere Too", mobile(), "Y", "01-01-2020")));
        String errors = errors(wrong, admin);
        assertThat(com.jayway.jsonpath.JsonPath.<List<String>>read(errors, "$.errors[*].sheet")).isSortedAccordingTo(java.util.Comparator.naturalOrder()).contains("Flats", "Residents");
        assertThat(com.jayway.jsonpath.JsonPath.<List<Integer>>read(errors, "$.errors[?(@.sheet == 'Residents')].row")).isSorted().contains(2, 3, 4);
    }

    @Test
    void householdRulesAreChecked() throws Exception {
        LoggedIn admin = admin();
        String a = mobile();
        String b = mobile();
        String c = mobile();
        byte[] f = file(rows(flat("A", "1"), flat("A", "2"), flat("A", "3"), flat("A", "4"), flat("A", "5")),
                rows(resident("A", "1", "Owner", null, "Owner One", a, "Y", "01-01-2020"), resident("A", "1", "Owner", null, "Owner Two", b, "Y", "01-01-2020"), // two primaries
                        resident("A", "2", "Owner", null, "Owner Three", c, "Y", "01-01-2020"),
                        resident("A", "2", "Tenant", null, "Tenant Dates", mobile(), "Y", "01-01-2021"),
                        resident("A", "3", "Owner", null, "Future Owner", mobile(), "Y", "01-01-2999"),
                        resident("A", "5", "Owner", null, "Bad Date Owner", mobile(), "Y", "31-02-2020"),
                        resident("A", "4", "Owner", null, "Good Owner", mobile(), "Y", "01-01-2020"),
                        resident("A", "4", "Family of owner", null, "No Relation", mobile(), "N", null),
                        resident("A", "4", "Family of owner", "Spouse", "Family Primary", mobile(), "Y", null)));
        String body = errors(f, admin);
        List<String> keys = com.jayway.jsonpath.JsonPath.read(body, "$.errors[*].messageKey");
        assertThat(keys).contains("import.errors.primaryTwice", "import.errors.dateFuture", "import.errors.date", "import.errors.required", "import.errors.familyPrimary");
        // an agreement end before its start
        List<Object> t = resident("A", "2", "Tenant", null, "Tenant Dates", mobile(), "Y", "01-01-2021");
        t.set(FlatSheets.R_AG_START, "01-06-2023");
        t.set(FlatSheets.R_AG_END, "01-05-2023");
        assertThat(errors(file(rows(flat("A", "2")), rows(t)), admin)).contains("import.errors.dateOrder");
    }

    // ---------------------------------------------------------------- AC-11.4, 11.11 import

    @Test
    void theImportSavesEverythingTogetherAndAuditsIt() throws Exception {
        LoggedIn admin = admin();
        String owner = mobile();
        String tenant = mobile();
        String family = mobile();
        List<Object> t = resident("A", "101", "Tenant", null, "Tina Tenant", tenant, "Y", "15-06-2023");
        t.set(FlatSheets.R_AG_START, "15-06-2023");
        t.set(FlatSheets.R_AG_END, "14-05-2024");
        t.set(FlatSheets.R_POLICE, "Pending");
        List<Object> o = resident("A", "101", "Owner", null, "Oscar Owner", owner, null, "01-04-2020");
        o.set(FlatSheets.R_EMAIL, "oscar@example.com");
        byte[] f = file(rows(flat("A", "Orchid", "101", 1, "2BHK", "Residential", 850.5, "SC-9", "N"), flat("A", null, "102", 1, "Shop", null, 300, null, "Y")),
                rows(o, t, resident("A", "101", "Family of owner", "Daughter", "Dina Daughter", family, "N", null)));
        String hash = hashOf(mvc, admin, f);
        ImportFiles.run(mvc, admin, f, hash).andExpect(status().isOk()).andExpect(jsonPath("$.counts.newFlats").value(2)).andExpect(jsonPath("$.counts.newWings").value(1))
                .andExpect(jsonPath("$.counts.newPeople").value(3)).andExpect(jsonPath("$.counts.newLinks").value(3)).andExpect(jsonPath("$.durationMs").isNumber());
        assertThat(count("wing", admin)).isEqualTo(1);
        assertThat(count("flat", admin)).isEqualTo(2);
        assertThat(count("flat_link", admin)).isEqualTo(3);
        assertThat(count("tenancy", admin)).isEqualTo(1);
        // new people are Invited, with the role of their link, and the e-mail is kept; no message is sent
        assertThat(jdbc.queryForObject("select m.status from society_member m join person p on p.id = m.person_id where p.mobile = ?", String.class, owner)).isEqualTo("INVITED");
        assertThat(jdbc.queryForObject("select array_to_string(m.roles, ',') from society_member m join person p on p.id = m.person_id where p.mobile = ?", String.class, tenant)).isEqualTo("TENANT");
        assertThat(jdbc.queryForObject("select array_to_string(m.roles, ',') from society_member m join person p on p.id = m.person_id where p.mobile = ?", String.class, family)).isEqualTo("FAMILY_MEMBER");
        assertThat(jdbc.queryForObject("select email from person where mobile = ?", String.class, owner)).isEqualTo("oscar@example.com");
        // the flat as the screen shows it
        String flatId = jdbc.queryForObject("select id::text from flat where society_id = ? and number = '101'", String.class, admin.society().getId());
        new FlatApi(mvc).get(admin, "/api/v1/flats/" + flatId).andExpect(status().isOk()).andExpect(jsonPath("$.label").value("A-101")).andExpect(jsonPath("$.ownerHousehold.members.length()").value(2))
                .andExpect(jsonPath("$.ownerHousehold.members[0].name").value("Oscar Owner")).andExpect(jsonPath("$.ownerHousehold.members[0].primary").value(true))
                .andExpect(jsonPath("$.tenantHousehold.agreementStart").value("2023-06-15")).andExpect(jsonPath("$.tenantHousehold.policeVerification").value("PENDING"))
                .andExpect(jsonPath("$.tenantHousehold.members[0].name").value("Tina Tenant")).andExpect(jsonPath("$.area").value(850.5));
        // AC-11.11: one import row with who, the file name and the counts; one audit row for each created link
        assertThat(jdbc.queryForObject("select count(*) from audit_log where society_id = ? and action = 'IMPORT'", Long.class, admin.society().getId())).isEqualTo(1);
        String detail = jdbc.queryForObject("select detail::text from audit_log where society_id = ? and action = 'IMPORT'", String.class, admin.society().getId());
        assertThat(detail).contains("flats.xlsx").contains("\"newFlats\"");
        assertThat(detail).doesNotContain(owner).doesNotContain(tenant);
        assertThat(jdbc.queryForObject("select count(*) from audit_log where society_id = ? and action = 'LINK_CREATED'", Long.class, admin.society().getId())).isEqualTo(3);
        assertThat(jdbc.queryForObject("select count(*) from audit_log where society_id = ? and action = 'FLAT_CREATED'", Long.class, admin.society().getId())).isEqualTo(2);
        // the same file again: everything is there already, nothing is created, nothing breaks
        String again = hashOf(mvc, admin, f);
        ImportFiles.run(mvc, admin, f, again).andExpect(status().isOk()).andExpect(jsonPath("$.counts.newFlats").value(0)).andExpect(jsonPath("$.counts.newLinks").value(0));
        assertThat(count("flat", admin)).isEqualTo(2);
        assertThat(count("flat_link", admin)).isEqualTo(3);
    }

    @Test
    void aFileWithErrorsSavesNothingAndAnswers422WithThePreview() throws Exception {
        LoggedIn admin = admin();
        byte[] f = file(rows(flat("A", "1"), flat("A", null, "2", "x", "2BHK", "Residential", 1, null, "Y")), none());
        String hash = ImportFiles.preview(mvc, admin, f).andReturn().getResponse().getContentAsString();
        String fileHash = com.jayway.jsonpath.JsonPath.read(hash, "$.fileHash");
        ImportFiles.run(mvc, admin, f, fileHash).andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("IMPORT_HAS_ERRORS"))
                .andExpect(jsonPath("$.preview.errorCount").value(1)).andExpect(jsonPath("$.preview.errors[0].messageKey").value("import.errors.floor"));
        assertThat(count("flat", admin)).isZero();
        assertThat(count("wing", admin)).isZero();
    }

    @Test
    void aDifferentFileThanTheCheckedOneIsRefused() throws Exception {
        LoggedIn admin = admin();
        byte[] checked = file(rows(flat("A", "1")), none());
        byte[] other = file(rows(flat("A", "1"), flat("A", "2")), none());
        String hash = hashOf(mvc, admin, checked);
        ImportFiles.run(mvc, admin, other, hash).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("IMPORT_FILE_CHANGED"));
        ImportFiles.run(mvc, admin, other, "").andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("IMPORT_FILE_CHANGED"));
        assertThat(count("flat", admin)).isZero();
    }

    @Test
    void aSecondImportOfTheSameSocietyIsRefusedAtOnceWhileOneRuns() throws Exception {
        LoggedIn admin = admin();
        byte[] f = file(rows(flat("A", "1")), none());
        String hash = hashOf(mvc, admin, f);
        try (java.sql.Connection holder = jdbc.getDataSource().getConnection()) {
            // another request holds the import key of this society (the same key and lock space as the service)
            try (var st = holder.prepareStatement("select pg_advisory_lock(hashtextextended(?, 0))")) {
                st.setString(1, "flat-import:" + admin.society().getId());
                st.execute();
            }
            ImportFiles.run(mvc, admin, f, hash).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("IMPORT_RUNNING"));
            try (var st = holder.prepareStatement("select pg_advisory_unlock_all()")) {
                st.execute();
            }
        }
        assertThat(count("flat", admin)).isZero();
        ImportFiles.run(mvc, admin, f, hash).andExpect(status().isOk());
        assertThat(count("flat", admin)).isEqualTo(1);
    }

    @Test
    void theErrorFileHasTheSheetsTheRowsAndAnErrorsColumnAndImportsAgainWhenFixed() throws Exception {
        LoggedIn admin = admin();
        byte[] f = file(rows(flat("A", "1"), flat("A", null, "2", "x", "2BHK", "Residential", 1, null, "Y")), none());
        byte[] error = ImportFiles.errorFile(mvc, admin, f).andExpect(status().isOk()).andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.header().string("Content-Type", ImportFiles.XLSX))
                .andReturn().getResponse().getContentAsByteArray();
        try (XSSFWorkbook wb = new XSSFWorkbook(new java.io.ByteArrayInputStream(error))) {
            var sheet = wb.getSheet("Flats");
            assertThat(sheet.getRow(0).getCell(FlatSheets.FLAT_HEADERS.size()).getStringCellValue()).isEqualTo("Errors");
            assertThat(sheet.getRow(1).getCell(FlatSheets.FLAT_HEADERS.size())).as("a good row has no error text").satisfiesAnyOf(c -> assertThat(c).isNull(),
                    c -> assertThat(c.getStringCellValue()).isEmpty());
            assertThat(sheet.getRow(2).getCell(FlatSheets.FLAT_HEADERS.size()).getStringCellValue()).contains("Floor").contains("whole number");
            assertThat(wb.getSheet("Residents")).isNotNull();
        }
        // the error file is a valid template: the errors column is ignored when it is uploaded again
        SpreadsheetReader.read(error, 5_000_000, FlatSheets.MARKER, List.of(FlatSheets.flatsSpec(10), FlatSheets.residentsSpec(10)));
    }

    @Test
    void onlyTheSocietyAdminMayImportAndEveryoneElseGetsTheRightAnswer() throws Exception {
        LoggedIn admin = admin();
        LoggedIn treasurer = login.active(admin.society(), Set.of(Role.TREASURER));
        LoggedIn committee = login.active(admin.society(), Set.of(Role.COMMITTEE_MEMBER));
        byte[] f = file(rows(flat("A", "1")), none());
        for (LoggedIn who : List.of(treasurer, committee)) {
            ImportFiles.preview(mvc, who, f).andExpect(status().isForbidden());
            ImportFiles.errorFile(mvc, who, f).andExpect(status().isForbidden());
            ImportFiles.run(mvc, who, f, "x").andExpect(status().isForbidden());
            mvc.perform(MockMvcRequestBuilders.get("/api/v1/flat-imports/template").header("Authorization", who.bearer())).andExpect(status().isForbidden());
        }
        mvc.perform(MockMvcRequestBuilders.get("/api/v1/flat-imports/template")).andExpect(status().isUnauthorized());
    }

    @Test
    void aFileOverTheLimitIsRefusedAs413() throws Exception {
        LoggedIn admin = admin();
        byte[] big = new byte[6 * 1024 * 1024];
        big[0] = 'P';
        ImportFiles.preview(mvc, admin, big).andExpect(status().isContentTooLarge()).andExpect(jsonPath("$.code").value("FILE_TOO_LARGE"));
    }
}
