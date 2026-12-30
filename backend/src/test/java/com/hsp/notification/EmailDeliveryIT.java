package com.hsp.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.contact.MobileNumber;
import com.hsp.common.security.Role;
import com.hsp.common.tenancy.SocietyContext;
import com.hsp.common.testsupport.AuthApi;
import com.hsp.common.testsupport.MutableClock;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.RecordingLoginCodeSender;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestPeople;
import com.hsp.notification.api.Channel;
import com.hsp.notification.api.NotificationRequest;
import com.hsp.notification.api.NotificationService;
import com.hsp.notification.api.RecipientRule;
import com.hsp.notification.api.Value;
import com.hsp.notification.config.F010NotificationTypes;
import com.hsp.people.entity.Member;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;

/**
 * US-5 (AC-5.1, AC-5.2, AC-5.3, AC-5.4, AC-5.6) and the e-mail limits of AC-18.6, with the real {@code EmailSender} on a real Mailpit:
 * the Delivery worker sends, Mailpit shows what a person would read. Test messages use the real type {@code TEST_NOTIFICATION}, which has
 * real Hindi and Marathi texts.
 */
@ExtendWith(OutputCaptureExtension.class)
class EmailDeliveryIT extends MailpitSupport {

    @Autowired AuthApi api;
    @Autowired RecordingLoginCodeSender codes;
    @Autowired TestLogin login;
    @Autowired MockMvc mvc;
    @Autowired MutableClock clock;
    @Autowired NotificationService notifications;
    @Autowired NotificationTestSupport nts;
    @Autowired TransactionTemplate tx;
    final JdbcTemplate owner = OwnerJdbc.template();

    @BeforeEach
    @AfterEach
    void freshDay() {
        clock.reset();
        owner.update("delete from mail_daily_count");
    }

    private void testMessage(UUID society, Member m, String key) {
        SocietyContext.runAs(society, () -> tx.execute(s -> notifications.request(NotificationRequest.of(F010NotificationTypes.TEST_NOTIFICATION)
                .key(key).recipients(RecipientRule.persons(m.getId())).build())));
    }

    private static String address() {
        return "asha." + UUID.randomUUID().toString().substring(0, 8) + "@example.com";
    }

    /** AC-5.1, AC-5.2, AC-5.3, AC-5.6: one mail, text and HTML, in the person's language, from "Society via HSP", footer, no Reply-To. */
    @Test
    void textAndHtmlInRecipientLanguage() throws Exception {
        NotificationWorld w = new NotificationWorld(login, mvc);
        Member hindi = w.person("Asha Hindi", Role.OWNER);
        Member english = w.person("Eli English", Role.OWNER);
        String a = address();
        String b = address();
        w.confirmedEmail(hindi, a);
        w.confirmedEmail(english, b);
        w.language(hindi, "hi");
        testMessage(w.society, hindi, "mail:" + UUID.randomUUID());
        testMessage(w.society, english, "mail:" + UUID.randomUUID());
        nts.process(w.society);

        List<JsonNode> hi = mailsTo(a, 5000);
        assertThat(hi).hasSize(1);
        JsonNode m = hi.get(0);
        assertThat(m.get("Subject").asString()).isEqualTo("HSP \u0938\u0947 \u092A\u0930\u0940\u0915\u094D\u0937\u0923 \u0938\u0902\u0926\u0947\u0936");
        assertThat(m.get("Text").asString()).contains("\u092F\u0939 HSP \u0915\u093E \u090F\u0915 \u092A\u0930\u0940\u0915\u094D\u0937\u0923 \u0938\u0902\u0926\u0947\u0936 \u0939\u0948").contains("HSP");
        assertThat(m.get("HTML").asString()).contains("<html").contains("\u092F\u0939 HSP");
        assertThat(m.get("From").get("Name").asString()).isEqualTo(w.admin.society().getName() + " via HSP");
        assertThat(m.get("From").get("Address").asString()).isEqualTo("no-reply@hsp.local");
        assertThat(m.get("ReplyTo")).isEmpty();
        assertThat(m.get("To")).hasSize(1);
        assertThat(m.get("Cc")).isEmpty();
        assertThat(m.get("Bcc")).isEmpty();
        // AC-5.3: reason and a plain link to the web address; nothing that tracks
        assertThat(m.get("Text").asString()).contains(w.admin.society().getName()).contains("http://localhost:3000/profile");
        assertThat(m.get("HTML").asString()).doesNotContain("<img", "<script");
        // AC-5.6: no mobile number
        assertThat(m.get("Text").asString() + m.get("HTML").asString()).doesNotContainPattern("\\+91|\\d{10}");

        JsonNode en = mailsTo(b, 5000).get(0);
        assertThat(en.get("Subject").asString()).isEqualTo("Test message from HSP");
        assertThat(en.get("Text").asString()).contains("This is a test message from HSP").contains("You get this e-mail because you are a member of");
        assertThat(nts.delivery(english.getId(), Channel.EMAIL)).containsEntry("status", "SENT");
    }

