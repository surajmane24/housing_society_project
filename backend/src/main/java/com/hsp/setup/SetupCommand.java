package com.hsp.setup;

import com.hsp.common.audit.AuditAction;
import com.hsp.account.service.AccountNotificationTypes;
import com.hsp.account.service.PersonLoginEmailService;
import com.hsp.auth.service.NetworkAddress;
import com.hsp.auth.service.OperatorPasses;
import com.hsp.common.contact.EmailAddress;
import com.hsp.common.contact.MobileNumber;
import com.hsp.common.error.ErrorCode;
import com.hsp.common.error.HspException;
import com.hsp.common.security.OperatorAuthentication;
import com.hsp.common.tenancy.SocietyContext;
import com.hsp.notification.api.DeliveryReason;
import com.hsp.notification.api.DeviceTokenKeys;
import com.hsp.notification.api.MailCheck;
import com.hsp.notification.api.NotificationService;
import com.hsp.people.service.PeopleCommandService;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.ExitCodeGenerator;
import org.springframework.core.env.Environment;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/**
 * The operator commands {@code setup} and {@code change-mobile} (F-002 design 5.6, AC-4.1 to 4.4, E-6), {@code change-email},
 * {@code renew-invite} and {@code mail-check} (F-025 AC-10.2, 10.3, 10.5), {@code free-number} (B-089) and {@code rekey-data} (B-044). Started by
 * {@code java -jar hsp-backend.jar setup}: the application starts without a port, runs the command and exits. Exit
 * code 0 = done or already set up, 2 = invalid input or refused. The messages never show a full number or a secret.
 */
@Component
public class SetupCommand implements ApplicationRunner, ExitCodeGenerator {

    static final String COMMAND_PROPERTY = "hsp.command";

    private final Environment env;
    private final FirstSetupService setup;
    private final PeopleCommandService people;
    private final MailCheck mailCheck;
    private final PersonLoginEmailService loginEmails;
    private final NotificationService notifications;
    private final OperatorPasses passes;
    private final DeviceTokenKeys tokenKeys;
    private volatile int exitCode;

    public SetupCommand(Environment env, FirstSetupService setup, PeopleCommandService people, MailCheck mailCheck,
            PersonLoginEmailService loginEmails, NotificationService notifications, OperatorPasses passes, DeviceTokenKeys tokenKeys) {
        this.tokenKeys = tokenKeys;
        this.passes = passes;
        this.loginEmails = loginEmails;
        this.notifications = notifications;
        this.env = env;
        this.setup = setup;
        this.people = people;
        this.mailCheck = mailCheck;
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
                case "change-email" -> runChangeEmail();
                case "renew-invite" -> runRenewInvite();
                case "free-number" -> runFreeNumber();
                case "mail-check" -> runMailCheck();
                case "rekey-data" -> runRekeyData();
                default -> fail("Unknown command: " + command + ". Use setup, change-mobile, change-email, renew-invite, free-number, mail-check or rekey-data.");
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
        inSocietyOf(oldMobile, "No person with the old number", () -> people.changeMobile(oldMobile, newMobile));
        System.out.println("The number " + oldMobile.masked() + " was changed to " + newMobile.masked()
                + ". All sessions of that person ended.");
    }

