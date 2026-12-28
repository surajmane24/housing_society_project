package com.hsp.notification.template;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hsp.common.security.Role;
import com.hsp.notification.api.Channel;
import com.hsp.notification.api.NotificationCategory;
import com.hsp.notification.api.NotificationTypeDefinition;
import com.hsp.notification.config.F010NotificationTypes;
import com.hsp.notification.service.NotificationCatalogue;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** AC-2.1, AC-2.2, AC-2.4: the server refuses to start without complete Templates; a missing text is English, never a key. */
class TemplateCatalogueTest {

    static final NotificationCategory CATEGORY = NotificationCategory.of("TEST_NOTICES", false, true, EnumSet.allOf(Role.class));

    static NotificationCatalogue catalogue(NotificationTypeDefinition... types) {
        return new NotificationCatalogue(List.of(types), List.of(CATEGORY));
    }

    static TemplateCatalogue templates(NotificationCatalogue catalogue, String approved) {
        return new TemplateCatalogue(catalogue, List.of("notifications", "notifications-test"), List.of(approved.split(",")), List.of());
    }

    @Test
    void theRealTypesHaveEveryChannelInThreeLanguages() {
        F010NotificationTypes f010 = new F010NotificationTypes();
        NotificationCatalogue real = new NotificationCatalogue(List.of(f010.emailConfirmationCode(), f010.testNotification()),
                List.of(f010.accountCategory(), f010.committeeAlertsCategory()));
        TemplateCatalogue t = new TemplateCatalogue(real, List.of("notifications"), List.of("en", "hi", "mr"), List.of());
        for (NotificationTypeDefinition type : real.types()) {
            for (Channel channel : type.channels()) {
                for (TemplateCatalogue.Part part : TemplateCatalogue.parts(channel)) {
                    for (String language : TemplateCatalogue.LANGUAGES) {
                        assertThat(t.template(type.code(), part, language)).as(type.code() + " " + part + " " + language).isPresent();
                    }
                }
            }
        }
    }

    @Test
    void everyDraftTemplateOfTheBundleHasAHindiAndMarathiText() {
        // the money types come with slice E; their Templates are already in the bundle and are complete in three languages
        TemplateCatalogue t = templates(catalogue(), "en,hi,mr");
        assertThat(t.text("notification.DUES_REMINDER.body.lines", "hi")).as("a list of line keys is the same in every language")
                .isEqualTo(t.text("notification.DUES_REMINDER.body.lines", "en"));
        for (String key : List.of("notification.BILL_ISSUED.body", "notification.DUES_REMINDER.inApp.title", "reminder.line1")) {
            assertThat(t.text(key, "hi")).isNotEqualTo(t.text(key, "en")).isNotNull();
            assertThat(t.text(key, "mr")).isNotEqualTo(t.text(key, "en")).isNotNull();
        }
    }

    @Test
    void aChannelWithoutTemplateStopsTheStart() {
        NotificationTypeDefinition noTemplate = NotificationTypeDefinition.of("TEST_WITHOUT", "TEST_NOTICES").channels(Channel.IN_APP).build();
        assertThatThrownBy(() -> templates(catalogue(noTemplate), "en")).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("TEST_WITHOUT has no Template");
    }

    @Test
    void aPlaceholderTheTypeDoesNotListStopsTheStart() {
        // TEST_BROKEN's Template uses {who}; a type that does not list it is refused
        NotificationTypeDefinition missing = NotificationTypeDefinition.of("TEST_BROKEN", "TEST_NOTICES").channels(Channel.IN_APP).build();
        assertThatThrownBy(() -> templates(catalogue(missing), "en")).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Placeholders the type does not list: [who]");
    }

    @Test
    void anUnapprovedLanguageAndAMissingTextGiveEnglish() {
        TemplateCatalogue t = templates(catalogue(), "en,hi");
        assertThat(t.language("hi")).isEqualTo("hi");
        assertThat(t.language("mr")).as("Marathi is not approved here").isEqualTo("en");
        assertThat(t.language(null)).isEqualTo("en");
        assertThat(t.language("fr")).isEqualTo("en");
        // TEST_INBOX_ONLY.body has no Hindi text: the English one, never the key
        assertThat(t.template("TEST_INBOX_ONLY", TemplateCatalogue.Part.IN_APP_BODY, "hi").orElseThrow().lines())
                .containsExactly("Only in the inbox: {flat}");
        assertThat(t.template("TEST_INBOX_ONLY", TemplateCatalogue.Part.IN_APP_TITLE, "hi").orElseThrow().lines().getFirst())
                .doesNotStartWith("notification.").doesNotStartWith("Inbox only");
    }

