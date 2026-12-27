package com.hsp.setup;

import com.hsp.HspApplication;
import com.hsp.common.testsupport.TestDatabase;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.util.ArrayList;
import java.util.List;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.web.server.context.WebServerApplicationContext;
import org.springframework.context.ConfigurableApplicationContext;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** Starts the application like {@code java -jar hsp-backend.jar <command>} against a database of a test. */
final class CommandRunner {

    /** The exit code, everything that was printed (the log too), and the port, at most 0 when none was opened. */
    record Run(int exitCode, String output, int port) {}

    private CommandRunner() {}

    static Run run(PostgreSQLContainer database, String name, String... properties) {
        PrintStream original = System.out;
        ByteArrayOutputStream captured = new ByteArrayOutputStream();
        System.setOut(new PrintStream(captured, true));
        try {
            SpringApplication app = new SpringApplication(HspApplication.class);
            List<String> args = new ArrayList<>(List.of(name, "--spring.profiles.active=test",
                    "--spring.datasource.url=" + database.getJdbcUrl(), "--spring.datasource.username=" + TestDatabase.APP_USER,
                    "--spring.datasource.password=" + TestDatabase.APP_PASSWORD, "--spring.flyway.user=" + database.getUsername(),
                    "--spring.flyway.password=" + database.getPassword(), "--server.port=-1", "--hsp.command=" + name,
                    "--hsp.auth.cleanup-enabled=false", "--spring.main.banner-mode=off"));
            for (String p : properties) {
                args.add("--" + p);
            }
            try (ConfigurableApplicationContext ctx = app.run(args.toArray(String[]::new))) {
                int port = ctx instanceof WebServerApplicationContext w && w.getWebServer() != null ? w.getWebServer().getPort() : -1;
                return new Run(SpringApplication.exit(ctx), captured.toString(), port);
            }
        } finally {
            System.setOut(original);
        }
    }
}