    /** AC-5.4 and Q3: an address that was never confirmed gets nothing; the Delivery says why. */
    @Test
    void skippedWithoutConfirmedAddress() throws Exception {
        NotificationWorld w = new NotificationWorld(login, mvc);
        Member m = w.person("Una Unconfirmed", Role.OWNER);
        String a = address();
        owner.update("update person set email = ? where id = (select person_id from society_member where id = ?)", a, m.getId());
        testMessage(w.society, m, "mail:" + UUID.randomUUID());
        nts.process(w.society);
        assertThat(nts.delivery(m.getId(), Channel.EMAIL)).containsEntry("status", "SKIPPED").containsEntry("reason", "NO_CONFIRMED_EMAIL");
        assertThat(noMailTo(a)).isTrue();
    }

    /** F-025 AC-5.3: a login with a code proves the mailbox, so the messages go there from then on, without a second confirmation. */
    @Test
    void aLoginWithACodeIsTheConfirmation() throws Exception {
        NotificationWorld w = new NotificationWorld(login, mvc);
        Member m = w.person("Lata Login", Role.OWNER);
        MobileNumber number = m.getPerson().getMobile();
        String a = TestPeople.emailOf(number);
        testMessage(w.society, m, "mail:" + UUID.randomUUID());
        nts.process(w.society);
        assertThat(nts.delivery(m.getId(), Channel.EMAIL)).containsEntry("reason", "NO_CONFIRMED_EMAIL");

        api.requestCode(number, TestLogin.randomAddress()).andExpect(status().isAccepted());
        api.login(number, codes.lastCode(number).orElseThrow(), "WEB").andExpect(status().isOk());
        testMessage(w.society, m, "mail:" + UUID.randomUUID());
        nts.process(w.society);
        assertThat(mailsTo(a, 5000)).singleElement().satisfies(mail -> assertThat(mail.get("Subject").asString()).isEqualTo("Test message from HSP"));
    }

    /** AC-18.3: the log shows the address only masked; the Delivery keeps no readable address. */
    @Test
    void maskedAddressInTheLog() throws Exception {
        NotificationWorld w = new NotificationWorld(login, mvc);
        Member m = w.person("Mia Masked", Role.OWNER);
        String a = address();
        w.confirmedEmail(m, a);
        testMessage(w.society, m, "mail:" + UUID.randomUUID());
        nts.process(w.society);
        assertThat(mailsTo(a, 5000)).hasSize(1);
        Map<String, Object> d = owner.queryForMap("select address_masked, title, body from delivery where recipient_member_id = ? and channel = 'EMAIL'", m.getId());
        assertThat(d.get("address_masked")).isEqualTo(a.charAt(0) + "***@example.com");
        assertThat(d.values().toString()).doesNotContain(a);
    }

    /** AC-18.6 with the classes of F-025: the 161st account mail of a day is skipped with a reason, one WARN line a day, and nothing is sent. */
    @Test
    void dailyLimitSkipsAndOneLogLine(CapturedOutput output) throws Exception {
        NotificationWorld w = new NotificationWorld(login, mvc);
        // a day of its own: the server writes the line once a day, and another test may have reached the limit of today already
        clock.advance(Duration.ofDays(40));
        LocalDate today = LocalDate.ofInstant(clock.instant(), ZoneId.of("Asia/Kolkata"));
        owner.update("insert into mail_daily_count (day, mail_class, scope_id, sent) values (?, 'ACCOUNT', '00000000-0000-0000-0000-000000000000', 159)", today);
        Member one = w.person("One First", Role.OWNER);
        Member two = w.person("Two Second", Role.OWNER);
        Member three = w.person("Three Third", Role.OWNER);
        String[] addresses = {address(), address(), address()};
        w.confirmedEmail(one, addresses[0]);
        w.confirmedEmail(two, addresses[1]);
        w.confirmedEmail(three, addresses[2]);
        for (Member m : List.of(one, two, three)) {
            testMessage(w.society, m, "mail:" + UUID.randomUUID());
        }
        nts.process(w.society);
        long sent = List.of(one, two, three).stream().filter(m -> nts.delivery(m.getId(), Channel.EMAIL).get("status").equals("SENT")).count();
        long skipped = List.of(one, two, three).stream().filter(m -> "DAILY_EMAIL_LIMIT".equals(nts.delivery(m.getId(), Channel.EMAIL).get("reason"))).count();
        assertThat(sent).isEqualTo(1);
        assertThat(skipped).isEqualTo(2);
        assertThat(owner.queryForObject("select sent from mail_daily_count where day = ? and mail_class = 'ACCOUNT' and scope_id = '00000000-0000-0000-0000-000000000000'", Integer.class, today)).isEqualTo(160);
        long mails = 0;
        for (String a : addresses) {
            mails += mailsTo(a, 300).size();
        }
        assertThat(mails).isEqualTo(1);
        assertThat(output.getAll().split("daily e-mail limit of 160 is reached", -1).length - 1).as("one line a day").isEqualTo(1);
        assertThat(output.getAll()).doesNotContain("example.com");
    }

