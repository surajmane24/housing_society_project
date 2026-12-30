package com.hsp.notification.api;

import java.util.Collections;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Glossary "Notification type", contributed as a bean by the owning module (D-9, recipe 2.3 step 1). It fixes the Category, the
 * Priority, the Channels ({@link Channel#IN_APP} = the type has an Inbox item), the Placeholders a request may fill, the society
 * switches it obeys, and whether it accepts secret Values (never stored; such requests are always expanded at once).
 */
public final class NotificationTypeDefinition {

    private static final Pattern CODE = Pattern.compile("^[A-Z][A-Z0-9_]{1,39}$");
    private static final Pattern PLACEHOLDER = Pattern.compile("^[a-z][A-Za-z0-9]{0,39}$");

    private final String code;
    private final String category;
    private final Priority priority;
    private final boolean priorityFromRequest;
    private final Set<Channel> channels;
    private final Set<String> placeholders;
    private final Set<SocietySwitch> switches;
    private final boolean transientValues;
    private final boolean unconfirmedEmailAllowed;
    private final MailClass mailClass;
    private final boolean addressFromRequest;
    private final boolean anyStatus;
    private final boolean placeTakenByRequest;
    private final String pluralBy;

    private NotificationTypeDefinition(Builder b) {
        this.code = b.code;
        this.category = b.category;
        this.priority = b.priority;
        this.priorityFromRequest = b.priorityFromRequest;
        this.channels = Collections.unmodifiableSet(EnumSet.copyOf(b.channels));
        this.placeholders = Collections.unmodifiableSet(new LinkedHashSet<>(b.placeholders));
        this.switches = b.switches.isEmpty() ? Set.of() : Collections.unmodifiableSet(EnumSet.copyOf(b.switches));
        this.transientValues = b.transientValues;
        this.unconfirmedEmailAllowed = b.unconfirmedEmailAllowed;
        this.mailClass = b.mailClass;
        this.addressFromRequest = b.addressFromRequest;
        this.anyStatus = b.anyStatus;
        this.placeTakenByRequest = b.placeTakenByRequest;
        this.pluralBy = b.pluralBy;
    }

    public static Builder of(String code, String category) {
        return new Builder(code, category);
    }

    public String code() {
        return code;
    }

    public String category() {
        return category;
    }

    public Priority priority() {
        return priority;
    }

    /** True when a request may set its own Priority (otherwise the type's Priority is used and another one is refused). */
    public boolean priorityFromRequest() {
        return priorityFromRequest;
    }

    public Set<Channel> channels() {
        return channels;
    }

    public boolean hasInbox() {
        return channels.contains(Channel.IN_APP);
    }

    /** The external Channels (each gets a Delivery). */
    public List<Channel> externalChannels() {
        return channels.stream().filter(Channel::isExternal).toList();
    }

    public Set<String> placeholders() {
        return placeholders;
    }

    public Set<SocietySwitch> switches() {
        return switches;
    }

    public boolean transientValues() {
        return transientValues;
    }

    /** True for the e-mail confirmation code only: it goes to an address that is not confirmed yet (Q3, US-6). */
    public boolean unconfirmedEmailAllowed() {
        return unconfirmedEmailAllowed;
    }

    /** The daily limit the e-mails of this type count for (F-025 US-2). */
    public MailClass mailClass() {
        return mailClass;
    }

    /** F-025: the e-mail goes to {@link NotificationRequest#toAddress()} and never to the address of the person (an address he had, or wants). */
    public boolean addressFromRequest() {
        return addressFromRequest;
    }

    /** F-025: the type also reaches a person who is Invited or Deactivated; every other type reaches Active people only (F-010 BR-4). */
    public boolean anyStatus() {
        return anyStatus;
    }

    /** B-091: whoever makes the request took the place of the day for the e-mail, or refused; the sender takes none. */
    public boolean placeTakenByRequest() {
        return placeTakenByRequest;
    }

    /** B-072: the Placeholder with the number of things the texts speak of, or null. When it is 1, the text {@code <key>.one} is used wherever there is one. */
    public String pluralBy() {
        return pluralBy;
    }

    @Override
    public String toString() {
        return "NotificationType[" + code + "]";
    }

    public static final class Builder {
        private final String code;
        private final String category;
        private Priority priority = Priority.NORMAL;
        private boolean priorityFromRequest;
        private final Set<Channel> channels = EnumSet.noneOf(Channel.class);
        private final Set<String> placeholders = new LinkedHashSet<>();
        private final Set<SocietySwitch> switches = EnumSet.noneOf(SocietySwitch.class);
        private boolean transientValues;
        private boolean unconfirmedEmailAllowed;
        private MailClass mailClass = MailClass.OTHER;
        private boolean addressFromRequest;
        private boolean anyStatus;
        private boolean placeTakenByRequest;
        private String pluralBy;

        private Builder(String code, String category) {
            if (code == null || !CODE.matcher(code).matches()) {
                throw new IllegalArgumentException("Type code must match " + CODE.pattern() + ": " + code);
            }
            this.code = code;
            this.category = Objects.requireNonNull(category, "category");
        }

        public Builder channels(Channel... values) {
            channels.addAll(List.of(values));
            return this;
        }

        public Builder placeholders(String... names) {
            for (String n : names) {
                if (!PLACEHOLDER.matcher(n).matches()) {
                    throw new IllegalArgumentException("Placeholder name must match " + PLACEHOLDER.pattern() + ": " + n);
                }
                placeholders.add(n);
            }
            return this;
        }

        public Builder priority(Priority value) {
            this.priority = Objects.requireNonNull(value);
            return this;
        }

        /** Requests of this type may choose Normal or Urgent themselves (F-014 visitor at the gate, F-019 emergency). */
        public Builder priorityFromRequest() {
            this.priorityFromRequest = true;
            return this;
        }

        public Builder switches(SocietySwitch... values) {
            switches.addAll(List.of(values));
            return this;
        }

        /** The type accepts {@link Value#secret}; its requests are always expanded at once and never stored with the secret. */
        public Builder transientValues() {
            this.transientValues = true;
            return this;
        }

        /** The e-mail Channel of this type may use an address that is not confirmed (only the confirmation code itself, BR-9). */
        public Builder unconfirmedEmailAllowed() {
            this.unconfirmedEmailAllowed = true;
            return this;
        }

        /** The e-mails of this type are account mails ({@link MailClass#ACCOUNT}): they have their own small daily limit. */
        public Builder accountMail() {
            this.mailClass = MailClass.ACCOUNT;
            return this;
        }

        /**
         * B-091: the message to the mailbox a person had ({@link MailClass#CHANGED}). Its address is stored with the change ({@code held_mail}, B-112)
         * and the worker sends it. Its place of the day comes from the change ({@link NotificationService#bookFormerAddressMail()}, B-113), so the sender takes
         * none and nothing waits for one. Its text may hold no secret Value.
         */
        public Builder formerAddressMail() {
            this.mailClass = MailClass.CHANGED;
            this.placeTakenByRequest = true;
            return this;
        }

        /** The caller of {@code requestNow} takes the place of the day itself, in its transaction ({@code MailBudget.takeInRequest}). */
        public Builder placeTakenByRequest() {
            this.placeTakenByRequest = true;
            return this;
        }

        /** One thing has a text of its own, {@code <key>.one}: "1 complaint is", "2 complaints are" (B-072). English, Hindi and Marathi need no third form. */
        public Builder pluralBy(String placeholder) {
            this.pluralBy = Objects.requireNonNull(placeholder);
            return this;
        }

        /**
         * The e-mail goes to the address of the request ({@link NotificationRequest.Builder#toAddress}), which exists only in memory: such a type is
         * sent by {@code requestNow} only and never by the worker (F-025 design 5.7). E-mail only.
         */
        public Builder addressFromRequest() {
            this.addressFromRequest = true;
            return this;
        }

        /** Also for people who are Invited or Deactivated: only for the messages about their own login address (F-025). E-mail only. */
        public Builder anyStatus() {
            this.anyStatus = true;
            return this;
        }

        public NotificationTypeDefinition build() {
            if (channels.isEmpty()) {
                throw new IllegalArgumentException("Type " + code + " has no Channel");
            }
            if (pluralBy != null && !placeholders.contains(pluralBy)) {
                throw new IllegalArgumentException("Type " + code + " counts by a Placeholder it does not list: " + pluralBy);
            }
            if ((addressFromRequest || anyStatus) && !channels.equals(EnumSet.of(Channel.EMAIL))) {
                throw new IllegalArgumentException("Type " + code + " must be e-mail only");
            }
            if (mailClass == MailClass.CHANGED && (!addressFromRequest || !anyStatus || transientValues)) {
                throw new IllegalArgumentException("Type " + code + " can wait only with an address of its own, for every status and without secret Values");
            }
            return new NotificationTypeDefinition(this);
        }
    }
}
