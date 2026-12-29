package com.hsp.billing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.paging.FlatLabelOrder;
import com.hsp.common.security.Role;
import com.hsp.common.spreadsheet.HarmlessCellsCheck;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.people.entity.Member;
import com.jayway.jsonpath.JsonPath;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

/**
 * B-043 (AC-B043.1, .2): every list that is sorted by flat label has 2 before 10, for the wing and for the number, upwards and downwards, and across its pages.
 * Two flats whose labels have the same key ({@code N2-01}, {@code N2-1}) have a fixed order too: no row is missing and none stands on two pages.
 */
class NaturalOrderIT extends AbstractIntegrationTest {

    private static final List<String> IN_ORDER = List.of("N2-01", "N2-1", "N2-2", "N2-2/10", "N2-10", "N2-S1", "N10-3");

    @Autowired MockMvc mvc;
    @Autowired TestLogin login;
    /** The application's own connection: it may use the function, but no owner's right. */
    @Autowired JdbcTemplate application;
    private final JdbcTemplate owner = OwnerJdbc.template();

    private LoggedIn admin;
    private PaymentsApi api;
    /** Label to id, entered in no order. */
    private final Map<String, String> flats = new LinkedHashMap<>();
    private String selectedHead;

    @BeforeEach
    void society() throws Exception {
        admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        api = new PaymentsApi(mvc);
        String ten = api.wing(admin, "N10");
        String two = api.wing(admin, "N2");
        flats.put("N10-3", api.flat(admin, ten, "3"));
        for (String number : List.of("10", "S1", "2/10", "1", "2", "01")) {
            flats.put("N2-" + number, api.flat(admin, two, number));
        }
        selectedHead = api.head(admin, "Parking", "PER_UNIT", "SELECTED_FLATS", 1, null, null, "500.00");
        BillsApiSupport.settings(api, admin);
    }

    private void charge(List<String> labels) throws Exception {
        String chosen = String.join(",", labels.stream().map(l -> "{\"flatId\":\"" + flats.get(l) + "\",\"units\":1}").toList());
        api.put(admin, "/api/v1/charge-heads/" + selectedHead + "/flats", "{\"version\":" + api.headVersion(admin, selectedHead) + ",\"flats\":[" + chosen + "]}").andExpect(status().isOk());
    }

