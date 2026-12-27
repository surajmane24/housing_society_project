package com.hsp.notification.email;

import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.notification.api.NotificationTypeDefinition;
import com.hsp.notification.api.Value;
import com.hsp.notification.config.F010NotificationTypes;
import com.hsp.notification.email.EmailComposer.Composed;
import com.hsp.notification.service.NotificationCatalogue;
import com.hsp.notification.template.TemplateCatalogue;
import com.hsp.notification.template.TemplateRenderer;
import com.hsp.notification.template.TemplateRenderer.Rendered;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/** AC-3.3, AC-3.4, AC-5.2, AC-5.3, AC-5.6: what the e-mail text and HTML look like. */
class EmailComposerTest {

    private static final String URL = "https://app.example/profile";
    private static final String REASON = "You get this e-mail because you are a member of Green Park on HSP.";
    private static final String SETTINGS = "You can change which messages you get under Profile: " + URL;

    private static Composed of(String society, String subject, String body) {
        return EmailComposer.compose(society, subject, body, REASON, SETTINGS, URL);
    }

    /** AC-3.3: markup in a Value is shown as text in the HTML part and is plain in the text part. */
    @Test
    void markupIsPlainText() {
        Composed c = of("Green Park", "Dues", "Flat <b>A-101</b> & \"x\" <script>alert(1)</script> <img src=x onerror=y>");
        assertThat(c.html()).doesNotContain("<script", "<img", "<b>").contains("&lt;b&gt;A-101&lt;/b&gt;", "&amp;", "&lt;script&gt;");
        assertThat(c.text()).contains("<b>A-101</b>").contains("& \"x\"");
    }

    /** AC-3.4: From name and subject are one line, whatever the society name or the Value holds. */
    @Test
    void headersStayOneLine() {
        Composed c = of("Green\r\nBcc: spy@example.com Park\u202E", "Hello\r\nBcc: x@example.com\u0000\t there", "Body");
        assertThat(c.fromName()).doesNotContain("\r", "\n", "\u202E", "\u0000").startsWith("Green").endsWith(" via HSP");
        assertThat(c.subject()).doesNotContain("\r", "\n", "\u0000").isEqualTo("Hello Bcc: x@example.com there");
    }

    /** AC-5.2: "<Society name> via HSP"; a long name is cut; an empty one gives just HSP. */
    @Test
    void senderIsSocietyViaHsp() {
        assertThat(of("Green Park Residency", "S", "B").fromName()).isEqualTo("Green Park Residency via HSP");
        assertThat(of("X".repeat(300), "S", "B").fromName()).hasSizeLessThanOrEqualTo(EmailComposer.NAME_MAX + EmailComposer.VIA.length());
        assertThat(of("   ", "S", "B").fromName()).isEqualTo("HSP");
        assertThat(of("Hari Om \u0939\u093E\u0909\u0938\u093F\u0902\u0917", "S", "B").fromName()).isEqualTo("Hari Om \u0939\u093E\u0909\u0938\u093F\u0902\u0917 via HSP");
    }

    /** AC-5.3: a footer with the reason and a plain link; no image, no token, no tracking, no shortened link. */
    @Test
    void footerPlainLinkNoTokenNoImage() {
        Composed c = of("Green Park", "S", "Body");
        assertThat(c.text()).contains(REASON).contains(SETTINGS).endsWith("\n");
        assertThat(c.html()).contains(REASON).contains("<a href=\"" + URL + "\">" + URL + "</a>");
        assertThat(c.html()).doesNotContain("<img", "<script", "<iframe", "pixel", "track", "?", "utm_", "bit.ly");
        assertThat(c.text()).doesNotContain("?token", "utm_");
    }

    @Test
    void withoutAWebAddressThereIsNoLinkLine() {
        Composed c = EmailComposer.compose("Green Park", "S", "Body", REASON, "", "");
        assertThat(c.text()).contains(REASON).doesNotContain("http");
        assertThat(c.html()).doesNotContain("<a ", "http");
    }

    /** The text of a language other than English is kept as it is (UTF-8) and the lines of the body stay lines. */
    @Test
    void bodyKeepsItsLines() {
        Composed c = of("Green Park", "S", "Line one\nLine two\r\nLine three");
        assertThat(c.text()).startsWith("Line one\nLine two\nLine three\n\n-- \n");
        assertThat(c.html()).contains("Line one<br>\nLine two<br>\nLine three");
    }