    /** AC-10.2, 10.6: with or without working mail settings; the output says what became of the two mails. */
    private void runChangeEmail() {
        MobileNumber mobile = MobileNumber.parse(env.getProperty("HSP_SETUP_MOBILE")).orElseThrow(
                () -> new IllegalArgumentException("The mobile number is not valid (HSP_SETUP_MOBILE)."));
        EmailAddress address = EmailAddress.parse(env.getProperty("HSP_SETUP_NEW_EMAIL")).orElseThrow(
                () -> new IllegalArgumentException("The new e-mail address is not valid (HSP_SETUP_NEW_EMAIL)."));
        inSocietyOf(mobile, "No person with this number", () -> {
            PersonLoginEmailService.OperatorChange change = loginEmails.changeByOperator(mobile, address);
            System.out.println("The login e-mail address of " + mobile.masked() + " is now " + address.masked() + " (not confirmed). All sessions of that person"
                    + " ended and open login codes stopped working. The next login code goes to the new address.");
            Mail old = Mail.NONE;
            if (change.oldMasked() == null) {
                System.out.println("There was no old address that could be told.");
            } else {
                old = toldBy(AccountNotificationTypes.LOGIN_EMAIL_CHANGED_OLD, change.messageKey(), "Message to the old address " + change.oldMasked());
            }
            Mail fresh = toldBy(AccountNotificationTypes.LOGIN_EMAIL_CHANGED_NEW, change.messageKey(), "Message to the new address " + address.masked());
            if (old == Mail.WAITS || fresh == Mail.WAITS) {
                System.out.println("The change is made. A message still waits and the running server sends it. If the notification log shows \"Failed\" for it later, tell the person yourself.");
            } else if (old != Mail.ACCEPTED && fresh != Mail.ACCEPTED) {
                System.out.println("The change is made, but no message was sent and none waits. Tell the person yourself.");
            }
        });
    }

    /** What became of one mail of a command. */
    private enum Mail { ACCEPTED, WAITS, NONE }

    /** Prints the line of one mail (B-117). */
    private Mail toldBy(String type, String key, String label) {
        var outcome = notifications.mailOutcomes(type, key).stream().findFirst();
        if (outcome.map(NotificationService.MailOutcome::accepted).orElse(false)) {
            System.out.println(label + ": accepted by the mail server.");
            return Mail.ACCEPTED;
        }
        String why = outcome.map(NotificationService.MailOutcome::reason).map(reason -> ", " + inWords(reason)).orElse("");
        if (outcome.map(NotificationService.MailOutcome::waiting).orElse(false)) {
            System.out.println(label + ": not sent yet" + why + ". The running server tries again for up to 3 days; the notification log shows the result.");
            return Mail.WAITS;
        }
        System.out.println(label + ": not sent" + why + ".");
        return Mail.NONE;
    }

    /** Plain words for the operator, with the word of the program, so that he finds it in the log. */
    static String inWords(DeliveryReason reason) {
        String words = switch (reason) {
            case NO_CONNECTION -> "the mail server could not be reached";
            case PROVIDER_ERROR -> "the mail server did not take it";
            case ADDRESS_REFUSED -> "the mail server refused the address";
            case NOT_SET_UP -> "e-mail is not set up on this server";
            case DAILY_EMAIL_LIMIT -> "the e-mails of today are used up";
            case INTERRUPTED -> "the send was cut off and is not repeated";
            // B-122, D-52
            case TIMEOUT -> "the mail server did not answer in time; the message may have arrived and is not sent again";
            case PROVIDER_BUSY -> "the mail server is busy";
            case SOCIETY_EMAIL_LIMIT -> "the e-mails of this society for today are used up";
            case HELD_FOR_NEXT_DAY -> "it waits for the next day";
            case NO_CONFIRMED_EMAIL -> "there is no address it may go to";
            case PERSON_NOT_ACTIVE -> "the person is not active";
            // these have nothing to do with a mail to an address: a push, the inbox, a switch of the person, a notice
            case OFF_BY_YOU, NO_DEVICE, ALREADY_READ, TOO_MANY, NO_LONGER_LINKED, SOURCE_CLOSED, DEVICE_NOT_REGISTERED, NO_INBOX -> null;
        };
        return words == null ? reason.name() : words + " (" + reason + ")";
    }

