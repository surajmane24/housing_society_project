package com.hsp.notification.template;

import com.hsp.notification.api.Channel;
import com.hsp.notification.api.NotificationTypeDefinition;
import com.hsp.notification.service.NotificationCatalogue;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Properties;
import java.util.Set;
import java.util.function.BinaryOperator;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * The Templates (design 5.5, BR-21): UTF-8 bundles {@code notifications.properties}, {@code _hi}, {@code _mr} read here, not by Spring's
 * {@code MessageSource} (trap 13: no {@code MessageFormat} rules). Keys {@code notification.<TYPE>.<inApp|push|email|sms>.<title|body|subject>};
 * a type-level {@code notification.<TYPE>.title}, {@code .body} or {@code .body.lines} (a list of line keys) serves every Channel that has
 * no own key. A language that is not approved (R-5, {@code hsp.notification.approved-languages}) or a missing key gives English, never a key
 * name (AC-2.2). The Hindi and Marathi texts of an unapproved bundle ({@code hsp.notification.unapproved-bundles}, F-025 AC-3.8, Q19) are drafts:
 * a type or text of such a bundle is English for everybody, whatever languages are approved. The server does not start when a Channel of a type has no English Template or a Template uses a Placeholder the type does
 * not list (AC-2.1, AC-2.4).
 *
 * <p>B-097: {@code <key>.unnamed} is the variant for an address nobody confirmed. It must not use {@code {name}}, and a type that may go to such an address
 * needs one wherever its text names the person; else the server does not start.
 *
 * <p>B-072: {@code <key>.one} is the variant for one thing, of a type with {@link NotificationTypeDefinition#pluralBy()}. A language that has the text but not this
 * variant uses the text, never the English variant.
 */
@Component
public class TemplateCatalogue {

    /** One part of one Channel. */
    public enum Part {
        IN_APP_TITLE(Channel.IN_APP, "inApp", "title"),
        IN_APP_BODY(Channel.IN_APP, "inApp", "body"),
        PUSH_TITLE(Channel.PUSH, "push", "title"),
        PUSH_BODY(Channel.PUSH, "push", "body"),
        EMAIL_SUBJECT(Channel.EMAIL, "email", "subject"),
        EMAIL_BODY(Channel.EMAIL, "email", "body"),
        SMS_BODY(Channel.SMS, "sms", "body"),
        WHATSAPP_BODY(Channel.WHATSAPP, "whatsapp", "body");

        final Channel channel;
        final String channelKey;
        final String part;

        Part(Channel channel, String channelKey, String part) {
            this.channel = channel;
            this.channelKey = channelKey;
            this.part = part;
        }

        boolean isBody() {
            return part.equals("body");
        }
    }

    /** The end of the key of a text that names no person. */
    public static final String UNNAMED = ".unnamed";
    /** The end of the key of a text that speaks of one thing. */
    static final String ONE = ".one";
    static final String NAME = "name";
    public static final List<String> LANGUAGES = List.of("en", "hi", "mr");
    static final Pattern PLACEHOLDER = Pattern.compile("\\{([a-z][A-Za-z0-9]{0,39})}");

    private final Map<String, Properties> bundles = new HashMap<>();
    private final Set<String> approved;
    /** The keys of the unapproved bundles: their Hindi and Marathi texts are never given out. */
    private final Set<String> draftKeys;

    public TemplateCatalogue(NotificationCatalogue catalogue,
            @Value("${hsp.notification.template-bundles:notifications,notifications-f025,notifications-p1}") List<String> basenames,
            @Value("${hsp.notification.approved-languages:en}") List<String> approvedLanguages,
            @Value("${hsp.notification.unapproved-bundles:notifications-f025,notifications-p1}") List<String> unapprovedBundles) {
        List<String> names = basenames.stream().map(String::trim).toList();
        Set<String> unapproved = new LinkedHashSet<>(unapprovedBundles.stream().map(String::trim).filter(b -> !b.isEmpty()).toList());
        if (!names.containsAll(unapproved)) {
            // a misspelt name would send the drafts, so the server does not start
            throw new IllegalStateException("hsp.notification.unapproved-bundles names a bundle that is not in hsp.notification.template-bundles: " + unapproved);
        }
        Set<String> drafts = new HashSet<>();
        for (String language : LANGUAGES) {
            Properties merged = new Properties();
            for (String base : names) {
                Properties p = load(base + (language.equals("en") ? "" : "_" + language) + ".properties",
                        language.equals("en") && (base.equals("notifications") || unapproved.contains(base)));
                if (unapproved.contains(base)) {
                    drafts.addAll(p.stringPropertyNames());
                }
                for (String key : p.stringPropertyNames()) {
                    if (merged.containsKey(key)) {
                        throw new IllegalStateException("Template key " + key + " is in two bundles");
                    }
                    merged.setProperty(key, p.getProperty(key));
                }
            }
            bundles.put(language, merged);
        }
        Set<String> a = new LinkedHashSet<>(List.of("en"));
        approvedLanguages.stream().map(String::trim).filter(LANGUAGES::contains).forEach(a::add);
        this.approved = Set.copyOf(a);
        this.draftKeys = Set.copyOf(drafts);
        check(catalogue);
    }

    private static Properties load(String name, boolean required) {
        Properties p = new Properties();
        try (InputStream in = TemplateCatalogue.class.getResourceAsStream("/" + name)) {
            if (in == null) {
                if (required) {
                    throw new IllegalStateException("The Template bundle " + name + " is missing");
                }
                return p;
            }
            p.load(new InputStreamReader(in, StandardCharsets.UTF_8));
            return p;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** The language the Recipient gets: his own when approved, else English (R-5). */
    public String language(String personLanguage) {
        return personLanguage != null && approved.contains(personLanguage) ? personLanguage : "en";
    }

    /** The language of a whole message of this type: English while a text of the type is a draft, so no message mixes two languages. */
    public String languageOfType(String type, String personLanguage) {
        String prefix = "notification." + type + ".";
        return draftKeys.stream().anyMatch(k -> k.startsWith(prefix)) ? "en" : language(personLanguage);
    }

    /** The language of a text that belongs to no type (the login code mail): English while it is a draft. */
    public String languageOfText(String key, String personLanguage) {
        return draftKeys.contains(key) ? "en" : language(personLanguage);
    }

    /** A text of the bundle in the language, else English, else null. A draft is always English. */
    public String text(String key, String language) {
        return stored(key, draftKeys.contains(key) ? "en" : language);
    }

    private String stored(String key, String language) {
        String own = bundles.getOrDefault(language, bundles.get("en")).getProperty(key);
        return own != null ? own : bundles.get("en").getProperty(key);
    }

    /** The Template of a type's part in the language (each key falls back to English on its own). Empty when there is none. */
    public Optional<Template> template(String type, Part part, String language) {
        return template(type, part, language, false);
    }

    /** With {@code unnamed} the variant that names no person, wherever there is one (B-097). */
    public Optional<Template> template(String type, Part part, String language, boolean unnamed) {
        return template(type, part, language, unnamed, false);
    }

    /** With {@code one} the variant for one thing, wherever there is one (B-072). */
    Optional<Template> template(String type, Part part, String language, boolean unnamed, boolean one) {
        return template(type, part, language, unnamed, one ? this::textForOne : this::text);
    }

    private String textForOne(String key, String language) {
        String own = draftKeys.contains(key) ? "en" : language;
        return storedForOne(key, own);
    }

    private String storedForOne(String key, String language) {
        Properties texts = bundles.getOrDefault(language, bundles.get("en"));
        String variant = (texts.containsKey(key) ? texts : bundles.get("en")).getProperty(key + ONE);
        return variant != null ? variant : stored(key, language);
    }

    private static Optional<Template> template(String type, Part part, String language, boolean unnamed, BinaryOperator<String> texts) {
        List<String> keys = new ArrayList<>();
        keys.add("notification." + type + "." + part.channelKey + "." + part.part);
        if (part.isBody()) {
            keys.add("notification." + type + "." + part.channelKey + ".body.lines");
            keys.add("notification." + type + ".body");
            keys.add("notification." + type + ".body.lines");
        } else {
            keys.add("notification." + type + ".title");
        }
        for (String key : keys) {
            String value = unnamed ? texts.apply(key + UNNAMED, language) : null;
            if (value != null) {
                return Optional.of(new Template(key + UNNAMED, List.of(value)));
            }
            value = texts.apply(key, language);
            if (value == null) {
                continue;
            }
            if (!key.endsWith(".lines")) {
                return Optional.of(new Template(key, List.of(value)));
            }
            List<String> lines = new ArrayList<>();
            for (String lineKey : Arrays.stream(value.split(",")).map(String::trim).filter(s -> !s.isEmpty()).toList()) {
                String line = texts.apply(lineKey, language);
                if (line == null) {
                    throw new TemplateException("The line " + lineKey + " of " + key + " has no text");
                }
                lines.add(line);
            }
            return Optional.of(new Template(key, lines));
        }
        return Optional.empty();
    }

    /** The parts a Channel needs. */
    public static List<Part> parts(Channel channel) {
        return Arrays.stream(Part.values()).filter(p -> p.channel == channel).toList();
    }

    public static Set<String> placeholders(Template t) {
        Set<String> out = new LinkedHashSet<>();
        for (String line : t.lines()) {
            Matcher m = PLACEHOLDER.matcher(line);
            while (m.find()) {
                out.add(m.group(1));
            }
        }
        return out;
    }

    /** AC-2.1, AC-2.4: every Channel part of every type has an English Template that uses only the type's Placeholders, in each language. */
    private void check(NotificationCatalogue catalogue) {
        List<String> problems = new ArrayList<>();
        for (NotificationTypeDefinition type : catalogue.types()) {
            for (Channel channel : type.channels()) {
                for (Part part : parts(channel)) {
                    for (String language : LANGUAGES) {
                        Optional<Template> t;
                        try {
                            t = template(type.code(), part, language, false, this::stored); // drafts are checked too
                        } catch (TemplateException e) {
                            problems.add(e.getMessage());
                            continue;
                        }
                        if (t.isEmpty()) {
                            problems.add(type.code() + " has no Template for " + part);
                            break;
                        }
                        Set<String> unknown = new LinkedHashSet<>(placeholders(t.get()));
                        unknown.removeAll(type.placeholders());
                        if (!unknown.isEmpty()) {
                            problems.add(type.code() + " " + part + " (" + language + ") uses Placeholders the type does not list: " + unknown);
                        }
                        if (type.pluralBy() != null) {
                            Set<String> ofOne = new LinkedHashSet<>(placeholders(template(type.code(), part, language, false, this::storedForOne).orElseThrow()));
                            ofOne.removeAll(type.placeholders());
                            if (!ofOne.isEmpty()) {
                                problems.add(type.code() + " " + part + " (" + language + ") uses Placeholders the type does not list in the text for one: " + ofOne);
                            }
                        }
                        if (type.unconfirmedEmailAllowed()
                                && placeholders(template(type.code(), part, language, true, this::stored).orElseThrow()).contains(NAME)) {
                            problems.add(type.code() + " " + part + " (" + language + ") names the person at an address nobody confirmed");
                        }
                    }
                }
            }
        }
        // also the variants that belong to no type (the login code)
        bundles.forEach((language, texts) -> texts.stringPropertyNames().stream().filter(k -> k.endsWith(UNNAMED))
                .filter(k -> placeholders(new Template(k, List.of(texts.getProperty(k)))).contains(NAME))
                .forEach(k -> problems.add(k + " (" + language + ") uses the Placeholder " + NAME)));
        if (!problems.isEmpty()) {
            throw new IllegalStateException("Notification Templates are not complete: " + problems);
        }
    }
}
