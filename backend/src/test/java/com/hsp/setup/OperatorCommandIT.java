package com.hsp.setup;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.auth.service.HmacHasher;
import com.hsp.auth.service.OperatorPasses;
import com.hsp.common.contact.MobileNumber;
import com.hsp.common.security.Role;
import com.hsp.common.testsupport.AuthApi;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.notification.api.NotificationService;
import com.hsp.notification.NotificationTestSupport;
import com.hsp.account.service.PersonLoginEmailService;
import com.hsp.common.testsupport.TestPeople;
import com.hsp.notification.MailpitSupport;
import com.hsp.notification.api.MailCheck;
import com.hsp.people.entity.Member;
import com.hsp.people.entity.MemberStatus;
import com.hsp.people.service.PeopleCommandService;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.env.MockEnvironment;
import tools.jackson.databind.JsonNode;

/** F-025 AC-10.2 to 10.6: the operator commands change-email, renew-invite and mail-check, started for real; the mails go to a real Mailpit. */
class OperatorCommandIT extends MailpitSupport {

    private static final String ONE_WAITS = "The change is made. A message still waits and the running server sends it. If the notification log shows \"Failed\" for it later, tell the person yourself.";

    @Autowired TestLogin login;
    @Autowired AuthApi api;
    @Autowired FirstSetupService setup;
    @Autowired PeopleCommandService people;
    @Autowired MailCheck mailCheck;
    @Autowired PersonLoginEmailService loginEmails;
    @Autowired NotificationService notifications;
    @Autowired NotificationTestSupport nts;
    @Autowired OperatorPasses passes;
    @Autowired com.hsp.notification.api.DeviceTokenKeys tokenKeys;
    @Autowired org.springframework.core.env.Environment environment;
    @Autowired HmacHasher hasher;
    JdbcTemplate jdbc = OwnerJdbc.template();

    private Map<String, Object> invite(Member m) {
        return jdbc.queryForMap("select status, invite_expires_at > now() + interval '29 days' and invite_expires_at < now() + interval '31 days' as renewed from society_member where id = ?", m.getId());
    }

    private int records(Member m) {
        return jdbc.queryForObject("select count(*) from audit_log where action = 'INVITE_RENEWED' and actor = 'operator' and target_id = ? and society_id = ?",
                Integer.class, m.getId(), m.getSocietyId());
    }

    /** The command with the beans of this context: the same code without the ten seconds of a start. */
    private CommandRunner.Run command(String name, String... keysAndValues) {
        MockEnvironment values = new MockEnvironment().withProperty("hsp.command", name);
        for (int i = 0; i < keysAndValues.length; i += 2) {
            values.setProperty(keysAndValues[i], keysAndValues[i + 1]);
        }
        SetupCommand command = new SetupCommand(values, setup, people, mailCheck, loginEmails, notifications, passes, tokenKeys);
        PrintStream original = System.out;
        ByteArrayOutputStream captured = new ByteArrayOutputStream();
        System.setOut(new PrintStream(captured, true));
        try {
            command.run(null);
        } finally {
            System.setOut(original);
        }
        return new CommandRunner.Run(command.getExitCode(), captured.toString(), 0);
    }

    private CommandRunner.Run renew(MobileNumber mobile) {
        return masked(mobile, command("renew-invite", "HSP_SETUP_MOBILE", mobile.e164()));
    }

    private static CommandRunner.Run masked(MobileNumber mobile, CommandRunner.Run run) {
        assertThat(run.output()).doesNotContain(mobile.e164().substring(3)).doesNotContain(TestPeople.emailOf(mobile));
        return run;
    }

