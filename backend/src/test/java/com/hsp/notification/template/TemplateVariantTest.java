package com.hsp.notification.template;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hsp.notification.api.Channel;
import com.hsp.notification.api.NotificationTypeDefinition;
import com.hsp.notification.api.Value;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** B-072: {@code <key>.one} of the bundle {@code notifications-test} is used when the counted Value is 1, and only then. */
class TemplateVariantTest {

    private static NotificationTypeDefinition.Builder type(String code) {
        return NotificationTypeDefinition.of(code, "TEST_NOTICES").channels(Channel.IN_APP).placeholders("count");
    }

    private static TemplateRenderer.Rendered render(NotificationTypeDefinition type, String language, String count) {
        return new TemplateRenderer(TemplateCatalogueTest.templates(TemplateCatalogueTest.catalogue(type), "en,hi,mr")).render(type, language, Map.of("count", Value.text(count)));
    }

    @Test
    void oneHasATextOfItsOwn() {
        NotificationTypeDefinition counted = type("TEST_COUNTED").pluralBy("count").build();
        assertThat(render(counted, "en", "1").inAppTitle()).isEqualTo("1 thing waits");
        for (String more : List.of("0", "2", "10", "11", "01")) {
            assertThat(render(counted, "en", more).inAppTitle()).isEqualTo(more + " things wait");
        }
        // a part without a variant uses its only text
        assertThat(render(counted, "en", "1").inAppBody()).isEqualTo("Open the list: 1");
        // a language with the text but without the variant stays in its language; a language without both is English for both
        assertThat(render(counted, "hi", "1").inAppTitle()).isEqualTo("HI 1");
        assertThat(render(counted, "mr", "1").inAppTitle()).isEqualTo("1 thing waits");
    }

    @Test
    void aTypeThatDoesNotCountIgnoresIt() {
        assertThat(render(type("TEST_COUNTED").build(), "en", "1").inAppTitle()).isEqualTo("1 things wait");
    }

    @Test
    void whatCannotWorkIsRefusedAtTheStart() {
        assertThatThrownBy(() -> type("TEST_COUNTED").pluralBy("number").build()).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("number");
        NotificationTypeDefinition broken = type("TEST_COUNTED_BROKEN").pluralBy("count").build();
        assertThatThrownBy(() -> render(broken, "en", "1")).isInstanceOf(IllegalStateException.class).hasMessageContaining("text for one: [who]");
    }
}
