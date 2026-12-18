package com.hsp.common.db;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hsp.HspApplication;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.TestDatabase;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;

/** AC-3.2: editing an already applied migration stops the application with a checksum message. */
class FlywayChecksumIT extends AbstractIntegrationTest {

    @TempDir Path dir;

    @Test
    void editedAppliedMigrationFailsStartup() throws Exception {
        String db = "checksum_check";
        String adminUrl = POSTGRES.getJdbcUrl();
        try (Connection c = DriverManager.getConnection(adminUrl, POSTGRES.getUsername(), POSTGRES.getPassword());
                Statement s = c.createStatement()) {
            s.execute("create database " + db);
        }
        String url = adminUrl.replaceFirst("/[^/?]+(\\?|$)", "/" + db + "$1");
        Path migration = dir.resolve("V1__baseline.sql");
        Files.writeString(migration, "SELECT 1;\n");
        Flyway.configure().dataSource(url, POSTGRES.getUsername(), POSTGRES.getPassword())
                .locations("filesystem:" + dir).load().migrate();

        Files.writeString(migration, "-- edited after it was applied\n", StandardOpenOption.APPEND);

        assertThatThrownBy(() -> new SpringApplicationBuilder(HspApplication.class)
                        .web(WebApplicationType.NONE)
                        .profiles("test")
                        .run(
                                "--spring.datasource.url=" + url,
                                "--spring.datasource.username=" + TestDatabase.APP_USER,
                                "--spring.datasource.password=" + TestDatabase.APP_PASSWORD,
                                "--spring.flyway.user=" + POSTGRES.getUsername(),
                                "--spring.flyway.password=" + POSTGRES.getPassword(),
                                "--spring.flyway.locations=filesystem:" + dir,
                                "--spring.main.banner-mode=off"))
                .hasStackTraceContaining("checksum");
        assertThat(Files.readString(migration)).contains("edited");
    }
}
