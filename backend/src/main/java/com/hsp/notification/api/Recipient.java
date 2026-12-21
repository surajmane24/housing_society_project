package com.hsp.notification.api;

import com.hsp.flat.entity.LinkRelation;
import java.util.Collections;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Glossary "Recipient": one person found by the Recipient rule when the request is processed. {@code values} are this person's own
 * Values (an audience may give a tenant other amounts than an owner, design 5.8); they override the request's Values.
 * {@code emailConfirmed} means the e-mail address may be used for the type: confirmed, or present for the confirmation code itself.
 * {@code relations} (R-6a): the link relations to the request's flat by which he was selected (empty for rules that name persons or
 * roles); stored with the Notification and the Inbox item. An audience may narrow them to the link it used ({@link #withRelations}).
 */
public record Recipient(UUID memberId, UUID personId, String name, String language, boolean emailConfirmed, Map<String, Value> values,
        Set<LinkRelation> relations) {

    public Recipient {
        values = values == null ? Map.of() : Collections.unmodifiableMap(new LinkedHashMap<>(values));
        relations = relations == null || relations.isEmpty() ? Set.of() : Collections.unmodifiableSet(EnumSet.copyOf(relations));
    }

    /** A Recipient not selected through a flat link. */
    public Recipient(UUID memberId, UUID personId, String name, String language, boolean emailConfirmed, Map<String, Value> values) {
        this(memberId, personId, name, language, emailConfirmed, values, Set.of());
    }

    /** The same Recipient with his own Values. */
    public Recipient withValues(Map<String, Value> own) {
        return new Recipient(memberId, personId, name, language, emailConfirmed, own, relations);
    }

    /** The same Recipient selected by these relations only (the link an audience used, e.g. Owner wins over Tenant on one flat). */
    public Recipient withRelations(Set<LinkRelation> used) {
        return new Recipient(memberId, personId, name, language, emailConfirmed, values, used);
    }

    /** The name is a person's: never in logs (AC-18.3). */
    @Override
    public String toString() {
        return "Recipient[" + memberId + "]";
    }
}