    @Test
    void theExpiredInviteOfASocietyAdminIsRenewedAndHeCanLogIn() throws Exception {
        MobileNumber mobile = TestLogin.randomMobile();
        Member admin = login.member(login.society(), mobile, "Late Admin", Set.of(Role.SOCIETY_ADMIN), MemberStatus.INVITED);
        jdbc.update("update society_member set invite_expires_at = now() - interval '5 days' where id = ?", admin.getId());

        CommandRunner.Run run = masked(mobile, CommandRunner.run(POSTGRES, "renew-invite", "HSP_SETUP_MOBILE=" + mobile.e164())); // started for real

        assertThat(run.exitCode()).isZero();
        assertThat(run.port()).isLessThanOrEqualTo(0);
        assertThat(run.output()).contains("was renewed").contains(mobile.masked());
        assertThat(invite(admin)).containsEntry("status", "INVITED").containsEntry("renewed", true);
        assertThat(records(admin)).isEqualTo(1);
        api.requestCode(mobile, TestLogin.randomAddress()).andExpect(status().isAccepted());
        // an open invite may be renewed too
        assertThat(renew(mobile).exitCode()).isZero();
        assertThat(records(admin)).isEqualTo(2);
    }

    @Test
    void everybodyElseIsRefusedAndNothingChanges() {
        var society = login.society();
        MobileNumber treasurerNumber = TestLogin.randomMobile();
        Member treasurer = login.member(society, treasurerNumber, "Some Treasurer", Set.of(Role.TREASURER), MemberStatus.INVITED);
        MobileNumber activeNumber = TestLogin.randomMobile();
        Member active = login.member(society, activeNumber, "Active Admin", Set.of(Role.SOCIETY_ADMIN), MemberStatus.ACTIVE);
        MobileNumber goneNumber = TestLogin.randomMobile();
        Member gone = login.member(society, goneNumber, "Gone Admin", Set.of(Role.SOCIETY_ADMIN), MemberStatus.DEACTIVATED);
        for (Member m : List.of(treasurer, active, gone)) {
            jdbc.update("update society_member set invite_expires_at = now() - interval '5 days' where id = ?", m.getId());
        }
        for (MobileNumber number : List.of(treasurerNumber, activeNumber, goneNumber, TestLogin.randomMobile())) {
            CommandRunner.Run run = renew(number);
            assertThat(run.exitCode()).isEqualTo(2);
            assertThat(run.output()).contains("NOT DONE. ");
        }
        for (Member m : List.of(treasurer, active, gone)) {
            assertThat(invite(m)).containsEntry("renewed", false);
            assertThat(records(m)).isZero();
        }
        assertThat(command("renew-invite", "HSP_SETUP_MOBILE", "12345").output()).contains("NOT DONE. ").contains("HSP_SETUP_MOBILE");
    }

    private String storedAddress(Member m) {
        return jdbc.queryForObject("select email from person where id = ?", String.class, m.getPersonId());
    }

    /** AC-10.2, N-5: the only Society Admin lost his mailbox. Started for real, with a real mail server. */
    @Test
    void theOperatorGivesTheOnlySocietyAdminAnotherAddress() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        MobileNumber mobile = admin.person().getMobile();
        String old = TestPeople.emailOf(mobile);
        String address = "rescued" + UUID.randomUUID().toString().substring(0, 8) + "@example.in";
        jdbc.update("update person set email_confirmed_at = now() where id = ?", admin.person().getId());

        CommandRunner.Run run = masked(mobile, CommandRunner.run(POSTGRES, "change-email", "HSP_SETUP_MOBILE=" + mobile.e164(), "HSP_SETUP_NEW_EMAIL=" + address,
                "spring.mail.host=" + MAILPIT.getHost(), "spring.mail.port=" + MAILPIT.getMappedPort(1025), "hsp.notification.email.sender=smtp"));

