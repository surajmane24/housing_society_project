package com.hsp.account;

import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.account.service.AccountNotificationTypes;
import com.hsp.notification.api.NotificationTypeDefinition;
import com.hsp.notification.api.Value;
import com.hsp.notification.config.F010NotificationTypes;
import com.hsp.notification.service.NotificationCatalogue;
import com.hsp.notification.template.TemplateCatalogue;
import com.hsp.notification.template.TemplateRenderer;
import com.hsp.notification.template.TemplateRenderer.Rendered;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.context.annotation.Bean;

/** F-025 AC-3.8, 8.5, 9.5, 9.6, 15.6: the texts of the messages about a changed login address, in three languages and with hostile names. */
class AccountTextsTest {

    private static final AccountNotificationTypes TYPES = new AccountNotificationTypes();

    private static List<NotificationTypeDefinition> types() {
        return Arrays.stream(AccountNotificationTypes.class.getDeclaredMethods()).filter(m -> m.isAnnotationPresent(Bean.class)).map(AccountTextsTest::type).toList();
    }

    private static NotificationTypeDefinition type(Method m) {
        try {
            return (NotificationTypeDefinition) m.invoke(TYPES);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static TemplateRenderer renderer(List<String> unapproved) {
        F010NotificationTypes f010 = new F010NotificationTypes();
        return new TemplateRenderer(new TemplateCatalogue(new NotificationCatalogue(types(), List.of(f010.accountCategory(), f010.committeeAlertsCategory())),
                List.of("notifications", "notifications-f025", "notifications-p1"), List.of("en", "hi", "mr"), unapproved));
    }

    private static Map<String, Value> values(NotificationTypeDefinition type, String name, String by) {
        Map<String, Value> all = Map.of("code", Value.secret("482913"), "name", Value.text(name), "person", Value.text(name), "society", Value.text("Green Park"),
                "when", Value.text("27-Dec-2026 10:05"), "by", Value.label("loginemail.by." + by), "who", Value.text("Bina Admin"), "what", Value.label("loginemail.what.address"));
        Map<String, Value> own = new HashMap<>(all);
        own.keySet().retainAll(type.placeholders());
        return own;
    }

    private static String all(Rendered r) {
        return String.join("\n", Arrays.asList(r.inAppTitle() + "", r.inAppBody() + "", r.pushTitle() + "", r.pushBody() + "", r.emailSubject() + "", r.emailBody() + ""));
    }

    private static NotificationTypeDefinition of(String code) {
        return types().stream().filter(t -> t.code().equals(code)).findFirst().orElseThrow();
    }

    @Test
    void theEnglishTextsAreThoseOfTheRequirements() {
        TemplateRenderer r = renderer(List.of());
        NotificationTypeDefinition old = of("LOGIN_EMAIL_CHANGED_OLD");
        assertThat(r.render(old, "en", values(old, "Asha Patil", "self")).emailBody()).isEqualTo("Hello Asha Patil,\n\nThe login e-mail address of your HSP account at Green Park was"
                + " changed on 27-Dec-2026 10:05. If this was not you, contact your committee at once.");
        assertThat(r.render(old, "en", values(old, "Asha Patil", "admin")).emailBody()).contains("10:05 by your Society Admin. If this");
        assertThat(r.render(old, "en", values(old, "Asha Patil", "operator")).emailBody()).contains("10:05 by the platform operator. If this");
        NotificationTypeDefinition committee = of("COMMITTEE_LOGIN_CHANGED");
        assertThat(r.render(committee, "en", values(committee, "Tara Treasurer", "self")).inAppBody()).isEqualTo("Bina Admin changed the login e-mail address of Tara Treasurer.");
    }

    @ParameterizedTest
    @ValueSource(strings = {"hi", "mr"})
    void everyLanguageHasEveryPartAndADraftGoesOutInEnglish(String language) {
        for (NotificationTypeDefinition type : types()) {
            Rendered own = renderer(List.of()).render(type, language, values(type, "आशा पाटील", "admin"));
            Rendered english = renderer(List.of()).render(type, "en", values(type, "आशा पाटील", "admin"));
            assertThat(all(own)).as(type.code()).isNotEqualTo(all(english)).contains("आशा पाटील".substring(0, type.placeholders().contains("name") || type.placeholders().contains("person") ? 9 : 0))
                    .doesNotContain("{").doesNotContain("http").doesNotContain("by your");
            assertThat(all(renderer(List.of("notifications-f025", "notifications-p1")).render(type, language, values(type, "आशा पाटील", "admin")))).as(type.code()).isEqualTo(all(english));
        }
    }

    /** B-097: the variant for an address nobody confirmed. It renders without a name, so none can be in it. */
    @ParameterizedTest
    @ValueSource(strings = {"en", "hi", "mr"})
    void theUnnamedMailsHaveNoNameAndKeepTheSociety(String language) {
        for (NotificationTypeDefinition type : types().stream().filter(NotificationTypeDefinition::unconfirmedEmailAllowed).toList()) {
            Map<String, Value> values = values(type, "Asha Patil", "admin");
            values.remove("name");
            Rendered r = renderer(List.of()).render(type, language, values, true);
            assertThat(all(r)).as(type.code()).contains("Green Park").doesNotContain("{").doesNotContain("http");
            assertThat(r.emailSubject()).isEqualTo(renderer(List.of()).render(type, language, values(type, "Asha Patil", "admin")).emailSubject());
            // while the new texts are drafts the whole mail is English, not only its body
            assertThat(renderer(List.of("notifications-p1")).render(type, language, values, true)).isEqualTo(renderer(List.of()).render(type, "en", values, true));
        }
        NotificationTypeDefinition fresh = of("EMAIL_CHANGE_CODE_NEW");
        assertThat(renderer(List.of()).render(fresh, "en", values(fresh, "Asha Patil", "self"), true).emailBody())
                .startsWith("482913 makes this address the login address of an HSP account at Green Park. Valid for 15 minutes.");
    }

    /** AC-15.6: a name can neither add a line, nor markup, nor a Placeholder, nor hidden characters; the subject holds no name at all. */
    @ParameterizedTest
    @ValueSource(strings = {"Asha\r\nBcc: x@evil.example\r\n\r\n111111", "{code} {society}", "Asha\u202Egnirts\u200B", "$1 \\ $0"})
    void aHostileNameStaysOnItsLine(String hostile) {
        for (NotificationTypeDefinition type : types()) {
            Rendered r = renderer(List.of()).render(type, "en", values(type, hostile, "self"));
            Rendered plain = renderer(List.of()).render(type, "en", values(type, "Asha", "self"));
            assertThat(all(r)).as(type.code()).doesNotContain("\u202E").doesNotContain("\u200B").doesNotContain("\r");
            assertThat(all(r).lines().count()).as(type.code()).isEqualTo(all(plain).lines().count());
            assertThat(r.emailSubject()).as(type.code()).isEqualTo(plain.emailSubject());
            if (type.transientValues()) {
                assertThat(r.emailBody().split("482913", -1)).as("the code stands there once").hasSize(2);
            }
        }
    }
}
