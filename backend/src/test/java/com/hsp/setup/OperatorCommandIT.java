package com.hsp.setup;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.contact.MobileNumber;
import com.hsp.common.security.Role;
import com.hsp.common.testsupport.AuthApi;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.TestLogin;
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

/** F-025 AC-10.3, 10.5, 10.6: the operator commands renew-invite and mail-check, started for real; the mails go to a real Mailpit. */
class OperatorCommandIT extends MailpitSupport {

    @Autowired TestLogin login;
    @Autowired AuthApi api;
    @Autowired FirstSetupService setup;
    @Autowired PeopleCommandService people;
    @Autowired MailCheck mailCheck;
    JdbcTemplate jdbc = OwnerJdbc.template();

    private Map<String, Object> invite(Member m) {
        return jdbc.queryForMap("select status, invite_expires_at > now() + interval '29 days' and invite_expires_at < now() + interval '31 days' as renewed from society_member where id = ?", m.getId());
    }

    private int records(Member m) {
        return jdbc.queryForObject("select count(*) from audit_log where action = 'INVITE_RENEWED' and actor = 'operator' and target_id = ? and society_id = ?",
                Integer.class, m.getId(), m.getSocietyId());
    }

    /** The command with the beans of this context: the same code without the ten seconds of a start. */
    private CommandRunner.Run command(String name, String key, String value) {
        SetupCommand command = new SetupCommand(new MockEnvironment().withProperty("hsp.command", name).withProperty(key, value), setup, people, mailCheck);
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

    private int accountMails() {
        return jdbc.queryForObject("select coalesce(sum(sent), 0) from mail_daily_count where mail_class = 'ACCOUNT' and scope_id = '00000000-0000-0000-0000-000000000000'", Integer.class);
    }
}
