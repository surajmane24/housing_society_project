package com.hsp.statement;

import static com.hsp.statement.StatementsApi.API;
import static com.hsp.statement.StatementsApi.LINES;
import static com.hsp.statement.StatementsApi.RUNS;
import static com.hsp.statement.StatementsApi.body;
import static com.hsp.statement.StatementsApi.csv;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.MutableClock;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.common.text.TextRules;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;

/** The security tester of F-012.1 (05-security-report.md): a second society, what a resident reads, characters that hide, and the rights in the database. Every text is made up. */
class StatementSecurityTesterIT extends AbstractIntegrationTest {

    private static final List<String> TABLES = List.of("bank_account", "bank_statement", "statement_line", "statement_line_part", "remembered_payer", "statement_record_run");

    @Autowired MockMvc mvc;
    @Autowired TestLogin login;
    @Autowired MutableClock clock;
    StatementWorld w;

    @BeforeEach
    void society() throws Exception {
        w = new StatementWorld(mvc, login, clock);
    }

    @AfterEach
    void today() {
        clock.reset();
    }

    private interface Call {
        ResultActions with(String id) throws Exception;
    }

    /** Status and text without what is different in every answer. */
    private static String answer(ResultActions a, String id) throws Exception {
        JsonNode n = body(a);
        assertThat(n.isObject()).isTrue();
        ObjectNode o = (ObjectNode) n;
        for (String each : List.of("requestId", "traceId", "timestamp")) {
            o.remove(each);
        }
        return a.andReturn().getResponse().getStatus() + " " + o.toString().replace(id, "ID");
    }

    private String rows() {
        StringBuilder all = new StringBuilder();
        for (String t : TABLES) {
            all.append(t).append(w.owner.queryForObject("select md5(coalesce(string_agg(x::text, '|' order by x.id), '')) from " + t + " x where x.society_id = ?", String.class, w.society()));
        }
        return all.toString();
    }

