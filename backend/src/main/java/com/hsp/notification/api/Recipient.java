package com.hsp.notification.api;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Glossary "Recipient": one person found by the Recipient rule when the request is processed. {@code values} are this person's own
 * Values (an audience may give a tenant other amounts than an owner, design 5.8); they override the request's Values.
 * {@code emailConfirmed} means the e-mail address may be used for the type: confirmed, or present for the confirmation code itself.
 */
public record Recipient(UUID memberId, UUID personId, String name, String language, boolean emailConfirmed, Map<String, Value> values) {

    public Recipient {
        values = values == null ? Map.of() : Collections.unmodifiableMap(new LinkedHashMap<>(values));
    }

    /** The same Recipient with his own Values. */
    public Recipient withValues(Map<String, Value> own) {
        return new Recipient(memberId, personId, name, language, emailConfirmed, own);
    }

    /** The name is a person's: never in logs (AC-18.3). */
    @Override
    public String toString() {
        return "Recipient[" + memberId + "]";
    }
}
