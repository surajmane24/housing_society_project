package com.hsp.badexamples;

import jakarta.persistence.NamedQuery;

/** SEC-22 G21: {@code @NamedQuery} on a class (no @Entity here): the text is read like a {@code @Query}. */
@NamedQuery(name = "G21.everyone", query = "select p from Person p")
public class BadNamedQueryOnEntity {}
