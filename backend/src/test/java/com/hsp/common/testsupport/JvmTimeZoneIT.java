package com.hsp.common.testsupport;

import static org.assertj.core.api.Assertions.assertThat;

import com.zaxxer.hikari.HikariDataSource;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.TimeZone;
import javax.sql.DataSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * F-012 AC-1.6 (B-080): after {@link JvmTimeZone} the zone of the JVM is the one from before, and no pool holds a connection that was opened
 * meanwhile. It also runs last in {@code ZoneOrderCheck}: there {@link #everyConnectionHasTheZoneOfTheJvm} looks at what the tests before it
 * left behind.
 */
@TestMethodOrder(MethodOrderer.OrderAnnotation.class) // the look at what others left comes first: the other test renews every connection
class JvmTimeZoneIT extends AbstractIntegrationTest {

    @Autowired DataSource appDataSource;

    private final TimeZone before = TimeZone.getDefault();

    @AfterEach
    void neverLeaveAnotherZone() {
        TimeZone.setDefault(before);
    }

    @Test
    @Order(1)
    void everyConnectionHasTheZoneOfTheJvm() throws Exception {
        assertThat(OwnerJdbc.template().queryForObject("select 1", Integer.class)).isEqualTo(1); // its pool is made at the first use
        assertThat(TestPools.open()).as("the pools of the application and of OwnerJdbc are known")
                .contains(appDataSource.unwrap(HikariDataSource.class), ((HikariDataSource) OwnerJdbc.dataSource()));
        assertAllConnectionsAreIn(TimeZone.getDefault());
    }

    @Test
    @Order(2)
    void theZoneAndTheConnectionsAreGivenBack() throws Exception {
        // another offset than this machine has, on a computer in India and in CI (UTC) alike
        String other = offset(before.toZoneId()).equals(ZoneOffset.UTC) ? "Asia/Kolkata" : "UTC";
        JvmTimeZone zone = new JvmTimeZone(other);
        zone.change();
        try {
            assertThat(TimeZone.getDefault().getID()).isEqualTo(other);
            assertAllConnectionsAreIn(TimeZone.getTimeZone(other)); // the control: without the change of the connections this would differ
        } finally {
            zone.restore();
        }
        assertThat(TimeZone.getDefault()).isEqualTo(before);
        assertAllConnectionsAreIn(before);
    }

    /** Takes every connection a pool can give at the same time, so that none is left out. */
    private static void assertAllConnectionsAreIn(TimeZone zone) throws SQLException {
        for (HikariDataSource pool : TestPools.open()) {
            int free = pool.getMaximumPoolSize() - pool.getHikariPoolMXBean().getActiveConnections();
            List<Connection> taken = new ArrayList<>();
            try {
                for (int i = 0; i < free; i++) {
                    Connection c = pool.getConnection();
                    taken.add(c);
                    try (Statement s = c.createStatement(); ResultSet r = s.executeQuery("select current_setting('TimeZone')")) {
                        r.next();
                        assertThat(offset(ZoneId.of(r.getString(1)))).as("connection %d of %s", taken.size(), pool.getPoolName()).isEqualTo(offset(zone.toZoneId()));
                    }
                }
            } finally {
                for (Connection c : taken) {
                    c.close();
                }
            }
        }
    }

    private static ZoneOffset offset(ZoneId zone) {
        return zone.getRules().getOffset(Instant.now());
    }
}
