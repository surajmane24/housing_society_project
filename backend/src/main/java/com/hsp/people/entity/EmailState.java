package com.hsp.people.entity;

import com.hsp.common.contact.EmailAddress;

/**
 * What the committee sees of the address of a person (F-025 AC-7.5, 9.2): never the address itself. A stored text that is no usable address (from before the
 * format rule) counts as missing, as for the login code and the message to the person (B-098). {@code MemberRepository} asks the same in queries.
 */
public enum EmailState {
    MISSING,
    NOT_CONFIRMED,
    CONFIRMED;

    public static EmailState of(Person person) {
        return EmailAddress.parse(person.getEmail()).isEmpty() ? MISSING : person.getEmailConfirmedAt() == null ? NOT_CONFIRMED : CONFIRMED;
    }
}
