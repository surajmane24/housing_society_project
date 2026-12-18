package com.hsp.flat;

import com.hsp.common.testsupport.OwnerJdbc;
import static com.hsp.flat.ImportFiles.file;
import static com.hsp.flat.ImportFiles.flat;
import static com.hsp.flat.ImportFiles.resident;
import static com.hsp.flat.ImportFiles.rows;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.people.entity.MemberStatus;
import com.jayway.jsonpath.JsonPath;
import java.io.ByteArrayInputStream;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.xssf.usermodel.XSSFCell;

import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** Security tester, F-003 slice C and End: headers, file name, audit content, roles, society isolation, no privilege through the file. */
class SecurityImportExportIT extends AbstractIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired TestLogin login;
    JdbcTemplate jdbc = OwnerJdbc.template();

    private static String mobile() {
        return TestLogin.randomMobile().e164();
    }

    private LoggedIn admin() {
        return login.active(Set.of(Role.SOCIETY_ADMIN));
    }

    @Test
    void everyEndpointRefusesNoLoginAndEveryRoleButTheAllowedOnes() throws Exception {
        LoggedIn admin = admin();
        LoggedIn treasurer = login.active(admin.society(), Set.of(Role.TREASURER));
        LoggedIn committee = login.active(admin.society(), Set.of(Role.COMMITTEE_MEMBER));
        LoggedIn owner = login.login(login.member(admin.society(), Set.of(Role.OWNER), MemberStatus.ACTIVE), "WEB");
        LoggedIn tenant = login.login(login.member(admin.society(), Set.of(Role.TENANT), MemberStatus.ACTIVE), "WEB");
        LoggedIn family = login.login(login.member(admin.society(), Set.of(Role.FAMILY_MEMBER), MemberStatus.ACTIVE), "WEB");
        byte[] f = file(rows(flat("A", "1")), rows());
        MockMultipartFile part = new MockMultipartFile("file", "x.xlsx", ImportFiles.XLSX, f);
        for (LoggedIn who : List.of(treasurer, committee, owner, tenant, family)) {
            mvc.perform(MockMvcRequestBuilders.get("/api/v1/flat-imports/template").header("Authorization", who.bearer())).andExpect(status().isForbidden());
            mvc.perform(MockMvcRequestBuilders.multipart("/api/v1/flat-imports/preview").file(part).header("Authorization", who.bearer())).andExpect(status().isForbidden());
            mvc.perform(MockMvcRequestBuilders.multipart("/api/v1/flat-imports/error-file").file(part).header("Authorization", who.bearer())).andExpect(status().isForbidden());
            mvc.perform(MockMvcRequestBuilders.multipart("/api/v1/flat-imports").file(part).param("fileHash", "x").header("Authorization", who.bearer())).andExpect(status().isForbidden());
        }
        for (LoggedIn who : List.of(committee, owner, tenant, family)) {
            mvc.perform(MockMvcRequestBuilders.get("/api/v1/flats/export").header("Authorization", who.bearer())).andExpect(status().isForbidden());
        }
        mvc.perform(MockMvcRequestBuilders.get("/api/v1/flat-imports/template")).andExpect(status().isUnauthorized());
        mvc.perform(MockMvcRequestBuilders.multipart("/api/v1/flat-imports/preview").file(part)).andExpect(status().isUnauthorized());
        mvc.perform(MockMvcRequestBuilders.multipart("/api/v1/flat-imports/error-file").file(part)).andExpect(status().isUnauthorized());
        mvc.perform(MockMvcRequestBuilders.multipart("/api/v1/flat-imports").file(part).param("fileHash", "x")).andExpect(status().isUnauthorized());
        mvc.perform(MockMvcRequestBuilders.get("/api/v1/flats/export")).andExpect(status().isUnauthorized());
        // a stale (deactivated) admin token
        jdbc.update("update society_member set status = 'DEACTIVATED' where id = ?", admin.member().getId());
        mvc.perform(MockMvcRequestBuilders.get("/api/v1/flat-imports/template").header("Authorization", admin.bearer())).andExpect(status().is4xxClientError());
    }

    @Test
    void downloadHeadersAreFixedNamesNoStoreAndNoSniffAndTheUploadNameNeverComesBack() throws Exception {
        LoggedIn a = admin();
        MvcResult t = mvc.perform(MockMvcRequestBuilders.get("/api/v1/flat-imports/template").header("Authorization", a.bearer())).andExpect(status().isOk()).andReturn();
        MvcResult e = mvc.perform(MockMvcRequestBuilders.get("/api/v1/flats/export").header("Authorization", a.bearer())).andExpect(status().isOk()).andReturn();
        byte[] bad = file(rows(flat("A", "=1+1")), rows());
        String evilName = "x\"; filename*=UTF-8''evil.exe\r\nSet-Cookie: a=b\r\n.xlsx";
        MvcResult ef = mvc.perform(MockMvcRequestBuilders.multipart("/api/v1/flat-imports/error-file").file(new MockMultipartFile("file", evilName, ImportFiles.XLSX, bad))
                .header("Authorization", a.bearer())).andExpect(status().isOk()).andReturn();
        for (MvcResult r : List.of(t, e, ef)) {
            System.out.println("SEC headers " + r.getResponse().getHeader("Content-Disposition") + " | " + r.getResponse().getHeader("Cache-Control") + " | " + r.getResponse().getHeader("X-Content-Type-Options"));
            assertThat(r.getResponse().getContentType()).isEqualTo(ImportFiles.XLSX);
            assertThat(r.getResponse().getHeader("Content-Disposition")).startsWith("attachment;").doesNotContain("evil").doesNotContain("\n");
            assertThat(r.getResponse().getHeader("Cache-Control")).contains("no-store");
            assertThat(r.getResponse().getHeader("X-Content-Type-Options")).isEqualTo("nosniff");
        }
        assertThat(e.getResponse().getHeader("Content-Disposition")).matches("attachment; filename=\"flats-\\d{4}-\\d{2}-\\d{2}\\.xlsx\"");
        assertThat(ef.getResponse().getHeader("Set-Cookie")).isNull();
        // the preview answers the cleaned name, no control character, no path
        MvcResult p = mvc.perform(MockMvcRequestBuilders.multipart("/api/v1/flat-imports/preview").file(new MockMultipartFile("file", "..\\..\\etc\\pass\r\nwd=1.xlsx", ImportFiles.XLSX, bad))
                .header("Authorization", a.bearer())).andExpect(status().isOk()).andReturn();
        String shown = JsonPath.read(p.getResponse().getContentAsString(), "$.fileName");
        System.out.println("SEC preview fileName=[" + shown + "]");
        assertThat(shown).doesNotContain("\r").doesNotContain("\n").doesNotContain("..").doesNotContain("\\");
    }

    @Test
    void theAuditRowKeepsACleanFileNameAndNoPersonalData() throws Exception {
        LoggedIn a = admin();
        String num = mobile();
        byte[] f = file(rows(flat("A", "1")), rows(resident("A", "1", "Owner", null, "Olga Owner", num, "Y", "01-04-2020")));
        String hash = ImportFiles.hashOf(mvc, a, f);
        mvc.perform(MockMvcRequestBuilders.multipart("/api/v1/flat-imports").file(new MockMultipartFile("file", "a\r\nFAKE LOG LINE\u0007 =HYPERLINK(\"x\").xlsx", ImportFiles.XLSX, f))
                .param("fileHash", hash).header("Authorization", a.bearer())).andExpect(status().isOk());
        List<String> rowsText = jdbc.queryForList("select detail::text from audit_log where society_id = ? and action = 'IMPORT'", String.class, a.society().getId());
        assertThat(rowsText).hasSize(1);
        System.out.println("SEC audit " + rowsText.get(0));
        assertThat(rowsText.get(0)).doesNotContain(num).doesNotContain("Olga").doesNotContain("\\n").doesNotContain("\\r").doesNotContain("\\u0007");
        // who and when
        assertThat(jdbc.queryForObject("select count(*) from audit_log where society_id = ? and action = 'IMPORT' and actor is not null and occurred_at is not null", Long.class,
                a.society().getId())).isEqualTo(1);
        // the link audit rows of the import carry no full number
        List<String> all = jdbc.queryForList("select detail::text from audit_log where society_id = ?", String.class, a.society().getId());
        assertThat(String.join("\n", all)).doesNotContain(num);
    }

    @Test
    void aFileCannotGiveAnyoneAnAdminRoleOrAnotherSociety() throws Exception {
        LoggedIn a = admin();
        LoggedIn b = admin();
        for (String relation : List.of("Society Admin", "Admin", "Treasurer", "Committee member", "SOCIETY_ADMIN", "OWNER'; update society_member set roles='x'--")) {
            byte[] f = file(rows(flat("A", "1")), rows(resident("A", "1", relation, null, "Mallory Mal", mobile(), "Y", "01-04-2020")));
            MvcResult r = ImportFiles.preview(mvc, a, f).andReturn();
            System.out.println("SEC relation [" + relation + "] -> " + r.getResponse().getStatus() + " canImport=" + JsonPath.read(r.getResponse().getContentAsString(), "$.canImport"));
            assertThat(JsonPath.<Boolean>read(r.getResponse().getContentAsString(), "$.canImport")).as(relation).isFalse();
        }
        // a good import: the new people hold only resident roles in the society of the caller
        byte[] f = file(rows(flat("A", "1")), rows(resident("A", "1", "Owner", null, "Olga Owner", mobile(), "Y", "01-04-2020")));
        String hash = ImportFiles.hashOf(mvc, a, f);
        ImportFiles.run(mvc, a, f, hash).andExpect(status().isOk());
        List<String> roles = jdbc.queryForList("select array_to_string(roles, chr(44)) from society_member where society_id = ? and id <> ?", String.class, a.society().getId(), a.member().getId());
        System.out.println("SEC roles of new people " + roles);
        assertThat(roles).isNotEmpty().allSatisfy(r -> assertThat(r).containsIgnoringCase("OWNER").doesNotContain("ADMIN").doesNotContain("TREASURER"));
        assertThat(jdbc.queryForObject("select count(*) from society_member where society_id = ?", Long.class, b.society().getId())).isEqualTo(1);
    }

    @Test
    void aNumberOfAnotherSocietyAndANumberOfAnOtherPersonRevealNoNameAndNoSociety() throws Exception {
        LoggedIn a = admin();
        LoggedIn b = admin();
        String num = mobile();
        byte[] inA = file(rows(flat("A", "1")), rows(resident("A", "1", "Owner", null, "Secret Sarita", num, "Y", "01-04-2020")));
        ImportFiles.run(mvc, a, inA, ImportFiles.hashOf(mvc, a, inA)).andExpect(status().isOk());
        byte[] inB = file(rows(flat("B", "9")), rows(resident("B", "9", "Owner", null, "Someone Else", num, "Y", "01-04-2020")));
        MvcResult r = ImportFiles.preview(mvc, b, inB).andReturn();
        String body = r.getResponse().getContentAsString();
        System.out.println("SEC other society number -> " + body);
        assertThat(JsonPath.<Boolean>read(body, "$.canImport")).isFalse();
        assertThat(body).doesNotContain("Secret").doesNotContain("Sarita").doesNotContain(a.society().getId().toString()).doesNotContain(a.society().getName());
        // the error file of B does not carry it either
        byte[] errs = ImportFiles.errorFile(mvc, b, inB).andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
        assertThat(new String(errs, java.nio.charset.StandardCharsets.ISO_8859_1)).doesNotContain("Sarita");
        try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(errs))) {
            for (var row : wb.getSheet("Residents")) {
                for (var c : row) {
                    assertThat(c.toString()).doesNotContain("Sarita");
                }
            }
        }
        // a forced run with the right hash saves nothing in B
        ImportFiles.run(mvc, b, inB, ImportFiles.hashOf(mvc, b, inB)).andExpect(status().isUnprocessableEntity());
    }

    @Test
    void theErrorFileHoldsNoFormulaCellAndEveryDangerousTextIsQuotePrefixed() throws Exception {
        LoggedIn a = admin();
        byte[] f = file(rows(flat("=A", "=1+1"), flat("B", "@SUM(1)")), rows(resident("A", "1", "Owner", null, "=cmd|' /C calc'!A0", "+919999999999", "Y", "01-04-2020"),
                resident("B", "2", "Owner", null, "-2+3", "9999999998", "Y", "01-04-2020")));
        byte[] errs = ImportFiles.errorFile(mvc, a, f).andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
        int dangerous = 0;
        try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(errs))) {
            for (org.apache.poi.ss.usermodel.Sheet s : wb) {
                for (var row : s) {
                    for (var cell : row) {
                        XSSFCell c = (XSSFCell) cell;
                        assertThat(c.getCellType()).as(s.getSheetName() + "!" + c.getAddress()).isNotEqualTo(CellType.FORMULA);
                        if (c.getCellType() == CellType.STRING) {
                            String v = c.getStringCellValue();
                            if (!v.isEmpty() && "=+-@\t\r".indexOf(v.charAt(0)) >= 0) {
                                dangerous++;
                                assertThat(c.getCellStyle().getQuotePrefixed()).as(s.getSheetName() + "!" + c.getAddress() + " [" + v + "]").isTrue();
                            }
                        }
                    }
                }
            }
        }
        System.out.println("SEC error file: dangerous strings found and all quote-prefixed = " + dangerous);
        assertThat(dangerous).isGreaterThanOrEqualTo(3);
    }

    @Test
    void importsOfTwoSocietiesRunAtTheSameTimeAndAnInjectionLikeHashIsRefused() throws Exception {
        LoggedIn a = admin();
        LoggedIn b = admin();
        byte[] fa = file(rows(flat("A", "1")), rows());
        byte[] fb = file(rows(flat("A", "1")), rows());
        String ha = ImportFiles.hashOf(mvc, a, fa);
        String hb = ImportFiles.hashOf(mvc, b, fb);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Callable<Integer> ca = () -> ImportFiles.run(mvc, a, fa, ha).andReturn().getResponse().getStatus();
            Callable<Integer> cb = () -> ImportFiles.run(mvc, b, fb, hb).andReturn().getResponse().getStatus();
            Future<Integer> x = pool.submit(ca);
            Future<Integer> y = pool.submit(cb);
            assertThat(x.get()).isEqualTo(200);
            assertThat(y.get()).isEqualTo(200);
        } finally {
            pool.shutdownNow();
        }
        for (String h : List.of("' or 1=1 --", "%00", "a".repeat(5000), "")) {
            int s = ImportFiles.run(mvc, a, fa, h).andReturn().getResponse().getStatus();
            assertThat(s).as("hash " + h.length()).isBetween(400, 499);
        }
    }

    @Test
    void zipBombIsAnswered400AndTheApiStaysUp() throws Exception {
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        try (java.util.zip.ZipOutputStream zo = new java.util.zip.ZipOutputStream(out)) {
            zo.putNextEntry(new java.util.zip.ZipEntry("xl/big.xml"));
            byte[] chunk = new byte[1024 * 1024]; // zeros: compressible, so the file stays small and below the file size limit
            for (int i = 0; i < 7; i++) {
                zo.write(chunk);
            }
            zo.closeEntry();
        }
        LoggedIn admin = admin();
        mvc.perform(MockMvcRequestBuilders.multipart("/api/v1/flat-imports/preview")
                        .file(new MockMultipartFile("file", "bomb.xlsx", ImportFiles.XLSX, out.toByteArray())).header("Authorization", admin.bearer()))
                .andExpect(status().isBadRequest())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.code").value("IMPORT_FILE_INVALID"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.reason").value("UNPACKED_TOO_LARGE"));
        mvc.perform(MockMvcRequestBuilders.get("/actuator/health")).andExpect(status().isOk());
    }
}
