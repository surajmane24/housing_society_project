package com.hsp.notification.api;

import com.hsp.common.contact.EmailAddress;
import java.time.Instant;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Glossary "Notification request": what a feature hands to F-010 for one business event (design 2.2). The request key never repeats
 * the type (D-10): {@code bill:<id>}, {@code payment:<id>}, {@code flat:<id>:<date>} ... Same type and key = the same request (BR-2).
 */
public final class NotificationRequest {

    public static final Pattern KEY = Pattern.compile("^[A-Za-z0-9:._-]{1,120}$");

    private final String type;
    private final String key;
    private final Source source;
    private final UUID flatId;
    private final RecipientRule recipients;
    private final Map<String, Value> values;
    private final Instant notBefore;
    private final Priority priority;
    private final UUID requestedBy;
    private final EmailAddress toAddress;
    private final boolean unnamed;

    private NotificationRequest(Builder b) {
        this.type = b.type;
        this.key = b.key;
        this.source = b.source;
        this.flatId = b.flatId;
        this.recipients = b.recipients;
        this.values = Collections.unmodifiableMap(new LinkedHashMap<>(b.values));
        this.notBefore = b.notBefore;
        this.priority = b.priority;
        this.requestedBy = b.requestedBy;
        this.toAddress = b.toAddress;
        this.unnamed = b.unnamed;
    }

    public static Builder of(String type) {
        return new Builder(type);
    }

    public String type() {
        return type;
    }

    public String key() {
        return key;
    }

    /** May be null (a test message has no Source). */
    public Source source() {
        return source;
    }

    /** The flat the Notification is about, or null; Inbox items of a flat are hidden when the person's link ends (BR-17). */
    public UUID flatId() {
        return flatId;
    }

    public RecipientRule recipients() {
        return recipients;
    }

    public Map<String, Value> values() {
        return values;
    }

    /** Null = now. */
    public Instant notBefore() {
        return notBefore;
    }

    /** Null = the type's Priority. */
    public Priority priority() {
        return priority;
    }

    /** The member who caused it (limits and the log), or null for a job. */
    public UUID requestedBy() {
        return requestedBy;
    }

    /**
     * F-025 (design 5.7): the address the e-mail goes to, or null for the address of the Recipient. It exists only in memory: it is never stored,
     * a Delivery keeps its masked form only.
     */
    public EmailAddress toAddress() {
        return toAddress;
    }

    /** B-097: the texts name no person, because the address was never confirmed ({@code MailNaming}). Only for a type that is sent at once. */
    public boolean unnamed() {
        return unnamed;
    }

    @Override
    public String toString() {
        return "NotificationRequest[" + type + " " + key + "]";
    }

    public static final class Builder {
        private final String type;
        private String key;
        private Source source;
        private UUID flatId;
        private RecipientRule recipients;
        private final Map<String, Value> values = new LinkedHashMap<>();
        private Instant notBefore;
        private Priority priority;
        private UUID requestedBy;
        private EmailAddress toAddress;
        private boolean unnamed;

        private Builder(String type) {
            this.type = Objects.requireNonNull(type, "type");
        }

        public Builder key(String value) {
            if (value == null || !KEY.matcher(value).matches()) {
                throw new IllegalArgumentException("Request key must match " + KEY.pattern());
            }
            this.key = value;
            return this;
        }

        public Builder source(Source value) {
            this.source = value;
            return this;
        }

        public Builder flat(UUID value) {
            this.flatId = value;
            return this;
        }

        public Builder recipients(RecipientRule value) {
            this.recipients = value;
            return this;
        }

        public Builder value(String name, Value value) {
            values.put(Objects.requireNonNull(name), Objects.requireNonNull(value));
            return this;
        }

        public Builder notBefore(Instant value) {
            this.notBefore = value;
            return this;
        }

        public Builder priority(Priority value) {
            this.priority = value;
            return this;
        }

        public Builder requestedBy(UUID memberId) {
            this.requestedBy = memberId;
            return this;
        }

        /** Only for {@code requestNow} and a type built with {@link NotificationTypeDefinition.Builder#addressFromRequest()}, which needs it. */
        public Builder toAddress(EmailAddress value) {
            this.toAddress = value;
            return this;
        }

        /** The variant of the texts that names no person; put no name into the Values then. Only for {@code requestNow}, like {@link #toAddress}. */
        public Builder unnamed() {
            this.unnamed = true;
            return this;
        }

        public NotificationRequest build() {
            Objects.requireNonNull(key, "key");
            Objects.requireNonNull(recipients, "recipients");
            return new NotificationRequest(this);
        }
    }
}
