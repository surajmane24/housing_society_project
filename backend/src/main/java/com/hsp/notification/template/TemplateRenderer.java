package com.hsp.notification.template;

import com.hsp.notification.api.Channel;
import com.hsp.notification.api.NotificationTypeDefinition;
import com.hsp.notification.api.Value;
import com.hsp.notification.template.TemplateCatalogue.Part;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import org.springframework.stereotype.Component;

/**
 * Design 5.5: fills the Templates of a type for one Recipient. {@code {name}} is replaced by the formatted Value and nothing else;
 * a Placeholder without Value is a {@link TemplateException} (AC-2.4); a line whose Value is omitted is left out. Inbox and e-mail
 * keep the full text (lines joined by a line break), push joins lines with a space and is cut to 65 / 240 (AC-2.5). Values changed
 * by the Safe message text rule are named in {@link Rendered#cleanedPlaceholders()} (the caller writes one warning, AC-3.5).
 */
@Component
public class TemplateRenderer {

    /** Room of the stored texts (V18): inbox title 300, body 4000 characters. */
    static final int TITLE_ROOM = 300;
    static final int BODY_ROOM = 4000;

    /** The texts of one Recipient; a part of a Channel the type does not have is null. */
    public record Rendered(String language, String inAppTitle, String inAppBody, String pushTitle, String pushBody, String emailSubject,
            String emailBody, Set<String> cleanedPlaceholders) {}

    private final TemplateCatalogue templates;

    public TemplateRenderer(TemplateCatalogue templates) {
        this.templates = templates;
    }

    public Rendered render(NotificationTypeDefinition type, String personLanguage, Map<String, Value> values) {
        return render(type, personLanguage, values, false);
    }

    /** With {@code unnamed} the texts for an address nobody confirmed: they name no person (B-097). */
    public Rendered render(NotificationTypeDefinition type, String personLanguage, Map<String, Value> values, boolean unnamed) {
        String language = templates.languageOfType(type.code(), personLanguage);
        Set<String> cleaned = new LinkedHashSet<>();
        boolean inApp = type.channels().contains(Channel.IN_APP);
        boolean push = type.channels().contains(Channel.PUSH);
        boolean email = type.channels().contains(Channel.EMAIL);
        // the inbox copy is made for every type that has one; push and e-mail texts only for their Channels
        String inAppTitle = inApp ? PushText.cut(text(type, Part.IN_APP_TITLE, language, values, unnamed, false, " ", cleaned), TITLE_ROOM) : null;
        String inAppBody = inApp ? PushText.cut(text(type, Part.IN_APP_BODY, language, values, unnamed, true, "\n", cleaned), BODY_ROOM) : null;
        String pushTitle = push ? PushText.cut(text(type, Part.PUSH_TITLE, language, values, unnamed, false, " ", cleaned), PushText.TITLE_MAX) : null;
        String pushBody = push ? PushText.cut(text(type, Part.PUSH_BODY, language, values, unnamed, false, " ", cleaned), PushText.BODY_MAX) : null;
        String subject = email ? PushText.cut(text(type, Part.EMAIL_SUBJECT, language, values, unnamed, false, " ", cleaned), TITLE_ROOM) : null;
        String emailBody = email ? PushText.cut(text(type, Part.EMAIL_BODY, language, values, unnamed, true, "\n", cleaned), BODY_ROOM) : null;
        return new Rendered(language, inAppTitle, inAppBody, pushTitle, pushBody, subject, emailBody, Set.copyOf(cleaned));
    }

    /**
     * One text of the bundles that belongs to no Notification type (the login code mail, F-025), in the language of the person when it is
     * approved, else English. Each Placeholder is replaced once, by a Value made safe and on one line, so a name can neither change the layout
     * nor bring in another Placeholder.
     */
    public String plainText(String key, String personLanguage, Map<String, String> values) {
        String text = templates.text(key, templates.languageOfText(key, personLanguage));
        if (text == null) {
            throw new TemplateException("There is no text " + key);
        }
        return TemplateCatalogue.PLACEHOLDER.matcher(text).replaceAll(m -> {
            String value = values.get(m.group(1));
            if (value == null) {
                throw new TemplateException(key + ": no Value for the Placeholder " + m.group(1));
            }
            return Matcher.quoteReplacement(SafeMessageText.oneLine(value));
        });
    }

    /** The language of a mail made of these texts: that of the person, or English while one of them is a draft or his language is not approved. */
    public String languageOfTexts(String personLanguage, String... keys) {
        for (String key : keys) {
            if (templates.languageOfText(key, personLanguage).equals("en")) {
                return "en";
            }
        }
        return personLanguage;
    }

    private String text(NotificationTypeDefinition type, Part part, String language, Map<String, Value> values, boolean unnamed, boolean allowLineBreaks,
            String joiner, Set<String> cleaned) {
        Optional<com.hsp.notification.template.Template> template = templates.template(type.code(), part, language, unnamed, isOne(type, values));
        if (template.isEmpty()) {
            throw new TemplateException(type.code() + " has no Template for " + part);
        }
        List<String> out = new ArrayList<>();
        boolean lines = template.get().isLines();
        for (String line : template.get().lines()) {
            String filled = fill(type, line, language, values, allowLineBreaks, lines, cleaned);
            if (filled != null) {
                out.add(filled);
            }
        }
        return String.join(joiner, out);
    }

    private static boolean isOne(NotificationTypeDefinition type, Map<String, Value> values) {
        return type.pluralBy() != null && values.get(type.pluralBy()) instanceof Value.Text count && count.text().equals("1");
    }

    /** The line with its Values, or null when an omitted Value leaves the line out. */
    private String fill(NotificationTypeDefinition type, String line, String language, Map<String, Value> values, boolean allowLineBreaks,
            boolean inLines, Set<String> cleaned) {
        Matcher m = TemplateCatalogue.PLACEHOLDER.matcher(line);
        StringBuilder out = new StringBuilder();
        while (m.find()) {
            String name = m.group(1);
            Value value = values.get(name);
            if (value == null) {
                throw new TemplateException(type.code() + ": no Value for the Placeholder " + name);
            }
            if (value instanceof Value.Omit) {
                if (inLines) {
                    return null;
                }
                throw new TemplateException(type.code() + ": the Placeholder " + name + " is omitted in a one-line Template");
            }
            SafeMessageText.Cleaned text = ValueFormatter.format(value, allowLineBreaks, key -> templates.text(key, language));
            if (text.changed()) {
                cleaned.add(name);
            }
            m.appendReplacement(out, Matcher.quoteReplacement(text.text()));
        }
        m.appendTail(out);
        return out.toString();
    }
}