    /** F-025 AC-3.8, Q19: the Hindi and Marathi texts of an unapproved bundle are not given out; those of every other bundle are as before. */
    @Test
    void theDraftsOfAnUnapprovedBundleStayEnglish() {
        NotificationTypeDefinition draft = NotificationTypeDefinition.of("TEST_DRAFT", "TEST_NOTICES").channels(Channel.EMAIL).build();
        NotificationTypeDefinition released = new F010NotificationTypes().testNotification();
        NotificationCatalogue types = new NotificationCatalogue(List.of(draft, released), List.of(CATEGORY, new F010NotificationTypes().accountCategory()));
        List<String> bundles = List.of("notifications", "notifications-f025", "notifications-testdraft");
        List<String> all = List.of("en", "hi", "mr");
        TemplateCatalogue unapproved = new TemplateCatalogue(types, bundles, all, List.of("notifications-f025", "notifications-testdraft"));
        TemplateRenderer renderer = new TemplateRenderer(unapproved);
        assertThat(unapproved.languageOfType("TEST_DRAFT", "hi")).as("also the footer of the mail").isEqualTo("en");
        assertThat(renderer.render(draft, "hi", Map.of()).emailSubject()).isEqualTo("A new mail");
        assertThat(renderer.render(draft, "hi", Map.of()).language()).isEqualTo("en");
        assertThat(renderer.plainText("logincode.subject", "mr", Map.of())).isEqualTo("Your HSP login code");
        assertThat(unapproved.text("logincode.subject", "hi")).isEqualTo("Your HSP login code");
        // a type of an earlier feature: exactly as with no unapproved bundle
        TemplateRenderer approved = new TemplateRenderer(new TemplateCatalogue(types, bundles, all, List.of()));
        assertThat(renderer.render(released, "hi", Map.of())).isEqualTo(approved.render(released, "hi", Map.of()));
        assertThat(renderer.render(released, "hi", Map.of()).language()).isEqualTo("hi");
        assertThat(approved.render(draft, "hi", Map.of()).emailSubject()).isEqualTo("\u0928\u0908 \u092e\u0947\u0932");
        assertThat(approved.plainText("logincode.subject", "mr", Map.of())).isNotEqualTo("Your HSP login code");
    }

    /** A misspelt bundle would send the drafts: the server does not start. */
    @Test
    void anUnknownUnapprovedBundleStopsTheStart() {
        assertThatThrownBy(() -> new TemplateCatalogue(catalogue(), List.of("notifications"), List.of("en", "hi"), List.of("notification-f025")))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("notification-f025");
    }

    /**
     * Every text of F-025 is in its own bundle, in three languages with the same keys. The approved bundle holds none of them, also none of those
     * the design names for slices D and E (design 5.7, 5.11): there they would be sent without an approval.
     */
    @Test
    void theTextsOfF025AreInTheirOwnBundle() throws Exception {
        for (String language : List.of("", "_hi", "_mr")) {
            assertThat(keys("notifications" + language)).as(language).noneMatch(k -> k.startsWith("logincode.") || k.startsWith("mailcheck.")
                    || k.contains("EMAIL_CHANGE") || k.contains("LOGIN_EMAIL") || k.contains("COMMITTEE_LOGIN"));
            assertThat(keys("notifications-f025" + language)).as(language).isEqualTo(keys("notifications-f025")).contains("logincode.subject");
            // B-097: only variants of texts of F-025, so nothing else waits for this approval
            assertThat(keys("notifications-p1" + language)).as(language).isEqualTo(keys("notifications-p1")).contains("logincode.body.unnamed")
                    .allMatch(k -> k.endsWith(".unnamed")).allMatch(k -> F025.contains(k.substring(0, k.length() - ".unnamed".length())));
        }
    }

    /** B-097: a mail that may go to an address nobody confirmed needs a text without the name; else the server does not start. */
    @Test
    void aTypeThatNamesThePersonAtAnUnconfirmedAddressStopsTheStart() throws Exception {
        NotificationTypeDefinition changed = new com.hsp.account.service.AccountNotificationTypes().loginEmailChangedOldType();
        NotificationCatalogue types = new NotificationCatalogue(List.of(changed), List.of(new F010NotificationTypes().accountCategory()));
        assertThatThrownBy(() -> new TemplateCatalogue(types, List.of("notifications", "notifications-f025"), List.of("en"), List.of()))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("LOGIN_EMAIL_CHANGED_OLD EMAIL_BODY (hi) names the person at an address nobody confirmed");
        assertThat(new TemplateCatalogue(types, List.of("notifications", "notifications-f025", "notifications-p1"), List.of("en"), List.of())).isNotNull();
    }

    private static final Set<String> F025 = f025();

    private static Set<String> f025() {
        try {
            return keys("notifications-f025");
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static Set<String> keys(String bundle) throws Exception {
        Properties p = new Properties();
        try (var in = new InputStreamReader(TemplateCatalogueTest.class.getResourceAsStream("/" + bundle + ".properties"), StandardCharsets.UTF_8)) {
            p.load(in);
        }
        return p.stringPropertyNames();
    }
}
