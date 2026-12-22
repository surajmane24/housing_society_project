package com.hsp.notification;

import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.common.security.Role;
import com.hsp.common.tenancy.SocietyContext;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.flat.entity.LinkRelation;
import com.hsp.notification.api.NotificationRequest;
import com.hsp.notification.api.NotificationService;
import com.hsp.notification.api.RecipientRule;
import com.hsp.notification.api.Value;
import com.hsp.notification.service.NotificationCatalogue;
import com.hsp.notification.template.TemplateRenderer;
import com.hsp.people.entity.Member;
import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * BUG-7 / B-047 (AC-1.6, trap 1): the expansion renders each Template once per distinct (language, Values) of a request. Written test
 * first against the code before the change. One worker batch with five requests of two flats: every Recipient gets exactly the texts
 * the renderer gives for his own language and his own Values (per-person amounts from the audience, the Hindi Template for a Hindi
 * reader); two Recipients with the same language and Values get the same text; a hostile Value is cleaned for every Recipient and
 * warned about once per request; a request never gets another request's Value; a Template error fails only its own request.
 */
@ExtendWith(OutputCaptureExtension.class)
class RenderOnceIT extends AbstractIntegrationTest {

    @Autowired TestLogin login;
    @Autowired MockMvc mvc;
    @Autowired NotificationService notifications;
    @Autowired NotificationTestSupport nts;
    @Autowired TransactionTemplate tx;
    @Autowired TemplateRenderer renderer;
    @Autowired NotificationCatalogue catalogue;
    final JdbcTemplate owner = OwnerJdbc.template();

    /** Bidi override, zero-width space and markup in one flat label: the Safe message text rule removes the first two. */
    static final String HOSTILE = "B-2\u202E0\u200B2 <b>x</b>";

    private Map<String, Object> only(Member m, String type) {
        var items = nts.inboxOf(m.getId()).stream().filter(i -> type.equals(i.get("type"))).toList();
        assertThat(items).as(type + " items of " + m.getId()).hasSize(1);
        return items.getFirst();
    }

    private Map<String, Object> only(Member m, String type, UUID flat) {
        var items = nts.inboxOf(m.getId()).stream().filter(i -> type.equals(i.get("type")) && flat.equals(i.get("flat_id"))).toList();
        assertThat(items).as(type + " items of " + m.getId() + " for " + flat).hasSize(1);
        return items.getFirst();
    }

    private TemplateRenderer.Rendered alone(String type, String language, Map<String, Value> values) {
        return renderer.render(catalogue.type(type), language, values);
    }

