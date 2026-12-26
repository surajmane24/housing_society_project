package com.hsp.common.testsupport;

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
        return "t" + mobile.substring(mobile.length() - 10) + "@example.in";
    }

    /** A new person with his address, not confirmed. */
    public static Person person(String name, MobileNumber mobile) {
        Person person = new Person(name, mobile);
        person.setEmail(emailOf(mobile));
        return person;
    }

    /** People from before F-025 have no address (US-7). Only the table owner can make such a row. */
    public static void withoutAddress(JdbcTemplate owner, UUID personId) {
        owner.update("update person set email = null, email_confirmed_at = null where id = ?", personId);
    }
}
