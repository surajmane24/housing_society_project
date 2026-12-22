package com.hsp.notification.template;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hsp.notification.api.Channel;
import com.hsp.notification.api.NotificationTypeDefinition;
import com.hsp.notification.api.Value;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Design 5.5, AC-2.2 to AC-2.5, AC-3.2, AC-3.5: filling the Templates for one Recipient. */
class TemplateRendererTest {

    static final NotificationTypeDefinition NOTICE = NotificationTypeDefinition.of("TEST_NOTICE", "TEST_NOTICES")
            .channels(Channel.IN_APP, Channel.PUSH, Channel.EMAIL).placeholders("flat", "amount", "when", "month", "note", "kind").build();
    static final NotificationTypeDefinition INBOX_ONLY = NotificationTypeDefinition.of("TEST_INBOX_ONLY", "TEST_NOTICES")
            .channels(Channel.IN_APP).placeholders("flat").build();
    static final NotificationTypeDefinition BROKEN = NotificationTypeDefinition.of("TEST_BROKEN", "TEST_NOTICES")
            .channels(Channel.IN_APP).placeholders("who").build();

    private final TemplateRenderer renderer = new TemplateRenderer(
            TemplateCatalogueTest.templates(TemplateCatalogueTest.catalogue(NOTICE, INBOX_ONLY, BROKEN), "en,hi"));

    private static Map<String, Value> notice(Value note) {
        Map<String, Value> v = new HashMap<>();
        v.put("flat", Value.text("A-101"));
        v.put("amount", Value.money(new BigDecimal("123456.5")));
        v.put("when", Value.date(LocalDate.of(2026, 12, 16)));
        v.put("month", Value.month(YearMonth.of(2026, 12)));
        v.put("note", note);
        v.put("kind", Value.label("test.kind.ONE"));
        return v;
    }

    @Test
    void everyChannelGetsItsTextWithFormattedValues() {
        TemplateRenderer.Rendered r = renderer.render(NOTICE, "en", notice(Value.multiLineText("first\nsecond")));
        assertThat(r.language()).isEqualTo("en");
        assertThat(r.inAppTitle()).isEqualTo("Notice for A-101");
        assertThat(r.inAppBody()).isEqualTo(
                "Flat A-101 has a notice.\nAmount ₹1,23,456.50.\nDate 16-Dec-2026, month Dec 2026.\nNote: first\nsecond (kind one in English)");
        assertThat(r.emailSubject()).isEqualTo("Notice for A-101");
        assertThat(r.emailBody()).isEqualTo(r.inAppBody());
        assertThat(r.pushTitle()).isEqualTo("Notice for A-101");
        assertThat(r.pushBody()).as("push is one line").doesNotContain("\n").contains("Note: first second");
        assertThat(r.cleanedPlaceholders()).as("a line break in a push is not a cleaning").isEmpty();
    }

    @Test
    void recipientLanguageElseEnglishNeverAKey() {
        TemplateRenderer.Rendered hindi = renderer.render(INBOX_ONLY, "hi", Map.of("flat", Value.text("A-101")));
        assertThat(hindi.language()).isEqualTo("hi");
        assertThat(hindi.inAppTitle()).isEqualTo("केवल इनबॉक्स A-101");
        assertThat(hindi.inAppBody()).as("no Hindi body: English").isEqualTo("Only in the inbox: A-101");
        TemplateRenderer.Rendered marathi = renderer.render(INBOX_ONLY, "mr", Map.of("flat", Value.text("A-101")));
        assertThat(marathi.language()).as("Marathi is not approved here").isEqualTo("en");
        assertThat(marathi.inAppTitle()).isEqualTo("Inbox only for A-101");
        assertThat(marathi.pushTitle()).as("no push Channel").isNull();
        assertThat(marathi.emailBody()).isNull();
    }

    @Test
    void anOmittedValueDropsItsLine() {
        TemplateRenderer.Rendered r = renderer.render(NOTICE, "en", notice(Value.omit()));
        assertThat(r.inAppBody()).isEqualTo("Flat A-101 has a notice.\nAmount ₹1,23,456.50.\nDate 16-Dec-2026, month Dec 2026.");
    }

    @Test
    void anOmittedValueInAOneLineTemplateIsATemplateError() {
        assertThatThrownBy(() -> renderer.render(INBOX_ONLY, "en", Map.of("flat", Value.omit()))).isInstanceOf(TemplateException.class);
    }

    @Test
    void placeholderWithoutValueIsATemplateError() {
        assertThatThrownBy(() -> renderer.render(BROKEN, "en", Map.of())).isInstanceOf(TemplateException.class)
                .hasMessageContaining("TEST_BROKEN").hasMessageContaining("who");
    }

    @Test
    void unsafeValuesAreCleanedAndNamedOnce() {
        Map<String, Value> v = notice(Value.multiLineText("ok\u202Etext\r\nnext"));
        v.put("flat", Value.text("A-1\u0000\n01"));
        TemplateRenderer.Rendered r = renderer.render(NOTICE, "en", v);
        assertThat(r.inAppTitle()).isEqualTo("Notice for A-1 01");
        assertThat(r.inAppBody()).contains("Note: oktext\nnext");
        assertThat(r.pushBody()).contains("Note: oktext next");
        assertThat(r.cleanedPlaceholders()).containsExactlyInAnyOrder("flat", "note");
    }

    @Test
    void aTemplateTextIsNeverReadAsAPatternOfItsValue() {
        Map<String, Value> v = notice(Value.text("$1 {flat} \\ {note}"));
        TemplateRenderer.Rendered r = renderer.render(NOTICE, "en", v);
        assertThat(r.inAppBody()).endsWith("Note: $1 {flat} \\ {note} (kind one in English)");
    }

    @Test
    void longPushTextsAreCut() {
        Map<String, Value> v = notice(Value.text("word ".repeat(100).trim()));
        v.put("flat", Value.text("flat ".repeat(30).trim()));
        TemplateRenderer.Rendered r = renderer.render(NOTICE, "en", v);
        assertThat(r.pushTitle().codePointCount(0, r.pushTitle().length())).isLessThanOrEqualTo(PushText.TITLE_MAX);
        assertThat(r.pushBody().codePointCount(0, r.pushBody().length())).isLessThanOrEqualTo(PushText.BODY_MAX);
        assertThat(r.pushBody()).endsWith("…");
        assertThat(r.inAppBody()).as("the inbox keeps the full text").contains("word ".repeat(99) + "word");
    }
}
