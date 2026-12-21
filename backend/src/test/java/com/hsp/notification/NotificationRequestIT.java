package com.hsp.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hsp.common.security.Role;
import com.hsp.common.tenancy.SocietyContext;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.notification.api.NotificationRequest;
import com.hsp.notification.api.NotificationService;
import com.hsp.notification.api.RecipientRule;
import com.hsp.notification.api.Value;
import com.hsp.notification.config.F010NotificationTypes;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.support.TransactionTemplate;

/** US-1 (AC-1.2, AC-1.3) at the request level, D-1: one outbox row in the caller's transaction, nothing after a rollback. */
class NotificationRequestIT extends AbstractIntegrationTest {

    @Autowired TestLogin login;
    @Autowired NotificationService notifications;
    @Autowired TransactionTemplate tx;
    final JdbcTemplate owner = OwnerJdbc.template();

    private NotificationRequest notice(UUID member, String key) {
        return NotificationRequest.of(NotificationTestTypes.NOTICE).key(key).recipients(RecipientRule.persons(member))
                .value("flat", Value.text("A-101")).build();
    }

    private void inTx(LoggedIn who, Runnable action) {
        SocietyContext.runAs(who.society().getId(), () -> tx.executeWithoutResult(s -> action.run()));
    }

    private int requests(UUID society, String key) {
        return owner.queryForObject("select count(*) from notification_request where society_id = ? and request_key = ?", Integer.class, society, key);
    }

    /** AC-1.2: the feature's change rolls back, so does the request. */
    @Test
    void rolledBackChangeLeavesNoRequest() {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        UUID society = admin.society().getId();
        String key = "test:" + UUID.randomUUID();
        assertThatThrownBy(() -> SocietyContext.runAs(society, () -> tx.execute(s -> {
            assertThat(notifications.request(notice(admin.member().getId(), key))).isTrue();
            throw new IllegalStateException("the feature fails after the request");
        }))).hasMessageContaining("feature fails");
        assertThat(requests(society, key)).isZero();
        assertThat(owner.queryForObject("select count(*) from notification where society_id = ?", Integer.class, society)).isZero();
    }

    /** AC-1.3, trap 3: the same type and key twice (also in one transaction and as a batch) is one row, and the caller's transaction goes on. */
    @Test
    void sameKeyTwiceIsOneRequestAndTheCallerGoesOn() {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        UUID society = admin.society().getId();
        String key = "test:" + UUID.randomUUID();
        Boolean second = SocietyContext.runAs(society, () -> tx.execute(s -> {
            assertThat(notifications.request(notice(admin.member().getId(), key))).isTrue();
            return notifications.request(notice(admin.member().getId(), key));
        }));
        assertThat(second).isFalse();
        Integer again = SocietyContext.runAs(society, () -> tx.execute(s -> notifications.requestAll(List.of(
                notice(admin.member().getId(), key), notice(admin.member().getId(), key + "b")))));
        assertThat(again).isEqualTo(1);
        assertThat(requests(society, key)).isEqualTo(1);
        assertThat(requests(society, key + "b")).isEqualTo(1);
        assertThat(owner.queryForObject("select status from notification_request where society_id = ? and request_key = ?", String.class, society, key))
                .isEqualTo("PENDING");
    }

    /** The same key in another society is another request (the unique rule includes the society). */
    @Test
    void sameKeyInAnotherSocietyIsAnotherRequest() {
        LoggedIn a = login.active(Set.of(Role.SOCIETY_ADMIN));
        LoggedIn b = login.active(Set.of(Role.SOCIETY_ADMIN));
        String key = "test:" + UUID.randomUUID();
        SocietyContext.runAs(a.society().getId(), () -> tx.execute(s -> notifications.request(notice(a.member().getId(), key))));
        Boolean inB = SocietyContext.runAs(b.society().getId(), () -> tx.execute(s -> notifications.request(notice(b.member().getId(), key))));
        assertThat(inB).isTrue();
    }

    /** Trap 2: a request outside a transaction is a programming error. */
    @Test
    void requestOutsideATransactionIsRefused() {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        assertThatThrownBy(() -> SocietyContext.runAs(admin.society().getId(),
                () -> notifications.request(notice(admin.member().getId(), "test:" + UUID.randomUUID()))))
                .isInstanceOf(IllegalTransactionStateException.class);
    }

    /** Design 5.2 step 1: an unknown type, a Value without Placeholder, a secret where not allowed, a secret type through request. */
    @Test
    void programmingErrorsAreRefusedBeforeAnythingIsWritten() {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        UUID me = admin.member().getId();
        assertThatThrownBy(() -> inTx(admin, () -> notifications.request(NotificationRequest.of("NO_SUCH_TYPE").key("k:1")
                .recipients(RecipientRule.persons(me)).build()))).hasMessageContaining("Unknown notification type");
        assertThatThrownBy(() -> inTx(admin, () -> notifications.request(NotificationRequest.of(NotificationTestTypes.NOTICE).key("k:2")
                .recipients(RecipientRule.persons(me)).value("nope", Value.text("x")).build()))).hasMessageContaining("no Placeholder nope");
        assertThatThrownBy(() -> inTx(admin, () -> notifications.request(NotificationRequest.of(NotificationTestTypes.NOTICE).key("k:3")
                .recipients(RecipientRule.persons(me)).value("flat", Value.secret("123456")).build()))).hasMessageContaining("secret");
        assertThatThrownBy(() -> inTx(admin, () -> notifications.request(NotificationRequest.of(F010NotificationTypes.EMAIL_CONFIRMATION_CODE).key("k:4")
                .recipients(RecipientRule.persons(me)).value("code", Value.secret("123456")).build()))).hasMessageContaining("requestNow");
        assertThat(owner.queryForObject("select count(*) from notification_request where society_id = ?", Integer.class, admin.society().getId())).isZero();
        assertThatThrownBy(() -> NotificationRequest.of(NotificationTestTypes.NOTICE).key("bad key with spaces")).isInstanceOf(IllegalArgumentException.class);
    }

    /** The stored row: Values typed, Recipient rule with its kind, no secret ever (trap 8). */
    @Test
    void theStoredRowHasTheRuleAndTheValues() {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        String key = "test:" + UUID.randomUUID();
        SocietyContext.runAs(admin.society().getId(), () -> tx.execute(s -> notifications.request(NotificationRequest.of(NotificationTestTypes.NOTICE)
                .key(key).recipients(RecipientRule.persons(admin.member().getId()))
                .value("amount", Value.money(new java.math.BigDecimal("1234.50"))).value("when", Value.date(java.time.LocalDate.of(2026, 12, 16)))
                .value("note", Value.omit()).build())));
        var row = owner.queryForMap("select recipient_rule::text as rule, placeholder_values::text as vals, priority, transient_values "
                + "from notification_request where request_key = ?", key);
        assertThat((String) row.get("rule")).contains("\"kind\": \"PERSONS\"").contains(admin.member().getId().toString());
        assertThat((String) row.get("vals")).contains("\"money\"").contains("1234.50").contains("2026-12-16").contains("\"omit\"");
        assertThat(row.get("priority")).isEqualTo("NORMAL");
        assertThat(row.get("transient_values")).isEqualTo(false);
    }
}
