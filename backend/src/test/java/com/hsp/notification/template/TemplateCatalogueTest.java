package com.hsp.notification.template;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hsp.common.security.Role;
import com.hsp.notification.api.Channel;
import com.hsp.notification.api.NotificationCategory;
import com.hsp.notification.api.NotificationTypeDefinition;
import com.hsp.notification.config.F010NotificationTypes;
import com.hsp.notification.service.NotificationCatalogue;
import java.util.EnumSet;
import java.util.List;
import org.junit.jupiter.api.Test;

/** AC-2.1, AC-2.2, AC-2.4: the server refuses to start without complete Templates; a missing text is English, never a key. */
class TemplateCatalogueTest {

    static final NotificationCategory CATEGORY = NotificationCategory.of("TEST_NOTICES", false, true, EnumSet.allOf(Role.class));

    static NotificationCatalogue catalogue(NotificationTypeDefinition... types) {
        return new NotificationCatalogue(List.of(types), List.of(CATEGORY));
    }

    static TemplateCatalogue templates(NotificationCatalogue catalogue, String approved) {
        return new TemplateCatalogue(catalogue, List.of("notifications", "notifications-test"), List.of(approved.split(",")));
    }

    @Test
    void theRealTypesHaveEveryChannelInThreeLanguages() {
        F010NotificationTypes f010 = new F010NotificationTypes();
        NotificationCatalogue real = new NotificationCatalogue(List.of(f010.emailConfirmationCode(), f010.testNotification()),
                List.of(f010.accountCategory(), f010.committeeAlertsCategory()));
        TemplateCatalogue t = new TemplateCatalogue(real, List.of("notifications"), List.of("en", "hi", "mr"));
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
}