    private void runRenewInvite() {
        MobileNumber mobile = MobileNumber.parse(env.getProperty("HSP_SETUP_MOBILE")).orElseThrow(
                () -> new IllegalArgumentException("The mobile number is not valid (HSP_SETUP_MOBILE)."));
        inSocietyOf(mobile, "No person with this number", () -> people.renewInviteAsOperator(mobile));
        System.out.println("The invite of the Society Admin " + mobile.masked() + " was renewed. The admin can log in now with this mobile number.");
    }

    /**
     * B-089, D-25: somebody else keeps asking for codes for the number. For one network address and 30 minutes the person gets what a known device gets;
     * nothing changes for any other address. The values come from the environment, so that they are in no list of processes.
     */
    private void runFreeNumber() {
        MobileNumber mobile = MobileNumber.parse(env.getProperty("HSP_SETUP_MOBILE")).orElseThrow(
                () -> new IllegalArgumentException("The mobile number is not valid (HSP_SETUP_MOBILE)."));
        NetworkAddress address = NetworkAddress.parse(env.getProperty("HSP_SETUP_NETWORK_ADDRESS")).orElseThrow(
                () -> new IllegalArgumentException("The network address is not valid (HSP_SETUP_NETWORK_ADDRESS). It must be one address in digits."));
        inSocietyOf(mobile, "No person with this number", () -> passes.open(mobile, address));
        System.out.println("The number " + mobile.masked() + " is open for the network address " + address.masked() + " for " + OperatorPasses.OPEN_FOR.toMinutes()
                + " minutes, until the first login. Ask the person to request a login code now, on that connection. The code goes to the registered e-mail address, as always.");
    }

    /** B-044: the push tokens get the current key. The keys come from the environment of the server; the output holds counts only. */
    private void runRekeyData() {
        SecurityContextHolder.getContext().setAuthentication(new OperatorAuthentication());
        DeviceTokenKeys.Result result;
        try {
            result = tokenKeys.renew();
        } finally {
            SecurityContextHolder.clearContext();
        }
        String done = result.changed() + " stored push tokens were written again with the data key number " + tokenKeys.currentKey() + ".";
        if (result.keyMissing() + result.keyWrong() + result.inUse() == 0) {
            System.out.println("Done. " + done + " No token needs a former key any more: remove HSP_DATA_KEY_OLD and start the server again.");
            return;
        }
        List<String> left = new ArrayList<>();
        if (result.keyMissing() > 0) {
            left.add(result.keyMissing() + ": this server does not have their key (KEY_MISSING)");
        }
        if (result.keyWrong() > 0) {
            left.add(result.keyWrong() + ": the key with their number does not open them (KEY_WRONG)");
        }
        if (result.inUse() > 0) {
            left.add(result.inUse() + ": they were being written at the same moment (IN_USE)");
        }
        fail(done + " Others stay as they are, " + String.join("; ", left) + ". Keep the former keys in HSP_DATA_KEY_OLD and run the command again (README, \"The data key\").");
    }

    private void runMailCheck() {
        EmailAddress to = EmailAddress.parse(env.getProperty("HSP_SETUP_MAIL_TO")).orElseThrow(
                () -> new IllegalArgumentException("The e-mail address is not valid (HSP_SETUP_MAIL_TO)."));
        MailCheck.Result result = mailCheck.send(to);
        if (result.accepted()) {
            System.out.println("Accepted. The mail server took the test mail for " + to.masked() + ". This does not prove that it arrives: look into the mailbox.");
        } else {
            fail("The test mail was not accepted (" + result.problem() + ").");
        }
    }

    /** F-024: the society of the person is found first (narrow function), then the change runs inside it, as the operator. */
    private void inSocietyOf(MobileNumber mobile, String notFound, Runnable change) {
        SecurityContextHolder.getContext().setAuthentication(new OperatorAuthentication());
        try {
            UUID society = people.societyOfMobile(mobile).orElseThrow(() -> new HspException(ErrorCode.NOT_FOUND, notFound));
            SocietyContext.runAs(society, change);
        } finally {
            SecurityContextHolder.clearContext();
        }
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