    /** AC-11.1: for the treasurer of another society a real id and one that was never given out have the same answer at every address with an id, and nothing changes. */
    @Test
    void anIdOfAnotherSocietyIsLikeOneThatWasNeverGivenOut() throws Exception {
        String st = w.upload(csv("03/12/2026|UPI/CR/KIRAN DEMO/kiran@demobank/A-301|SEC0000001|100.00", "04/12/2026|SOMETHING ELSE|SEC0000002|200.00"));
        String run = w.run(w.treasurer, st);
        w.next(w.treasurer, run).andExpect(status().isOk());
        JsonNode open = w.lines(st).get(3);
        String line = open.get("id").asString();
        long version = open.get("version").asLong();
        String payment = w.owner.queryForObject("select payment_id::text from statement_line_part where society_id = ?", String.class, w.society());
        String payer = w.owner.queryForObject("select id::text from remembered_payer where society_id = ?", String.class, w.society());
        long accountVersion = w.owner.queryForObject("select version from bank_account where id = ?::uuid", Long.class, w.account);
        LoggedIn stranger = login.active(Set.of(Role.TREASURER));
        LoggedIn strangerAdmin = login.active(stranger.society(), Set.of(Role.SOCIETY_ADMIN));
        String theirFlat = w.api.flat(strangerAdmin, w.api.wing(strangerAdmin, "A"), "301");
        byte[] file = csv("03/12/2026|UPI A-301|SEC0000003|100.00");
        JsonNode seen = w.api.seen(w.treasurer, w.account, file);
        String confirmed = "{\"payments\":1,\"total\":\"1.00\",\"stamp\":\"" + "0".repeat(64) + "\"}";

        Map<String, Map.Entry<String, Call>> calls = new LinkedHashMap<>();
        calls.put("change account", Map.entry(w.account, id -> w.api.put(stranger, "/api/v1/bank-accounts/" + id, "{\"name\":\"Mine\",\"last4\":\"1111\",\"active\":false,\"version\":" + accountVersion + "}")));
        calls.put("delete account", Map.entry(w.account, id -> w.api.delete(stranger, "/api/v1/bank-accounts/" + id + "?version=" + accountVersion)));
        calls.put("preview", Map.entry(w.account, id -> w.api.preview(stranger, id, file, null)));
        calls.put("save", Map.entry(w.account, id -> w.api.save(stranger, UUID.randomUUID().toString(), file, "a.csv", StatementsApi.confirmed(id, seen))));
        calls.put("statement", Map.entry(st, id -> w.api.get(stranger, API + "/" + id)));
        calls.put("lines", Map.entry(st, id -> w.api.get(stranger, API + "/" + id + "/lines?tab=CHECK&search=kiran")));
        calls.put("match", Map.entry(st, id -> w.api.post(stranger, API + "/" + id + "/match", "")));
        calls.put("delete statement", Map.entry(st, id -> w.api.delete(stranger, API + "/" + id + "?version=0")));
        calls.put("summary", Map.entry(st, id -> w.api.get(stranger, API + "/" + id + "/record-summary")));
        calls.put("start", Map.entry(st, id -> w.start(stranger, id, UUID.randomUUID().toString(), confirmed)));
        calls.put("run", Map.entry(run, id -> w.api.get(stranger, RUNS + "/" + id)));
        calls.put("next", Map.entry(run, id -> w.next(stranger, id)));
        calls.put("choose", Map.entry(line, id -> w.api.put(stranger, LINES + "/" + id + "/flats", "{\"version\":" + version + ",\"parts\":[{\"flatId\":\"" + theirFlat + "\",\"amount\":\"200.00\"}]}")));
        calls.put("forget the choice", Map.entry(line, id -> w.api.delete(stranger, LINES + "/" + id + "/flats?version=" + version)));
        calls.put("change line", Map.entry(line, id -> w.api.patch(stranger, LINES + "/" + id, "{\"version\":" + version + ",\"hold\":true}")));
        calls.put("set aside", Map.entry(line, id -> w.api.post(stranger, LINES + "/" + id + "/set-aside", "{\"version\":" + version + ",\"reason\":\"INTEREST\"}")));
        calls.put("bring back", Map.entry(line, id -> w.api.post(stranger, LINES + "/" + id + "/bring-back", "{\"version\":" + version + "}")));
        calls.put("origin", Map.entry(payment, id -> w.api.get(stranger, LINES + "/by-payment/" + id)));
        calls.put("delete payer", Map.entry(payer, id -> w.api.delete(stranger, "/api/v1/remembered-payers/" + id + "?version=0")));

        String before = rows();
        for (var c : calls.entrySet()) {
            String real = c.getValue().getKey();
            String unknown = UUID.randomUUID().toString();
            String toReal = answer(c.getValue().getValue().with(real), real);
            assertThat(toReal).as(c.getKey()).startsWith("404 ").isEqualTo(answer(c.getValue().getValue().with(unknown), unknown));
        }
        assertThat(rows()).as("nothing of the society was touched").isEqualTo(before);
        // the lists: a filter with an id of the other society finds nothing and says nothing
        assertThat(body(w.api.get(stranger, API + "?bankAccountId=" + w.account)).get("items")).isEmpty();
        assertThat(body(w.api.get(stranger, "/api/v1/remembered-payers?flatId=" + w.flats.get("A-301"))).get("items")).isEmpty();
        assertThat(body(w.api.get(stranger, "/api/v1/bank-accounts")).toString()).doesNotContain(w.account);
        assertThat(body(w.api.get(stranger, API + "/open-count")).get("openLines").asLong()).isZero();
        // and the other way round: a flat of another society is none for a split either
        w.api.put(w.treasurer, LINES + "/" + line + "/flats", "{\"version\":" + version + ",\"parts\":[{\"flatId\":\"" + w.flats.get("A-301") + "\",\"amount\":\"100.00\"},{\"flatId\":\"" + theirFlat
                + "\",\"amount\":\"100.00\"}]}").andExpect(status().isBadRequest());
        assertThat(rows()).isEqualTo(before);
    }

    /** AC-11.4: everything the resident of the flat can open about the payment, the printed receipt and his messages included; and nothing for the flat next door. */
    @Test
    void aResidentReadsNothingOfTheBank() throws Exception {
        w.record(w.upload(csv("03/12/2026|UPI/CR/633700000044/ZEBRA DEMO/ABCD/zebra@demobank/A-302 QUAGGA||3500.00")));
        LoggedIn owner = login.login(w.owners.get("A-302"), "WEB");
        LoggedIn neighbour = login.login(w.owners.get("A-301"), "WEB");
        String id = w.owner.queryForObject("select payment_id::text from statement_line_part where society_id = ?", String.class, w.society());
        StringBuilder read = new StringBuilder();
        for (String address : List.of("/my-payments", "/my-payments/" + id, "/my-dues", "/my-bills", "/me/inbox-items")) {
            read.append(w.api.get(owner, "/api/v1" + address).andExpect(status().isOk()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8)).append('\n');
        }
        byte[] pdf = w.api.get(owner, "/api/v1/my-payments/" + id + "/receipt").andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
        try (var doc = Loader.loadPDF(pdf)) {
            read.append(new PDFTextStripper().getText(doc));
        }
        assertThat(read.toString()).contains("3,500.00").contains("Leela Menon");
        for (String secret : List.of("zebra", "quagga", "demobank", "statement", "remembered", "Current account", "4321", "bankText", "upiId")) {
            assertThat(read.toString()).as(secret).doesNotContainIgnoringCase(secret);
        }
        w.api.get(owner, LINES + "/by-payment/" + id).andExpect(status().isForbidden());
        w.api.get(neighbour, "/api/v1/my-payments/" + id).andExpect(status().isNotFound());
        w.api.get(neighbour, "/api/v1/my-payments/" + id + "/receipt").andExpect(status().isNotFound());
    }

