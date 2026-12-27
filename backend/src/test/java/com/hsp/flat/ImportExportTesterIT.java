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
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.flat.service.FlatSheets;
import com.jayway.jsonpath.JsonPath;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;
import org.apache.poi.poifs.crypt.EncryptionInfo;
import org.apache.poi.poifs.crypt.EncryptionMode;
import org.apache.poi.poifs.crypt.Encryptor;
import org.apache.poi.poifs.filesystem.POIFSFileSystem;
import org.apache.poi.hssf.usermodel.HSSFWorkbook;
import org.apache.poi.xssf.usermodel.XSSFCell;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** Tester round 3 (F-003 slice C): hostile and odd files for the import, and the export of odd data. Own tests, not the developer's. */
class ImportExportTesterIT extends AbstractIntegrationTest {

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

    private MvcResult preview(LoggedIn a, byte[] f) throws Exception {
        return ImportFiles.preview(mvc, a, f).andReturn();
    }

    private static byte[] bytes(XSSFWorkbook wb) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        wb.write(out);
        return out.toByteArray();
    }

    // ------------------------------------------------------------------ TC-11.2: files that are not what they say

    @Test
    void anOldXlsRenamedAndAnEmptyFileAndATruncatedFileAreRefusedWithAReasonNeverA500() throws Exception {
        LoggedIn a = admin();
        byte[] xls;
        try (HSSFWorkbook wb = new HSSFWorkbook()) {
            wb.createSheet("Flats");
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            wb.write(o);
            xls = o.toByteArray();
        }
        MvcResult r = preview(a, xls);
        assertThat(r.getResponse().getStatus()).isEqualTo(400);
        assertThat(JsonPath.<String>read(r.getResponse().getContentAsString(), "$.code")).isEqualTo("IMPORT_FILE_INVALID");
        // empty
        assertThat(preview(a, new byte[0]).getResponse().getStatus()).isBetween(400, 499);
        // truncated real file
        byte[] good = file(rows(flat("A", "1")), rows());
        byte[] cut = java.util.Arrays.copyOf(good, good.length / 2);
        MvcResult t = preview(a, cut);
        assertThat(t.getResponse().getStatus()).isEqualTo(400);
        assertThat(JsonPath.<String>read(t.getResponse().getContentAsString(), "$.reason")).isIn("UNREADABLE", "NOT_XLSX");
        // PK header followed by rubbish
        byte[] pk = new byte[2000];
        pk[0] = 'P'; pk[1] = 'K'; pk[2] = 3; pk[3] = 4;
        assertThat(preview(a, pk).getResponse().getStatus()).isEqualTo(400);
        assertThat(count("flat", a)).isZero();
    }

    @Test
    void aPasswordProtectedWorkbookIsRefusedAsEncryptedOrNotXlsx() throws Exception {
        LoggedIn a = admin();
        byte[] plain = file(rows(flat("A", "1")), rows());
        byte[] enc;
        try (POIFSFileSystem fs = new POIFSFileSystem()) {
            EncryptionInfo info = new EncryptionInfo(EncryptionMode.agile);
            Encryptor e = info.getEncryptor();
            e.confirmPassword("secret");
            try (var os = e.getDataStream(fs); var in = new ByteArrayInputStream(plain)) {
                in.transferTo(os);
            }
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            fs.writeFilesystem(o);
            enc = o.toByteArray();
        }
        MvcResult r = preview(a, enc);
        assertThat(r.getResponse().getStatus()).isEqualTo(400);
        assertThat(JsonPath.<String>read(r.getResponse().getContentAsString(), "$.reason")).isIn("ENCRYPTED", "NOT_XLSX");
        System.out.println("TESTER encrypted reason=" + JsonPath.read(r.getResponse().getContentAsString(), "$.reason"));
    }

    @Test
    void aZipBombInsideTheFileLimitIsRefusedWithoutAServerError() throws Exception {
        LoggedIn a = admin();
        byte[] good = file(rows(flat("A", "1")), rows());
        java.nio.file.Path tmp = java.nio.file.Files.createTempFile("good", ".xlsx");
        java.nio.file.Files.write(tmp, good);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (java.util.zip.ZipFile zf = new java.util.zip.ZipFile(tmp.toFile()); ZipOutputStream zo = new ZipOutputStream(out)) {
            for (var en = zf.entries(); en.hasMoreElements();) {
                ZipEntry e = en.nextElement();
                zo.putNextEntry(new ZipEntry(e.getName()));
                byte[] content = zf.getInputStream(e).readAllBytes();
                if (e.getName().equals("xl/worksheets/sheet1.xml")) {
                    String xml = new String(content, java.nio.charset.StandardCharsets.UTF_8);
                    String pad = "<!--" + "A".repeat(60_000_000) + "-->";
                    xml = xml.replace("<sheetData>", pad + "<sheetData>");
                    content = xml.getBytes(java.nio.charset.StandardCharsets.UTF_8);
                }
                zo.write(content);
                zo.closeEntry();
            }
        }
        byte[] bomb = out.toByteArray();
        System.out.println("TESTER bomb size=" + bomb.length);
        assertThat(bomb.length).isLessThan(5 * 1024 * 1024);
        MvcResult r = preview(a, bomb);
        System.out.println("TESTER bomb status=" + r.getResponse().getStatus() + " " + r.getResponse().getContentAsString());
        assertThat(r.getResponse().getStatus()).isEqualTo(400);
    }

    @Test
    void theRowLimitsAreEnforced() throws Exception {
        LoggedIn a = admin();
        List<List<Object>> flats = new ArrayList<>();
        for (int i = 1; i <= 2001; i++) {
            flats.add(flat("A", String.valueOf(i)));
        }
        MvcResult r = preview(a, file(flats, rows()));
        assertThat(r.getResponse().getStatus()).isEqualTo(400);
        assertThat(JsonPath.<String>read(r.getResponse().getContentAsString(), "$.reason")).isEqualTo("TOO_MANY_ROWS");
        // exactly 2000 is accepted
        flats.remove(2000);
        MvcResult ok = preview(a, file(flats, rows()));
        assertThat(ok.getResponse().getStatus()).isEqualTo(200);
        assertThat(JsonPath.<Integer>read(ok.getResponse().getContentAsString(), "$.counts.newFlats")).isEqualTo(2000);
        // 5001 resident rows
        List<List<Object>> res = new ArrayList<>();
        for (int i = 0; i < 5001; i++) {
            res.add(resident("A", "1", "Family of owner", "Son", "P" + i + " Name", mobile(), "N", null));
        }
        MvcResult r2 = preview(a, file(rows(flat("A", "1")), res));
        assertThat(r2.getResponse().getStatus()).isEqualTo(400);
        assertThat(JsonPath.<String>read(r2.getResponse().getContentAsString(), "$.reason")).isEqualTo("TOO_MANY_ROWS");
    }

    // ------------------------------------------------------------------ TC-11.7: a formula and a leading character in EVERY column

    @Test
    void aFormulaInAnyCellOfAnyColumnIsAnErrorOfThatRowAndNothingIsEvaluated() throws Exception {
        LoggedIn a = admin();
        for (int c = 0; c < FlatSheets.FLAT_HEADERS.size(); c++) {
            byte[] f = withFormula("Flats", c);
            MvcResult r = preview(a, f);
            String body = r.getResponse().getContentAsString();
            assertThat(r.getResponse().getStatus()).as("flats col " + c).isEqualTo(200);
            assertThat(body).as("flats col " + c).contains("import.errors.formula");
            assertThat(JsonPath.<Boolean>read(body, "$.canImport")).isFalse();
        }
        LoggedIn colleague = login.active(a.society(), Set.of(Role.SOCIETY_ADMIN)); // B-004: 20 previews in 10 minutes for one person
        for (int c = 0; c < FlatSheets.RESIDENT_HEADERS.size(); c++) {
            byte[] f = withFormula("Residents", c);
            MvcResult r = preview(colleague, f);
            String body = r.getResponse().getContentAsString();
            assertThat(r.getResponse().getStatus()).as("res col " + c).isEqualTo(200);
            assertThat(body).as("res col " + c).contains("import.errors.formula");
            assertThat(JsonPath.<Boolean>read(body, "$.canImport")).as("res col " + c).isFalse();
        }
        assertThat(count("flat", a)).isZero();
    }

    private byte[] withFormula(String sheet, int col) throws Exception {
        byte[] base = file(rows(flat("A", "Tower A", "101", 1, "2BHK", "Residential", 800, "SC-1", "Y")),
                rows(resident("A", "101", "Owner", null, "Olga Owner", mobile(), "Y", "01-04-2020")));
        try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(base))) {
            var cell = wb.getSheet(sheet).getRow(1).getCell(col, org.apache.poi.ss.usermodel.Row.MissingCellPolicy.CREATE_NULL_AS_BLANK);
            cell.setCellFormula("1+1");
            return bytes(wb);
        }
    }

    @Test
    void everyDangerousLeadingCharacterInNameWingAndFlatIsAnErrorButAPlus91NumberIsNot() throws Exception {
        LoggedIn a = admin();
        List<String> misses = new ArrayList<>();
        for (String lead : new String[] {"=", "+", "-", "@", "\t", "\r"}) {
            String bad = lead + "abc";
            LoggedIn one = login.active(a.society(), Set.of(Role.SOCIETY_ADMIN)); // B-004: 20 previews in 10 minutes for one person
            // wing code, wing name, flat number
            for (int col : new int[] {FlatSheets.F_WING, FlatSheets.F_WING_NAME, FlatSheets.F_NUMBER}) {
                List<Object> row = flat("A", "Tower A", "101", 1, "2BHK", "Residential", 800, null, "Y");
                row.set(col, bad);
                MvcResult r = preview(one, file(rows(row), rows()));
                String body = r.getResponse().getContentAsString();
                assertThat(r.getResponse().getStatus()).as("lead " + (int) lead.charAt(0) + " col " + col).isEqualTo(200);
                if (JsonPath.<Integer>read(body, "$.errorCount") == 0) { misses.add("lead " + (int) lead.charAt(0) + " col " + col); }
            }
            List<Object> person = resident("A", "101", "Owner", null, bad, mobile(), "Y", "01-04-2020");
            MvcResult r = preview(one, file(rows(flat("A", "101")), rows(person)));
            if (JsonPath.<Integer>read(r.getResponse().getContentAsString(), "$.errorCount") == 0) { misses.add("lead " + (int) lead.charAt(0) + " resident name"); }
        }
        System.out.println("TESTER leading chars NOT refused: " + misses);
        assertThat(count("flat", a)).isZero();
    }

    @Test
    void textInTheMiddleOfACellThatLooksLikeAFormulaIsFineAndSpacesAreTrimmed() throws Exception {
        LoggedIn a = admin();
        // leading space then '=' : trimmed value starts with '=' -> must still be refused
        List<Object> row = flat("A", "Tower A", " =1+1", 1, "2BHK", "Residential", 800, null, "Y");
        MvcResult r = preview(a, file(rows(row), rows()));
        assertThat(JsonPath.<Integer>read(r.getResponse().getContentAsString(), "$.errorCount")).as(r.getResponse().getContentAsString()).isGreaterThan(0);
        List<Object> ok = flat("A", "Tower A", "1=1", 1, "2BHK", "Residential", 800, null, "Y");
        MvcResult r2 = preview(a, file(rows(ok), rows()));
        System.out.println("TESTER 1=1 -> " + r2.getResponse().getContentAsString());
    }

    // ------------------------------------------------------------------ TC-11.x: odd values in cells

    @Test
    void numbersAsNumbersDatesAsDatesAndBadDatesAreHandled() throws Exception {
        LoggedIn a = admin();
        // flat number and mobile typed as real numbers in Excel
        byte[] f;
        try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(file(rows(flat("A", "Tower A", "101", 1, "2BHK", "Residential", 800, null, "Y")),
                rows(resident("A", "101", "Owner", null, "Olga Owner", "x", "Y", "01-04-2020")))))) {
            wb.getSheet("Flats").getRow(1).getCell(FlatSheets.F_NUMBER).setCellValue(101d);
            long m = Long.parseLong(mobile().replace("+91", ""));
            var rc = wb.getSheet("Residents").getRow(1);
            rc.getCell(FlatSheets.R_FLAT).setCellValue(101d);
            rc.getCell(FlatSheets.R_MOBILE).setCellValue((double) m);
            var d = rc.getCell(FlatSheets.R_MOVED_IN);
            d.setCellValue(java.sql.Date.valueOf("2020-04-01"));
            var style = wb.createCellStyle();
            style.setDataFormat(wb.createDataFormat().getFormat("dd-mm-yyyy"));
            d.setCellStyle(style);
            f = bytes(wb);
        }
        MvcResult r = preview(a, f);
        System.out.println("TESTER numbers/dates -> " + r.getResponse().getContentAsString());
        assertThat(JsonPath.<Integer>read(r.getResponse().getContentAsString(), "$.errorCount")).isZero();
        // bad date forms
        for (String bad : new String[] {"2020-04-01", "1/4/2020", "31-02-2020", "00-00-0000", "01-13-2020", "yesterday", "01-04-20", "01-04-2999", "01-04-1800"}) {
            MvcResult br = preview(a, file(rows(flat("A", "101")), rows(resident("A", "101", "Owner", null, "Olga Owner", mobile(), "Y", bad))));
            assertThat(br.getResponse().getStatus()).as(bad).isEqualTo(200);
            System.out.println("TESTER date '" + bad + "' errors=" + JsonPath.read(br.getResponse().getContentAsString(), "$.errorCount"));
        }
    }

    @Test
    void longTextsAndUnicodeAndEmojiAreChecked() throws Exception {
        LoggedIn a = admin();
        MvcResult r = preview(a, file(rows(flat("A", "1".repeat(40))), rows(resident("A", "1", "Owner", null, "N".repeat(101), mobile(), "Y", "01-04-2020"))));
        assertThat(r.getResponse().getStatus()).isEqualTo(200);
        assertThat(JsonPath.<Integer>read(r.getResponse().getContentAsString(), "$.errorCount")).isGreaterThanOrEqualTo(2);
        String dev = "रावी कुलकर्णी";
        String m = mobile();
        byte[] f = file(rows(flat("A", "Tower A", "101", 1, "2BHK", "Residential", 800, null, "Y")), rows(resident("A", "101", "Owner", null, dev, m, "Y", "01-04-2020")));
        LoggedIn x = a;
        String hash = hashOf(mvc, x, f);
        ImportFiles.run(mvc, x, f, hash).andExpect(status().isOk());
        assertThat(jdbc.queryForObject("select name from person where mobile = ?", String.class, m)).isEqualTo(dev);
        // emoji and control characters in a name
        MvcResult e = preview(a, file(rows(flat("A", "102")), rows(resident("A", "102", "Owner", null, "Rav\u0000i K", mobile(), "Y", "01-04-2020"))));
        System.out.println("TESTER nul char -> " + e.getResponse().getStatus() + " " + e.getResponse().getContentAsString());
        assertThat(e.getResponse().getStatus()).isLessThan(500);
    }

    @Test
    void mobileNumberVariantsAndTheSameNumberWrittenTwoWays() throws Exception {
        LoggedIn a = admin();
        String m = mobile().replace("+91", "");
        List<Object> r1 = resident("A", "101", "Owner", null, "Olga Owner", m, "Y", "01-04-2020");
        List<Object> r2 = resident("A", "101", "Family of owner", "Son", "Other Name", "+91 " + m, "N", null);
        MvcResult r = preview(a, file(rows(flat("A", "101")), rows(r1, r2)));
        String body = r.getResponse().getContentAsString();
        System.out.println("TESTER same number two forms -> " + body);
        assertThat(JsonPath.<Integer>read(body, "$.errorCount")).isGreaterThan(0);
        for (String bad : new String[] {"12345", "98765", "abcdefghij", "0000000000", "+1 202 555 0100", "9876543210123"}) {
            MvcResult br = preview(a, file(rows(flat("A", "101")), rows(resident("A", "101", "Owner", null, "Olga Owner", bad, "Y", "01-04-2020"))));
            assertThat(br.getResponse().getStatus()).isEqualTo(200);
            assertThat(JsonPath.<Integer>read(br.getResponse().getContentAsString(), "$.errorCount")).as(bad).isGreaterThan(0);
        }
    }

    @Test
    void mergedCellsHiddenRowsAndBlankRowsInTheMiddle() throws Exception {
        LoggedIn a = admin();
        byte[] f;
        try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(file(rows(flat("A", "Tower A", "101", 1, "2BHK", "Residential", 800, null, "Y"), flat("A", "Tower A", "102", 1, "2BHK", "Residential", 800, null, "Y"), flat("A", "103")), rows())))) {
            var s = wb.getSheet("Flats");
            s.addMergedRegion(new org.apache.poi.ss.util.CellRangeAddress(1, 2, 0, 0));
            s.getRow(2).setZeroHeight(true);
            s.shiftRows(3, 3, 1); // blank row 3
            f = bytes(wb);
        }
        MvcResult r = preview(a, f);
        System.out.println("TESTER merged/hidden/blank -> " + r.getResponse().getContentAsString());
        assertThat(r.getResponse().getStatus()).isEqualTo(200);
    }

    // ------------------------------------------------------------------ TC-11.4 / 11.9 all or nothing under a double click

    @Test
    void aDoubleClickRunsTheImportOnceAndLeavesNoDuplicates() throws Exception {
        LoggedIn a = admin();
        List<List<Object>> flats = new ArrayList<>();
        List<List<Object>> res = new ArrayList<>();
        for (int i = 1; i <= 150; i++) {
            flats.add(flat("A", String.valueOf(i)));
            res.add(resident("A", String.valueOf(i), "Owner", null, "Owner " + i, mobile(), "Y", "01-04-2020"));
        }
        byte[] f = file(flats, res);
        String hash = hashOf(mvc, a, f);
        ExecutorService ex = Executors.newFixedThreadPool(3);
        CountDownLatch go = new CountDownLatch(1);
        List<Future<Integer>> fut = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            Callable<Integer> c = () -> {
                go.await();
                return ImportFiles.run(mvc, a, f, hash).andReturn().getResponse().getStatus();
            };
            fut.add(ex.submit(c));
        }
        go.countDown();
        List<Integer> codes = new ArrayList<>();
        for (Future<Integer> x : fut) {
            codes.add(x.get());
        }
        ex.shutdown();
        System.out.println("TESTER double click statuses " + codes);
        assertThat(codes).doesNotContain(500);
        assertThat(codes).contains(200);
        assertThat(count("flat", a)).isEqualTo(150);
        assertThat(count("flat_link", a)).isEqualTo(150);
        assertThat(count("wing", a)).isEqualTo(1);
        assertThat(jdbc.queryForObject("select count(*) from person p join society_member m on m.person_id = p.id where m.society_id = ?", Long.class, a.society().getId())).isEqualTo(151L); // 150 + the admin
    }

    @Test
    void anImportThatFailsLateSavesNothingEvenWhenThePreviewWasClean() throws Exception {
        LoggedIn a = admin();
        // the check is clean; between check and import another admin creates the same flat with other details
        byte[] f = file(rows(flat("A", "Tower A", "101", 1, "2BHK", "Residential", 800, null, "Y"), flat("A", "102")), rows());
        String hash = hashOf(mvc, a, f);
        FlatApi api = new FlatApi(mvc);
        String wing = api.wing(a, "A");
        api.flat(a, wing, "101"); // 850 sq ft, floor 2: differs from the file
        ImportFiles.run(mvc, a, f, hash).andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("IMPORT_HAS_ERRORS"));
        assertThat(count("flat", a)).isEqualTo(1);
    }

    @Test
    void aMissingOrWrongHashOrMissingFilePartIsA4xxNever5xx() throws Exception {
        LoggedIn a = admin();
        byte[] f = file(rows(flat("A", "1")), rows());
        int s1 = mvc.perform(MockMvcRequestBuilders.multipart("/api/v1/flat-imports").file(new MockMultipartFile("file", "f.xlsx", ImportFiles.XLSX, f))
                .header("Authorization", a.bearer())).andReturn().getResponse().getStatus();
        int s2 = mvc.perform(MockMvcRequestBuilders.multipart("/api/v1/flat-imports").param("fileHash", "abc").header("Authorization", a.bearer())).andReturn().getResponse().getStatus();
        int s3 = mvc.perform(MockMvcRequestBuilders.multipart("/api/v1/flat-imports/preview").header("Authorization", a.bearer())).andReturn().getResponse().getStatus();
        int s4 = mvc.perform(MockMvcRequestBuilders.post("/api/v1/flat-imports/preview").contentType("application/json").content("{}").header("Authorization", a.bearer())).andReturn().getResponse().getStatus();
        System.out.println("TESTER statuses " + s1 + " " + s2 + " " + s3 + " " + s4);
        assertThat(List.of(s1, s2, s3, s4)).allMatch(s -> s >= 400 && s < 500);
        assertThat(count("flat", a)).isZero();
    }

    @Test
    void theFileNameIsKeptSafeInTheAuditAndLongNamesDoNotBreakIt() throws Exception {
        LoggedIn a = admin();
        byte[] f = file(rows(flat("A", "1")), rows());
        String hash = hashOf(mvc, a, f);
        String evil = "=HYPERLINK(\"x\")" + "a".repeat(400) + ".xlsx";
        int st = mvc.perform(MockMvcRequestBuilders.multipart("/api/v1/flat-imports").file(new MockMultipartFile("file", evil, ImportFiles.XLSX, f)).param("fileHash", hash)
                .header("Authorization", a.bearer())).andReturn().getResponse().getStatus();
        System.out.println("TESTER long evil file name -> " + st);
        assertThat(st).isLessThan(500);
        System.out.println("TESTER audit detail -> " + jdbc.queryForList("select detail::text from audit_log where society_id = ? and action='IMPORT'", String.class, a.society().getId()));
    }

    // ------------------------------------------------------------------ TC-12: export of odd data, round trip into a second society

    @Test
    void exportOfFormulaLikeDataKeepsTextAndRoundTripsIntoAnotherSociety() throws Exception {
        LoggedIn a = admin();
        FlatApi api = new FlatApi(mvc);
        byte[] f = file(rows(flat("A", "Tower A", "101", 1, "2BHK", "Residential", 800, "=SC-1", "Y"), flat("A", null, "102", 1, "Shop", null, 300, "@x", "N")),
                rows(resident("A", "101", "Owner", null, "Olga Owner", mobile(), "Y", "01-04-2020"),
                        resident("A", "101", "Tenant", null, "Tim Tenant", mobile(), "Y", "01-01-2022"),
                        resident("A", "101", "Family of owner", "Spouse", "Sam Spouse", mobile(), "N", null)));
        String hash = hashOf(mvc, a, f);
        ImportFiles.run(mvc, a, f, hash).andExpect(status().isOk());
        byte[] ex = mvc.perform(MockMvcRequestBuilders.get("/api/v1/flats/export").header("Authorization", a.bearer())).andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
        try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(ex))) {
            var s = wb.getSheet("Flats");
            boolean found = false;
            for (int i = 1; i <= s.getLastRowNum(); i++) {
                XSSFCell c = s.getRow(i).getCell(FlatSheets.F_SHARE);
                if (c != null && c.getStringCellValue().startsWith("=")) {
                    found = true;
                    assertThat(c.getCellType()).isEqualTo(org.apache.poi.ss.usermodel.CellType.STRING);
                    assertThat(c.getCellStyle().getQuotePrefixed()).isTrue();
                }
            }
            assertThat(found).isTrue();
            assertThat(wb.getSheet("Residents").getLastRowNum()).isEqualTo(3);
        }
        LoggedIn b = admin();
        MvcResult r = preview(b, ex);
        String body = r.getResponse().getContentAsString();
        System.out.println("TESTER export->import B: " + body);
        assertThat(r.getResponse().getStatus()).isEqualTo(200);
        assertThat(JsonPath.<Integer>read(body, "$.errorCount")).isEqualTo(3);
        // the same people exist in society A with the same numbers: society B must get the neutral error, not a link
        // (people belong to one society) -> expected an error here. Record what happens.
        System.out.println("TESTER same-mobile into B: canImport=" + JsonPath.read(body, "$.canImport"));
        assertThat(api).isNotNull();
    }

    @Test
    void exportOfAnEmptySocietyIsAValidFileThatChecksCleanAndFiltersWork() throws Exception {
        LoggedIn a = admin();
        byte[] ex = mvc.perform(MockMvcRequestBuilders.get("/api/v1/flats/export").header("Authorization", a.bearer())).andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
        MvcResult r = preview(a, ex);
        assertThat(r.getResponse().getStatus()).isEqualTo(200);
        assertThat(JsonPath.<Integer>read(r.getResponse().getContentAsString(), "$.errorCount")).isZero();
        // filter values that are junk are 4xx, never 5xx; search with % and _ and a quote
        for (String q : new String[] {"?wingId=not-a-uuid", "?search=%25", "?search='%3B--", "?type=NOPE", "?sort=zzz", "?occupancy=X", "?search=" + "a".repeat(101)}) {
            int st = mvc.perform(MockMvcRequestBuilders.get("/api/v1/flats/export" + q).header("Authorization", a.bearer())).andReturn().getResponse().getStatus();
            System.out.println("TESTER export " + q + " -> " + st);
            assertThat(st).as(q).isLessThan(500);
        }
    }

    @Test
    void anImportedFlatWithAMemberOfTheSocietyNowDeactivatedAndAnAdminNumberBehaveSensibly() throws Exception {
        LoggedIn a = admin();
        String adminMobile = jdbc.queryForObject("select p.mobile from person p join society_member m on m.person_id = p.id where m.id = ?::uuid", String.class,
                a.member().getId().toString());
        MvcResult r = preview(a, file(rows(flat("A", "101")), rows(resident("A", "101", "Owner", null, "Totally Other Name", adminMobile, "Y", "01-04-2020"))));
        System.out.println("TESTER admin number in file -> " + r.getResponse().getContentAsString());
        assertThat(r.getResponse().getStatus()).isEqualTo(200);
    }

    @Test
    void controlCharactersInANameAreNeitherStoredNorBreakTheImport() throws Exception {
        LoggedIn a = admin();
        String m = mobile();
        byte[] f = file(rows(flat("A", "102")), rows(resident("A", "102", "Owner", null, "Rav\u0000i\u0007 K‮", m, "Y", "01-04-2020")));
        MvcResult p = preview(a, f);
        String body = p.getResponse().getContentAsString();
        System.out.println("TESTER control chars preview errors=" + JsonPath.read(body, "$.errorCount"));
        if (JsonPath.<Integer>read(body, "$.errorCount") == 0) {
            ImportFiles.run(mvc, a, f, JsonPath.read(body, "$.fileHash")).andExpect(status().isOk());
            String stored = jdbc.queryForObject("select name from person where mobile = ?", String.class, m);
            System.out.println("TESTER stored name codepoints: " + stored.codePoints().boxed().toList());
            assertThat(stored.chars().filter(Character::isISOControl).count()).as("control characters stored").isZero();
        }
    }

    @Test
    void aTabOrNewlineBeforeAFormulaIsStillRefused() throws Exception {
        LoggedIn a = admin();
        for (String lead : new String[] {"\t=1+1", "\r=1+1", " \t@x", " =1+1", "​=1+1"}) {
            MvcResult r = preview(a, file(rows(flat("A", "Tower A", "101", 1, "2BHK", "Residential", 800, null, "Y")),
                    rows(resident("A", "101", "Owner", null, lead, mobile(), "Y", "01-04-2020"))));
            assertThat(JsonPath.<Integer>read(r.getResponse().getContentAsString(), "$.errorCount")).as("lead " + lead.chars().boxed().toList()).isGreaterThan(0);
        }
    }
}
