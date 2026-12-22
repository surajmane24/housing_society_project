package com.hsp.notification.email;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.mail.Session;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Properties;
import org.junit.jupiter.api.Test;
import org.springframework.mail.javamail.MimeMessageHelper;

/**
 * Security tester, slices B to D: what really goes on the wire. The message is serialised the way the SMTP client sends it and the
 * header block is read line by line: hostile society names and subjects (line breaks of every kind, Unicode separators, "Bcc:" text,
 * encoded words, very long lines) must not create a header, and the HTML part holds every hostile text only as escaped text.
 */
class EmailHeaderSecurityTest {

    private static final List<String> HOSTILE = List.of("Green\r\nBcc: spy@example.com Park", "Green\nBcc: spy@example.com", "Green\rBcc: spy@example.com",
            "Green\u2028Bcc: spy@example.com", "Green\u0085Bcc: spy@example.com", "Green\u000b\u000cBcc: spy@example.com", "=?UTF-8?B?QmNjOiBzcHlAZXhhbXBsZS5jb20=?=",
            "Green%0d%0aBcc: spy@example.com", "A".repeat(400) + "\r\nBcc: spy@example.com", "\u202eGreen\u202c Park\u0000\t", "<script>alert(1)</script>");

    private static byte[] wire(String societyName, String subject, String body) throws Exception {
        EmailComposer.Composed c = EmailComposer.compose(societyName, subject, body, "You get this because you are a member.",
                "Change your settings at https://app.example/profile", "https://app.example/profile");
        MimeMessage mime = new MimeMessage(Session.getInstance(new Properties()));
        MimeMessageHelper helper = new MimeMessageHelper(mime, true, "UTF-8");
        helper.setFrom(new InternetAddress("no-reply@hsp.example", c.fromName(), "UTF-8"));
        helper.setTo(new InternetAddress("resident@example.com", null, "UTF-8"));
        helper.setSubject(c.subject());
        helper.setText(c.text(), c.html());
        mime.saveChanges();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        mime.writeTo(out);
        return out.toByteArray();
    }

    /** The names of the top-level header lines (continuation lines start with white space and are not headers). */
    private static List<String> headerNames(byte[] wire) {
        String text = new String(wire, StandardCharsets.ISO_8859_1);
        String block = text.substring(0, text.indexOf("\r\n\r\n") >= 0 ? text.indexOf("\r\n\r\n") : text.indexOf("\n\n"));
        List<String> names = new ArrayList<>();
        for (String line : block.split("\r?\n")) {
            if (line.isEmpty() || line.charAt(0) == ' ' || line.charAt(0) == '\t') {
                continue;
            }
            names.add(line.substring(0, line.indexOf(':')).toLowerCase(Locale.ROOT));
        }
        return names;
    }

    @Test
    void hostileSocietyNameAndSubjectNeverCreateAHeader() throws Exception {
        for (String hostile : HOSTILE) {
            byte[] wire = wire(hostile, hostile, "Body line");
            assertThat(headerNames(wire)).as(hostile).containsOnly("date", "from", "to", "message-id", "subject", "mime-version", "content-type")
                    .doesNotContain("bcc", "cc", "reply-to");
            String header = new String(wire, StandardCharsets.ISO_8859_1);
            header = header.substring(0, header.indexOf("\n\n") >= 0 ? header.indexOf("\n\n") : header.indexOf("\r\n\r\n"));
            assertThat(header.toLowerCase(Locale.ROOT)).as(hostile).doesNotContain("\nbcc:", "\ncc:", "\nreply-to:");
        }
    }

    @Test
    void thereIsExactlyOneRecipientAndNoCopy() throws Exception {
        byte[] wire = wire("Green Park", "Dues", "Body");
        MimeMessage parsed = new MimeMessage(Session.getInstance(new Properties()), new java.io.ByteArrayInputStream(wire));
        assertThat(parsed.getAllRecipients()).hasSize(1);
        assertThat(parsed.getRecipients(jakarta.mail.Message.RecipientType.TO)).hasSize(1);
        assertThat(parsed.getReplyTo()).as("Reply-To falls back to From when absent").hasSize(1);
        assertThat(parsed.getHeader("Reply-To")).isNull();
    }

    @Test
    void markupInAnyValueStaysTextInTheHtmlPart() throws Exception {
        EmailComposer.Composed c = EmailComposer.compose("<b>Green</b>", "<i>Dues</i>", "<img src=x onerror=alert(1)> &amp; \"quote\" 'single' <a href=\"https://evil\">x</a>",
                "Reason <u>line</u>", "Settings <script>x</script>", "https://app.example/profile");
        assertThat(c.html()).doesNotContain("<img", "<script", "<i>", "<b>", "<u>", "href=\"https://evil\"");
        assertThat(c.html()).contains("&lt;img src=x onerror=alert(1)&gt;", "&amp;amp;");
        assertThat(c.html()).as("no remote resource, tracking or image").doesNotContain("<link", "<style", "<iframe", "background:url");
    }
}
