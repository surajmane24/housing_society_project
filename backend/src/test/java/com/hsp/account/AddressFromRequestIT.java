package com.hsp.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hsp.account.service.AccountNotificationTypes;
import com.hsp.common.contact.EmailAddress;
import com.hsp.common.security.Role;
import com.hsp.common.tenancy.SocietyContext;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestPeople;
import com.hsp.notification.MailpitSupport;
import com.hsp.notification.NotificationTestSupport;
import com.hsp.notification.api.NotificationRequest;
import com.hsp.notification.api.NotificationService;
import com.hsp.notification.api.NotificationTypeDefinition;
import com.hsp.notification.api.RecipientRule;
import com.hsp.notification.api.Value;
import com.hsp.notification.service.NotificationCatalogue;
import com.hsp.notification.service.RecipientFinder;
import com.hsp.people.entity.Member;
import com.hsp.people.entity.MemberStatus;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;

/**
 * F-025 T-D2, design 5.7: a message to an address that exists only in memory, and a type that reaches people who are not Active. With the real {@code
 * EmailSender} and a real Mailpit.
 */
class AddressFromRequestIT extends MailpitSupport {

    @Autowired TestLogin login;
    @Autowired NotificationService notifications;
    @Autowired NotificationCatalogue catalogue;
    @Autowired RecipientFinder finder;
    @Autowired NotificationTestSupport nts;
    @Autowired TransactionTemplate tx;
    final JdbcTemplate owner = OwnerJdbc.template();

    private static String fresh(String name) {
        return name + "." + UUID.randomUUID().toString().substring(0, 12) + "@example.in";
    }

    private static NotificationRequest.Builder old(Member m) {
        return NotificationRequest.of(AccountNotificationTypes.LOGIN_EMAIL_CHANGED_OLD).key("t:" + UUID.randomUUID()).recipients(RecipientRule.persons(m.getId()))
                .value("name", Value.text("Asha Test")).value("society", Value.text("Green Park")).value("when", Value.text("27-Dec-2026 10:05"))
                .value("by", Value.label("loginemail.by.admin"));
    }

    private <T> T in(Member m, java.util.function.Supplier<T> work) {
        return SocietyContext.runAs(m.getSocietyId(), () -> tx.execute(s -> work.get()));
    }

    private Map<String, Object> delivery(Member m) {
        return owner.queryForMap("select id, status, reason, address_masked, coalesce(title, '') || ' ' || coalesce(body, '') as text from delivery where recipient_member_id = ?", m.getId());
    }

    @Test
    void theMailGoesToTheAddressOfTheRequestWhateverTheStatusAndOnlyItsMaskedFormIsStored() throws Exception {
        for (MemberStatus status : MemberStatus.values()) {
            Member m = login.member(login.society(), Set.of(Role.OWNER), status);
            String to = fresh("old");
            in(m, () -> notifications.requestNow(old(m).toAddress(EmailAddress.of(to)).build()));
            List<JsonNode> mails = mailsTo(to, 5000);
            assertThat(mails).as(status.name()).hasSize(1);
            assertThat(mails.get(0).get("Text").asString()).contains("The login e-mail address of your HSP account at Green Park was changed on 27-Dec-2026 10:05 by your Society Admin."
                    + " If this was not you, contact your committee at once.").doesNotContain(to);
            assertThat(noMailTo(TestPeople.emailOf(m.getPerson().getMobile()))).as("nothing to the address of the person").isTrue();
            assertThat(delivery(m)).containsEntry("status", "SENT").containsEntry("address_masked", "o***@example.in");
            for (String table : List.of("notification_request", "notification", "delivery", "delivery_attempt")) {
                assertThat(owner.queryForList("select t::text from " + table + " t where society_id = ?", String.class, m.getSocietyId())).as(table).isNotEmpty()
                        .noneMatch(row -> row.contains(to));
            }
        }
    }

    /** R-7: a Delivery of such a type that the worker finds goes nowhere, above all not to the address the person has now. */
    @Test
    void theWorkerNeverSendsSuchAMessage() throws Exception {
        Member m = login.member(login.society(), Set.of(Role.OWNER), MemberStatus.ACTIVE);
        String to = fresh("once");
        in(m, () -> notifications.requestNow(old(m).toAddress(EmailAddress.of(to)).build()));
        assertThat(mailsTo(to, 5000)).hasSize(1);
        owner.update("update delivery set status = 'QUEUED', next_attempt_at = now() - interval '1 minute', finished_at = null, claimed_until = null, sent_at = null where recipient_member_id = ?", m.getId());
        nts.sendOnly(m.getSocietyId());
        assertThat(delivery(m)).containsEntry("status", "FAILED").containsEntry("reason", "NO_CONFIRMED_EMAIL");
        assertThat(mailsTo(to, 300)).hasSize(1);
        assertThat(noMailTo(TestPeople.emailOf(m.getPerson().getMobile()))).isTrue();
    }

    @Test
    void theAddressAndTheTypeBelongTogetherAndOnlyRequestNowTakesThem() {
        Member m = login.member(login.society(), Set.of(Role.OWNER), MemberStatus.ACTIVE);
        EmailAddress to = EmailAddress.of(fresh("x"));
        assertThatThrownBy(() -> in(m, () -> notifications.requestNow(old(m).build()))).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("needs an address");
        assertThatThrownBy(() -> in(m, () -> notifications.request(old(m).toAddress(to).build()))).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("requestNow");
        assertThatThrownBy(() -> in(m, () -> notifications.requestAll(List.of(old(m).toAddress(to).build())))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> in(m, () -> notifications.requestNow(NotificationRequest.of("TEST_NOTIFICATION").key("t:" + UUID.randomUUID())
                .recipients(RecipientRule.persons(m.getId())).toAddress(to).build()))).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("does not accept");
    }

    /** F-010 BR-4 stays: only the types about the own login address reach somebody who is not Active. */
    @Test
    void everyOtherTypeStillReachesActivePeopleOnly() {
        Member invited = login.member(login.society(), Set.of(Role.OWNER), MemberStatus.INVITED);
        Set<String> any = Set.of("EMAIL_CHANGE_CODE_CURRENT", "EMAIL_CHANGE_CODE_NEW", "LOGIN_EMAIL_CHANGED_OLD", "LOGIN_EMAIL_CHANGED_NEW");
        for (NotificationTypeDefinition type : catalogue.types()) {
            if (type.code().startsWith("TEST_") || !type.switches().isEmpty()) {
                continue; // test types, and types of the flat screens whose audience needs a flat
            }
            assertThat(type.anyStatus()).as(type.code()).isEqualTo(any.contains(type.code()));
            if (type.anyStatus()) {
                assertThat(in(invited, () -> finder.find(type, RecipientRule.persons(invited.getId()), null, null, Map.of()))).as(type.code()).hasSize(1);
            }
        }
        assertThat(in(invited, () -> finder.find(catalogue.type("TEST_NOTIFICATION"), RecipientRule.persons(invited.getId()), null, null, Map.of()))).isEmpty();
        assertThat(in(invited, () -> finder.find(catalogue.type("LOGIN_EMAIL_CHANGED"), RecipientRule.persons(invited.getId()), null, null, Map.of()))).isEmpty();
        assertThatThrownBy(() -> NotificationTypeDefinition.of("TEST_X", "ACCOUNT").channels(com.hsp.notification.api.Channel.EMAIL, com.hsp.notification.api.Channel.PUSH).anyStatus().build())
                .isInstanceOf(IllegalArgumentException.class);
    }
}