    @Test
    void eachRecipientOfOneBatchGetsTheTextsOfHisOwnLanguageAndValues(CapturedOutput output) throws Exception {
        NotificationWorld w = new NotificationWorld(login, mvc);
        UUID f1 = w.flat("301");
        UUID f2 = w.flat("302");
        Member ann = w.person("Ann Owner", Role.OWNER); // 9 letters: amount 9.00
        Member bea = w.person("Bea Owner", Role.OWNER); // 9 letters, reads Hindi
        Member chandra = w.person("Chandra Tenant", Role.TENANT); // 14 letters: amount 14.00
        Member dev = w.person("Dev Owner", Role.OWNER); // 9 letters, other flat
        w.owner(f1, ann);
        w.owner(f1, bea);
        w.tenant(f1, chandra, "2025-01-01");
        w.owner(f2, dev);
        w.language(bea, "hi");
        String k = "render-once:" + UUID.randomUUID();
        RecipientRule flat1 = RecipientRule.flatResidents(f1, LinkRelation.OWNER, LinkRelation.TENANT);
        SocietyContext.runAs(w.society, () -> tx.execute(s -> {
            notifications.request(NotificationRequest.of(NotificationTestTypes.AUDIENCE).key(k + ":a1").flat(f1).recipients(flat1).build());
            notifications.request(NotificationRequest.of(NotificationTestTypes.INBOX_ONLY).key(k + ":i1").flat(f1).recipients(flat1)
                    .value("flat", Value.text(HOSTILE)).build());
            notifications.request(NotificationRequest.of(NotificationTestTypes.AUDIENCE).key(k + ":a2").flat(f2)
                    .recipients(RecipientRule.flatResidents(f2, LinkRelation.OWNER)).build());
            notifications.request(NotificationRequest.of(NotificationTestTypes.BROKEN).key(k + ":b").recipients(RecipientRule.persons(ann.getId())).build());
            notifications.request(NotificationRequest.of(NotificationTestTypes.INBOX_ONLY).key(k + ":i2").flat(f2)
                    .recipients(RecipientRule.flatResidents(f2, LinkRelation.OWNER)).value("flat", Value.text("C-302")).build());
            return null;
        }));

        nts.expandOnly(w.society);

        assertThat(output.getAll()).as("one batch, not split").doesNotContain("processing them one by one");
        // a Template error fails only its own request
        assertThat(nts.request(w.society, NotificationTestTypes.BROKEN, k + ":b")).containsEntry("status", "FAILED").containsEntry("failure_code", "TEMPLATE_ERROR");
        for (String key : new String[] {k + ":a1", k + ":a2"}) {
            assertThat(nts.request(w.society, NotificationTestTypes.AUDIENCE, key).get("status")).as(key).isEqualTo("DONE");
        }
        assertThat(nts.request(w.society, NotificationTestTypes.INBOX_ONLY, k + ":i1")).containsEntry("status", "DONE").containsEntry("recipient_count", 3);
        assertThat(nts.request(w.society, NotificationTestTypes.INBOX_ONLY, k + ":i2")).containsEntry("status", "DONE").containsEntry("recipient_count", 1);

        // per-person Values: each his own amount; the same language and Values give the same text, another request its own
        assertThat(only(ann, NotificationTestTypes.AUDIENCE).get("body")).isEqualTo("Your amount is ₹9.00");
        assertThat(only(chandra, NotificationTestTypes.AUDIENCE).get("body")).isEqualTo("Your amount is ₹14.00");
        assertThat(only(bea, NotificationTestTypes.AUDIENCE).get("body"))
                .isEqualTo(alone(NotificationTestTypes.AUDIENCE, "hi", Map.of("amount", Value.money(new BigDecimal("9.00")))).inAppBody());
        assertThat(only(dev, NotificationTestTypes.AUDIENCE).get("body")).isEqualTo("Your amount is ₹9.00");

        // language and the hostile Value: exactly what the renderer gives each person alone; cleaned for all; Hindi only for Bea
        Map<String, Value> hostile = Map.of("flat", Value.text(HOSTILE));
        TemplateRenderer.Rendered en = alone(NotificationTestTypes.INBOX_ONLY, "en", hostile);
        TemplateRenderer.Rendered hi = alone(NotificationTestTypes.INBOX_ONLY, "hi", hostile);
        assertThat(hi.inAppTitle()).isNotEqualTo(en.inAppTitle()).startsWith("केवल इनबॉक्स");
        assertThat(en.inAppTitle()).doesNotContain("\u202E").doesNotContain("\u200B").contains("B-202");
        for (Member m : new Member[] {ann, chandra}) {
            Map<String, Object> item = only(m, NotificationTestTypes.INBOX_ONLY, f1);
            assertThat(item.get("title")).isEqualTo(en.inAppTitle());
            assertThat(item.get("body")).isEqualTo(en.inAppBody());
        }
        Map<String, Object> beas = only(bea, NotificationTestTypes.INBOX_ONLY, f1);
        assertThat(beas.get("title")).isEqualTo(hi.inAppTitle());
        assertThat(beas.get("body")).isEqualTo(hi.inAppBody());
        assertThat(only(dev, NotificationTestTypes.INBOX_ONLY, f2)).satisfies(i -> {
            assertThat(i.get("title")).isEqualTo("Inbox only for C-302");
            assertThat(i.get("body").toString()).doesNotContain("B-2");
        });
        String i1 = nts.request(w.society, NotificationTestTypes.INBOX_ONLY, k + ":i1").get("id").toString();
        assertThat(output.getAll().split("Notification request " + i1 + " type TEST_INBOX_ONLY: the Value of flat had characters that were removed", -1))
                .as("one warning for the request, not one per Recipient").hasSize(2);
        assertThat(output.getAll()).doesNotContain("\u202E");
    }
}