    private void notice(UUID society, Member m) {
        SocietyContext.runAs(society, () -> tx.execute(s -> notifications.request(NotificationRequest.of(NotificationTestTypes.NOTICE).key("mail:" + UUID.randomUUID())
                .recipients(RecipientRule.persons(m.getId())).value("flat", Value.text("R-1")).value("amount", Value.omit()).value("when", Value.omit())
                .value("month", Value.omit()).value("note", Value.omit()).value("kind", Value.omit()).build())));
    }

    /** F-025 AC-2.2, AC-2.3: when "all other mails" are used up an account mail still goes out, and the other way round. */
    @Test
    void theMailClassesDoNotUseEachOthersPlaces() throws Exception {
        NotificationWorld w = new NotificationWorld(login, mvc);
        LocalDate today = LocalDate.now(ZoneId.of("Asia/Kolkata"));
        owner.update("insert into mail_daily_count (day, mail_class, scope_id, sent) values (?, 'OTHER', '00000000-0000-0000-0000-000000000000', 2000)", today);
        Member notice = w.person("Nora Notice", Role.OWNER);
        Member account = w.person("Abe Account", Role.OWNER);
        w.confirmedEmail(notice, address());
        w.confirmedEmail(account, address());
        notice(w.society, notice);
        testMessage(w.society, account, "mail:" + UUID.randomUUID());
        nts.process(w.society);
        assertThat(nts.delivery(notice.getId(), Channel.EMAIL)).containsEntry("status", "SKIPPED").containsEntry("reason", "DAILY_EMAIL_LIMIT");
        assertThat(nts.delivery(account.getId(), Channel.EMAIL)).containsEntry("status", "SENT");

        owner.update("delete from mail_daily_count");
        owner.update("insert into mail_daily_count (day, mail_class, scope_id, sent) values (?, 'ACCOUNT', '00000000-0000-0000-0000-000000000000', 160)", today);
        Member notice2 = w.person("Nils Notice", Role.OWNER);
        Member account2 = w.person("Ada Account", Role.OWNER);
        w.confirmedEmail(notice2, address());
        w.confirmedEmail(account2, address());
        notice(w.society, notice2);
        testMessage(w.society, account2, "mail:" + UUID.randomUUID());
        nts.process(w.society);
        assertThat(nts.delivery(notice2.getId(), Channel.EMAIL)).containsEntry("status", "SENT");
        assertThat(nts.delivery(account2.getId(), Channel.EMAIL)).containsEntry("status", "SKIPPED").containsEntry("reason", "DAILY_EMAIL_LIMIT");
    }

    /** F-025 AC-2.6: the society that used its share gets the reason of its own; the mail of another society goes out. */
    @Test
    void aSocietyOverItsShareIsSkippedAndTheOthersGoOn() throws Exception {
        NotificationWorld full = new NotificationWorld(login, mvc);
        NotificationWorld other = new NotificationWorld(login, mvc);
        owner.update("insert into mail_daily_count (day, mail_class, scope_id, sent) values (?, 'OTHER', ?, 2000)", LocalDate.now(ZoneId.of("Asia/Kolkata")), full.society);
        Member one = full.person("Fay Full", Role.OWNER);
        Member two = other.person("Otto Other", Role.OWNER);
        confirmedWithNotice(full, one);
        confirmedWithNotice(other, two);
        nts.process(full.society);
        nts.process(other.society);
        assertThat(nts.delivery(one.getId(), Channel.EMAIL)).containsEntry("status", "SKIPPED").containsEntry("reason", "SOCIETY_EMAIL_LIMIT");
        assertThat(nts.delivery(two.getId(), Channel.EMAIL)).containsEntry("status", "SENT");
    }

    private void confirmedWithNotice(NotificationWorld w, Member m) {
        w.confirmedEmail(m, address());
        notice(w.society, m);
    }
}
