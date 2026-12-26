package com.hsp.report;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.pdf.PdfSafety;
import com.hsp.common.pdf.PdfText;
import com.hsp.common.security.Role;
import com.hsp.common.spreadsheet.HarmlessCellsCheck;
import com.hsp.common.testsupport.ResidentApiSupport;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.people.entity.MemberStatus;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** F-012 T-20 (US-6, US-8, US-9): the dues list as a file, against the list the screen gets at the same moment. */
class DuesExportIT extends ReportSupport {

    private static final LocalDate DAY = LocalDate.of(2026, 12, 26);
    private static final String LIST = "/api/v1/dues";
    private static final String NOTE = "Whether a member is a defaulter under your bye-laws is for the committee to decide.";

    /** Wing D "Block D" with {@code n} flats; each owes its number in rupees and ten paise since {@code due}. */
    private void flatsWithDues(int n, LocalDate due) {
        UUID wing = UUID.randomUUID();
        owner.update("insert into wing (id, society_id, created_at, created_by, updated_at, updated_by, code, name) values (?, ?, now(), 'test', now(), 'test', 'D', 'Block D')", wing, societyId());
        owner.update("insert into flat (id, society_id, created_at, created_by, updated_at, updated_by, wing_id, number, floor, type, use, area, owner_lives_here)"
                + " select gen_random_uuid(), ?, now(), 'test', now(), 'test', ?, lpad(g::text, 4, '0'), 1, 'TWO_BHK', 'RESIDENTIAL', 850.00, true from generate_series(1, ?) g", societyId(), wing, n);
        owner.update("insert into opening_balance (id, society_id, created_at, created_by, updated_at, updated_by, flat_id, kind, amount)"
                + " select gen_random_uuid(), society_id, now(), 'test', now(), 'test', id, 'DUES', number::int + 0.10 from flat where society_id = ?", societyId());
        owner.update("insert into flat_due (id, society_id, created_at, created_by, updated_at, updated_by, flat_id, kind, opening_balance_id, due_date, charges, outstanding)"
                + " select gen_random_uuid(), society_id, now(), 'test', now(), 'test', flat_id, 'OPENING', id, ?, amount, amount from opening_balance where society_id = ?", due, societyId());
    }

    private void ownerOf(String number, String name) {
        var member = login.member(admin.society(), TestLogin.randomMobile(), name, Set.of(Role.OWNER), MemberStatus.ACTIVE);
        UUID flat = owner.queryForObject("select id from flat where society_id = ? and number = ?", UUID.class, societyId(), number);
        ResidentApiSupport.newLink(new LoggedIn(admin.society(), null, member, null, null), flat, "OWNER", null);
    }

    private void start(int flats) {
        emptySociety();
        day(DAY);
        flatsWithDues(flats, DAY.minusDays(10));
    }

    private static List<String> column(byte[] xlsx, int column) {
        List<List<Object>> rows = HarmlessCellsCheck.rows(xlsx);
        int head = rows.indexOf(rows.stream().filter(r -> !r.isEmpty() && "Flat".equals(r.getFirst())).findFirst().orElseThrow());
        return rows.stream().skip(head + 1).takeWhile(r -> !r.isEmpty()).map(r -> String.valueOf(r.get(column))).toList();
    }

