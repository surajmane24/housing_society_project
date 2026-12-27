package com.hsp.common.testsupport;

import com.hsp.common.contact.EmailAddress;
import com.hsp.common.contact.MobileNumber;
import com.hsp.people.entity.Person;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Test helper (F-025 design 10.2, AC-3.7): every person of the test data has an address, because his login code goes there. Production code never
 * makes an address from a number; only this class does.
 */
public final class TestPeople {

    /** The SQL form of {@link #emailOf} for bulk inserts: {@code " + TestPeople.EMAIL_SQL.formatted("mobile column") + "}. */
    public static final String EMAIL_SQL = "'t' || right(%s, 10) || '@example.in'";

    private TestPeople() {}

    /** {@code t8123456789@example.in}: the address of the person with this number in all test data. */
    public static String emailOf(MobileNumber mobile) {
        return emailOf(mobile.e164());
    }

    /** The same for a number in any notation. */
    public static String emailOf(String mobile) {
        String digits = mobile.replaceAll("[^0-9]", "");
        return "t" + digits.substring(Math.max(0, digits.length() - 10)) + "@example.in";
    }

    /** {@code "email":"t8123456789@example.in",} for the JSON body of a new person with this number. */
    public static String emailField(String mobile) {
        return "\"email\":\"" + emailOf(mobile) + "\",";
    }

    /** The same with an address nobody has, for a body whose number is made on the spot. */
    public static String emailField() {
        return "\"email\":\"p" + UUID.randomUUID().toString().substring(0, 13) + "@example.in\",";
    }

    /** A new person with his address, not confirmed. */
    public static Person person(String name, MobileNumber mobile) {
        return new Person(name, mobile, EmailAddress.of(emailOf(mobile)));
    }

    /** People from before F-025 have no address (US-7). Only the table owner can make such a row: the mark {@code email_exempt} is what V31 gave them. */
    public static void withoutAddress(JdbcTemplate owner, UUID personId) {
        owner.update("update person set email = null, email_confirmed_at = null, email_exempt = true where id = ?", personId);
    }
}
