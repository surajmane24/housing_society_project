package com.hsp.statement;

import static com.hsp.statement.StatementsApi.body;
import static com.hsp.statement.StatementsApi.confirmed;
import static com.hsp.statement.StatementsApi.csv;
import static com.hsp.statement.StatementsApi.sample;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.JsonNode;

/** F-012.1 T-7, E5 and E6: looking at a file (AC-2.1, AC-2.3, AC-2.5 to AC-2.7, AC-3.1, AC-11.1, AC-11.8). */
class StatementPreviewIT extends AbstractIntegrationTest {

    private static final List<String> TABLES = List.of("bank_statement", "statement_line", "statement_line_part", "remembered_payer", "statement_record_run", "payment", "stored_file", "audit_log");

    @Autowired MockMvc mvc;
    @Autowired TestLogin login;
    final JdbcTemplate owner = OwnerJdbc.template();
    StatementsApi api;
    LoggedIn who;
    String account;

    @BeforeEach
    void society() throws Exception {
        api = new StatementsApi(mvc);
        who = login.active(Set.of(Role.TREASURER));
        account = api.account(who, "Current account");
    }

    private Map<String, Object> rows() {
        Map<String, Object> out = new LinkedHashMap<>();
        TABLES.forEach(t -> out.put(t, owner.queryForObject("select count(*) from " + t + " where society_id = ?", Long.class, who.society().getId())));
        out.put("layout", String.valueOf(owner.queryForObject("select layout::text from bank_account where id = ?::uuid", String.class, account)));
        return out;
    }

    @Test
    void theSampleIsCountedAndNothingIsStored() throws Exception {
        Map<String, Object> before = rows();
        for (String type : List.of("xlsx", "csv")) {
            JsonNode p = api.seen(who, account, sample(type));
            assertThat(p.get("fileType").asString()).isEqualTo(type.toUpperCase());
            assertThat(p.get("fileHash").asString()).matches("[0-9a-f]{64}");
            assertThat(p.get("layoutSource").asString()).isEqualTo("PROPOSED");
            assertThat(p.get("layout").get("headingRow").asInt()).isEqualTo(7);
            JsonNode c = p.get("counts");
            assertThat(List.of(c.get("rowsRead").asInt(), c.get("moneyIn").asInt(), c.get("moneyOut").asInt(), c.get("alreadyKnown").asInt(), c.get("newLines").asInt())).containsExactly(16, 13, 1, 0, 13);
            assertThat(c.get("moneyInSum").asString()).isEqualTo("49652.50");
            assertThat(c.get("moneyOutSum").asString()).isEqualTo("12500.00");
            assertThat(c.get("skipped").toString()).isEqualTo("[{\"reason\":\"TOTAL_ROW\",\"rows\":1,\"firstRowNumbers\":[23]},{\"reason\":\"NO_AMOUNT\",\"rows\":1,\"firstRowNumbers\":[8]}]");
            assertThat(p.get("periodFrom").asString()).isEqualTo("2026-12-01");
            assertThat(p.get("periodTo").asString()).isEqualTo("2026-12-12");
            assertThat(p.get("warnings")).isEmpty();
            assertThat(p.get("sampleRows")).hasSize(10);
            assertThat(p.get("sampleLines").get(1).get("text").asString()).contains("SUNITA RAO");
            assertThat(p.get("sampleLines").get(1).get("moneyIn").asString()).isEqualTo("3500.00");
            assertThat(p.get("sampleLines").get(0).get("problem").asString()).isEqualTo("NO_AMOUNT");
        }
        assertThat(rows()).isEqualTo(before);
    }

