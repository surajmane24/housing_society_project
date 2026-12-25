package com.hsp.billing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.pdf.PdfSafety;
import com.hsp.common.pdf.PdfText;
import com.hsp.common.security.Role;
import com.hsp.common.tenancy.SocietyContext;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.people.entity.Member;
import com.hsp.people.entity.MemberStatus;
import com.jayway.jsonpath.JsonPath;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URI;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** Security tester, F-006 (05-security-report.md): what the tests of the developer and the tester leave open. {@code _recorded} = today's behaviour of a finding. */
@ExtendWith(OutputCaptureExtension.class)
class OneTimeSecurityTesterIT extends OneTimeSupport {

    private static final YearMonth JAN = YearMonth.of(2027, 1);
    private static final YearMonth FEB = YearMonth.of(2027, 2);

    @Autowired JdbcTemplate appJdbc;

    private MockHttpServletResponse get(LoggedIn who, String path) throws Exception {
        return mvc.perform(MockMvcRequestBuilders.get(URI.create(path)).header("Authorization", who.bearer())).andReturn().getResponse();
    }

    private MockHttpServletResponse issue(LoggedIn who, String key, String body) throws Exception {
        return mvc.perform(MockMvcRequestBuilders.post(ChargesApi.URL).header("Authorization", who.bearer()).header("Idempotency-Key", key).contentType("application/json").content(body)).andReturn().getResponse();
    }

    private LoggedIn with(Role role) {
        return login.login(login.member(admin.society(), Set.of(role), MemberStatus.ACTIVE), "WEB");
    }

    private void world(String wing, int flatCount) throws Exception {
        society(wing, flatCount, "500.00", TODAY, JAN, OFF);
        useCharges();
    }

    /** Another society's admin gets the same answer for a real id as for one that does not exist, and changes nothing. */
    @Test
    void anotherSocietyCannotTellARealChargeFromAnInventedOne() throws Exception {
        world("SA", 2);
        String charge = charges.issueId(admin, ChargesApi.fixed("Lift repair", "1000.00", DUE));
        String bill = oneTimeBill(charge, flats.get(0));
        LoggedIn b = login.active(Set.of(Role.SOCIETY_ADMIN));
        for (String path : List.of(ChargesApi.URL + "/", "/api/v1/bills/", "/api/v1/my-bills/")) {
            String real = path.equals(ChargesApi.URL + "/") ? charge : bill;
            String none = UUID.randomUUID().toString();
            MockHttpServletResponse r = get(b, path + real);
            MockHttpServletResponse n = get(b, path + none);
            assertThat(r.getStatus()).as(path).isEqualTo(n.getStatus()).isIn(403, 404);
            assertThat((String) JsonPath.read(r.getContentAsString(), "$.code")).isEqualTo(JsonPath.read(n.getContentAsString(), "$.code"));
            assertThat((String) JsonPath.read(r.getContentAsString(), "$.detail")).isEqualTo(JsonPath.read(n.getContentAsString(), "$.detail"));
        }
        assertThat(get(b, "/api/v1/bills/" + bill + "/pdf").getStatus()).isEqualTo(404);
        for (String list : List.of("/api/v1/bills?chargeId=" + charge, ChargesApi.URL + "?search=Lift")) {
            MockHttpServletResponse r = get(b, list);
            assertThat(r.getStatus()).isEqualTo(200);
            assertThat((Integer) JsonPath.read(r.getContentAsString(), "$.totalItems")).as(list).isZero();
            assertThat(r.getContentAsString()).doesNotContain("Lift repair").doesNotContain("1000.00");
        }
        api.post(b, ChargesApi.URL + "/" + charge + "/cancel", "{\"reason\":\"Foreign cancel\",\"confirmLiveBills\":2}").andExpect(status().isNotFound());
        api.post(b, "/api/v1/bills/" + bill + "/cancel", "{\"reason\":\"Foreign cancel\",\"version\":0}").andExpect(status().isNotFound());
        assertThat(count("bill", "status = 'ISSUED'")).isEqualTo(2);
        assertThat(count("one_time_charge", "cancelled_at is null")).isEqualTo(1);
    }

