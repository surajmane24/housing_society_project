package com.hsp.billing;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.people.entity.Member;
import java.time.LocalDate;
import java.time.YearMonth;

/**
 * The flat of F-005 US-15 and US-16: one flat, the old owner pays December and part of January; a new owner "since 10-Jan-2027" and a
 * tenant "since 15-Jan-2027" join; more payments follow. The clock ends on 2027-02-02.
 *
 * <pre>
 *  1-Dec  December bill 3,837.50          10-Dec  payment A 3,837.50 (December paid)
 *  1-Jan  January bill 3,837.50           5-Jan   payment B 1,000.00 (January part)
 * 10-Jan  new owner N since 10-Jan        15-Jan  tenant T moves in
 * 20-Jan  payment C 500.00 (January)      1-Feb   February bill 3,837.50   2-Feb  payment D 2,337.50 (January paid)
 * </pre>
 */
abstract class ResidentWorldSupport extends TimeTravelSupport {

    String flat;
    Member newOwner;
    Member tenant;
    String payA;
    String payB;
    String payC;
    String payD;

    void residentWorld(String wing) throws Exception {
        society(wing, 1, "3837.50", LocalDate.of(2026, 11, 30), YearMonth.of(2026, 12), interest("12.00", 0));
        flat = flats.get(0);
        newOwner = BillsApiSupport.person(login, admin, "Nina Owner", Role.OWNER);
        tenant = BillsApiSupport.person(login, admin, "Tara Tenant", Role.TENANT);
        day(LocalDate.of(2026, 12, 1));
        run(YearMonth.of(2026, 12));
        day(LocalDate.of(2026, 12, 10));
        payA = payId(pay(flat, "3837.50", "UPI000000A"));
        day(LocalDate.of(2027, 1, 1));
        run(YearMonth.of(2027, 1));
        day(LocalDate.of(2027, 1, 5));
        payB = payId(pay(flat, "1000.00", "UPI000000B"));
        day(LocalDate.of(2027, 1, 10));
        addOwnerSince(newOwner, "2027-01-10");
        day(LocalDate.of(2027, 1, 15));
        BillsApiSupport.addTenant(api, admin, flat, tenant, "2027-01-15");
        day(LocalDate.of(2027, 1, 20));
        payC = payId(pay(flat, "500.00", "UPI000000C"));
        day(LocalDate.of(2027, 2, 1));
        run(YearMonth.of(2027, 2));
        day(LocalDate.of(2027, 2, 2));
        payD = payId(pay(flat, "2337.50", "UPI000000D"));
    }

    /** {@code pay} returns the payment id already. */
    static String payId(String id) {
        return id;
    }

    void addOwnerSince(Member m, String since) throws Exception {
        api.post(admin, "/api/v1/flats/" + flat + "/owners", "{\"person\":" + BillingApi.existing(m.getId()) + ",\"ownerSince\":\"" + since + "\",\"flatVersion\":"
                + api.flatVersion(admin, flat) + "}").andExpect(status().isCreated());
    }

    LoggedIn as(Member m) {
        return login.login(m, "WEB");
    }

    /** The old data of F-003: an owner link with no date. */
    void ownerWithoutDate(Member m) {
        owner.update("update flat_link set moved_in_on = null where member_id = ? and relation = 'OWNER'", m.getId());
    }
}
