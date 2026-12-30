package com.hsp;

import com.hsp.common.config.StartupSettingsGuard;
import com.hsp.setup.MigrateCommand;
import java.util.Arrays;
import java.util.Set;
import java.util.stream.Stream;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.security.autoconfigure.UserDetailsServiceAutoConfiguration;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication(exclude = UserDetailsServiceAutoConfiguration.class)
@ConfigurationPropertiesScan
public class HspApplication {

    /** The operator commands (design 5.6): the first word of the command line. They start the application without a port. */
    static final Set<String> COMMANDS = Set.of("setup", "change-mobile", "change-email", "renew-invite", "free-number", "mail-check", "rekey-data", StartupSettingsGuard.MIGRATE);

    /** The first word that is not an option ({@code --name=value}): the Maven plugin puts {@code --spring.profiles.active} first. */
    static String commandOf(String[] args) {
        return Arrays.stream(args).filter(a -> !a.startsWith("--")).findFirst().filter(COMMANDS::contains).orElse(null);
    }

    public static void main(String[] args) {
        String command = commandOf(args);
        if (StartupSettingsGuard.MIGRATE.equals(command)) {
            System.exit(MigrateCommand.run(args)); // a small application of its own: only the database
        }
        if (command != null) {
            SpringApplication app = new SpringApplication(HspApplication.class);
            // no port is opened, the command runs once (SetupCommand) and the process ends with its exit code.
            // Command-line arguments beat application.yml, which sets the port to 8080.
            String[] withFlags = Stream.concat(Arrays.stream(args), Stream.of("--server.port=-1", "--hsp.command=" + command,
                    // the mails of the command are handed over before it ends; what waits in the outbox is for the running server
                    "--hsp.auth.cleanup-enabled=false", "--hsp.notification.async=false", "--hsp.notification.worker-enabled=false")).toArray(String[]::new);
            System.exit(SpringApplication.exit(app.run(withFlags)));
        }
        SpringApplication.run(HspApplication.class, args);
    }
}
