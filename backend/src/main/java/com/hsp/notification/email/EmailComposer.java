package com.hsp.notification.email;

import com.hsp.notification.template.PushText;
import com.hsp.notification.template.SafeMessageText;
import org.springframework.web.util.HtmlUtils;

/**
 * Design 5.6 (US-5, AC-3.3, AC-3.4, AC-5.2, AC-5.3): the parts of one e-mail from the texts the Template already made. Pure, so every
 * rule is a unit test. The plain-text part is the body and a footer; the HTML part is the same text with HTML escaped (a Value that
 * looks like markup stays text, AC-3.3), no image, no tracking, no shortened link. From name and subject are one line (AC-3.4); there is
 * no Reply-To anywhere (AC-5.2).
 */
final class EmailComposer {

    /** Room of the From name before " via HSP" and of the subject (code points). */
    static final int NAME_MAX = 80;
    static final int SUBJECT_MAX = 200;
    static final String VIA = " via HSP";

    /** {@code fromName} is the display name only; the address is the server's no-reply address. */
    record Composed(String fromName, String subject, String text, String html) {}

    private EmailComposer() {}

    /**
     * @param reasonLine why the person gets this e-mail, in his language
     * @param settingsLine where he changes his settings, in his language; may contain the {@code url}
     * @param url the HSP web address of the profile page; blank = no link line (the web address is not set on this server)
     */
    static Composed compose(String societyName, String subject, String body, String reasonLine, String settingsLine, String url) {
        String name = PushText.cut(SafeMessageText.oneLine(societyName == null ? "" : societyName).strip(), NAME_MAX);
        String fromName = (name.isEmpty() ? "HSP" : name + VIA);
        String cleanSubject = PushText.cut(SafeMessageText.oneLine(subject == null ? "" : subject).strip(), SUBJECT_MAX);
        if (cleanSubject.isEmpty()) {
            cleanSubject = "HSP";
        }
        String bodyText = body == null ? "" : body.replace("\r\n", "\n").replace('\r', '\n').strip();
        String reason = oneLine(reasonLine);
        String settings = oneLine(settingsLine);
        boolean link = url != null && !url.isBlank();

        StringBuilder text = new StringBuilder(bodyText).append("\n\n-- \n").append(reason);
        if (!settings.isEmpty()) {
            text.append('\n').append(settings);
        }
        text.append('\n');

        StringBuilder html = new StringBuilder("<!DOCTYPE html>\n<html><body style=\"font-family:Arial,Helvetica,sans-serif;font-size:15px;color:#1a1a1a\">\n");
        html.append("<p>").append(HtmlUtils.htmlEscape(bodyText).replace("\n", "<br>\n")).append("</p>\n");
        html.append("<hr style=\"border:none;border-top:1px solid #cccccc\">\n<p style=\"font-size:12px;color:#555555\">")
                .append(HtmlUtils.htmlEscape(reason));
        if (!settings.isEmpty()) {
            html.append("<br>\n");
            String escaped = HtmlUtils.htmlEscape(settings);
            if (link && settings.contains(url)) {
                String escapedUrl = HtmlUtils.htmlEscape(url);
                html.append(escaped.replace(escapedUrl, "<a href=\"" + escapedUrl + "\">" + escapedUrl + "</a>"));
            } else {
                html.append(escaped);
            }
        }
        html.append("</p>\n</body></html>\n");
        return new Composed(fromName, cleanSubject, text.toString(), html.toString());
    }

    private static String oneLine(String value) {
        return value == null ? "" : SafeMessageText.oneLine(value).strip();
    }
}
