package com.hsp.common.testsupport;

import com.hsp.common.contact.MobileNumber;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicLong;

/**
 * TEST ONLY (F-005 AC-1.1). One counter for the whole test run with a random start, so a number never repeats inside a run
 * (a plain random draw does, by the birthday effect, and the repeat showed up as a rare red test). The numbers start with 8 and
 * 9 digits follow: no fixed number of any test uses that range (they use 98765…, 91234…, 9000000…, 9999999…).
 */
public final class UniqueMobiles {

    private static final long RANGE = 1_000_000_000L;
    private static final AtomicLong NEXT = new AtomicLong(ThreadLocalRandom.current().nextLong(RANGE));

    private UniqueMobiles() {
    }

    /** The next ten digits, "8" + 9 digits; distinct for {@link #RANGE} calls in one JVM. */
    public static String next() {
        long n = Math.floorMod(NEXT.getAndIncrement(), RANGE);
        return "8" + String.format("%09d", n);
    }

    public static MobileNumber nextNumber() {
        return MobileNumber.of(next());
    }
}