    /** AC-8.3, AC-8.7: all rows and not a page, the order of the list, its summary, and an address with a page changes nothing. */
    @Test
    void everyRowOfTheListInItsOrder() throws Exception {
        start(120);
        ownerOf("0120", "Asha Patil");
        String list = json(LIST, "sort", "totalDues,desc", "size", 100);
        byte[] xlsx = file(admin, "HSP-dues-2026-12-26.xlsx", DUES_FILE, "xlsx", "sort", "totalDues,desc", "page", 5, "size", 1000);
        List<String> labels = column(xlsx, 0);
        assertThat(labels).hasSize(120).startsWith("D-0120", "D-0119").endsWith("D-0001");
        assertThat(labels.subList(0, 100)).isEqualTo(at(list, "$.items[*].flatLabel"));
        assertThat(HarmlessCellsCheck.row(xlsx, "D-0120").subList(0, 2)).containsExactly("Block D", "Asha Patil");
        assertThat(HarmlessCellsCheck.row(xlsx, "D-0120").subList(2, 8).stream().map(v -> v instanceof BigDecimal b ? b.stripTrailingZeros().toPlainString() : String.valueOf(v)).toList())
                .containsExactly("120.1", "0", "120.1", "120.1", "2026-12-16", "10");
        assertThat(((BigDecimal) HarmlessCellsCheck.row(xlsx, "Number of flats").getFirst()).intValueExact()).isEqualTo(120).isEqualTo((int) at(list, "$.totalItems"));
        assertThat((BigDecimal) HarmlessCellsCheck.row(xlsx, "Total dues").getFirst()).isEqualByComparingTo(text(list, "$.totalDues")).isEqualByComparingTo("7272.00");
        assertThat((BigDecimal) HarmlessCellsCheck.row(xlsx, "Total overdue").getFirst()).isEqualByComparingTo(text(list, "$.totalOverdue"));
        assertThat(HarmlessCellsCheck.rows(xlsx).subList(1, 3)).containsExactly(List.of("Dues list"), List.of("As on 26-Dec-2026"));
        byte[] pdf = file(admin, "HSP-dues-2026-12-26.pdf", DUES_FILE, "pdf", "sort", "flatLabel,asc");
        assertThat(PdfText.of(pdf)).contains("D-0120 Block D Asha Patil ₹120.10 ₹0.00 ₹120.10 ₹120.10 16-Dec-2026 10").contains("Total dues ₹7,272.00").doesNotContain(NOTE)
                .contains("Names in scripts other than Latin and Devanagari appear as ? in this PDF. The Excel file shows them.");
        for (int p = 1; p <= PdfText.pages(pdf); p++) {
            assertThat(PdfText.page(pdf, p)).contains("Dues list").contains("As on 26-Dec-2026").contains("Page " + p + " of " + PdfText.pages(pdf));
        }
        assertThat(PdfSafety.problems(pdf)).isEmpty();
    }

    /** AC-6.4, AC-8.7, AC-11.3. */
    @Test
    void theDefaultersListNamesItsFiltersAndWhoDecides() throws Exception {
        start(3);
        String wing = owner.queryForObject("select id::text from wing where society_id = ?", String.class, societyId());
        byte[] xlsx = file(admin, "HSP-overdue-dues-2026-12-26.xlsx", DUES_FILE, "xlsx", "overdueOnly", true, "band", "D1_30", "wingId", wing, "search", "0002", "sort", "totalDues,desc");
        assertThat(HarmlessCellsCheck.rows(xlsx).get(1)).containsExactly("Overdue dues (defaulters list)");
        assertThat(HarmlessCellsCheck.text(xlsx)).contains(NOTE);
        assertThat(HarmlessCellsCheck.row(xlsx, "Overdue only")).containsExactly("Yes");
        assertThat(HarmlessCellsCheck.row(xlsx, "Days overdue")).containsExactly("1 to 30 days");
        assertThat(HarmlessCellsCheck.row(xlsx, "Search")).containsExactly("0002");
        assertThat(column(xlsx, 0)).containsExactly("D-0002");
        assertThat(PdfText.of(file(admin, "HSP-overdue-dues-2026-12-26.pdf", DUES_FILE, "pdf", "band", "D1_30"))).contains("Overdue dues (defaulters list)").contains(NOTE).contains("Days overdue 1 to 30 days");
        assertThat(exports().getFirst()).contains("\"band\": \"D1_30\"").contains("\"searchUsed\": true").contains(wing).contains("totalDues,desc").contains("\"rows\": 1").doesNotContain("0002");
    }

    @Test
    void theAdvances() throws Exception {
        emptySociety();
        day(DAY);
        String flat = api.flat(admin, api.wing(admin, "V"), "1");
        openings(DAY.minusDays(1), opening(flat, null, "500.50"));
        byte[] xlsx = file(admin, "HSP-advances-2026-12-26.xlsx", DUES_FILE, "xlsx", "view", "ADVANCE");
        assertThat(HarmlessCellsCheck.row(xlsx, "Flat")).containsExactly("Wing", "Primary owner", "Advance");
        assertThat((BigDecimal) HarmlessCellsCheck.row(xlsx, "Total advance").getFirst()).isEqualByComparingTo("500.50").isEqualByComparingTo(text(json(LIST, "view", "ADVANCE"), "$.totalAdvance"));
    }

