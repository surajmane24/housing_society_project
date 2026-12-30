package com.hsp.flat;

import com.hsp.common.testsupport.OwnerJdbc;
import static com.hsp.flat.ImportFiles.file;
import static com.hsp.flat.ImportFiles.flat;
import static com.hsp.flat.ImportFiles.hashOf;
import static com.hsp.flat.ImportFiles.resident;
import static com.hsp.flat.ImportFiles.rows;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.CurrentUser;
import com.hsp.common.security.Permission;
import com.hsp.common.security.Role;
import com.hsp.common.spreadsheet.SpreadsheetReader;
import com.hsp.common.tenancy.SocietyContext;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.flat.service.FlatExportService;
import com.hsp.flat.service.FlatSheets;
import com.hsp.people.entity.MemberStatus;
import java.io.ByteArrayInputStream;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** F-003 US-12 (T-32): the export has the columns of the template, the filters of the list, neutral text cells, masked numbers and an audit row. */
class FlatExportIT extends AbstractIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired TestLogin login;
    JdbcTemplate jdbc = OwnerJdbc.template();
    @Autowired FlatExportService exports;

    private static String mobile() {
        return TestLogin.randomMobile().e164();
    }

    private byte[] export(LoggedIn who, String query) throws Exception {
        return mvc.perform(MockMvcRequestBuilders.get("/api/v1/flats/export" + query).header("Authorization", who.bearer())).andExpect(status().isOk())
                .andExpect(header().string("Content-Type", ImportFiles.XLSX)).andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.containsString("attachment")))
                .andReturn().getResponse().getContentAsByteArray();
    }

    private void load(LoggedIn admin, byte[] f) throws Exception {
        ImportFiles.run(mvc, admin, f, hashOf(mvc, admin, f)).andExpect(status().isOk());
    }

    private static String text(Cell c) {
        return c == null ? null : c.getCellType().name().equals("NUMERIC") ? String.valueOf(c.getNumericCellValue()) : c.getStringCellValue();
    }

    @Test
    void theExportHasTheTemplateColumnsTheFiltersOfTheListAndCurrentLinksOnly() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        String owner = mobile();
        String tenant = mobile();
        List<Object> t = resident("A", "101", "Tenant", null, "Tina Tenant", tenant, "Y", "15-06-2023");
        t.set(FlatSheets.R_AG_START, "15-06-2023");
        t.set(FlatSheets.R_AG_END, "14-05-2024");
        t.set(FlatSheets.R_POLICE, "Pending");
        load(admin, file(rows(flat("A", "Orchid", "101", 1, "2BHK", "Residential", 850.5, "SC-9", "N"), flat("A", null, "102", 1, "Shop", null, 300, null, "Y"), flat("B", "Bay", "201", 2, "1BHK", "Residential", 500, null, "Y")),
                rows(resident("A", "101", "Owner", null, "Oscar Owner", owner, "Y", "01-04-2020"), t, resident("A", "101", "Family of owner", "Daughter", "Dina Daughter", mobile(), "N", null),
                        resident("B", "201", "Owner", null, "Bea Owner", mobile(), "Y", "01-01-2019"))));
        // a resident who moved out is not in the export (current links only)
        FlatApi api = new FlatApi(mvc);
        byte[] all = export(admin, "");
        try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(all))) {
            assertThat(wb.getSheet("Flats").getRow(0).getCell(0).getStringCellValue()).isEqualTo("Wing code");
            assertThat(wb.getSheet("Flats").getLastRowNum()).isEqualTo(3);
            assertThat(wb.getSheet("Residents").getLastRowNum()).isEqualTo(4);
            assertThat(wb.isSheetHidden(wb.getSheetIndex("_hsp"))).isTrue();
            var first = wb.getSheet("Flats").getRow(1);
            assertThat(first.getCell(0).getStringCellValue()).isEqualTo("A");
            assertThat(first.getCell(2).getStringCellValue()).isEqualTo("101");
            assertThat(first.getCell(4).getStringCellValue()).isEqualTo("2BHK");
            assertThat(first.getCell(6).getNumericCellValue()).isEqualTo(850.5);
            assertThat(first.getCell(8).getStringCellValue()).isEqualTo("N");
        }
        // only the flats of wing A and only shops: the same filters as the list
        String wingA = jdbc.queryForObject("select id::text from wing where society_id = ? and code = 'A'", String.class, admin.society().getId());
        SpreadsheetReader.Result a = SpreadsheetReader.read(export(admin, "?wingId=" + wingA), 5_000_000, FlatSheets.MARKER, List.of(FlatSheets.flatsSpec(100), FlatSheets.residentsSpec(100)));
        assertThat(a.sheets().get("Flats")).hasSize(2);
        assertThat(a.sheets().get("Residents")).as("residents of the exported flats only").hasSize(3);
        SpreadsheetReader.Result shops = SpreadsheetReader.read(export(admin, "?type=SHOP"), 5_000_000, FlatSheets.MARKER, List.of(FlatSheets.flatsSpec(100), FlatSheets.residentsSpec(100)));
        assertThat(shops.sheets().get("Flats")).hasSize(1);
        assertThat(shops.sheets().get("Residents")).isEmpty();
        SpreadsheetReader.Result byName = SpreadsheetReader.read(export(admin, "?search=Oscar"), 5_000_000, FlatSheets.MARKER, List.of(FlatSheets.flatsSpec(100), FlatSheets.residentsSpec(100)));
        assertThat(byName.sheets().get("Flats")).hasSize(1);
        mvc.perform(MockMvcRequestBuilders.get("/api/v1/flats/export?type=NOPE").header("Authorization", admin.bearer())).andExpect(status().isBadRequest());
        // a family member who left is no longer in the file (current links only)
        String flat101 = jdbc.queryForObject("select id::text from flat where society_id = ? and number = '101'", String.class, admin.society().getId());
        String familyLink = jdbc.queryForObject("select id::text from flat_link where flat_id = ?::uuid and relation = 'FAMILY'", String.class, flat101);
        Long linkVersion = jdbc.queryForObject("select version from flat_link where id = ?::uuid", Long.class, familyLink);
        api.post(admin, "/api/v1/flats/" + flat101 + "/links/" + familyLink + "/end", "{\"date\":\"" + java.time.LocalDate.now(java.time.ZoneId.of("Asia/Kolkata")) + "\",\"version\":" + linkVersion + "}").andExpect(status().isOk());
        SpreadsheetReader.Result after = SpreadsheetReader.read(export(admin, ""), 5_000_000, FlatSheets.MARKER, List.of(FlatSheets.flatsSpec(100), FlatSheets.residentsSpec(100)));
        assertThat(after.sheets().get("Residents")).hasSize(3);
    }

    @Test
    void textThatLooksLikeAFormulaIsExportedAsTextWithTheQuotePrefixInEveryColumn() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        FlatApi api = new FlatApi(mvc);
        String wing = api.wing(admin, "Q");
        int n = 0;
        for (String share : List.of("=HYPERLINK(\"http://x\")", "+91-1", "-2+3", "@SUM(A1)")) {
            api.post(admin, "/api/v1/flats", "{\"wingId\":\"" + wing + "\",\"number\":\"" + (++n) + "\",\"floor\":1,\"type\":\"TWO_BHK\",\"use\":\"RESIDENTIAL\",\"area\":\"800.00\","
                    + "\"shareCertificateNo\":\"" + share.replace("\"", "\\\"") + "\",\"ownerLivesHere\":true}").andExpect(status().isCreated());
        }
        byte[] f = export(admin, "");
        try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(f))) {
            for (int r = 1; r <= 4; r++) {
                Cell cell = wb.getSheet("Flats").getRow(r).getCell(FlatSheets.F_SHARE);
                assertThat(cell.getCellType().name()).as("row " + r).isEqualTo("STRING");
                assertThat(cell.getCellStyle().getQuotePrefixed()).as("row " + r).isTrue();
                assertThat(List.of("=HYPERLINK(\"http://x\")", "+91-1", "-2+3", "@SUM(A1)")).contains(cell.getStringCellValue());
            }
            assertThat(wb.getSheet("Flats").getRow(1).getCell(FlatSheets.F_NUMBER).getCellStyle().getQuotePrefixed()).isFalse();
        }
        // and the value in the file is the value in HSP: the file imports again as it is
        SpreadsheetReader.Result back = SpreadsheetReader.read(f, 5_000_000, FlatSheets.MARKER, List.of(FlatSheets.flatsSpec(100), FlatSheets.residentsSpec(100)));
        assertThat(back.sheets().get("Flats").get(0).cell(FlatSheets.F_SHARE).text()).isEqualTo("=HYPERLINK(\"http://x\")");
    }

    /** B-082: a typed character code of the Excel format is shown as it was typed, and the file imports the same characters. */
    @Test
    void aTypedCharacterCodeStaysTheTypedText() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        FlatApi api = new FlatApi(mvc);
        String wing = api.wing(admin, "Q");
        api.post(admin, "/api/v1/flats", "{\"wingId\":\"" + wing + "\",\"number\":\"1\",\"floor\":1,\"type\":\"TWO_BHK\",\"use\":\"RESIDENTIAL\",\"area\":\"800.00\",\"shareCertificateNo\":\"_x003D_1+1\",\"ownerLivesHere\":true}")
                .andExpect(status().isCreated());
        byte[] f = export(admin, "");
        try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(f))) {
            Cell cell = wb.getSheet("Flats").getRow(1).getCell(FlatSheets.F_SHARE);
            assertThat(cell.getStringCellValue()).isEqualTo("_x003D_1+1");
            assertThat(cell.getCellType().name()).isEqualTo("STRING");
        }
        SpreadsheetReader.Result back = SpreadsheetReader.read(f, 5_000_000, FlatSheets.MARKER, List.of(FlatSheets.flatsSpec(100), FlatSheets.residentsSpec(100)));
        assertThat(back.sheets().get("Flats").getFirst().cell(FlatSheets.F_SHARE).text()).isEqualTo("_x003D_1+1");
    }

    @Test
    void anExportedFileImportsAgainWithoutErrors() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        String ownerMobile = mobile();
        List<Object> t = resident("A", "101", "Tenant", null, "Tina Tenant", mobile(), "Y", "15-06-2023");
        t.set(FlatSheets.R_AG_START, "15-06-2023");
        t.set(FlatSheets.R_AG_END, "14-05-2024");
        t.set(FlatSheets.R_POLICE, "Done");
        load(admin, file(rows(flat("A", "Orchid", "101", 1, "2BHK", "Residential", 850.5, "SC-9", "N"), flat("A", null, "102", 1, "Shop", null, 300, "=1+1", "Y")),
                rows(resident("A", "101", "Owner", null, "Oscar Owner", ownerMobile, "Y", "01-04-2020"), t,
                        resident("A", "101", "Family of tenant", "Spouse", "Sia Spouse", mobile(), "N", null), resident("A", "101", "Family of owner", "Son", "Sam Son", mobile(), "N", null))));
        byte[] exported = export(admin, "");
        long people = jdbc.queryForObject("select count(*) from society_member where society_id = ?", Long.class, admin.society().getId());
        // "a society with no flats": the flats, tenancies and links are taken away (the people stay, as they would after a clean-up)
        jdbc.update("delete from flat_link where society_id = ?", admin.society().getId());
        jdbc.update("delete from tenancy where society_id = ?", admin.society().getId());
        jdbc.update("delete from flat where society_id = ?", admin.society().getId());
        jdbc.update("delete from wing where society_id = ?", admin.society().getId());
        String body = ImportFiles.preview(mvc, admin, exported).andExpect(status().isOk()).andExpect(jsonPath("$.errorCount").value(0)).andExpect(jsonPath("$.counts.newFlats").value(2))
                .andExpect(jsonPath("$.counts.newLinks").value(4)).andExpect(jsonPath("$.counts.linksToExistingPeople").value(4)).andReturn().getResponse().getContentAsString();
        ImportFiles.run(mvc, admin, exported, com.jayway.jsonpath.JsonPath.read(body, "$.fileHash")).andExpect(status().isOk());
        assertThat(jdbc.queryForObject("select count(*) from flat_link where society_id = ? and moved_out_on is null", Long.class, admin.society().getId())).isEqualTo(4);
        assertThat(jdbc.queryForObject("select count(*) from society_member where society_id = ?", Long.class, admin.society().getId())).isEqualTo(people + 0);
        assertThat(jdbc.queryForObject("select police_verification from tenancy where society_id = ?", String.class, admin.society().getId())).isEqualTo("DONE");
        assertThat(jdbc.queryForObject("select share_certificate_no from flat where society_id = ? and number = '102'", String.class, admin.society().getId())).isEqualTo("=1+1");
    }

    @Test
    void numbersAreMaskedWithoutTheRightAndTheExportIsAudited() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        String owner = mobile();
        load(admin, file(rows(flat("A", "1")), rows(resident("A", "1", "Owner", null, "Oscar Owner", owner, "Y", "01-04-2020"))));
        byte[] full = export(admin, "");
        assertThat(SpreadsheetReader.read(full, 5_000_000, FlatSheets.MARKER, List.of(FlatSheets.flatsSpec(10), FlatSheets.residentsSpec(10))).sheets().get("Residents").get(0).cell(FlatSheets.R_MOBILE).text())
                .isEqualTo(owner);
        // a caller who may export but may not see full numbers (no role has this today; the rule is in the service)
        CurrentUser limited = new CurrentUser(admin.person().getId(), admin.member().getId(), admin.society().getId(), UUID.randomUUID(), Set.of(Permission.FLATS_EXPORT, Permission.FLATS_VIEW));
        SocietyContext.set(admin.society().getId());
        byte[] masked;
        try {
            masked = exports.export(limited, null, null, null, null, null);
        } finally {
            SocietyContext.clear();
        }
        String shown = SpreadsheetReader.read(masked, 5_000_000, FlatSheets.MARKER, List.of(FlatSheets.flatsSpec(10), FlatSheets.residentsSpec(10))).sheets().get("Residents").get(0).cell(FlatSheets.R_MOBILE).text();
        assertThat(shown).contains("*").isNotEqualTo(owner).endsWith(owner.substring(owner.length() - 4));
        // AC-12.4: one audit row for each export with the counts and no number
        List<String> details = jdbc.queryForList("select detail::text from audit_log where society_id = ? and action = 'EXPORT'", String.class, admin.society().getId());
        assertThat(details).hasSize(2);
        assertThat(details).allSatisfy(d -> assertThat(d).contains("\"flats\": 1").contains("\"residents\": 1").doesNotContain(owner));
    }

    /** AC-13.8, society B test for the endpoints of slice C: export and import never read or change what belongs to another society. */
    @Test
    void societyBGetsNothingOfSocietyAFromTheExportAndTheImportChangesNothingThere() throws Exception {
        LoggedIn a = login.active(Set.of(Role.SOCIETY_ADMIN));
        LoggedIn b = login.active(Set.of(Role.SOCIETY_ADMIN));
        String ownerA = mobile();
        byte[] fileA = file(rows(flat("A", "101")), rows(resident("A", "101", "Owner", null, "Alma Owner", ownerA, "Y", "01-04-2020")));
        load(a, fileA);
        // B exports: nothing of A, not a name, not a number
        byte[] empty = export(b, "");
        SpreadsheetReader.Result r = SpreadsheetReader.read(empty, 5_000_000, FlatSheets.MARKER, List.of(FlatSheets.flatsSpec(10), FlatSheets.residentsSpec(10)));
        assertThat(r.sheets().get("Flats")).isEmpty();
        assertThat(r.sheets().get("Residents")).isEmpty();
        assertThat(new String(empty, java.nio.charset.StandardCharsets.ISO_8859_1)).doesNotContain("Alma Owner").doesNotContain(ownerA);
        // B filters by the id of the wing of A: the same answer as for a wing that does not exist
        String wingOfA = jdbc.queryForObject("select id::text from wing where society_id = ? and code = 'A'", String.class, a.society().getId());
        SpreadsheetReader.Result byWing = SpreadsheetReader.read(export(b, "?wingId=" + wingOfA), 5_000_000, FlatSheets.MARKER, List.of(FlatSheets.flatsSpec(10), FlatSheets.residentsSpec(10)));
        assertThat(byWing.sheets().get("Flats")).isEmpty();
        // B imports the same file: the flat A-101 is new for B, nothing changes in A
        long linksOfA = jdbc.queryForObject("select count(*) from flat_link where society_id = ?", Long.class, a.society().getId());
        ImportFiles.preview(mvc, b, fileA).andExpect(status().isOk()).andExpect(jsonPath("$.counts.newFlats").value(1)).andExpect(jsonPath("$.counts.unchangedFlats").value(0));
        assertThat(jdbc.queryForObject("select count(*) from flat_link where society_id = ?", Long.class, a.society().getId())).isEqualTo(linksOfA);
        assertThat(jdbc.queryForObject("select count(*) from flat where society_id = ?", Long.class, a.society().getId())).isEqualTo(1);
        // and the audit rows of B are B's own
        assertThat(jdbc.queryForObject("select count(*) from audit_log where society_id = ? and action = 'EXPORT'", Long.class, a.society().getId())).isZero();
    }

    @Test
    void onlyAdminAndTreasurerMayExport() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        LoggedIn treasurer = login.active(admin.society(), Set.of(Role.TREASURER));
        LoggedIn committee = login.active(admin.society(), Set.of(Role.COMMITTEE_MEMBER));
        LoggedIn resident = login.login(login.member(admin.society(), Set.of(Role.OWNER), MemberStatus.ACTIVE), "WEB");
        export(admin, "");
        export(treasurer, "");
        for (LoggedIn who : List.of(committee, resident)) {
            mvc.perform(MockMvcRequestBuilders.get("/api/v1/flats/export").header("Authorization", who.bearer())).andExpect(status().isForbidden());
        }
        mvc.perform(MockMvcRequestBuilders.get("/api/v1/flats/export")).andExpect(status().isUnauthorized());
    }
}
