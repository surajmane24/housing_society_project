package com.hsp.common.testsupport;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import java.nio.file.Path;
import java.util.Map;
import org.slf4j.LoggerFactory;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.MountableFile;

/**
 * TEST ONLY. A PostgreSQL container with the two database users of F-024 (ADR-012 D-7, D-9): the container user is the table
 * owner (Flyway, {@link OwnerJdbc}); {@link #APP_USER} is made by the same init script as on a developer machine and in CI
 * ({@code infra/postgres/initdb/10-hsp-app-role.sh}) and is what the application connects as. No {@code @ServiceConnection}:
 * it would hand the container superuser to the application and to Flyway.
 */
public final class TestDatabase {

    public static final String APP_USER = "hsp_app";
    /** LOCAL ONLY, test containers. */
    public static final String APP_PASSWORD = "hsp_app_local_only";

    private static final Path INIT_SCRIPT = Path.of("..", "infra", "postgres", "initdb", "10-hsp-app-role.sh");

    static {
        logFlagsFrozenAtTrace();
    }

    /** The owner of a server's database: no superuser (B-030). */
    public static final String SERVER_OWNER = "hsp_server_owner";
    /** LOCAL ONLY, test containers. */
    public static final String SERVER_OWNER_PASSWORD = "hsp_server_owner_local_only";
    private static final Path OWNER_SCRIPT = Path.of("..", "infra", "server", "postgres", "05-hsp-owner-role.sh");

    private TestDatabase() {
    }

    /**
     * B-093: these two classes of Hibernate look once, when they are loaded, whether their logger is at TRACE, and keep the answer for ever. A server that
     * starts at TRACE writes their lines; a test that sets TRACE later would never see them and would say that nothing leaks. So they are loaded here, before
     * the first application of the test run, while their loggers are at TRACE. Without TRACE the loggers still write nothing.
     */
    private static void logFlagsFrozenAtTrace() {
        Map.of("org.hibernate.resource.jdbc.internal.ResourceRegistryStandardImpl", "org.hibernate.orm.resource",
                "org.hibernate.engine.jdbc.internal.JdbcCoordinatorImpl", "org.hibernate.orm.jdbc").forEach((type, category) -> {
                    Logger logger = (Logger) LoggerFactory.getLogger(category);
                    Level before = logger.getLevel();
                    logger.setLevel(Level.TRACE);
                    try {
                        Class.forName(type);
                    } catch (ClassNotFoundException e) {
                        throw new IllegalStateException("Hibernate has no " + type + " any more; look for the class that writes " + category, e);
                    } finally {
                        logger.setLevel(before);
                    }
                });
    }

    /** The image of {@link TestImages#POSTGRES} with the init script copied in (mode 0755) and the app role variables set. */
    public static PostgreSQLContainer newContainer() {
        return new PostgreSQLContainer(TestImages.POSTGRES)
                // F-010: many cached test contexts each hold a connection pool; 100 (the default) was reached in CI (SQLSTATE 53300)
                .withCommand("postgres", "-c", "fsync=off", "-c", "max_connections=300")
                .withEnv("HSP_APP_DB_USER", APP_USER)
                .withEnv("HSP_APP_DB_PASSWORD", APP_PASSWORD)
                .withCopyFileToContainer(MountableFile.forHostPath(INIT_SCRIPT, 0755), "/docker-entrypoint-initdb.d/10-hsp-app-role.sh");
    }

    /**
     * B-030: a database as {@code infra/server} makes it. The container user is its administrator, the tables belong to {@link #SERVER_OWNER}, and the log holds no
     * detail lines (AC-B004.17).
     */
    public static PostgreSQLContainer newServerContainer() {
        return newContainer().withCommand("postgres", "-c", "fsync=off", "-c", "log_error_verbosity=terse")
                .withEnv("DB_OWNER_USERNAME", SERVER_OWNER)
                .withEnv("DB_OWNER_PASSWORD", SERVER_OWNER_PASSWORD)
                .withCopyFileToContainer(MountableFile.forHostPath(OWNER_SCRIPT, 0755), "/docker-entrypoint-initdb.d/05-hsp-owner-role.sh");
    }

    /** spring.datasource.* = container URL + app role; spring.flyway.user/password = the container user (the owner). */
    public static void register(DynamicPropertyRegistry registry, PostgreSQLContainer container) {
        registry.add("spring.datasource.url", container::getJdbcUrl);
        registry.add("spring.datasource.username", () -> APP_USER);
        registry.add("spring.datasource.password", () -> APP_PASSWORD);
        registry.add("spring.flyway.user", container::getUsername);
        registry.add("spring.flyway.password", container::getPassword);
        // B-030: the test applications migrate themselves, also with the prod profile, and they share one database: its random binding key stays
        registry.add("hsp.db.migrate-at-start", () -> "true");
        registry.add("hsp.db.binding-key", () -> "");
        // F-005 AC-1.4: the automatic bill job is off in every test, also with the prod profile (tests call BillingAutoRunJob.runOnce())
        registry.add("hsp.billing.auto-run-enabled", () -> "false");
    }
}