    /** The preview token gives no right: from another society, for other content, or from somebody without the permission it issues nothing. */
    @Test
    void aPreviewTokenGivesNoRight() throws Exception {
        world("SB", 2);
        String form = ChargesApi.fixed("Lift repair", "1000.00", DUE, flats.get(0));
        String token = charges.token(admin, form);
        LoggedIn b = login.active(Set.of(Role.SOCIETY_ADMIN));
        api.flat(b, api.wing(b, "SB"), "1");
        MockHttpServletResponse r = issue(b, UUID.randomUUID().toString(), ChargesApi.issueBody(form, token));
        assertThat(r.getStatus()).isEqualTo(409);
        assertThat(r.getContentAsString()).contains("CHARGE_PREVIEW_STALE").doesNotContain("SB-1").doesNotContain(flats.get(0));
        // the token of 1000.00 does not issue 9000.00, another title, date or flat
        for (String other : List.of(ChargesApi.fixed("Lift repair", "9000.00", DUE, flats.get(0)), ChargesApi.fixed("Lift repairs", "1000.00", DUE, flats.get(0)),
                ChargesApi.fixed("Lift repair", "1000.00", DUE.plusDays(1), flats.get(0)), ChargesApi.fixed("Lift repair", "1000.00", DUE, flats.get(1)), ChargesApi.fixed("Lift repair", "1000.00", DUE))) {
            MockHttpServletResponse x = issue(admin, UUID.randomUUID().toString(), ChargesApi.issueBody(other, token));
            assertThat(x.getStatus()).as(other).isEqualTo(409);
            assertThat(x.getContentAsString()).contains("CHARGE_PREVIEW_STALE");
        }
        for (Role role : List.of(Role.OWNER, Role.TENANT, Role.FAMILY_MEMBER, Role.COMMITTEE_MEMBER)) {
            assertThat(issue(with(role), UUID.randomUUID().toString(), ChargesApi.issueBody(form, token)).getStatus()).as("%s", role).isEqualTo(403);
        }
        nothingOfAChargeWasSaved();
    }

    /** Replaying a saved key: refused with no trace of the charge for a resident and for a treasurer who lost the role with a token still running. */
    @Test
    void aReplayByAPersonWithoutTheRightShowsNothing() throws Exception {
        world("SC", 1);
        LoggedIn treasurer = with(Role.TREASURER);
        String form = ChargesApi.fixed("Lift repair", "1000.00", DUE);
        String key = UUID.randomUUID().toString();
        String body = ChargesApi.issueBody(form, charges.token(treasurer, form));
        MockHttpServletResponse first = issue(treasurer, key, body);
        assertThat(first.getStatus()).isEqualTo(201);
        String id = JsonPath.read(first.getContentAsString(), "$.id");
        MockHttpServletResponse resident = issue(with(Role.OWNER), key, body);
        assertThat(resident.getStatus()).isEqualTo(403);
        assertThat(resident.getContentAsString()).doesNotContain(id).doesNotContain("Lift");
        owner.update("update society_member set status = 'DEACTIVATED' where id = ?", treasurer.member().getId());
        MockHttpServletResponse gone = issue(treasurer, key, body);
        assertThat(gone.getStatus()).isIn(401, 403);
        assertThat(gone.getContentAsString()).doesNotContain(id).doesNotContain("Lift");
        assertThat(count("one_time_charge")).isEqualTo(1);
    }

    @Test
    void extraFieldsChangeNothing() throws Exception {
        world("SD", 1);
        String form = ChargesApi.fixed("Lift repair", "1000.00", DUE);
        String extra = "\"id\":\"" + UUID.randomUUID() + "\",\"societyId\":\"" + UUID.randomUUID() + "\",\"chargeDate\":\"2020-01-01\",\"total\":\"0.01\",\"flatCount\":99,\"amount\":\"0.01\",\"status\":\"CANCELLED\","
                + "\"issuedByMemberId\":\"" + UUID.randomUUID() + "\",\"issuedAt\":\"2020-01-01T00:00:00Z\",\"requestHash\":\"x\",\"cancelledAt\":\"2020-01-01T00:00:00Z\",\"version\":7,\"deletedAt\":\"2020-01-01T00:00:00Z\",";
        String body = "{" + extra + "\"charge\":{" + extra + form.substring(1) + ",\"previewToken\":\"" + charges.token(admin, form) + "\"}";
        int code = issue(admin, UUID.randomUUID().toString(), body).getStatus();
        assertThat(code).isIn(201, 400);
        if (code == 201) {
            Map<String, Object> row = owner.queryForMap("select charge_date::text d, total, flat_count n, issued_by_member_id m, cancelled_at c, deleted_at x, version v from one_time_charge where society_id = ?", societyId());
            assertThat(row).containsEntry("d", "2026-12-23").containsEntry("total", new BigDecimal("1000.00")).containsEntry("n", 1).containsEntry("m", admin.member().getId()).containsEntry("c", null).containsEntry("x", null).containsEntry("v", 0L);
            assertThat(count("bill", "status = 'ISSUED' and total = 1000.00")).isEqualTo(1);
        }
    }

