package com.hsp.badexamples;

import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import java.util.function.Function;

/** Case 6: a method reference to createNativeQuery (a reference is not a call). */
public class BadMethodReference {
    private EntityManager em;

    Function<String, Query> reference() {
        return em::createNativeQuery;
    }
}