    @Test
    void otherColumnsAreReadFromTheSampleRows() throws Exception {
        JsonNode p = api.seen(who, account, sample("csv"));
        List<String> cells = new ArrayList<>();
        p.get("sampleRows").forEach(r -> cells.add("{\"cells\":" + r.get("cells") + "}"));
        String rows = ",\"headings\":[],\"rows\":[" + String.join(",", cells) + "]}";
        String same = "{\"layout\":" + p.get("layout") + rows;
        JsonNode lines = body(api.post(who, StatementsApi.API + "/preview-rows", same).andExpect(status().isOk())).get("lines");
        assertThat(lines).hasSize(10);
        for (int i = 0; i < 10; i++) {
            for (String field : List.of("date", "text", "moneyIn", "moneyOut", "reference", "balance", "problem")) {
                assertThat(lines.get(i).get(field)).as("row %d %s", i, field).isEqualTo(p.get("sampleLines").get(i).get(field));
            }
        }
        // the column with the balance as money in: every row changes at once
        String other = "{\"layout\":{\"headingRow\":7,\"amountForm\":\"TWO_COLUMNS\",\"columns\":{\"date\":0,\"text\":2,\"moneyIn\":6}}" + rows;
        assertThat(body(api.post(who, StatementsApi.API + "/preview-rows", other).andExpect(status().isOk())).get("lines").get(0).get("moneyIn").asString()).isEqualTo("150000.00");

        api.post(who, StatementsApi.API + "/preview-rows", "{\"layout\":{\"headingRow\":7,\"amountForm\":\"TWO_COLUMNS\",\"columns\":{\"date\":0,\"text\":0}}" + rows).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("STATEMENT_LAYOUT_INVALID")).andExpect(jsonPath("$.fieldErrors[?(@.field=='layout.columns.moneyIn')]").exists())
                .andExpect(jsonPath("$.fieldErrors[?(@.field=='layout.columns.text')]").exists());
        String row = "{\"cells\":[\"" + "x".repeat(121) + "\"]}";
        for (String bad : List.of("{}", same.replace(rows, ",\"rows\":[]}"), same.replace(rows, ",\"rows\":[" + row + "]}"), same.replace(rows, ",\"rows\":[" + "{\"cells\":[\"a\"]},".repeat(10) + "{\"cells\":[\"a\"]}]}"),
                same.replace(rows, ",\"rows\":[{\"cells\":[" + "\"a\",".repeat(40) + "\"a\"]}]}"), same.replace(rows, ",\"rows\":[null]}"), same.replace(rows, ",\"rows\":[{}]}"))) {
            api.post(who, StatementsApi.API + "/preview-rows", bad).andExpect(status().isBadRequest());
        }
    }

    @Test
    void aFileWithoutKnownHeadingsAsksForTheRowAndTheColumnsAreRemembered() throws Exception {
        byte[] file = "Statement\n\nTag,Worum,Plus\n03/12/2026,MAINT A-101 UPI,500.00\n04/12/2026,MAINT A-102 UPI,600.00\n".getBytes(StandardCharsets.UTF_8);
        api.preview(who, account, file, null).andExpect(status().isOk()).andExpect(jsonPath("$.layoutSource").value("CHOOSE_ROW")).andExpect(jsonPath("$.layout").doesNotExist())
                .andExpect(jsonPath("$.firstRows.length()").value(4)).andExpect(jsonPath("$.firstRows[1].rowNumber").value(3)).andExpect(jsonPath("$.firstRows[1].cells[1]").value("Worum"))
                .andExpect(jsonPath("$.counts").doesNotExist());
        String layout = "{\"headingRow\":3,\"amountForm\":\"TWO_COLUMNS\",\"columns\":{\"date\":0,\"text\":1,\"moneyIn\":2}}";
        JsonNode given = body(api.preview(who, account, file, layout).andExpect(status().isOk()).andExpect(jsonPath("$.layoutSource").value("GIVEN")).andExpect(jsonPath("$.counts.newLines").value(2))
                .andExpect(jsonPath("$.headings[2]").value("Plus")));
        // a row that is not there: choose again. At the save it is refused, and so is a transaction as the heading row, whose text would be remembered
        api.preview(who, account, file, layout.replace(":3", ":2")).andExpect(jsonPath("$.layoutSource").value("CHOOSE_ROW"));
        for (String row : List.of(":2", ":4", ":39")) {
            api.save(who, UUID.randomUUID().toString(), file, "a.csv", StatementsApi.form(account, given.get("fileHash").asString(), layout.replace(":3", row))).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("STATEMENT_FILE_REFUSED")).andExpect(jsonPath("$.reason").value("NO_HEADINGS"));
        }
        api.save(who, UUID.randomUUID().toString(), file, "a.csv", confirmed(account, given)).andExpect(status().isCreated());
        api.get(who, "/api/v1/bank-accounts").andExpect(jsonPath("$.items[0].hasLayout").value(true));
        // the next file of this account has the same headings one row higher
        byte[] next = "x\nTag,Worum,Plus\n05/12/2026,MAINT A-101 UPI,500.00\n".getBytes(StandardCharsets.UTF_8);
        api.preview(who, account, next, null).andExpect(jsonPath("$.layoutSource").value("REMEMBERED")).andExpect(jsonPath("$.layout.headingRow").value(2)).andExpect(jsonPath("$.warnings").isEmpty());
        api.preview(who, account, csv("05/12/2026|MAINT|X1234567|5"), null).andExpect(jsonPath("$.layoutSource").value("PROPOSED")).andExpect(jsonPath("$.warnings[0].code").value("LAYOUT_CHANGED"));
        String stored = owner.queryForObject("select layout::text from bank_account where id = ?::uuid", String.class, account);
        assertThat(stored).contains("Worum").doesNotContain("MAINT").doesNotContain("500");
    }

    @Test
    void aLayoutThatIsNoneIsRefusedWithoutSayingWhatWasSent() throws Exception {
        byte[] file = csv("05/12/2026|MAINT|X1234567|5");
        String hash = api.seen(who, account, file).get("fileHash").asString();
        for (String bad : List.of("SECRETWORD", "[]", "{}", "null", "{\"headingRow\":1}", "{\"headingRow\":0,\"amountForm\":\"TWO_COLUMNS\",\"columns\":{\"date\":0,\"text\":1,\"moneyIn\":4}}",
                "{\"headingRow\":41,\"amountForm\":\"TWO_COLUMNS\",\"columns\":{\"date\":0,\"text\":1,\"moneyIn\":4}}", "{\"headingRow\":1,\"amountForm\":\"SECRETWORD\",\"columns\":{}}",
                "{\"headingRow\":1,\"amountForm\":\"TWO_COLUMNS\",\"columns\":{\"date\":0,\"text\":1,\"moneyIn\":40}}", "{\"headingRow\":1,\"amountForm\":\"TWO_COLUMNS\",\"columns\":{\"date\":-1,\"text\":1,\"moneyIn\":4}}")) {
            for (var call : List.of(api.preview(who, account, file, bad), api.save(who, UUID.randomUUID().toString(), file, "a.csv", StatementsApi.form(account, hash, bad)))) {
                String answer = call.andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("STATEMENT_LAYOUT_INVALID")).andExpect(jsonPath("$.fieldErrors[0].field").value(containsString("layout")))
                        .andReturn().getResponse().getContentAsString();
                assertThat(answer).as(bad).doesNotContain("SECRETWORD");
            }
        }
        assertThat(owner.queryForObject("select count(*) from bank_statement where society_id = ?", Long.class, who.society().getId())).isZero();
    }

    @Test
    void aFileOfAnotherAccountNumberNeedsAConfirmation() throws Exception {
        String other = api.read(api.post(who, "/api/v1/bank-accounts", "{\"name\":\"Savings\",\"last4\":\"9999\"}"), "$.id");
        JsonNode p = api.seen(who, other, sample("csv"));
        assertThat(p.get("warnings").get(0).get("code").asString()).isEqualTo("ACCOUNT_DIGITS_DIFFER");
        Map<String, String> form = confirmed(other, p);
        api.save(who, UUID.randomUUID().toString(), sample("csv"), "a.csv", form).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("STATEMENT_ACCOUNT_DIGITS"));
        form.put("accountDigitsConfirmed", "true");
        api.save(who, UUID.randomUUID().toString(), sample("csv"), "a.csv", form).andExpect(status().isCreated()).andExpect(jsonPath("$.lines").value(13));
    }

    @Test
    void linesThatShareTheirReferenceAreCountedInAWarning() throws Exception {
        byte[] file = csv("05/12/2026|MAINT A|TRANSFER FROM 1|5.00", "05/12/2026|MAINT B|TRANSFER FROM 1|6.00", "06/12/2026|MAINT C|TRANSFER FROM 2|7.00", "06/12/2026|MAINT D|OTHER0001|7.00",
                "06/12/2026|MAINT E||7.00", "06/12/2026|MAINT F||7.00", "07/12/2026|MAINT G|transfer/from-1|7.00");
        api.preview(who, account, file, null).andExpect(jsonPath("$.warnings.length()").value(1)).andExpect(jsonPath("$.warnings[0].code").value("REFERENCE_REPEATS"))
                .andExpect(jsonPath("$.warnings[0].count").value(3));
    }

    @Test
    void everyFileHspCannotReadSaysWhatToDo() throws Exception {
        Map<String, byte[]> files = new LinkedHashMap<>();
        files.put("EMPTY", new byte[0]);
        files.put("PDF", "%PDF-1.7 something".getBytes(StandardCharsets.US_ASCII));
        files.put("PICTURE", new byte[] {(byte) 0xff, (byte) 0xd8, (byte) 0xff, 0, 1});
        files.put("XLS", new byte[] {(byte) 0xd0, (byte) 0xcf, 0x11, (byte) 0xe0, (byte) 0xa1, (byte) 0xb1, 0x1a, (byte) 0xe1, 0, 0});
        files.put("NOT_TEXT", new byte[] {'a', ',', 0, ',', 'b', '\n'});
        files.put("TOO_LARGE", new byte[5 * 1024 * 1024 + 1]);
        files.put("TOO_MANY_ROWS", csv("05/12/2026|MAINT|X1234567|5\n".repeat(5001).strip().split("\n")));
        files.put("TOO_MANY_COLUMNS", ("a,b," + "c,".repeat(39) + "\n").repeat(3).concat("a,b" + ",c".repeat(39)).getBytes(StandardCharsets.US_ASCII));
        for (Map.Entry<String, byte[]> f : files.entrySet()) {
            api.preview(who, account, f.getValue(), null).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("STATEMENT_FILE_REFUSED")).andExpect(jsonPath("$.reason").value(f.getKey()))
                    .andExpect(jsonPath("$.detail").isNotEmpty());
        }
        api.preview(who, account, csv("05/12/2026|MAINT|X1234567|5\n".repeat(5000).strip().split("\n")), null).andExpect(status().isOk()).andExpect(jsonPath("$.counts.rowsRead").value(5000));
    }

    @Test
    void anAccountThatIsSwitchedOffOrOfAnotherSocietyIsNotOffered() throws Exception {
        byte[] file = csv("05/12/2026|MAINT|X1234567|5");
        Map<String, String> form = confirmed(account, api.seen(who, account, file));
        LoggedIn stranger = login.active(Set.of(Role.TREASURER));
        for (String id : List.of(account, UUID.randomUUID().toString())) {
            form.put("bankAccountId", id);
            api.preview(stranger, id, file, null).andExpect(status().isNotFound());
            api.save(stranger, UUID.randomUUID().toString(), file, "a.csv", form).andExpect(status().isNotFound());
        }
        api.put(who, "/api/v1/bank-accounts/" + account, "{\"name\":\"Current account\",\"last4\":\"4321\",\"active\":false,\"version\":0}").andExpect(status().isOk());
        form.put("bankAccountId", account);
        api.preview(who, account, file, null).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("BANK_ACCOUNT_INACTIVE"));
        api.save(who, UUID.randomUUID().toString(), file, "a.csv", form).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("BANK_ACCOUNT_INACTIVE"));
    }

    @Test
    void sixtyFilesAnHourAndRefusedOnesCount() throws Exception {
        for (int i = 0; i < 60; i++) {
            api.preview(who, account, new byte[0], null).andExpect(status().isBadRequest());
        }
        api.preview(who, account, sample("csv"), null).andExpect(status().isTooManyRequests()).andExpect(jsonPath("$.code").value("RATE_LIMITED"));
        api.save(who, UUID.randomUUID().toString(), sample("csv"), "a.csv", StatementsApi.form(account, "x", "x")).andExpect(status().isTooManyRequests());
        LoggedIn colleague = login.active(who.society(), Set.of(Role.TREASURER));
        api.preview(colleague, account, sample("csv"), null).andExpect(status().isOk());
    }
}