        assertThat(run.exitCode()).as(run.output()).isZero();
        assertThat(run.port()).isLessThanOrEqualTo(0);
        assertThat(run.output()).contains("(not confirmed)").contains("Message to the old address t***@example.in: accepted").contains("Message to the new address r***@example.in: accepted")
                .doesNotContain(address).doesNotContain("no message was sent");
        assertThat(storedAddress(admin.member())).isEqualTo(address);
        assertThat(jdbc.queryForObject("select email_confirmed_at is null from person where id = ?", Boolean.class, admin.person().getId())).isTrue();
        assertThat(jdbc.queryForObject("select count(*) from login_session where person_id = ? and ended_at is null", Integer.class, admin.person().getId())).isZero();
        assertThat(mailsTo(old, 5000)).singleElement().satisfies(m -> assertThat(m.get("Text").asString()).contains("by the platform operator").doesNotContain(address));
        assertThat(mailsTo(address, 5000)).singleElement().satisfies(m -> assertThat(m.get("Text").asString()).doesNotContain(old));
        assertThat(jdbc.queryForMap("select actor, detail ->> 'path' as path from audit_log where action = 'EMAIL_CHANGED' and target_id = ?", admin.member().getId()))
                .containsEntry("actor", "operator").containsEntry("path", "OPERATOR");
        nts.process(admin.society().getId());
        assertThat(nts.inboxOf(admin.member().getId())).extracting(i -> i.get("type")).containsExactly("LOGIN_EMAIL_CHANGED");
        // he is in again
        api.requestCode(mobile, TestLogin.randomAddress()).andExpect(status().isAccepted());
    }

    /** B-113 (AC-B113.5): the messages to former addresses are used up on three days; the one of the operator goes out at once all the same and takes no place. */
    @Test
    void theMessageOfTheOperatorNeedsNoPlace() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        MobileNumber mobile = admin.person().getMobile();
        String old = TestPeople.emailOf(mobile);
        String address = "waits" + UUID.randomUUID().toString().substring(0, 8) + "@example.in";
        jdbc.update("insert into mail_daily_count (day, mail_class, scope_id, sent) select (now() at time zone 'Asia/Kolkata')::date + d, 'CHANGED', s, 40 from generate_series(0, 2) d,"
                + " unnest(array['00000000-0000-0000-0000-000000000000'::uuid, ?]) s on conflict (day, mail_class, scope_id) do update set sent = 40", admin.society().getId());
        try {
            CommandRunner.Run run = masked(mobile, CommandRunner.run(POSTGRES, "change-email", "HSP_SETUP_MOBILE=" + mobile.e164(), "HSP_SETUP_NEW_EMAIL=" + address,
                    "spring.mail.host=" + MAILPIT.getHost(), "spring.mail.port=" + MAILPIT.getMappedPort(1025), "hsp.notification.email.sender=smtp"));
            assertThat(run.exitCode()).as(run.output()).isZero();
            assertThat(run.output()).contains("Message to the old address t***@example.in: accepted by the mail server.").doesNotContain("The change is made").doesNotContain("waits")
                    .contains("Message to the new address w***@example.in: accepted").doesNotContain(old).doesNotContain(address);
            assertThat(jdbc.queryForObject("select count(*) from held_mail where society_id = ?", Integer.class, admin.society().getId())).isZero();
            assertThat(mailsTo(old, 5000)).hasSize(1);
            assertThat(jdbc.queryForList("select distinct sent from mail_daily_count where mail_class = 'CHANGED'", Integer.class)).as("no place was taken").containsExactly(40);
        } finally {
            jdbc.update("delete from mail_daily_count");
            nothingWaits(admin.society().getId());
        }
    }

    /** Nothing stays in the queue for the classes after this one. */
    private void nothingWaits(UUID society) {
        jdbc.update("delete from held_mail where society_id = ?", society);
        jdbc.update("update delivery set status = 'SKIPPED', reason = 'DAILY_EMAIL_LIMIT', next_attempt_at = null, finished_at = now() where society_id = ? and status = 'QUEUED'", society);
    }

    /** B-112: the mail server cannot be reached during the command. The operator reads the truth, and the running server sends the message to the old address later. */
    @Test
    void theRunningServerSendsWhatTheCommandCouldNot() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        MobileNumber mobile = admin.person().getMobile();
        UUID society = admin.society().getId();
        String old = TestPeople.emailOf(mobile);
        String address = "later" + UUID.randomUUID().toString().substring(0, 8) + "@example.in";
        CommandRunner.Run run = masked(mobile, CommandRunner.run(POSTGRES, "change-email", "HSP_SETUP_MOBILE=" + mobile.e164(), "HSP_SETUP_NEW_EMAIL=" + address,
                "spring.mail.host=127.0.0.1", "spring.mail.port=1", "hsp.notification.email.sender=smtp"));
        assertThat(run.exitCode()).as(run.output()).isZero();
        assertThat(run.output()).contains("Message to the old address t***@example.in: not sent yet, the mail server could not be reached (NO_CONNECTION). The running server tries again for up to 3 days;"
                        + " the notification log shows the result.")
                .contains("Message to the new address l***@example.in: not sent, the mail server could not be reached (NO_CONNECTION).").contains(ONE_WAITS)
                .doesNotContain("o message was sent").doesNotContain("used up").doesNotContain(address).doesNotContain(old);
        assertThat(jdbc.queryForObject("select to_address from held_mail where society_id = ?", String.class, society)).isEqualTo(old);

        jdbc.update("update delivery set next_attempt_at = now() where society_id = ? and status = 'QUEUED'", society); // the minute is over
        nts.sendOnly(society);
        nts.sendOnly(society);
        assertThat(mailsTo(old, 5000)).singleElement().satisfies(m -> assertThat(m.get("Text").asString()).contains("by the platform operator").doesNotContain(address));
        assertThat(jdbc.queryForObject("select count(*) from held_mail where society_id = ?", Integer.class, society)).isZero();
    }

    /** B-117 (AC-B117.2, F-025 AC-10.6): without mail settings nothing is sent and nothing can wait: the person has to be told. No full number and no address in any line. */
    @Test
    void withoutMailSettingsNobodyIsTold() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        MobileNumber mobile = admin.person().getMobile();
        String address = "alone" + UUID.randomUUID().toString().substring(0, 8) + "@example.in";
        CommandRunner.Run run = masked(mobile, CommandRunner.run(POSTGRES, "change-email", "HSP_SETUP_MOBILE=" + mobile.e164(), "HSP_SETUP_NEW_EMAIL=" + address,
                "hsp.notification.email.enabled=false", "hsp.notification.email.sender=smtp"));
        assertThat(run.exitCode()).as(run.output()).isZero();
        assertThat(run.output()).contains("Message to the old address t***@example.in: not sent, e-mail is not set up on this server (NOT_SET_UP).")
                .contains("Message to the new address a***@example.in: not sent, e-mail is not set up on this server (NOT_SET_UP).")
                .contains("The change is made, but no message was sent and none waits. Tell the person yourself.").doesNotContain("still waits")
                .doesNotContain(address).doesNotContain(TestPeople.emailOf(mobile));
        assertThat(storedAddress(admin.member())).isEqualTo(address);
        assertThat(jdbc.queryForObject("select count(*) from held_mail where society_id = ?", Integer.class, admin.society().getId())).isZero();
    }

    /** AC-10.4, 10.6: refused with the reason and nothing changed; without a working mail server the change is made and the output says that nobody was told. */
    @Test
    void changeEmailSaysWhatItDidAndWhatItDidNot() {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        LoggedIn second = login.active(admin.society(), Set.of(Role.SOCIETY_ADMIN));
        LoggedIn resident = login.active(admin.society(), Set.of(Role.OWNER));
        MobileNumber mobile = admin.person().getMobile();
        String old = TestPeople.emailOf(mobile);
        String address = "op" + UUID.randomUUID().toString().substring(0, 8) + "@example.in";
        List<String[]> refusals = List.of(new String[] {"HSP_SETUP_MOBILE", TestLogin.randomMobile().e164(), "HSP_SETUP_NEW_EMAIL", address}, new String[] {"HSP_SETUP_MOBILE", mobile.e164()},
                new String[] {"HSP_SETUP_MOBILE", mobile.e164(), "HSP_SETUP_NEW_EMAIL", "a@example.in, b@example.in"}, new String[] {"HSP_SETUP_NEW_EMAIL", address},
                new String[] {"HSP_SETUP_MOBILE", mobile.e164(), "HSP_SETUP_NEW_EMAIL", old}, new String[] {"HSP_SETUP_MOBILE", mobile.e164(), "HSP_SETUP_NEW_EMAIL", TestPeople.emailOf(resident.person().getMobile())});
        for (String[] values : refusals) {
            CommandRunner.Run run = command("change-email", values);
            assertThat(run.exitCode()).as(run.output()).isEqualTo(2);
            assertThat(run.output()).contains("NOT DONE. ").doesNotContain("@").doesNotContain(mobile.e164().substring(3));
            assertThat(storedAddress(admin.member())).isEqualTo(old);
        }
        assertThat(jdbc.queryForList("select detail ->> 'reason' from audit_log where action = 'EMAIL_CHANGE_REFUSED' and actor = 'operator' and target_id = ?", String.class, admin.member().getId()))
                .containsExactly("EMAIL_COMMITTEE_SHARED");

        CommandRunner.Run run;
        MAILPIT.getDockerClient().pauseContainerCmd(MAILPIT.getContainerId()).exec();
        try {
            run = masked(mobile, command("change-email", "HSP_SETUP_MOBILE", mobile.e164(), "HSP_SETUP_NEW_EMAIL", address));
        } finally {
            MAILPIT.getDockerClient().unpauseContainerCmd(MAILPIT.getContainerId()).exec();
        }
        assertThat(run.exitCode()).isZero();
        assertThat(run.output()).contains("no message was sent and none waits. Tell the person yourself.").contains(": not sent").doesNotContain("still waits").doesNotContain(address);
        assertThat(storedAddress(admin.member())).isEqualTo(address);
        nts.process(admin.society().getId());
        assertThat(nts.inboxOf(second.member().getId())).singleElement().satisfies(i -> assertThat((String) i.get("body")).startsWith("The platform operator changed the login e-mail address of "));
        assertThat(nts.inboxOf(admin.member().getId())).extracting(i -> i.get("type")).containsExactly("LOGIN_EMAIL_CHANGED");
        nothingWaits(admin.society().getId());
    }

    @Test
    void theTestMailIsHandedToTheMailServerWithoutACode() throws Exception {
        String to = "check" + UUID.randomUUID().toString().substring(0, 8) + "@example.in";
        int before = accountMails();
        CommandRunner.Run run = CommandRunner.run(POSTGRES, "mail-check", "HSP_SETUP_MAIL_TO=" + to, "spring.mail.host=" + MAILPIT.getHost(),
                "spring.mail.port=" + MAILPIT.getMappedPort(1025), "hsp.notification.email.sender=smtp"); // started for real
        assertThat(run.exitCode()).as(run.output()).isZero();
        assertThat(run.output()).contains("Accepted.").contains("does not prove").contains("c***@example.in").doesNotContain(to);
        assertThat(run.port()).isLessThanOrEqualTo(0);
        List<JsonNode> mails = mailsTo(to, 5000);
        assertThat(mails).hasSize(1);
        assertThat(mails.get(0).get("Subject").asString()).isEqualTo("Test mail from HSP");
        assertThat(mails.get(0).get("Text").asString()).doesNotContainPattern("[0-9]{4}").doesNotContain("http");
        assertThat(accountMails()).as("a place of the class Other account mails (AC-10.5)").isEqualTo(before + 1);
    }

    /** The kinds of error themselves: {@code SmtpMailCheckTest}. */
    @Test
    void aWrongAddressIsRefusedBeforeAnyMail() {
        int before = accountMails();
        for (String bad : List.of("", "a@example.in, b@example.in")) {
            CommandRunner.Run run = command("mail-check", "HSP_SETUP_MAIL_TO", bad);
            assertThat(run.exitCode()).isEqualTo(2);
            assertThat(run.output()).contains("NOT DONE. ").contains("HSP_SETUP_MAIL_TO").doesNotContain("@");
        }
        assertThat(accountMails()).isEqualTo(before);
    }

    private int passes(Member m) {
        return jdbc.queryForObject("select count(*) from operator_pass where person_id = ?", Integer.class, m.getPersonId());
    }

    private int freed(Member m) {
        return jdbc.queryForObject("select count(*) from audit_log where action = 'NUMBER_FREED' and target_id = ?", Integer.class, m.getPersonId());
    }

    /**
     * B-089, AC-B089.2, .3: started for real. The pass that the other process wrote counts in this application, masked output, a record with "operator" and
     * without the number and the address.
     */
    @Test
    void theOperatorOpensANumberForOneNetworkAddress() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        MobileNumber mobile = admin.person().getMobile();
        String home = "203.0.113." + (1 + (int) (Math.random() * 250));
        for (int i = 0; i < 10; i++) { // somebody else used up the day of the number
            jdbc.update("insert into login_code (id, mobile_hash, address_hash, code_hash, deliverable, attempts, created_at, expires_at) values (?, ?, ?, ?, false, 0, now() - interval '70 minutes',"
                    + " now() - interval '60 minutes')", UUID.randomUUID(), hasher.mobileHash(mobile), hasher.networkHash(TestLogin.randomAddress()), hasher.hash("x" + UUID.randomUUID()));
        }
        api.requestCode(mobile, home).andExpect(status().isTooManyRequests());

        CommandRunner.Run run = masked(mobile, CommandRunner.run(POSTGRES, "free-number", "HSP_SETUP_MOBILE=" + mobile.e164(), "HSP_SETUP_NETWORK_ADDRESS=" + home));

        assertThat(run.exitCode()).as(run.output()).isZero();
        assertThat(run.port()).isLessThanOrEqualTo(0);
        assertThat(run.output()).contains("The number " + mobile.masked() + " is open for the network address 203.0.*.* for 30 minutes").doesNotContain(home).doesNotContain("NOT DONE");
        assertThat(jdbc.queryForList("select actor, society_id, target_type, detail::text as detail from audit_log where action = 'NUMBER_FREED' and target_id = ?", admin.person().getId()))
                .singleElement().satisfies(r -> assertThat(r).containsEntry("actor", "operator").containsEntry("society_id", admin.society().getId())
                        .containsEntry("target_type", "person").containsEntry("detail", null)); // no detail at all: no number, no address
        api.requestCode(mobile, TestLogin.randomAddress()).andExpect(status().isTooManyRequests());
        api.requestCode(mobile, home).andExpect(status().isAccepted());
    }

    /** AC-B089.4: an unknown number, a missing or an invalid value. The reason, an error code, and nothing changed. */
    @Test
    void freeNumberRefusesWhatItCannotDoAndChangesNothing() {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        MobileNumber mobile = admin.person().getMobile();
        LoggedIn gone = login.active(admin.society(), Set.of(Role.OWNER));
        jdbc.update("update society_member set status = 'DEACTIVATED' where id = ?", gone.member().getId());
        int allPasses = jdbc.queryForObject("select count(*) from operator_pass", Integer.class);
        int allRecords = jdbc.queryForObject("select count(*) from audit_log", Integer.class);
        String home = "203.0.113.7";
        List<String[]> refusals = List.of(new String[] {"HSP_SETUP_MOBILE", TestLogin.randomMobile().e164(), "HSP_SETUP_NETWORK_ADDRESS", home}, new String[] {"HSP_SETUP_NETWORK_ADDRESS", home},
                new String[] {"HSP_SETUP_MOBILE", mobile.e164()}, new String[] {"HSP_SETUP_MOBILE", "", "HSP_SETUP_NETWORK_ADDRESS", home}, new String[] {"HSP_SETUP_MOBILE", mobile.e164(), "HSP_SETUP_NETWORK_ADDRESS", " "},
                new String[] {"HSP_SETUP_MOBILE", "1e9", "HSP_SETUP_NETWORK_ADDRESS", home}, new String[] {"HSP_SETUP_MOBILE", mobile.e164(), "HSP_SETUP_NETWORK_ADDRESS", home + "/24"},
                new String[] {"HSP_SETUP_MOBILE", mobile.e164(), "HSP_SETUP_NETWORK_ADDRESS", "example.in"}, new String[] {"HSP_SETUP_MOBILE", gone.person().getMobile().e164(), "HSP_SETUP_NETWORK_ADDRESS", home});
        for (String[] values : refusals) {
            CommandRunner.Run run = command("free-number", values);
            assertThat(run.exitCode()).as(String.join(" ", values)).isEqualTo(2);
            assertThat(run.output()).startsWith("NOT DONE. ").doesNotContain(home).doesNotContain("example.in").doesNotContain(mobile.e164().substring(3)).doesNotContain(" is open ");
        }
        assertThat(jdbc.queryForObject("select count(*) from operator_pass", Integer.class)).isEqualTo(allPasses);
        assertThat(jdbc.queryForObject("select count(*) from audit_log", Integer.class)).as("no record either").isEqualTo(allRecords);
        // and with right values it works, for everybody who may log in (D-17), and again
        for (int i = 1; i <= 2; i++) {
            assertThat(masked(mobile, command("free-number", "HSP_SETUP_MOBILE", mobile.e164(), "HSP_SETUP_NETWORK_ADDRESS", home)).exitCode()).isZero();
            assertThat(passes(admin.member())).as("one pass at a time").isEqualTo(1);
            assertThat(freed(admin.member())).isEqualTo(i);
        }
    }

    /** B-044, design 5.7: the command gives every token the new key; the reasons of what stays are in plain words; no token and no key is printed. */
    @Test
    void rekeyDataWritesTheTokensWithTheNewKey() {
        String testKey = environment.getProperty("hsp.data-key.value");
        String newKey = java.util.Base64.getEncoder().encodeToString("a-new-data-key-of-a-command-0001".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        jdbc.update("delete from device_registration"); // it works for all societies
        LoggedIn person = login.login(login.active(Set.of(Role.OWNER)).member(), "MOBILE");
        String token = "tokenOfACommand" + UUID.randomUUID();
        jdbc.update("insert into device_registration (id, society_id, member_id, session_id, installation_id, platform, provider, push_token, push_token_hash, app_language, created_at, last_seen_at)"
                + " values (?, ?, ?, ?, ?, 'ANDROID', 'FCM', ?, ?, 'en', now(), now())", UUID.randomUUID(), person.member().getSocietyId(), person.member().getId(), person.sessionId(), UUID.randomUUID(),
                token, hasher.hash("push-token|" + token));

        CommandRunner.Run run = command("rekey-data");
        assertThat(run.exitCode()).as(run.output()).isZero();
        assertThat(run.output()).isEqualToIgnoringNewLines("Done. 1 stored push tokens were written again with the data key number 1. No token needs a former key any more: remove HSP_DATA_KEY_OLD and start the server again.");
        // started for real, with the new key and the former one
        run = CommandRunner.run(POSTGRES, "rekey-data", "hsp.data-key.value=" + newKey, "hsp.data-key.number=7", "hsp.data-key.old=1:" + testKey);
        assertThat(run.exitCode()).as(run.output()).isZero();
        assertThat(run.port()).isLessThanOrEqualTo(0);
        assertThat(run.output()).contains("Done. 1 stored push tokens were written again with the data key number 7.").doesNotContain(token).doesNotContain(newKey).doesNotContain(testKey);
        assertThat(jdbc.queryForObject("select push_token_key from device_registration", Integer.class)).isEqualTo(7);
        assertThat(jdbc.queryForList("select actor, detail::text as detail from audit_log where action = 'DATA_KEY_CHANGED' and society_id = ? order by occurred_at", person.member().getSocietyId()))
                .hasSize(2).allSatisfy(r -> assertThat(r).containsEntry("actor", "operator"));
        // without the key of the tokens: said in plain words, and nothing is lost
        run = command("rekey-data");
        assertThat(run.exitCode()).isEqualTo(2);
        assertThat(run.output()).startsWith("NOT DONE. ").contains("1: this server does not have their key (KEY_MISSING)").contains("HSP_DATA_KEY_OLD");
        run = CommandRunner.run(POSTGRES, "rekey-data", "hsp.data-key.value=" + newKey, "hsp.data-key.number=8", "hsp.data-key.old=7:" + testKey);
        assertThat(run.exitCode()).isEqualTo(2);
        assertThat(run.output()).contains("1: the key with their number does not open them (KEY_WRONG)").doesNotContain(newKey).doesNotContain(testKey);
        assertThat(jdbc.queryForObject("select push_token_key from device_registration", Integer.class)).isEqualTo(7);
        jdbc.update("delete from device_registration");
    }

    private int accountMails() {
        return jdbc.queryForObject("select coalesce(sum(sent), 0) from mail_daily_count where mail_class = 'ACCOUNT' and scope_id = '00000000-0000-0000-0000-000000000000'", Integer.class);
    }
}