    /** Characters that a spreadsheet can carry and nobody can see, also in the headings that are kept: no fault of the server, and nothing hidden in an answer or a row. */
    @Test
    void hiddenCharactersOfASpreadsheetAreTakenOut() throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (XSSFWorkbook wb = new XSSFWorkbook()) {
            var sheet = wb.createSheet("x");
            String[][] cells = {{"Date", "Narration", "Ref No", "Deposit Amt", "Note_x202E__xD83D_"},
                    {"03/12/2026", "UPI A-3_x0000_01 _x202E_10BA_xD83D_ =cmd|1", "SEC_x0000_0000009", "100.00", "_x0000_"}, {"04/12/2026", "=1+1<script>alert(1)</script>", "SEC0000010", "200.00", ""}};
            for (int r = 0; r < cells.length; r++) {
                Row row = sheet.createRow(r);
                for (int c = 0; c < cells[r].length; c++) {
                    row.createCell(c).setCellValue(cells[r][c]);
                }
            }
            wb.write(out);
        }
        String answer = w.api.preview(w.treasurer, w.account, out.toByteArray(), null).andExpect(status().isOk()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(answer).doesNotContain("\\u0000").doesNotContain("\u202e");
        JsonNode saved = body(w.api.save(w.treasurer, UUID.randomUUID().toString(), out.toByteArray(), "a\u202evsc.xlsx", StatementsApi.confirmed(w.account, StatementsApi.JSON.readTree(answer)))
                .andExpect(status().is2xxSuccessful()));
        assertThat(TextRules.isSafe(saved.get("fileName").asString())).isTrue();
        assertThat(w.lines(saved.get("id").asString()).values()).hasSize(2).allSatisfy(l -> assertThat(TextRules.isSafe(l.get("bankText").asString())).isTrue())
                .anySatisfy(l -> assertThat(l.get("bankText").asString()).isEqualTo("=1+1<script>alert(1)</script>")); // shown as text, never changed in secret
    }

    /** Who loses the right between the press and the next step records nothing more. */
    @Test
    void aRunEndsWithTheRightOfItsPerson() throws Exception {
        String run = w.run(w.treasurer, w.upload(csv("03/12/2026|UPI A-301|SEC0000001|100.00")));
        assertThat(w.owner.update("update society_member set roles = '{COMMITTEE_MEMBER}' where id = ?", w.treasurer.member().getId())).isEqualTo(1);
        w.next(w.treasurer, run).andExpect(status().isForbidden());
        assertThat(w.payments()).isZero();
    }

    /** V43 to V45: what the role of the application may do, and who else may use the functions. */
    @Test
    void theDatabaseGivesTheApplicationNoMoreThanItNeeds() {
        String app = w.owner.queryForObject("select grantee from information_schema.routine_privileges where routine_name = 'purge_statement_texts' and grantee not in (select tableowner from pg_tables"
                + " where tablename = 'statement_line')", String.class);
        for (String table : TABLES) {
            for (String right : List.of("DELETE", "TRUNCATE", "TRIGGER", "REFERENCES")) {
                assertThat(w.owner.queryForObject("select has_table_privilege(?, ?, ?)", Boolean.class, app, table, right)).as(right + " on " + table).isFalse();
            }
            assertThat(w.owner.queryForObject("select count(*) from information_schema.role_table_grants where table_name = ? and grantee = 'PUBLIC'", Integer.class, table)).as(table).isZero();
            assertThat(w.owner.queryForObject("select tableowner = ? from pg_tables where tablename = ?", Boolean.class, app, table)).as("the owner is not under the policy").isFalse();
        }
        assertThat(w.owner.queryForObject("select count(*) from information_schema.routine_privileges where routine_name in ('hsp_reference_key', 'purge_statement_texts') and grantee = 'PUBLIC'", Integer.class))
                .isZero();
        // the one that runs with the rights of the owner looks for nothing in a place where the application could put something
        assertThat(w.owner.queryForList("select proname || ' ' || prosecdef || ' ' || coalesce(array_to_string(proconfig, ';'), '') from pg_proc where proname in ('hsp_reference_key', 'purge_statement_texts')"
                + " order by proname", String.class)).containsExactly("hsp_reference_key false ", "purge_statement_texts true search_path=pg_catalog, pg_temp");
    }
}
