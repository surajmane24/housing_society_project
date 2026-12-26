package com.hsp.billing;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.MutableClock;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.jayway.jsonpath.JsonPath;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Base of the tests that live through several business days (F-005 design 9.5): the clock is set to a given day (trap 17), the admin logs
 * in again after every move, and the clock is reset after each test. One society, one wing, flats {@code 1..n}, one fixed head.
 */
public abstract class TimeTravelSupport extends AbstractIntegrationTest {

    @Autowired protected MockMvc mvc;
    @Autowired protected TestLogin login;
    @Autowired protected MutableClock clock;
    protected final JdbcTemplate owner = OwnerJdbc.template();

    protected PaymentsApi api;
    protected LoggedIn admin;
    protected List<String> flats;

    @AfterEach
    protected void resetClock() {
        clock.reset();
    }

    /** Moves the clock to this business day (noon India) and logs the admin in again. */
    protected void day(LocalDate day) {
        clock.setToday(day);
        LoggedIn in = login.login(admin.member(), "WEB");
        admin = new LoggedIn(admin.society(), in.person(), in.member(), in.sessionId(), in.bearer());
    }

    /**
     * A society with a wing {@code wing}, {@code flatCount} flats and one FIXED_PER_FLAT head with {@code rate}; the clock is on {@code start}.
     * Settings are saved with the first billing month {@code first}, bill day 1, due after 15 days, and the given late-fee JSON.
     */
    protected void society(String wing, int flatCount, String rate, LocalDate start, YearMonth first, String lateFeeJson) throws Exception {
        admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        api = new PaymentsApi(mvc);
        day(start);
        String w = api.wing(admin, wing);
        flats = new java.util.ArrayList<>();
        for (int i = 1; i <= flatCount; i++) {
            flats.add(api.flat(admin, w, String.valueOf(i)));
        }
        api.head(admin, "Maintenance", "FIXED_PER_FLAT", "ALL_FLATS", 1, rate, null, null);
        settings(first, lateFeeJson, null);
    }

    protected void settings(YearMonth first, String lateFeeJson, Long version) throws Exception {
        Long v = version != null ? version : (owner.queryForObject("select count(*) from billing_settings where society_id = ?", Integer.class, admin.society().getId()) == 0 ? null
                : ((Number) PaymentsApi.readAny(api.get(admin, "/api/v1/billing-settings"), "$.version")).longValue());
        api.put(admin, "/api/v1/billing-settings", "{\"autoBilling\":false,\"firstBillingMonth\":\"" + first + "\",\"billDay\":1,\"dueDays\":15,\"billNote\":null,\"version\":" + v
                + (lateFeeJson == null ? "" : ",\"lateFee\":" + lateFeeJson) + "}").andExpect(status().isOk());
    }

    protected static String interest(String rate, int grace) {
        return "{\"method\":\"SIMPLE_INTEREST\",\"rate\":\"" + rate + "\",\"amount\":null,\"graceDays\":" + grace + "}";
    }

    protected static String fixed(String amount, int grace) {
        return "{\"method\":\"FIXED_AMOUNT\",\"rate\":null,\"amount\":\"" + amount + "\",\"graceDays\":" + grace + "}";
    }

    protected static final String OFF = "{\"method\":\"OFF\",\"rate\":null,\"amount\":null,\"graceDays\":null}";

    /** Runs the bills of a month by hand on the day the clock shows; returns the JSON of the run. */
    protected String run(YearMonth month) throws Exception {
        return api.post(admin, "/api/v1/bill-runs", "{\"month\":\"" + month + "\"}").andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
    }

    protected String preview(YearMonth month) throws Exception {
        return api.get(admin, "/api/v1/bill-runs/preview?month=" + month).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    /** The id of the live or cancelled bill of this flat and month. */
    protected String billId(String flat, YearMonth month) throws Exception {
        String page = api.get(admin, "/api/v1/bills?month=" + month + "&flatId=" + flat + "&sort=billNumber,desc").andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(page, "$.items[0].id");
    }

    protected String bill(String flat, YearMonth month) throws Exception {
        return api.get(admin, "/api/v1/bills/" + billId(flat, month)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    protected String account(String flat) throws Exception {
        return api.get(admin, "/api/v1/flat-accounts/" + flat).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    /** Outstanding of the bill of a month in the account of the flat; 0.00 when it is not among the open dues. */
    protected BigDecimal outstanding(String account, String billNumber) {
        List<String> found = JsonPath.read(account, "$.dues[?(@.billNumber == '" + billNumber + "')].outstanding");
        return found.isEmpty() ? new BigDecimal("0.00") : new BigDecimal(found.get(0));
    }

    protected BigDecimal openingOutstanding(String account) {
        List<String> found = JsonPath.read(account, "$.dues[?(@.kind == 'OPENING')].outstanding");
        return found.isEmpty() ? new BigDecimal("0.00") : new BigDecimal(found.get(0));
    }

    protected BigDecimal dec(String json, String path) {
        Object o = JsonPath.read(json, path);
        return new BigDecimal(o.toString());
    }

    /** UPI payment of the day; returns the payment id. */
    protected String pay(String flat, String amount, String reference) throws Exception {
        return PaymentsApi.read(api.pay(admin, PaymentsApi.form(flat, amount, "UPI", clock.instant().atZone(java.time.ZoneId.of("Asia/Kolkata")).toLocalDate(), reference, null, null, null, "Asha Patil", null))
                .andExpect(status().isCreated()), "$.payment.id");
    }

    protected String payOn(String flat, String amount, String reference, LocalDate receivedOn) throws Exception {
        return api.pay(admin, PaymentsApi.form(flat, amount, "UPI", receivedOn, reference, null, null, null, "Asha Patil", null)).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
    }

    protected void reverse(String paymentId) throws Exception {
        api.post(admin, "/api/v1/payments/" + paymentId + "/reverse", "{\"kind\":\"PAYMENT_FAILED\",\"reason\":\"Cheque bounced\",\"version\":0}").andExpect(status().isOk());
    }
}
