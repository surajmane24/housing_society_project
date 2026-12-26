package com.hsp.common.testsupport;

import java.util.TimeZone;
import org.junit.jupiter.api.extension.AfterAllCallback;
import org.junit.jupiter.api.extension.BeforeAllCallback;
import org.junit.jupiter.api.extension.ExtensionContext;

/**
 * TEST ONLY (B-080). Runs a test class in another time zone of the JVM and leaves nothing of it behind:
 * {@code @RegisterExtension static final JvmTimeZone ZONE = new JvmTimeZone("UTC");}. A database connection takes the zone of the JVM when
 * it is opened and keeps it. So the connections are renewed after the change and again after the zone is back; otherwise a later test
 * writes times that are hours off. <b>Never call {@code TimeZone.setDefault} in a test yourself.</b>
 */
public final class JvmTimeZone implements BeforeAllCallback, AfterAllCallback {

    private final TimeZone wanted;
    private TimeZone before;

    public JvmTimeZone(String zone) {
        this.wanted = TimeZone.getTimeZone(java.time.ZoneId.of(zone)); // ZoneId: an unknown name is an error, not GMT
    }

    @Override
    public void beforeAll(ExtensionContext context) {
        change();
    }

    @Override
    public void afterAll(ExtensionContext context) {
        restore();
    }

    /** Runs the action with the JVM and every connection in this zone. */
    public static void in(String zone, Runnable action) {
        JvmTimeZone z = new JvmTimeZone(zone);
        z.change();
        try {
            action.run();
        } finally {
            z.restore();
        }
    }

    /** The fault of B-080 on purpose: the JVM is in its own zone, but every connection was opened while it was in this one. */
    public static void withConnectionsOf(String zone, Runnable action) {
        JvmTimeZone z = new JvmTimeZone(zone);
        z.change();
        try {
            TestPools.awaitFull(); // all open again, in the other zone
            TimeZone.setDefault(z.before);
            action.run();
        } finally {
            z.restore();
        }
    }

    void change() {
        before = TimeZone.getDefault();
        TimeZone.setDefault(wanted);
        TestPools.renewAllConnections();
    }

    void restore() {
        TimeZone.setDefault(before);
        TestPools.renewAllConnections();
    }
}
