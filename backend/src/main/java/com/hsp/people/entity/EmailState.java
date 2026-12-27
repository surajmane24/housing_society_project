package com.hsp.people.entity;

/** What the committee sees of the address of a person (F-025 AC-7.5, 9.2): never the address itself. */
public enum EmailState {
    MISSING,
    NOT_CONFIRMED,
    CONFIRMED;

    public static EmailState of(Person person) {
        return person.getEmail() == null ? MISSING : person.getEmailConfirmedAt() == null ? NOT_CONFIRMED : CONFIRMED;
    }
}
