package com.hsp.billing.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.notification.api.NotificationTypeDefinition;
import com.hsp.notification.api.Value;
import com.hsp.notification.config.F010NotificationTypes;
import com.hsp.notification.service.NotificationCatalogue;
import com.hsp.notification.template.TemplateCatalogue;
import com.hsp.notification.template.TemplateRenderer;
import com.hsp.notification.template.TemplateRenderer.Rendered;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * F-010 slice E (US-3 for the money types): hostile text in the Values of every money type (society name, flat label, receipt number) never
 * reaches a Channel text as it is. In every language and every Channel text: no control or format character, a line break in a one-line
 * Value adds no line, {@code $1} and {@code {x}} stay as they are (no regex group, no second placeholder), HTML stays plain text.
 */
class MoneyTextsHostileTest {

    private static final BillingNotificationTypes MONEY = new BillingNotificationTypes();
    private static final F010NotificationTypes F010 = new F010NotificationTypes();
    private static final List<NotificationTypeDefinition> TYPES = List.of(MONEY.duesReminderType(), MONEY.duesOverdueType(), MONEY.duesDueSoonType(),
            MONEY.billIssuedType(), MONEY.chargeIssuedType(), MONEY.paymentRecordedType(), MONEY.paymentReversedType(), MONEY.billRunFailedType());
    private static final TemplateRenderer RENDERER = new TemplateRenderer(new TemplateCatalogue(
            new NotificationCatalogue(TYPES, List.of(MONEY.billsPaymentsCategory(), F010.accountCategory(), F010.committeeAlertsCategory())),
            List.of("notifications"), List.of("en", "hi", "mr"), List.of()));

    private static final String HOSTILE = "A\u202E-30\n2\r\t$1 {x} <b>x</b>\u0000\u0007\uFEFF\u2066\u200E";
    private static final String BAD = "[\\u0000-\\u0008\\u000B-\\u001F\\u007F\\u200E\\u200F\\u202A-\\u202E\\u2066-\\u2069\\uFEFF]";

    static Stream<Arguments> cases() {
        List<Arguments> out = new ArrayList<>();
        for (NotificationTypeDefinition type : TYPES) {
            for (String language : List.of("en", "hi", "mr")) out.add(Arguments.of(type.code(), language));
        }
        return out.stream();
    }

    private static Map<String, Value> values(String text) {
        Map<String, Value> v = new HashMap<>();
        v.put("society", Value.text(text));
        v.put("flat", Value.text(text));
        v.put("title", Value.text(text));
        v.put("receiptNumber", Value.text(text));
        v.put("total", Value.money(new BigDecimal("3837.50")));
        v.put("overdue", Value.money(new BigDecimal("1200.00")));
        v.put("amount", Value.money(new BigDecimal("3837.50")));
        v.put("date", Value.date(LocalDate.of(2027, 1, 10)));
        v.put("dueDate", Value.date(LocalDate.of(2027, 1, 10)));
        v.put("month", Value.month(YearMonth.of(2026, 12)));
        v.put("reversalKind", Value.label("notification.reversalKind.ENTERED_BY_MISTAKE"));
        return v;
    }

    private static List<String> texts(Rendered r) {
        List<String> t = new ArrayList<>();
        for (String s : new String[] {r.inAppTitle(), r.inAppBody(), r.pushTitle(), r.pushBody(), r.emailSubject(), r.emailBody()}) {
            if (s != null) t.add(s);
        }
        return t;
    }

    private static NotificationTypeDefinition type(String code) {
        return TYPES.stream().filter(t -> t.code().equals(code)).findFirst().orElseThrow();
    }

    @ParameterizedTest(name = "{0} in {1}")
    @MethodSource("cases")
    void hostileValuesNeverReachAChannelTextAsTheyAre(String code, String language) {
        NotificationTypeDefinition type = type(code);
        Map<String, Value> values = values(HOSTILE);
        // only the placeholders of the type: the renderer must not get Values it does not know
        values.keySet().retainAll(type.placeholders());
        Map<String, Value> plainValues = values("A-302");
        plainValues.keySet().retainAll(type.placeholders());
        List<String> hostile = texts(RENDERER.render(type, language, values));
        List<String> plain = texts(RENDERER.render(type, language, plainValues));
        assertThat(hostile).hasSameSizeAs(plain).isNotEmpty();
        boolean hasTextValue = type.placeholders().stream().anyMatch(p -> List.of("society", "flat", "title", "receiptNumber").contains(p));
        for (int i = 0; i < hostile.size(); i++) {
            String text = hostile.get(i);
            assertThat(text).as("no control or format character").doesNotContainPattern(BAD);
            assertThat(text.split("\n", -1)).as("a line break in a one-line Value adds no line").hasSameSizeAs(plain.get(i).split("\n", -1));
            if (hasTextValue && plain.get(i).contains("A-302")) {
                assertThat(text).as("$1 and {x} stay as they are, HTML stays text").contains("$1").contains("{x}").contains("<b>x</b>");
            }
        }
    }

    /** F-006 AC-7.6: the title of a one-time charge is in the inbox, push and e-mail text exactly as typed; nothing in it is formatted. */
    @ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"en", "hi", "mr"})
    void chargeTitle(String language) {
        String typed = "<b>Lift</b> & pump {total} $1 **x** 100%";
        Map<String, Value> v = new HashMap<>(Map.of("flat", Value.text("A-302"), "title", Value.text(typed), "total", Value.money(new BigDecimal("1000.00")),
                "dueDate", Value.date(LocalDate.of(2027, 1, 7))));
        Rendered r = RENDERER.render(type("CHARGE_ISSUED"), language, v);
        for (String text : List.of(r.inAppBody(), r.pushBody(), r.emailSubject(), r.emailBody())) {
            assertThat(text).contains(typed);
        }
        assertThat(r.inAppBody()).contains("₹1,000.00").contains("A-302");
    }
}