    /** AC-5.6: nothing in the composer adds a mobile number or a name; what is not in the Template is not in the e-mail. */
    @Test
    void composerAddsNoMobileNumberOrName() {
        Composed c = of("Green Park", "Dues for A-101", "Total dues are Rs 1,200.");
        assertThat(c.text() + c.html()).doesNotContainPattern("\\+?\\d{10}").doesNotContain("Reply-To");
    }

    // ------------------------------------------------------------------------------------------------ AC-5.6 over every money type (T-END)

    private static final com.hsp.billing.service.BillingNotificationTypes MONEY = new com.hsp.billing.service.BillingNotificationTypes();
    private static final List<NotificationTypeDefinition> MONEY_TYPES = List.of(MONEY.duesReminderType(), MONEY.duesOverdueType(), MONEY.duesDueSoonType(),
            MONEY.billIssuedType(), MONEY.paymentRecordedType(), MONEY.paymentReversedType(), MONEY.billRunFailedType());
    private static final F010NotificationTypes F010 = new F010NotificationTypes();
    private static final TemplateRenderer RENDERER = new TemplateRenderer(new TemplateCatalogue(
            new NotificationCatalogue(MONEY_TYPES, List.of(MONEY.billsPaymentsCategory(), F010.accountCategory(), F010.committeeAlertsCategory())),
            List.of("notifications"), List.of("en", "hi", "mr"), List.of()));
    /** The only Values a money type may carry: none names a person or holds a contact detail. */
    private static final Set<String> MONEY_PLACEHOLDERS = Set.of("society", "flat", "total", "overdue", "date", "amount", "dueDate", "receiptNumber",
            "reversalKind", "month");
    private static final String MOBILE = "(\\+?91[ -]?)?[6-9]\\d{9}";

    static Stream<Arguments> moneyTypes() {
        return MONEY_TYPES.stream().flatMap(t -> Stream.of("en", "hi", "mr").map(l -> Arguments.of(t.code(), l)));
    }

    /**
     * AC-5.6 (T-END, Manager slice E review E5): every money type in every language, e-mail subject, text and HTML part (and the inbox
     * and push texts made from the same Values): no mobile number and no resident's name. A money type has no Placeholder for a person
     * or a contact detail, so even a hostile society name, flat label or receipt number cannot bring one in from a Template.
     */
    @ParameterizedTest(name = "{0} in {1}")
    @MethodSource("moneyTypes")
    void noMobileNoOtherResidentName(String code, String language) {
        NotificationTypeDefinition type = MONEY_TYPES.stream().filter(t -> t.code().equals(code)).findFirst().orElseThrow();
        assertThat(MONEY_PLACEHOLDERS).as("placeholders of " + code).containsAll(type.placeholders());
        Map<String, Value> v = new HashMap<>();
        String hostile = "Green\u202E <b>Park</b> $1 {name} {mobile}";
        v.put("society", Value.text(hostile));
        v.put("flat", Value.text("A-101 " + hostile));
        v.put("receiptNumber", Value.text("RCPT/2026-27/000123"));
        v.put("total", Value.money(new BigDecimal("1234567.50")));
        v.put("overdue", Value.money(new BigDecimal("1200.00")));
        v.put("amount", Value.money(new BigDecimal("3837.50")));
        v.put("date", Value.date(LocalDate.of(2027, 1, 10)));
        v.put("dueDate", Value.date(LocalDate.of(2027, 1, 10)));
        v.put("month", Value.month(YearMonth.of(2026, 12)));
        v.put("reversalKind", Value.label("notification.reversalKind.ENTERED_BY_MISTAKE"));
        v.keySet().retainAll(type.placeholders());
        Rendered r = RENDERER.render(type, language, v);
        assertThat(r.emailSubject()).as("every money type has an e-mail").isNotNull();
        Composed c = of(hostile, r.emailSubject(), r.emailBody());
        for (String text : List.of(c.fromName(), c.subject(), c.text(), c.html(), String.valueOf(r.inAppTitle()), String.valueOf(r.inAppBody()),
                String.valueOf(r.pushTitle()), String.valueOf(r.pushBody()))) {
            assertThat(text).as(code + " " + language).doesNotContainPattern(MOBILE);
        }
    }
}