    /** AC-8.8. */
    @Test
    void withoutAMatchTheFileHasTheHeadingsAndSaysSo() throws Exception {
        start(2);
        byte[] xlsx = file(admin, "HSP-dues-", DUES_FILE, "xlsx", "search", "nobody");
        assertThat(HarmlessCellsCheck.text(xlsx)).contains("Primary owner").contains("No rows match");
        assertThat(PdfText.of(file(admin, "HSP-dues-", DUES_FILE, "pdf", "wingId", UUID.randomUUID()))).contains("Primary owner").contains("No rows match").contains("Wing Unknown wing");
    }

    /** AC-9.5: 2,000 flats fit, one more does not, and the Excel file has them all. */
    @Test
    void aPdfHasAtMost2000Rows() throws Exception {
        start(2_001);
        call(admin, DUES_FILE, "format", "pdf").andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("EXPORT_TOO_LARGE")).andExpect(jsonPath("$.reason").value("PDF_ROWS"))
                .andExpect(jsonPath("$.limit").value(2_000)).andExpect(jsonPath("$.detail").value("This list is too long for a PDF. Use Excel."));
        assertThat(exports()).isEmpty();
        assertThat(column(file(admin, "HSP-dues-", DUES_FILE, "xlsx"), 0)).hasSize(2_001);
        owner.update("delete from flat_due where flat_id = (select id from flat where society_id = ? and number = '2001')", societyId());
        byte[] pdf = file(admin, "HSP-dues-", DUES_FILE, "pdf", "sort", "flatLabel,asc");
        assertThat(PdfText.of(pdf)).contains("D-2000 Block D");
        int pages = PdfText.pages(pdf);
        for (int page : new int[] {1, 2, pages / 2, pages - 1}) { // AC-9.4: the headings again on every page, and each row whole
            assertThat(PdfText.page(pdf, page)).contains("Primary owner").contains("Oldest due date").containsPattern("D-\\d{4} Block D ₹[\\d,.]+ ₹0\\.00 ₹[\\d,.]+ ₹[\\d,.]+ 16-Dec-2026 10");
        }
    }

    /** AC-9.3, AC-9.6, AC-11.1, E-13, E-14. */
    @Test
    void whatPeopleTypedIsShownAsTextAndDoesNothing() throws Exception {
        start(6);
        ownerOf("0001", "आशा पाटील");
        ownerOf("0002", "முருகன்");
        ownerOf("0003", "<b>Asha</b>");
        ownerOf("0004", "<img src=http://example.com/x.png>");
        ownerOf("0005", "=1+1");
        owner.update("update wing set name = '@SUM(A1)' where society_id = ?", societyId());
        byte[] xlsx = file(admin, "HSP-dues-", DUES_FILE, "xlsx", "sort", "flatLabel,asc");
        assertThat(column(xlsx, 2).subList(0, 5)).containsExactly("आशा पाटील", "முருகன்", "<b>Asha</b>", "<img src=http://example.com/x.png>", "=1+1");
        assertThat(HarmlessCellsCheck.dangerousTexts(xlsx)).hasSize(7).containsOnly("=1+1", "@SUM(A1)");
        byte[] pdf = file(admin, "HSP-dues-", DUES_FILE, "pdf", "sort", "flatLabel,asc");
        assertThat(PdfText.of(pdf).replace(" ", "")).contains("<b>Asha</b>").contains("<imgsrc=http://example.com/x.png>").contains("=1+1").contains("?").doesNotContain("முருகன்");
        assertThat(PdfSafety.problems(pdf)).isEmpty();
    }

    /** AC-8.4: with owners who have a mobile number and an e-mail address, the file has neither. */
    @Test
    void noNumberAndNoAddressOfAPerson() throws Exception {
        start(1);
        ownerOf("0001", "Asha Patil");
        List<String> mobiles = owner.queryForList("select mobile from person p join society_member m on m.person_id = p.id where m.society_id = ?", String.class, societyId());
        assertThat(mobiles).isNotEmpty();
        String all = Stream.of(HarmlessCellsCheck.text(file(admin, "HSP-", DUES_FILE, "xlsx")), PdfText.of(file(admin, "HSP-", DUES_FILE, "pdf"))).collect(Collectors.joining());
        assertThat(all).contains("Asha Patil").doesNotContain("@");
        mobiles.forEach(m -> assertThat(all).doesNotContain(m).doesNotContain(m.substring(Math.max(0, m.length() - 10))));
    }

    /** AC-8.4: a co-owner, a tenant and a family member of a flat are not named in its row, nor anywhere else in the file. */
    @Test
    void onlyThePrimaryOwnerIsNamed() throws Exception {
        start(1);
        ownerOf("0001", "Asha Patil");
        UUID flat = owner.queryForObject("select id from flat where society_id = ?", UUID.class, societyId());
        for (var other : List.of(List.of("OWNER", "Coowner Rao"), List.of("TENANT", "Tenant Shah"), List.of("FAMILY", "Family Joshi"))) {
            var member = login.member(admin.society(), TestLogin.randomMobile(), other.get(1), Set.of(Role.OWNER), MemberStatus.ACTIVE);
            ResidentApiSupport.newLink(new LoggedIn(admin.society(), null, member, null, null), flat, other.getFirst(), DAY.minusDays(20));
        }
        owner.update("update flat_link set is_primary = (member_id in (select m.id from society_member m join person p on p.id = m.person_id where p.name = 'Asha Patil')) where flat_id = ?", flat);
        assertThat(owner.queryForObject("select count(*) from flat_link where flat_id = ?", Integer.class, flat)).isEqualTo(4);
        for (String all : List.of(HarmlessCellsCheck.text(file(admin, "HSP-", DUES_FILE, "xlsx")), PdfText.of(file(admin, "HSP-", DUES_FILE, "pdf")))) {
            assertThat(all).contains("Asha Patil").doesNotContain("Coowner").doesNotContain("Tenant Shah").doesNotContain("Family Joshi");
        }
    }

    /** AC-8.9: somebody who reads HSP in Hindi or Marathi gets the labels in English and the names as they were typed. */
    @Test
    void theLabelsAreEnglishWhateverTheLanguageIs() throws Exception {
        start(1);
        ownerOf("0001", "आशा पाटील");
        for (String language : List.of("hi", "mr")) {
            owner.update("update person set language = ? where id = ?", language, admin.person().getId());
            for (String format : List.of("xlsx", "pdf")) {
                byte[] file = mvc.perform(MockMvcRequestBuilders.get(DUES_FILE).param("format", format).header("Authorization", admin.bearer()).header("Accept-Language", language))
                        .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
                String all = "pdf".equals(format) ? PdfText.of(file) : HarmlessCellsCheck.text(file);
                assertThat(all).contains("Dues list").contains("As on 26-Dec-2026").contains("Primary owner").contains("Total dues").contains("Number of flats");
            }
            assertThat(HarmlessCellsCheck.row(file(admin, "HSP-", DUES_FILE, "xlsx"), "D-0001")).contains("आशा पाटील");
        }
    }

    @Test
    void wrongQuestionsAreRefused() throws Exception {
        start(1);
        refused(DUES_FILE, "format");
        refused(DUES_FILE, "format", "format", "csv");
        refused(DUES_FILE, "sort", "format", "xlsx", "sort", "mobile,asc");
        refused(DUES_FILE, "search", "format", "xlsx", "search", "x".repeat(31));
        call(admin, DUES_FILE, "format", "xlsx", "band", "SOMETHING").andExpect(status().isBadRequest());
        assertThat(exports()).isEmpty();
        String body = call(colleague(Role.COMMITTEE_MEMBER), DUES_FILE, "format", "xlsx").andExpect(status().isForbidden()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(body).doesNotContain("D-0001");
    }
}