    private String body(LoggedIn who, String path) throws Exception {
        return api.get(who, path).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    private List<String> labels(LoggedIn who, String path, String json) throws Exception {
        return JsonPath.read(body(who, path), json);
    }

    /** All pages of two rows, one after the other. */
    private List<String> pages(String path, String field) throws Exception {
        List<String> out = new ArrayList<>();
        int total = JsonPath.read(body(admin, path + "&size=2"), "$.totalItems");
        for (int page = 0; page * 2 < total; page++) {
            List<String> rows = labels(admin, path + "&size=2&page=" + page, "$.items[*]." + field);
            assertThat(rows).as(path + ", page " + page).isEqualTo(labels(admin, path + "&size=2&page=" + page, "$.items[*]." + field));
            out.addAll(rows);
        }
        return out;
    }

    private void everyWay(String path, String sort, String field) throws Exception {
        assertThat(pages(path + "?sort=" + sort + ",asc", field)).as(path).isEqualTo(IN_ORDER);
        assertThat(pages(path + "?sort=" + sort + ",desc", field)).as(path + ", downwards").isEqualTo(IN_ORDER.reversed());
        assertThat(labels(admin, path + "?sort=" + sort + ",asc&size=100", "$.items[*]." + field)).as(path + ", one page").isEqualTo(IN_ORDER);
    }

    private static List<String> firstColumn(byte[] xlsx, String heading) {
        List<List<Object>> rows = HarmlessCellsCheck.rows(xlsx);
        return rows.stream().dropWhile(r -> r.isEmpty() || !heading.equals(r.getFirst())).skip(1).takeWhile(r -> !r.isEmpty()).map(r -> String.valueOf(r.getFirst())).toList();
    }

    private byte[] file(String path) throws Exception {
        return api.get(admin, path).andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
    }

    @Test
    void theListsOfTheCommittee() throws Exception {
        everyWay("/api/v1/flats", "label", "label");
        assertThat(pages("/api/v1/flats?search=N", "label")).as("without a sort").isEqualTo(IN_ORDER);
        assertThat(pages("/api/v1/flats?sort=floor,asc&sort=label,asc", "label")).as("behind another column").isEqualTo(IN_ORDER);

        charge(new ArrayList<>(flats.keySet()));
        assertThat(labels(admin, "/api/v1/charge-heads/" + selectedHead + "/flats", "$.flats[*].label")).isEqualTo(IN_ORDER);
        assertThat(labels(admin, "/api/v1/opening-balances", "$..flatLabel")).as("the opening balances").isEqualTo(IN_ORDER);
        assertThat(labels(admin, "/api/v1/bill-runs/preview?month=" + BillsApiSupport.now(), "$.flats[*].label")).as("the preview of the bills").isEqualTo(IN_ORDER);
        BillsApiSupport.generate(api, admin);

        everyWay("/api/v1/bills", "flatLabel", "flatLabel");
        assertThat(pages("/api/v1/bills?search=N", "flatLabel")).as("newest first, then the flat").isEqualTo(IN_ORDER);
        assertThat(pages("/api/v1/bills?sort=billNumber,asc", "flatLabel")).as("the bills are numbered in the order of the flats").isEqualTo(IN_ORDER);
        everyWay("/api/v1/dues", "flatLabel", "flatLabel");
        assertThat(pages("/api/v1/dues?sort=totalDues,desc", "flatLabel")).as("all owe the same: the flat decides").isEqualTo(IN_ORDER);
        assertThat(firstColumn(file("/api/v1/dues/export?format=xlsx&sort=flatLabel,asc"), "Flat")).as("the file of the dues").isEqualTo(IN_ORDER);

        int i = 0;
        for (String flat : flats.values()) {
            api.pay(admin, PaymentsApi.upi(flat, "100.00", "NATURAL000" + i++)).andExpect(status().isCreated());
        }
        everyWay("/api/v1/payments", "flatLabel", "flatLabel");
        List<String> newestFirst = new ArrayList<>(flats.keySet()).reversed();
        assertThat(pages("/api/v1/payments?search=N", "flatLabel")).as("without a sort nothing changed: the newest receipt first").isEqualTo(newestFirst);
    }

    @Test
    void theSkippedFlatsOfARun() throws Exception {
        charge(List.of("N2-2"));
        String run = BillsApiSupport.generate(api, admin);
        assertThat(labels(admin, "/api/v1/bill-runs/" + run, "$.skipped[*].label")).isEqualTo(IN_ORDER.stream().filter(l -> !l.equals("N2-2")).toList());
    }

    @Test
    void theListsOfAPerson() throws Exception {
        Member asha = BillsApiSupport.person(login, admin, "Asha Patil", Role.OWNER);
        for (String flat : flats.values()) {
            BillsApiSupport.addOwner(api, admin, flat, asha);
        }
        charge(new ArrayList<>(flats.keySet()));
        BillsApiSupport.generate(api, admin);
        LoggedIn her = login.login(asha, "WEB");
        assertThat(labels(her, "/api/v1/my-bills", "$.flats[*].label")).isEqualTo(IN_ORDER);
        assertThat(labels(her, "/api/v1/my-bills", "$.items[*].flatLabel")).isEqualTo(IN_ORDER);
        assertThat(labels(her, "/api/v1/my-dues", "$.flats[*].flatLabel")).isEqualTo(IN_ORDER);
        assertThat(labels(her, "/api/v1/my-payments", "$.flats[*].label")).isEqualTo(IN_ORDER);
        assertThat(labels(admin, "/api/v1/people/" + asha.getId(), "$.flatLabels[*]")).as("no flat is lost, although two have the same key").isEqualTo(IN_ORDER);
        assertThat(labels(admin, "/api/v1/people/" + asha.getId(), "$.residences[*].label")).isEqualTo(IN_ORDER);
        String complaint = PaymentsApi.read(mvc.perform(post("/api/v1/my-complaints").header("Authorization", her.bearer()).header("Idempotency-Key", UUID.randomUUID()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"category\":\"LIFT\",\"about\":\"COMMON_AREA\",\"place\":\"Lift\",\"title\":\"Lift stops\",\"description\":\"It stops between two floors.\"}")).andExpect(status().isCreated()), "$.id");
        assertThat(labels(admin, "/api/v1/complaints/" + complaint, "$.raiser.flats[*].label")).as("the flats of the person who raised a complaint").isEqualTo(IN_ORDER);
    }

    /** The same rule in the database and in Java, also for texts that no flat can have today. */
    @Test
    void oneRuleInTheDatabaseAndInJava() {
        List<String> labels = List.of("A-1", "a-1", "A-01", "A-000", "A-0", "", "Penthouse", "A2B10", "B-10/2", "A-999999999999999999999999999999", "000000000000000000000000000000",
                "999999999999999999999999999999", "1-1-1-1-1-1-1-1-1-1-1-1-1-1-1", "ए-१०", "ए-10", "ब विंग-2", "É-2", "A 3", "٣-3", "0000000000000000000000000000000000000012345678901234567890123456789012",
                "x\ty-7");
        for (String label : labels) {
            assertThat(application.queryForObject("select hsp_natural_key(?)", String.class, label)).as(label).isEqualTo(FlatLabelOrder.key(label));
        }
        List<String> sorted = labels.stream().sorted(FlatLabelOrder.NATURAL).toList();
        String values = String.join(",", labels.stream().map(l -> "(?)").toList());
        assertThat(application.queryForList("select l from (values " + values + ") v(l) order by hsp_natural_key(l) collate \"C\", l collate \"C\"", String.class, labels.toArray()))
                .isEqualTo(sorted);
        assertThat(sorted).containsSubsequence("A-0", "A-01", "A-1", "A-999999999999999999999999999999").hasSameSizeAs(labels);
    }

    /** The new columns are the database's own: nobody can write one, the rights and the row level security of the tables are as before. */
    @Test
    void theColumnsBelongToTheDatabase() {
        String columns = "select table_name || '.' || column_name from information_schema.columns where column_name in ('code_sort', 'number_sort', 'flat_label_sort') and is_generated = 'ALWAYS' order by 1";
        assertThat(owner.queryForList(columns, String.class)).containsExactly("bill.flat_label_sort", "bill_run_skip.flat_label_sort", "flat.number_sort", "payment.flat_label_sort", "wing.code_sort");
        assertThat(owner.queryForList("select relname from pg_class where relname in ('bill', 'bill_run_skip', 'flat', 'payment', 'wing') and relkind = 'r' and not relrowsecurity",
                String.class)).isEmpty();
        assertThat(application.queryForObject("select count(*) from flat", Integer.class)).as("without a society the application sees no flat").isZero();
        assertThat(owner.queryForObject("select has_function_privilege('public', 'hsp_natural_key(text)', 'EXECUTE')", Boolean.class)).isFalse();
    }
}
