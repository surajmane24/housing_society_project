package com.hsp.billing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.people.entity.Member;
import com.hsp.people.entity.MemberStatus;
import com.jayway.jsonpath.JsonPath;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** F-008 AC-1.8 to AC-1.10 (B-051, F-006/SEC-1): a long list of empty elements is refused at once, honest lists work as before. */
class HeavyListRequestIT extends AbstractIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired TestLogin login;
    final JdbcTemplate jdbc = OwnerJdbc.template();

    private static final LocalDate TODAY = LocalDate.now(ZoneId.of("Asia/Kolkata"));
    private static final String NOBODY = UUID.randomUUID().toString();

    /** Every request with a list. {@code valid} is a good element for the field check (nothing behind the ids exists). */
    enum Request {
        CHARGE_PREVIEW(HttpMethod.POST, ChargesApi.URL + "/preview", "flatIds", false, Request::charge, i -> "\"" + UUID.randomUUID() + "\""),
        CHARGE_ISSUE(HttpMethod.POST, ChargesApi.URL, "charge.flatIds", false, l -> ChargesApi.issueBody(charge(l), "0".repeat(64)), i -> "\"" + UUID.randomUUID() + "\""),
        MY_SETTINGS(HttpMethod.PUT, "/api/v1/me/notification-settings", "preferences", true, l -> "{\"preferences\":" + l + "}",
                i -> "{\"category\":\"BILLS_PAYMENTS\",\"channel\":\"PUSH\",\"enabled\":false}"),
        HEAD_FLATS(HttpMethod.PUT, "/api/v1/charge-heads/" + NOBODY + "/flats", "flats", true, l -> "{\"version\":0,\"flats\":" + l + "}",
                i -> "{\"flatId\":\"" + UUID.randomUUID() + "\",\"units\":1}"),
        CONFIRM_LINKS(HttpMethod.POST, "/api/v1/flat-link-proposals/confirm", "items", true, l -> "{\"items\":" + l + "}",
                i -> "{\"memberId\":\"" + UUID.randomUUID() + "\",\"memberVersion\":0,\"flatId\":\"" + NOBODY + "\",\"relation\":\"OWNER\",\"household\":\"OWNER\"}"),
        TRANSFER(HttpMethod.POST, "/api/v1/flats/" + NOBODY + "/transfer", "newOwners", true, l -> "{\"date\":\"" + TODAY + "\",\"newOwners\":" + l + ",\"primaryIndex\":0,\"flatVersion\":0}",
                i -> "{\"memberId\":\"" + UUID.randomUUID() + "\"}"),
        TENANCY(HttpMethod.POST, "/api/v1/flats/" + NOBODY + "/tenancy", "tenants", true, l -> "{\"tenants\":" + l + ",\"primaryIndex\":0,\"movedInOn\":\"" + TODAY + "\",\"flatVersion\":0}",
                i -> "{\"memberId\":\"" + UUID.randomUUID() + "\"}"),
        OPENING_BALANCES(HttpMethod.PUT, "/api/v1/opening-balances", "rows", true, l -> "{\"asOn\":\"" + TODAY + "\",\"setupVersion\":null,\"rows\":" + l + "}",
                i -> "{\"flatId\":\"" + UUID.randomUUID() + "\",\"owes\":\"1.00\"}"),
        EXPENSE(HttpMethod.POST, "/api/v1/expenses", "fileIds", false, l -> "{\"fileIds\":" + l + "}", i -> "\"" + UUID.randomUUID() + "\"");

        final HttpMethod method;
        final String path;
        final String list;
        final boolean objects;
        final Function<String, String> body;
        final Function<Integer, String> valid;
        /** On the list of the addresses with one row for every flat, {@code hsp.web.json-large-paths}. */
        final boolean large;

        Request(HttpMethod method, String path, String list, boolean objects, Function<String, String> body, Function<Integer, String> valid) {
            this.method = method;
            this.path = path;
            this.list = list;
            this.objects = objects;
            this.body = body;
            this.valid = valid;
            this.large = List.of(ChargesApi.URL, ChargesApi.URL + "/preview", "/api/v1/opening-balances").contains(path) || path.startsWith("/api/v1/charge-heads/");
        }

        private static String charge(String list) {
            return ChargesApi.form("Lift repair", "FINE", null, "FIXED_PER_FLAT", "\"1.00\"", "SELECTED_FLATS", List.of(), TODAY.plusDays(15)).replace("\"flatIds\":[]", "\"flatIds\":" + list);
        }
    }

    private MockHttpServletResponse send(LoggedIn who, Request r, List<String> elements) throws Exception {
        var request = MockMvcRequestBuilders.request(r.method, r.path).header("Authorization", who.bearer()).contentType(MediaType.APPLICATION_JSON);
        if (r == Request.CHARGE_ISSUE || r == Request.EXPENSE) {
            request.header("Idempotency-Key", UUID.randomUUID().toString());
        }
        return mvc.perform(request.content(r.body.apply("[" + String.join(",", elements) + "]"))).andReturn().getResponse();
    }

    private LoggedIn tenantOf(LoggedIn admin) {
        return login.login(login.member(admin.society(), Set.of(Role.TENANT), MemberStatus.ACTIVE), "WEB");
    }

    /** AC-1.8: about 200 KB of nothing, as an admin and as a tenant (the fields are checked before the role, B-013). Where a request may only have 64 KB: also as much as fits. */
    @ParameterizedTest
    @EnumSource
    void fortyThousandEmptyElementsAreRefusedAtOnce(Request r) throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        LoggedIn tenant = tenantOf(admin);
        send(tenant, r, List.of()); // the first call of a path is slower
        for (String element : r.objects ? List.of("null", "{}") : List.of("null")) {
            for (LoggedIn who : List.of(admin, tenant)) {
                long start = System.nanoTime();
                MockHttpServletResponse answer = send(who, r, Collections.nCopies(40_000, element));
                Duration took = Duration.ofNanos(System.nanoTime() - start);
                System.out.println("HeavyListRequestIT " + r + " 40000 x " + element + ": " + answer.getStatus() + " in " + took.toMillis() + " ms");
                assertThat(took).as(r + " with " + element).isLessThan(Duration.ofSeconds(1));
                assertThat(answer.getContentAsString().length()).isLessThan(1500);
                if (!r.large) {
                    assertThat(answer.getStatus()).as("larger than the body limit of the address (B-004)").isEqualTo(413);
                    if (r == Request.EXPENSE) {
                        continue; // the shorter list: ExpenseCreateIT
                    }
                    answer = send(who, r, Collections.nCopies(60_000 / (element.length() + 1), element)); // as many as fit into the limit
                }
                assertThat(answer.getStatus()).isEqualTo(400);
                assertThat(answer.getContentType()).startsWith("application/problem+json");
                assertThat((String) JsonPath.read(answer.getContentAsString(), "$.code")).isEqualTo("VALIDATION_FAILED");
                assertThat((List<String>) JsonPath.read(answer.getContentAsString(), "$.fieldErrors[*].field")).containsExactly(r.list);
                assertThat((String) JsonPath.read(answer.getContentAsString(), "$.fieldErrors[0].messageKey")).isEqualTo("validation.size");
                assertThat((String) JsonPath.read(answer.getContentAsString(), "$.fieldErrors[0].message")).doesNotContain("{");
            }
        }
    }

    /** Within the size limit: 5,000 (or fewer) empty elements are bounded too. */
    @ParameterizedTest
    @EnumSource(names = {"CHARGE_PREVIEW", "CHARGE_ISSUE", "HEAD_FLATS", "OPENING_BALANCES", "CONFIRM_LINKS", "MY_SETTINGS"})
    void aFullListOfEmptyElementsIsBounded(Request r) throws Exception {
        LoggedIn tenant = tenantOf(login.active(Set.of(Role.SOCIETY_ADMIN)));
        send(tenant, r, List.of());
        int most = switch (r) {
            case CONFIRM_LINKS -> 200;
            case MY_SETTINGS -> 100;
            default -> 5000;
        };
        for (String element : r.objects ? List.of("null", "{}") : List.of("null")) {
            long start = System.nanoTime();
            MockHttpServletResponse answer = send(tenant, r, Collections.nCopies(most, element));
            assertThat(Duration.ofNanos(System.nanoTime() - start)).as(r + " with " + element).isLessThan(Duration.ofSeconds(1));
            assertThat(answer.getStatus()).isEqualTo(400);
            List<String> fields = JsonPath.read(answer.getContentAsString(), "$.fieldErrors[*].field");
            if (element.equals("null")) {
                assertThat(fields).containsExactly(r.list);
            } else {
                assertThat(fields.size()).isBetween(1, most == 5000 ? 20 : most * 5);
            }
        }
    }

    /** AC-1.9: one empty element among good ones is an error at the list; an empty object is an error at its own fields, as before. */
    @ParameterizedTest
    @EnumSource
    void oneEmptyElementIsAFieldErrorAtTheList(Request r) throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        MockHttpServletResponse answer = send(admin, r, List.of(r.valid.apply(0), "null", r.valid.apply(2)));
        if (r == Request.EXPENSE) {
            // F-007: the expense form reports its own rules first; an empty file id is refused there, and nothing is saved
            assertThat(answer.getStatus()).isEqualTo(400);
        } else {
            assertThat(answer.getStatus()).isEqualTo(400);
            assertThat((List<String>) JsonPath.read(answer.getContentAsString(), "$.fieldErrors[*].field")).containsExactly(r.list);
            assertThat((String) JsonPath.read(answer.getContentAsString(), "$.fieldErrors[0].messageKey")).isEqualTo("validation.invalid");
        }
        if (r == Request.HEAD_FLATS || r == Request.OPENING_BALANCES || r == Request.CONFIRM_LINKS || r == Request.MY_SETTINGS) {
            answer = send(admin, r, List.of(r.valid.apply(0), "{}"));
            assertThat(answer.getStatus()).isEqualTo(400);
            assertThat((List<String>) JsonPath.read(answer.getContentAsString(), "$.fieldErrors[*].field")).isNotEmpty().allMatch(f -> f.startsWith(r.list + "[1]."));
            assertThat((List<String>) JsonPath.read(answer.getContentAsString(), "$.fieldErrors[*].messageKey")).containsOnly("validation.required");
        }
        UUID society = admin.society().getId();
        for (String table : List.of("one_time_charge", "charge_head_flat", "flat_link", "tenancy", "opening_balance", "expense", "notification_preference")) {
            assertThat(jdbc.queryForObject("select count(*) from " + table + " where society_id = ?", Integer.class, society)).as(table).isZero();
        }
    }

    /** The texts of a large list are the same as those of any other field: in the language of the person, with the limits filled in. */
    @Test
    void errorsOfALargeListHaveTheirTexts() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        String body = "{\"version\":0,\"flats\":[{\"flatId\":\"" + NOBODY + "\",\"units\":1},{\"flatId\":\"" + NOBODY + "\",\"units\":100}]}";
        for (String language : List.of("en", "hi", "mr")) {
            String json = mvc.perform(MockMvcRequestBuilders.put(Request.HEAD_FLATS.path).header("Authorization", admin.bearer()).header("Accept-Language", language)
                    .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors.length()").value(1))
                    .andExpect(jsonPath("$.fieldErrors[0].field").value("flats[1].units")).andExpect(jsonPath("$.fieldErrors[0].messageKey").value("validation.max"))
                    .andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
            assertThat((String) JsonPath.read(json, "$.fieldErrors[0].message")).contains("99").doesNotContain("{");
        }
    }

    // ---- AC-1.10: the largest honest lists

    private List<String> flats(LoggedIn admin, String code, int count) {
        UUID society = admin.society().getId();
        UUID wing = UUID.randomUUID();
        String audit = "created_at, created_by, updated_at, updated_by";
        String now = "now(), 'test', now(), 'test'";
        jdbc.update("insert into wing (id, society_id, " + audit + ", code) values (?, ?, " + now + ", ?)", wing, society, code);
        List<String> ids = new ArrayList<>();
        List<Object[]> rows = new ArrayList<>();
        for (int i = 1; i <= count; i++) {
            UUID id = UUID.randomUUID();
            ids.add(id.toString());
            rows.add(new Object[] {id, society, wing, String.valueOf(i)});
        }
        jdbc.batchUpdate("insert into flat (id, society_id, " + audit + ", wing_id, number, floor, type, use, area, owner_lives_here) values (?, ?, " + now
                + ", ?, ?, 1, 'TWO_BHK', 'RESIDENTIAL', 850.00, true)", rows);
        return ids;
    }

    @Test
    void largestValidList_fiveThousandFlatsOfAChargeHead() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        List<String> flats = flats(admin, "HL", 5000);
        BillingApi api = new BillingApi(mvc);
        String head = api.head(admin, "Parking", "PER_UNIT", "SELECTED_FLATS", 1, null, null, "500.00");
        String rows = flats.stream().map(f -> "{\"flatId\":\"" + f + "\",\"units\":2}").collect(Collectors.joining(","));
        api.put(admin, "/api/v1/charge-heads/" + head + "/flats", "{\"version\":" + api.headVersion(admin, head) + ",\"flats\":[" + rows + "]}").andExpect(status().isOk());
        assertThat(jdbc.queryForObject("select count(*) from charge_head_flat where society_id = ?", Integer.class, admin.society().getId())).isEqualTo(5000);
        // rows without an amount are valid and change nothing: saving 5,000 real amounts takes minutes (F-005, not a matter of the request)
        String opening = flats.stream().map(f -> "{\"flatId\":\"" + f + "\"}").collect(Collectors.joining(","));
        api.put(admin, "/api/v1/opening-balances", "{\"asOn\":null,\"setupVersion\":null,\"rows\":[" + opening + "]}").andExpect(status().isOk())
                .andExpect(jsonPath("$.rows.length()").value(5000));
    }

    @Test
    void largestValidList_twoThousandFlatsOfAOneTimeCharge() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        List<String> flats = flats(admin, "HO", 2000);
        ChargesApi api = new ChargesApi(mvc);
        String form = ChargesApi.form("Lift repair", "REPAIRS", null, "FIXED_PER_FLAT", "\"10.00\"", "SELECTED_FLATS", flats, TODAY.plusDays(15));
        String issued = api.issue(admin, form);
        assertThat((int) JsonPath.read(issued, "$.flatCount")).isEqualTo(2000);
    }

    @Test
    void largestValidList_linksPeopleAndSettings() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        BillingApi api = new BillingApi(mvc);
        List<String> flats = flats(admin, "HP", 202);
        String items = IntStream.range(0, 200).mapToObj(i -> {
            Member m = login.member(admin.society(), Set.of(Role.OWNER), MemberStatus.ACTIVE);
            long version = jdbc.queryForObject("select version from society_member where id = ?", Long.class, m.getId());
            return "{\"memberId\":\"" + m.getId() + "\",\"memberVersion\":" + version + ",\"flatId\":\"" + flats.get(i) + "\",\"relation\":\"OWNER\",\"household\":\"OWNER\"}";
        }).collect(Collectors.joining(","));
        api.post(admin, "/api/v1/flat-link-proposals/confirm", "{\"items\":[" + items + "]}").andExpect(status().isOk()).andExpect(jsonPath("$.linked").value(200));

        String sold = flats.get(0);
        String owners = people("Owner");
        api.post(admin, "/api/v1/flats/" + sold + "/transfer", "{\"date\":\"" + TODAY + "\",\"newOwners\":" + owners + ",\"primaryIndex\":0,\"flatVersion\":" + api.flatVersion(admin, sold) + "}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.ownerHousehold.members.length()").value(10));
        String let = flats.get(1);
        api.post(admin, "/api/v1/flats/" + let + "/tenancy", "{\"tenants\":" + people("Tenant") + ",\"primaryIndex\":0,\"movedInOn\":\"" + TODAY + "\",\"flatVersion\":" + api.flatVersion(admin, let) + "}")
                .andExpect(status().is2xxSuccessful());
        assertThat(jdbc.queryForObject("select count(*) from flat_link where flat_id = ?::uuid and relation = 'TENANT'", Integer.class, let)).isEqualTo(10);

        String switches = IntStream.range(0, 100).mapToObj(Request.MY_SETTINGS.valid::apply).collect(Collectors.joining(","));
        api.put(admin, Request.MY_SETTINGS.path, "{\"preferences\":[" + switches + "]}").andExpect(status().isOk());
    }

    private static String people(String name) {
        return IntStream.range(0, 10).mapToObj(i -> BillingApi.newPerson(name + " " + (char) ('A' + i), TestLogin.randomMobile().e164())).collect(Collectors.joining(",", "[", "]"));
    }
}
