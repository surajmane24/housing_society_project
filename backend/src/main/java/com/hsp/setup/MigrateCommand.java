package com.hsp.setup;

import com.hsp.common.config.StartupSettingsGuard;
import com.hsp.common.tenancy.DatabaseRoleCheck;
import com.hsp.common.tenancy.DatabaseSocietyBinder;
import com.hsp.common.tenancy.DatabaseStart;
import com.hsp.common.tenancy.DatabaseStart.Versions;
import java.util.Arrays;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.springframework.boot.Banner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.flyway.autoconfigure.FlywayAutoConfiguration;
import org.springframework.boot.flyway.autoconfigure.FlywayMigrationStrategy;
import org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

/**
 * The operator command {@code migrate} (B-030, ADR-019): {@code java -jar hsp-backend.jar migrate} brings the database to the version of this jar as the table owner and
 * ends. It is the only thing on a server that has the owner's password. It opens no port and starts nothing else of HSP, so it needs the settings of the database only.
 * Exit code 0 = the database is at the version, 2 = not done, with the reason in one line.
 */
public final class MigrateCommand {

    private MigrateCommand() {}

    /** Not found by the component scan of the application on purpose (no annotation that it looks for). */
    @ImportAutoConfiguration({DataSourceAutoConfiguration.class, FlywayAutoConfiguration.class})
    @Import({DatabaseRoleCheck.class, DatabaseSocietyBinder.class, DatabaseStart.class})
    static class Settings {

        /** The start of this small application migrates nothing; {@link #run} does, and says what it did. */
        @Bean
        FlywayMigrationStrategy notAtTheStart() {
            return flyway -> { };
        }
    }

    public static int run(String[] args) {
        SpringApplication app = new SpringApplication(Settings.class);
        app.setWebApplicationType(WebApplicationType.NONE);
        app.setBannerMode(Banner.Mode.OFF);
        app.setRegisterShutdownHook(false);
        String[] all = Stream.concat(Arrays.stream(args), Stream.of("--hsp.command=" + StartupSettingsGuard.MIGRATE)).toArray(String[]::new);
        try (ConfigurableApplicationContext ctx = app.run(all)) {
            Versions v = ctx.getBean(DatabaseStart.class).migrate(ctx.getBean(Flyway.class), ctx.getBean(DataSource.class));
            if (v.after().equals(v.before())) {
                System.out.println("The database is at " + v.after() + " already. Nothing was migrated.");
            } else {
                System.out.println("Migration done. The database was " + (v.before() == null ? "empty" : "at " + v.before()) + " and is at " + v.after() + " now.");
            }
            return 0;
        } catch (RuntimeException e) {
            System.out.println("NOT DONE. " + reason(e));
            return 2;
        }
    }

    /** The message without the detail lines of PostgreSQL: they can hold a value of a row, for example a mobile number. */
    static String reason(Throwable e) {
        String message = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
        return message.lines().filter(l -> !l.strip().matches("(?i)(detail|where|parameters)\\s*:.*")).collect(Collectors.joining("\n"));
    }
}
