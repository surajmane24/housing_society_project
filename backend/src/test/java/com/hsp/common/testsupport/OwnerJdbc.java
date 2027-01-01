package com.hsp.common.testsupport;

import com.zaxxer.hikari.HikariDataSource;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import javax.sql.DataSource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.JdbcTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * TEST ONLY. JDBC as the table OWNER of the test database: row-level security does not bind it (ADR-012 D-8), so set-up that
 * spans societies and inspection of rows are possible. <b>Never use it for the read a test asserts about isolation</b>
 * (AC-8.2): that read goes through the application paths (entity manager, the application's own {@code JdbcTemplate},
 * MockMvc), and only "the other society is unchanged" is proved through this helper.
 */
public final class OwnerJdbc {

    private static final Map<PostgreSQLContainer, HikariDataSource> POOLS = new ConcurrentHashMap<>();

    private OwnerJdbc() {
    }

    /** On {@link AbstractIntegrationTest#POSTGRES}. */
    public static JdbcTemplate template() {
        return template(AbstractIntegrationTest.POSTGRES);
    }

    public static JdbcClient client() {
        return JdbcClient.create(dataSource());
    }

    /** One pool (max 4, name "owner-test-helper") per container. */
    public static DataSource dataSource() {
        return dataSource(AbstractIntegrationTest.POSTGRES);
    }

    /** The writes of {@code work} through {@code jdbc} in one transaction: a person and his membership are only stored together (V34). */
    public static void together(JdbcTemplate jdbc, Runnable work) {
        new TransactionTemplate(new JdbcTransactionManager(jdbc.getDataSource())).executeWithoutResult(s -> work.run());
    }

    /**
     * A transaction of somebody else that has done these statements and is not over, so nothing depends on the speed of the computer: {@code commit} or {@code rollback} ends
     * it, and closing it gives everything back.
     */
    public static Connection holding(String... statements) throws SQLException {
        Connection c = dataSource().getConnection();
        try {
            c.setAutoCommit(false);
            try (Statement s = c.createStatement()) {
                for (String statement : statements) {
                    s.execute(statement);
                }
            }
            return c;
        } catch (SQLException e) {
            c.close();
            throw e;
        }
    }

    /** The statement that takes the lock of {@code AdvisoryLock} on this key. */
    public static String lockOn(String key) {
        return "select pg_advisory_xact_lock(hashtextextended('" + key + "', 0))";
    }

    /** How many transactions wait for the lock on this key. */
    public static int waitingFor(String key) {
        return locks(key, false);
    }

    /** Whether somebody has the lock on this key. */
    public static boolean isHeld(String key) {
        return locks(key, true) > 0;
    }

    private static int locks(String key, boolean granted) {
        return template().queryForObject("select count(*) from pg_locks where locktype = 'advisory' and granted = ? and ((classid::bigint << 32) | objid::bigint) = hashtextextended(?, 0)",
                Integer.class, granted, key);
    }

    /** For a test with its own container (FirstSetupIT); cached per container. */
    public static JdbcTemplate template(PostgreSQLContainer container) {
        return new JdbcTemplate(dataSource(container));
    }

    private static DataSource dataSource(PostgreSQLContainer container) {
        return POOLS.computeIfAbsent(container, c -> {
            HikariDataSource ds = new HikariDataSource();
            ds.setJdbcUrl(c.getJdbcUrl());
            ds.setUsername(c.getUsername());
            ds.setPassword(c.getPassword());
            ds.setMaximumPoolSize(4);
            ds.setPoolName("owner-test-helper");
            TestPools.register(ds);
            return ds;
        });
    }
}
