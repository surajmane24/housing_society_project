package com.hsp.statement;

import static com.hsp.statement.StatementsApi.body;
import static com.hsp.statement.StatementsApi.confirmed;
import static com.hsp.statement.StatementsApi.csv;
import static com.hsp.statement.StatementsApi.sample;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.JsonNode;

/** F-012.1 T-7, E7: saving a statement, and that no line is there twice (AC-4.1, AC-4.2, AC-11.2, AC-11.6, BR-9, C-13). */
class StatementKnownLinesIT extends AbstractIntegrationTest {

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

    private long count(String what) {
        return owner.queryForObject("select count(*) from " + what + " and society_id = ?", Long.class, who.society().getId());
    }

    private void lines(JsonNode statement, int fresh, int known) {
        assertThat(statement.get("lines").asInt()).isEqualTo(fresh);
        assertThat(statement.get("alreadyKnownAtUpload").asInt()).isEqualTo(known);
    }

    @Test
    void theSampleIsSavedOnceWhateverFileItComesIn() throws Exception {
        JsonNode first = api.upload(who, account, sample("xlsx"));
        lines(first, 13, 0);
        assertThat(first.get("linesSum").asString()).isEqualTo("49652.50");
        assertThat(first.get("bankAccount").get("last4").asString()).isEqualTo("4321");
        assertThat(first.get("uploadedByName").asString()).isEqualTo(who.person().getName());
        // lines 8 and 9 are equal and both are there (AC-4.2)
        assertThat(owner.queryForList("select occurrence from statement_line where society_id = ? and bank_text like 'BY TRANSFER MAINT A301' order by row_no", Integer.class, who.society().getId())).containsExactly(1, 2);
        // the same lines as .csv: the key is made of what was read, not of the file
        assertThat(api.seen(who, account, sample("csv")).get("counts").get("alreadyKnown").asInt()).isEqualTo(13);
        lines(api.upload(who, account, sample("csv")), 0, 13);
        lines(api.upload(who, account, sample("xlsx")), 0, 13);
        assertThat(count("statement_line where deleted_at is null")).isEqualTo(13);
        // in another bank account they are other lines
        lines(api.upload(who, api.account(who, "Savings"), sample("csv")), 13, 0);
    }

    @Test
    void anOverlappingPeriodAddsOnlyTheNewLines() throws Exception {
        String equal = "05/12/2026|BY TRANSFER MAINT||100.00";
        lines(api.upload(who, account, csv("04/12/2026|MAINT X|REF0000001|5.00", equal, equal)), 3, 0);
        // the later file begins inside the period and has one equal line more
        lines(api.upload(who, account, csv(equal, equal, equal, "06/12/2026|MAINT Y|REF0000002|5.00")), 2, 2);
        // other capitals and spaces are the same line; another day, amount, reference or word is not
        lines(api.upload(who, account, csv("04/12/2026|maint   x|ref0000001|5", "03/12/2026|MAINT X|REF0000001|5.00", "04/12/2026|MAINT X|REF0000001|5.01", "04/12/2026|MAINT X|REF0000003|5.00",
                "04/12/2026|MAINT Z|REF0000001|5.00")), 4, 1);
    }

    @Test
    void aLongTextIsCutOnlyAfterTheKeyWasMade() throws Exception {
        String head = "MAINT " + "AB ".repeat(200);
        lines(api.upload(who, account, csv("04/12/2026|" + head + "ONE||5.00", "04/12/2026|" + head + "TWO||5.00")), 2, 0);
        assertThat(owner.queryForObject("select max(char_length(bank_text)) from statement_line where society_id = ?", Integer.class, who.society().getId())).isEqualTo(500);
        assertThat(owner.queryForObject("select max(occurrence) from statement_line where society_id = ?", Integer.class, who.society().getId())).isEqualTo(1);
        lines(api.upload(who, account, csv("04/12/2026|" + head + "TWO||5.00")), 0, 1);
    }

    /** R-10: another reference column makes the old rows new lines. They are asked, not recorded (the matching of T-8 shows it). */
    @Test
    void withAnotherReferenceColumnTheOldRowsAreNewLines() throws Exception {
        byte[] file = csv("04/12/2026|MAINT X|REF0000001|5.00");
        api.upload(who, account, file);
        JsonNode p = api.seen(who, account, file);
        Map<String, String> form = confirmed(account, p);
        form.put("layout", form.get("layout").replaceAll("\"reference\":\\d+", "\"reference\":null"));
        lines(body(api.save(who, UUID.randomUUID().toString(), file, "a.csv", form).andExpect(status().isCreated())), 1, 0);
    }

