package com.hsp.notification.email;

import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.notification.email.EmailComposer.Composed;
import org.junit.jupiter.api.Test;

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
}