    /** Lists: wrong or hostile parameters are a 4xx or plain text, never a server error, and never show SQL. */
    @Test
    void hostileParametersOfTheLists() throws Exception {
        world("SE", 1);
        charges.issue(admin, ChargesApi.fixed("Lift 100% repair", "1000.00", DUE));
        String u = ChargesApi.URL;
        List<String> wrong = new ArrayList<>();
        for (String p : List.of(u + "?sort=requestHash", u + "?sort=societyId,desc", u + "?sort=title%3Bdrop%20table%20bill", u + "?category=BOOKING", u + "?chargeDateFrom=2027-13-45", u + "?search=" + "a".repeat(61),
                u + "?search=%27%20or%201%3D1%20--", u + "?search=_", u + "?search=%5C", u + "?search=a%00b", u + "?page=-1", u + "?page=100000", u + "?size=100000", u + "/not-an-id", u + "?chargeDateFrom=0001-01-01",
                u + "?chargeDateFrom=%2B999999999-12-31", u + "?chargeDateTo=-999999999-01-01", u + "?chargeDateFrom=2027-01-01&chargeDateTo=2026-01-01", "/api/v1/bills?chargeId=nope", "/api/v1/bills?kind=PENALTY",
                "/api/v1/bills?month=%2B999999999-12", "/api/v1/bills?month=-999999999-01", "/api/v1/bills?month=0000-01", "/api/v1/bills?sort=oneTimeChargeId", "/api/v1/my-bills?sort=title")) {
            MockHttpServletResponse r = get(admin, p);
            if (r.getStatus() >= 500) {
                wrong.add(r.getStatus() + " " + p);
            }
            assertThat(r.getContentAsString()).as(p).doesNotContain("select ").doesNotContain("org.").doesNotContain("SQL");
        }
        assertThat(wrong).as("server errors").isEmpty();
        // SEC-4 = B-054 (fixed in F-009, turned round): the largest page number was a server error, now it is refused; the answer shows nothing
        MockHttpServletResponse last = get(admin, u + "?page=2147483647");
        assertThat(last.getStatus()).isEqualTo(400);
        assertThat(last.getContentAsString()).contains("VALIDATION_FAILED").contains("\"page\"").doesNotContain("Exception").doesNotContain("offset");
        assertThat((Integer) JsonPath.read(get(admin, u + "?search=%25").getContentAsString(), "$.totalItems")).isEqualTo(1);
        assertThat((Integer) JsonPath.read(get(admin, u + "?search=_").getContentAsString(), "$.totalItems")).isZero();
        assertThat(get(admin, u + "?sort=requestHash").getStatus()).isEqualTo(400);
    }

    @Test
    void hostileBodiesAreRefusedAndNotRepeated() throws Exception {
        world("SF", 1);
        for (String rate : List.of("1e999999999", "\"1E+400\"", "\"NaN\"", "\"SENTINELtext\"", "\"0x10\"", "[\"1\"]", "{}", "\"" + "9".repeat(5000) + "\"", "0." + "0".repeat(900) + "1")) {
            MockHttpServletResponse r = charges.preview(admin, ChargesApi.form("Lift repair", "FINE", null, "FIXED_PER_FLAT", rate, "ALL_FLATS", null, DUE)).andReturn().getResponse();
            assertThat(r.getStatus()).as(rate.substring(0, Math.min(20, rate.length()))).isEqualTo(400);
            assertThat(r.getContentAsString().length()).isLessThan(2000);
            assertThat(r.getContentAsString()).doesNotContain("SENTINEL").doesNotContain("jackson").doesNotContain("com.hsp");
        }
        for (String text : List.of("a\\u0000bcd", "ab\\ncd", "ab\\rcd: x", "ab\\u2028cd", "ab\\u2066cd", "ab\\u001bcd")) {
            charges.preview(admin, ChargesApi.form(text, "FINE", null, "FIXED_PER_FLAT", "\"1.00\"", "ALL_FLATS", null, DUE)).andExpect(status().isBadRequest());
            charges.preview(admin, ChargesApi.form("Lift repair", "FINE", text, "FIXED_PER_FLAT", "\"1.00\"", "ALL_FLATS", null, DUE)).andExpect(status().isBadRequest());
            api.post(admin, ChargesApi.URL + "/" + UUID.randomUUID() + "/cancel", "{\"reason\":\"" + text + "\",\"confirmLiveBills\":1}").andExpect(status().isBadRequest());
        }
        nothingOfAChargeWasSaved();
    }

