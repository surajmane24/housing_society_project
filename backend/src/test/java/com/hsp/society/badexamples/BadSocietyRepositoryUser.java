package com.hsp.society.badexamples;

import com.hsp.society.repository.SocietyRepository;

/** G-F3-1: a class of the society module outside its services (here a controller-like class) that uses the society repository. */
public class BadSocietyRepositoryUser {
    private SocietyRepository societies;

    public String nameOf(java.util.UUID id) {
        return societies.findById(id).map(s -> s.getName()).orElse("");
    }
}
