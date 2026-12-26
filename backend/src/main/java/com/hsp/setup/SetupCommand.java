package com.hsp.setup;

import com.hsp.common.audit.AuditAction;
import com.hsp.common.contact.MobileNumber;
import com.hsp.common.error.ErrorCode;
import com.hsp.common.error.HspException;
import com.hsp.common.security.OperatorAuthentication;
import com.hsp.common.tenancy.SocietyContext;
import com.hsp.people.service.PeopleCommandService;
import java.util.UUID;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.ExitCodeGenerator;
import org.springframework.core.env.Environment;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/**
 * The operator commands {@code setup} and {@code change-mobile} (design 5.6, AC-4.1 to 4.4, E-6). Started by
 * {@code java -jar hsp-backend.jar setup}: the application starts without a port, runs the command and exits. Exit
 * code 0 = done or already set up, 2 = invalid input or refused. The messages never show a full number or a secret.
 */
@Component
public class SetupCommand implements ApplicationRunner, ExitCodeGenerator {

    static final String COMMAND_PROPERTY = "hsp.command";

    private final Environment env;
    private final FirstSetupService setup;
    private final PeopleCommandService people;
    private volatile int exitCode;

    public SetupCommand(Environment env, FirstSetupService setup, PeopleCommandService people) {
        this.env = env;
        this.setup = setup;
        this.people = people;
    }

    @Override
    public void run(ApplicationArguments args) {
        String command = env.getProperty(COMMAND_PROPERTY);
        if (command == null) {
            return; // a normal server start
        }
        try {
            switch (command) {
                case "setup" -> runSetup();
                case "change-mobile" -> runChangeMobile();
                default -> fail("Unknown command: " + command + ". Use setup or change-mobile.");
            }
        } catch (IllegalArgumentException e) {
            fail(e.getMessage());
        } catch (HspException e) {
            fail("Refused (" + e.code() + "): " + e.getMessage());
        }
    }

    private void runSetup() {
        var input = FirstSetupService.Input.validated(env.getProperty("HSP_SETUP_SOCIETY_NAME"),
                env.getProperty("HSP_SETUP_ADMIN_NAME"), env.getProperty("HSP_SETUP_ADMIN_MOBILE"),
                env.getProperty("HSP_SETUP_ADMIN_EMAIL"));
        switch (setup.setUp(input)) {
            case CREATED -> System.out.println("Set-up done. Society \"" + input.societyName() + "\" and its first Society Admin "
                    + input.adminName() + " (" + input.adminMobile().masked() + ", " + input.adminEmail().masked() + ", status Invited) were created. "
                    + "The admin can log in now with this mobile number; the code goes to this e-mail address.");
            case ALREADY_SET_UP -> System.out.println("Already set up. Nothing was created or changed.");
        }
    }

    private void runChangeMobile() {
        MobileNumber oldMobile = MobileNumber.parse(env.getProperty("HSP_SETUP_OLD_MOBILE")).orElseThrow(
                () -> new IllegalArgumentException("The old mobile number is not valid (HSP_SETUP_OLD_MOBILE)."));
        MobileNumber newMobile = MobileNumber.parse(env.getProperty("HSP_SETUP_NEW_MOBILE")).orElseThrow(
                () -> new IllegalArgumentException("The new mobile number is not valid (HSP_SETUP_NEW_MOBILE)."));
        SecurityContextHolder.getContext().setAuthentication(new OperatorAuthentication());
        try {
            // F-024: the society of the person is found first (narrow function), then the change runs inside it
            UUID society = people.societyOfMobile(oldMobile)
                    .orElseThrow(() -> new HspException(ErrorCode.NOT_FOUND, "No person with the old number"));
            SocietyContext.runAs(society, () -> people.changeMobile(oldMobile, newMobile));
        } finally {
            SecurityContextHolder.clearContext();
        }
        System.out.println("The number " + oldMobile.masked() + " was changed to " + newMobile.masked()
                + ". All sessions of that person ended.");
    }

    private void fail(String message) {
        System.out.println("NOT DONE. " + message);
        exitCode = 2;
    }

    @Override
    public int getExitCode() {
        return exitCode;
    }
}