    /**
     * F-006/SEC-1, fixed by B-051 (F-008 AC-1.11; before the fix this test recorded one error for each empty id, and 40,000 took 109 seconds): an empty
     * flat id is one error at the list, and a list over the limit is refused before its elements are looked at, however long it is.
     */
    @Test
    void emptyFlatIdsAreOneErrorAndAreRefusedAtOnceAlsoForATenant() throws Exception {
        world("SG", 1);
        LoggedIn tenant = with(Role.TENANT);
        charges.preview(tenant, emptyFlatIds(1)); // the first call is slower
        for (int n : new int[] {1_500, 5_000, 40_000}) {
            long start = System.nanoTime();
            MockHttpServletResponse r = charges.preview(tenant, emptyFlatIds(n)).andReturn().getResponse();
            assertThat(java.time.Duration.ofNanos(System.nanoTime() - start)).as(n + " empty ids").isLessThan(java.time.Duration.ofSeconds(1));
            assertThat(r.getStatus()).as("the fields are checked before the role (B-013)").isEqualTo(400);
            assertThat((List<String>) JsonPath.read(r.getContentAsString(), "$.fieldErrors[*].field")).containsExactly("flatIds");
            assertThat((String) JsonPath.read(r.getContentAsString(), "$.fieldErrors[0].messageKey")).isEqualTo(n > 5_000 ? "validation.size" : "validation.invalid");
        }
        nothingOfAChargeWasSaved();
    }

    static String emptyFlatIds(int n) {
        return ChargesApi.form("Lift repair", "FINE", null, "FIXED_PER_FLAT", "\"1.00\"", "SELECTED_FLATS", List.of(), DUE).replace("\"flatIds\":[]", "\"flatIds\":[" + String.join(",", Collections.nCopies(n, "null")) + "]");
    }

    /** O-1 of the test report: what a tenant can read, and work out, about a one-time bill from before his move-in from the late-fee breakdown. */
    @Test
    void theLateFeeBreakdownTellsATenantAboutAnEarlierCharge_recorded() throws Exception {
        society("SH", 1, "500.00", TODAY, FEB, interest("12.00", 0));
        useCharges();
        String flat = flats.get(0);
        String hidden = oneTimeBill(charges.issueId(admin, ChargesApi.form("Secret fine", "FINE", "Secret reason", "FIXED_PER_FLAT", "\"10000.00\"", "ALL_FLATS", null, DUE)), flat);
        String number = owner.queryForObject("select bill_number from bill where id = ?::uuid", String.class, hidden);
        Member tenant = BillsApiSupport.person(login, admin, "Tara Tenant", Role.TENANT);
        day(LocalDate.of(2027, 1, 15));
        BillsApiSupport.addTenant(api, admin, flat, tenant, "2027-01-15");
        day(LocalDate.of(2027, 2, 1));
        run(FEB);
        String feb = billId(flat, FEB);
        LoggedIn t = login.login(tenant, "WEB");
        assertThat(get(t, "/api/v1/my-bills/" + hidden).getStatus()).isEqualTo(404);
        String seen = get(t, "/api/v1/my-bills/" + feb).getContentAsString();
        String pdf = PdfText.of(get(t, "/api/v1/my-bills/" + feb + "/pdf").getContentAsByteArray());
        // without the ids and times, in which "10000" can stand by chance
        String words = (seen + pdf).replaceAll("[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}|[0-9]{2}:[0-9]{2}:[0-9]{2}\\.[0-9]+", "");
        assertThat(words).doesNotContain("Secret").doesNotContain("FINE").doesNotContain("10000").doesNotContain("10,000");
        // SEC-2: number, id, days and fee of the hidden bill are there; with the rate on his own bill they give its due date and its amount
        assertThat((String) JsonPath.read(seen, "$.lateFeeItems[0].billNumber")).isEqualTo(number);
        assertThat((String) JsonPath.read(seen, "$.lateFeeItems[0].lateBillId")).isEqualTo(hidden);
        assertThat(pdf).contains(number);
        int days = JsonPath.read(seen, "$.lateFeeItems[0].days");
        LocalDate due = LocalDate.parse(JsonPath.read(seen, "$.lateFeeItems[0].countedTo")).minusDays(days);
        assertThat(due).isEqualTo(DUE);
        BigDecimal amount = dec(seen, "$.lateFeeItems[0].amount").multiply(new BigDecimal("36500")).divide(dec(seen, "$.lateFeeRule.rate").multiply(new BigDecimal(days)), 2, RoundingMode.HALF_UP);
        assertThat(amount).isBetween(new BigDecimal("9995.00"), new BigDecimal("10005.00"));
    }

