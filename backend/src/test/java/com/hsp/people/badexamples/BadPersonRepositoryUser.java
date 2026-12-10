package com.hsp.people.badexamples;

import com.hsp.people.repository.PersonRepository;

/** Uses the platform-level person repository outside com.hsp.people.service. */
public class BadPersonRepositoryUser {
    private PersonRepository persons;
}