    @Test
    void onlyLinesAreKeptAndTheFileNameHasNoAccountNumber() throws Exception {
        JsonNode p = api.seen(who, account, sample("csv"));
        JsonNode s = body(api.save(who, UUID.randomUUID().toString(), sample("csv"), "C:\\x\\Stmt_50100123454321_Dec-2026.csv", confirmed(account, p)).andExpect(status().isCreated()));
        assertThat(s.get("fileName").asString()).isEqualTo("Stmt_#_Dec-2026.csv");
        // no money out, no balance, no opening row (AC-11.2)
        String all = String.join("\n", owner.queryForList("select to_jsonb(l)::text from statement_line l where society_id = ? union all select to_jsonb(s)::text from bank_statement s where society_id = ?"
                + " union all select to_jsonb(a)::text from bank_account a where society_id = ?", String.class, who.society().getId(), who.society().getId(), who.society().getId()));
        assertThat(all).doesNotContain("LIFT SERVICE").doesNotContain("12500").doesNotContain("153500").doesNotContain("OPENING").doesNotContain("SAMPLE HOUSING").doesNotContain("50100123454321");
        assertThat(count("stored_file where true")).isZero();
        List<String> audit = owner.queryForList("select detail::text from audit_log where society_id = ? and action = 'STATEMENT_UPLOADED'", String.class, who.society().getId());
        assertThat(audit).hasSize(1);
        assertThat(StatementsApi.JSON.readTree(audit.getFirst())).isEqualTo(StatementsApi.JSON.readTree("{\"rows\":16,\"skipped\":2,\"newLines\":13,\"knownLines\":0}"));
        for (String name : List.of("", "12345678", "a".repeat(200) + ".csv", "a\u0000b\u202e.csv")) {
            api.save(who, UUID.randomUUID().toString(), sample("csv"), name, confirmed(account, p)).andExpect(status().isCreated());
        }
    }

    @Test
    void aFileWithOnlyMoneyOutIsAStatementWithoutLines() throws Exception {
        byte[] file = (StatementsApi.HEADINGS + "\n04/12/2026,LIFT SERVICE,CHQ000871,500.00,\n").getBytes(java.nio.charset.StandardCharsets.UTF_8);
        JsonNode p = api.seen(who, account, file);
        assertThat(p.get("warnings").get(0).get("code").asString()).isEqualTo("NO_MONEY_IN");
        JsonNode s = api.upload(who, account, file);
        lines(s, 0, 0);
        assertThat(s.get("periodFrom").asString()).isEqualTo("2026-12-04");
    }

    @Test
    void theSamePressTwiceIsOneStatementAndTheKeyIsNeeded() throws Exception {
        byte[] file = csv("04/12/2026|MAINT X|REF0000001|5.00");
        Map<String, String> form = confirmed(account, api.seen(who, account, file));
        String key = UUID.randomUUID().toString();
        String id = api.read(api.save(who, key, file, "a.csv", form).andExpect(status().isCreated()), "$.id");
        api.save(who, key, file, "a.csv", form).andExpect(status().isOk()).andExpect(jsonPath("$.id").value(id)).andExpect(jsonPath("$.lines").value(1));
        assertThat(count("bank_statement where true")).isEqualTo(1);
        // the same key with another file is never answered with "saved already"
        byte[] other = csv("05/12/2026|MAINT X|REF0000002|5.00");
        api.save(who, key, other, "a.csv", confirmed(account, api.seen(who, account, other))).andExpect(status().isCreated()).andExpect(jsonPath("$.lines").value(1));
        api.save(who, null, file, "a.csv", form).andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors[0].field").value("idempotencyKey"));
        // another file than the one that was looked at
        api.save(who, UUID.randomUUID().toString(), other, "a.csv", form).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("STATEMENT_FILE_CHANGED"));
    }

    /** The guard is the lock of the account; the unique index stands behind it. */
    @Test
    void theSameFileSavedTwiceAtOnceIsThereOnce() throws Exception {
        LoggedIn colleague = login.active(who.society(), Set.of(Role.TREASURER));
        int both = 0;
        try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
            for (int round = 0; round < 10; round++) {
                String bank = api.account(who, "Round " + round);
                Map<String, String> form = confirmed(bank, api.seen(who, bank, sample("csv")));
                CountDownLatch go = new CountDownLatch(1);
                List<Future<Integer>> sent = List.of(who, colleague).stream().map(p -> pool.submit(() -> {
                    go.await();
                    return api.save(p, UUID.randomUUID().toString(), sample("csv"), "a.csv", form).andReturn().getResponse().getStatus();
                })).toList();
                go.countDown();
                List<Integer> codes = List.of(sent.get(0).get(), sent.get(1).get());
                assertThat(codes).as("round %d", round).contains(201).allMatch(c -> c == 201 || c == 409);
                both += codes.stream().allMatch(c -> c == 201) ? 1 : 0;
                assertThat(owner.queryForObject("select count(*) from statement_line where bank_account_id = ?::uuid and deleted_at is null", Long.class, bank)).as("round %d", round).isEqualTo(13);
            }
        }
        System.out.println("F-012.1 two saves at once: both answered 201 in " + both + " of 10 rounds, 13 lines in each");
    }
}