    /** Title and description with markup and addresses: the bill PDF and the receipt hold no link, action or outside object. */
    @Test
    void theDocumentsOfAHostileChargeCanDoNothing() throws Exception {
        world("SI", 1);
        String title = "<a href=javascript:alert(1)>Pay</a> =1+1 %s ${x}";
        String description = "https://example.com/pay <img src=x onerror=alert(1)> [x](javascript:alert(1)) ) Tj ET";
        String bill = oneTimeBill(charges.issueId(admin, ChargesApi.form(title, "OTHER", description, "FIXED_PER_FLAT", "\"1000.00\"", "ALL_FLATS", null, DUE)), flats.get(0));
        String payment = pay(flats.get(0), "1000.00", "UPI0000SI01");
        MockHttpServletResponse b = get(admin, "/api/v1/bills/" + bill + "/pdf");
        MockHttpServletResponse r = get(admin, "/api/v1/payments/" + payment + "/receipt");
        for (MockHttpServletResponse d : List.of(b, r)) {
            assertThat(PdfSafety.problems(d.getContentAsByteArray())).isEmpty();
            assertThat(PdfText.of(d.getContentAsByteArray())).contains("javascript:alert(1)");
            assertThat(PdfSafety.info(d.getContentAsByteArray())).noneMatch(i -> i.contains("javascript"));
            assertThat(d.getHeader("Content-Disposition")).startsWith("attachment;").doesNotContain("javascript");
            assertThat(d.getHeader("Cache-Control")).contains("no-store");
            assertThat(d.getHeader("X-Content-Type-Options")).isEqualTo("nosniff");
        }
        for (String path : List.of("/api/v1/bills/" + bill + "/pdf", ChargesApi.URL, ChargesApi.URL + "/defaults")) {
            assertThat(mvc.perform(MockMvcRequestBuilders.get(path)).andReturn().getResponse().getStatus()).as(path).isEqualTo(401);
        }
    }

    @Test
    void eightCancelsAtOnceCancelOnce() throws Exception {
        world("SJ", 3);
        String charge = charges.issueId(admin, ChargesApi.fixed("Lift repair", "1000.00", DUE));
        List<Integer> codes = together(8, () -> api.post(admin, ChargesApi.URL + "/" + charge + "/cancel", "{\"reason\":\"Issued by mistake\",\"confirmLiveBills\":3}").andReturn().getResponse().getStatus());
        assertThat(codes).filteredOn(c -> c == 200).as("%s", codes).hasSize(1);
        assertThat(codes).filteredOn(c -> c == 409).as("%s", codes).hasSize(7);
        assertThat(count("audit_log", "action = 'ONE_TIME_CHARGE_CANCELLED'")).isEqualTo(1);
        assertThat(count("audit_log", "action = 'BILL_CANCELLED'")).isEqualTo(3);
        assertThat(count("flat_due", "voided_at is null")).isZero();
    }

