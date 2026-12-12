package com.hsp.badexamples;

import jakarta.persistence.EntityManager;

/** Case 12: a JPQL query on Person through the entity manager (the text inside cannot be seen, so the entity manager is forbidden). */
public class BadJpqlOnPerson {
    private EntityManager em;

    Object everyone() {
        return em.createQuery("select p from Person p").getResultList();
    }
}