    private static <T> List<T> together(int n, Callable<T> job) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(n);
        try {
            CountDownLatch go = new CountDownLatch(1);
            List<Future<T>> fs = new ArrayList<>();
            for (int i = 0; i < n; i++) {
                fs.add(pool.submit(() -> {
                    go.await();
                    return job.call();
                }));
            }
            go.countDown();
            List<T> out = new ArrayList<>();
            for (Future<T> f : fs) {
                out.add(f.get());
            }
            return out;
        } finally {
            pool.shutdownNow();
        }
    }

    /** Cancelling, searching and refused calls: no title, description, reason, name or amount in the log; who did it is in the audit row. */
    @Test
    void logAndAuditOfCancelSearchAndRefusals(CapturedOutput output) throws Exception {
        world("SK", 2);
        Member res = BillsApiSupport.person(login, admin, "Quentin Zorander", Role.OWNER);
        BillsApiSupport.addOwner(api, admin, flats.get(0), res);
        LoggedIn treasurer = with(Role.TREASURER);
        String charge = charges.issueId(admin, ChargesApi.form("Titlewombat", "FINE", "Descwombat", "FIXED_PER_FLAT", "\"7654.32\"", "ALL_FLATS", null, DUE));
        get(admin, ChargesApi.URL + "?search=Titlewombat");
        get(login.login(res, "WEB"), "/api/v1/my-bills/" + oneTimeBill(charge, flats.get(0)) + "/pdf");
        api.post(treasurer, ChargesApi.URL + "/" + charge + "/cancel", "{\"reason\":\"Reasonwombat\",\"confirmLiveBills\":1}").andExpect(status().isBadRequest());
        api.post(treasurer, ChargesApi.URL + "/" + charge + "/cancel", "{\"reason\":\"Reasonwombat\",\"confirmLiveBills\":2}").andExpect(status().isOk());
        api.post(treasurer, ChargesApi.URL + "/" + charge + "/cancel", "{\"reason\":\"Reasonwombat\",\"confirmLiveBills\":2}").andExpect(status().isConflict());
        assertThat(output.getAll()).contains("request completed");
        for (String secret : List.of("Titlewombat", "Descwombat", "Reasonwombat", "7654.32", "Quentin", "Zorander")) {
            assertThat(output.getAll()).as("log: " + secret).doesNotContain(secret);
        }
        List<Map<String, Object>> rows = owner.queryForList("select action, actor, detail::text d from audit_log where society_id = ? and action in ('ONE_TIME_CHARGE_CANCELLED', 'BILL_CANCELLED')", societyId());
        assertThat(rows).hasSize(3).allSatisfy(r -> {
            assertThat(r).containsEntry("actor", treasurer.person().getId().toString());
            assertThat((String) r.get("d")).contains("Reasonwombat").doesNotContain("Zorander").doesNotContain("Titlewombat").doesNotContain("+91");
        });
    }

    /** The database as the app role: no way round the policy, no DELETE or TRUNCATE, and a bill cannot be tied to another society's charge. */
    @Test
    void theDatabaseKeepsChargesOfSocietiesApart() throws Exception {
        world("SL", 1);
        String bill = oneTimeBill(charges.issueId(admin, ChargesApi.fixed("Lift repair", "1000.00", DUE)), flats.get(0));
        UUID a = societyId();
        LoggedIn b = login.active(Set.of(Role.SOCIETY_ADMIN));
        api.flat(b, api.wing(b, "SL"), "1");
        String foreign = charges.issueId(b, ChargesApi.fixed("Foreign", "5.00", DUE));
        assertThat(owner.queryForObject("select relrowsecurity and pg_get_userbyid(relowner) <> 'hsp_app' from pg_class where relname = 'one_time_charge'", Boolean.class)).isTrue();
        for (String p : List.of("DELETE", "TRUNCATE", "REFERENCES", "TRIGGER")) {
            assertThat(owner.queryForObject("select has_table_privilege('hsp_app', 'one_time_charge', ?)", Boolean.class, p)).as(p).isFalse();
        }
        assertThatThrownBy(() -> SocietyContext.runAs(a, () -> tx.execute(s -> appJdbc.update("update bill set one_time_charge_id = ?::uuid where id = ?::uuid", foreign, bill))))
                .isInstanceOf(DataAccessException.class).hasStackTraceContaining("fk_bill_one_time_charge");
        assertThatThrownBy(() -> SocietyContext.runAs(a, () -> tx.execute(s -> appJdbc.update("update one_time_charge set society_id = ?", b.society().getId())))).isInstanceOf(DataAccessException.class);
        assertThat(SocietyContext.<Long>runAs(a, () -> tx.execute(s -> appJdbc.queryForObject("select count(*) from one_time_charge where id = ?::uuid", Long.class, foreign)))).isZero();
        // SEC-3 (as B-042 for payments): only the code, not the database, keeps an issued charge and bill unchanged
        assertThat(SocietyContext.<Integer>runAs(a, () -> tx.execute(s -> {
            int n = appJdbc.update("update one_time_charge set total = 1.00, title = 'Changed'");
            s.setRollbackOnly();
            return n;
        }))).as("recorded").isEqualTo(1);
    }
}
